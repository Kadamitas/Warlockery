package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.RelicBlockEntity;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.UtilityDecision;
import com.kadamitas.warlockery.magic.BranchWorship;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.ritual.hex.HexRuntime;
import com.kadamitas.warlockery.ritual.hex.HexState;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class StatueBlock extends Block implements AnimatedRelic {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ACTIVE = BlockStateProperties.ENABLED;
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final List<Part> WIDE_EXTENSIONS = List.of(
        Part.BASE_LEFT, Part.BASE_RIGHT, Part.MIDDLE, Part.MIDDLE_LEFT,
        Part.MIDDLE_RIGHT, Part.TOP, Part.TOP_LEFT, Part.TOP_RIGHT
    );
    private final Map<Part, Map<Direction, VoxelShape>> shapes = new EnumMap<>(Part.class);
    private final StatueProfile profile;
    private final List<Part> extensions;

    public StatueBlock(final BlockBehaviour.Properties properties, final StatueProfile profile) {
        super(properties.pushReaction(PushReaction.IMMOVEABLE));
        this.profile = profile;
        this.extensions = switch (profile.id()) {
            case "statueofworship", "broken_hexes_statue" -> WIDE_EXTENSIONS;
            default -> List.of(Part.MIDDLE, Part.TOP);
        };
        for (final Part part : Part.values()) {
            shapes.put(part, Shapes.rotateHorizontal(northShape(part)));
        }
        // Single-block statues in old saves keep their existing positions and bindings.
        registerDefaultState(stateDefinition.any().setValue(ACTIVE, false)
            .setValue(FACING, Direction.NORTH).setValue(PART, Part.SINGLE));
    }

    public StatueProfile profile() {
        return profile;
    }

    public boolean occludes(final BlockState state) {
        // Ritual scans count a statue once even though all three pieces light up.
        return profile.effect() == StatueProfile.Effect.OCCLUDE_RITUALS
            && state.getValue(PART).anchor() && state.getValue(ACTIVE);
    }

    public static BlockPos basePosition(final BlockState state, final BlockPos pos) {
        final Part part = state.getValue(PART);
        return pos.below(part.height).relative(state.getValue(FACING).getClockWise(), -part.side);
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE, FACING, PART);
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        return shapes.get(state.getValue(PART)).get(state.getValue(FACING));
    }

    private VoxelShape northShape(final Part part) {
        final boolean patron = profile.effect() == StatueProfile.Effect.PATRON_BLESSING;
        final boolean narrow = part.side == 0 && extensions.size() == 2;
        return switch (part) {
            case SINGLE -> Shapes.block();
            case BASE -> !narrow ? Shapes.block() : Shapes.or(
                Block.box(0, 0, 0, 16, 8, 16), Block.box(2, 8, 2, 14, 16, 15)
            );
            case MIDDLE -> narrow ? Block.box(2, 0, 1, 14, 16, 15) : Shapes.block();
            case TOP -> patron ? Block.box(0, 0, 0, 16, 15, 16) : Block.box(2, 0, 2, 14, 15, 14);
            case BASE_LEFT, BASE_RIGHT -> Shapes.or(part.sideShape(12, 8, 16), part.sideShape(5, 16, 13));
            case MIDDLE_LEFT, MIDDLE_RIGHT -> part.sideShape(patron ? 11 : 8, 16, 16);
            // The pick extends above the patron's right flipper. The other side ends at the crown.
            case TOP_LEFT -> patron ? part.sideShape(14, 6, 16) : part.sideShape(8, 4, 10);
            case TOP_RIGHT -> patron ? part.sideShape(2, 13, 12) : part.sideShape(8, 4, 10);
        };
    }

    @Override
    public @Nullable BlockState getStateForPlacement(final BlockPlaceContext context) {
        final Level level = context.getLevel();
        final BlockPos base = context.getClickedPos();
        // Requiring support only at placement prevents digging under someone else's ward to bypass ownership.
        if (!level.isInWorldBounds(base.above(2)) || !Block.canSupportCenter(level, base.below(), Direction.UP)) {
            return null;
        }
        final BlockState state = defaultBlockState().setValue(PART, Part.BASE)
            .setValue(FACING, context.getHorizontalDirection().getOpposite());
        final CollisionContext collision = CollisionContext.placementContext(context.getPlayer());
        for (final Part part : extensions) {
            final BlockPos at = part.position(base, state.getValue(FACING));
            if (!level.getWorldBorder().isWithinBounds(at) || !level.getBlockState(at).canBeReplaced(context)
                || !level.isUnobstructed(state.setValue(PART, part), at, collision)) {
                return null;
            }
        }
        return state;
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(final BlockState state, final Mirror mirror) {
        return mirror == Mirror.NONE ? state : state.setValue(FACING, mirror.mirror(state.getValue(FACING)))
            .setValue(PART, state.getValue(PART).mirrored());
    }

    @Override
    protected InteractionResult useItemOn(
        final ItemStack stack,
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final InteractionHand hand,
        final BlockHitResult hit
    ) {
        if (profile.effect() != StatueProfile.Effect.PATRON_BLESSING) {
            return useWithoutItem(state, level, pos, player, hit);
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        final BlockPos base = basePosition(state, pos);
        final var binding = BoundStatueData.get(serverLevel).binding(base);
        final var target = binding.flatMap(value -> value.resolve(serverLevel.getServer()));
        if (stack.isEmpty()) return useWithoutItem(state, level, pos, player, hit);
        final InteractionResult quarry = com.kadamitas.warlockery.entity.goblin.GoblinColony
            .interactStatue(serverLevel, base, player, stack);
        if (quarry != InteractionResult.PASS) return quarry;
        if (stack.is(Items.NETHER_STAR)) {
            if (!(player instanceof ServerPlayer owner) || target.orElse(null) != owner) {
                player.sendOverlayMessage(Component.translatable("message.warlockery.statue.patron_owner_required")
                    .withStyle(ChatFormatting.RED));
                return InteractionResult.FAIL;
            }
            return BranchWorship.offerNetherStar(serverLevel, base, owner, stack)
                ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        final UtilityDecision decision = StatueProfile.patron(
            binding.isPresent(),
            target.isPresent(),
            stack.is(WarlockeryTags.Items.PATRON_OFFERINGS)
        );
        if (!decision.success()) {
            show(player, decision);
            return InteractionResult.FAIL;
        }
        final LivingEntity beneficiary = target.orElseThrow();
        beneficiary.addEffect(new MobEffectInstance(MobEffects.LUCK, 2_400, 1));
        beneficiary.addEffect(new MobEffectInstance(MobEffects.HASTE, 2_400, 0));
        if (!player.hasInfiniteMaterials()) {
            stack.shrink(1);
        }
        player.sendOverlayMessage(Component.translatable(
            "message.warlockery.statue.patron_blessed_target",
            beneficiary.getDisplayName()
        ).withStyle(ChatFormatting.GREEN));
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final BlockHitResult hit
    ) {
        final BlockPos base = basePosition(state, pos);
        if ("broken_hexes_statue".equals(profile.id())) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.warlockery.statue.hex_ward_active")
                    .withStyle(ChatFormatting.GREEN));
            }
            return InteractionResult.SUCCESS;
        }
        if (profile.effect() == StatueProfile.Effect.OCCLUDE_RITUALS) {
            if (!level.isClientSide()) {
                final boolean active = !state.getValue(ACTIVE);
                if (!(player instanceof ServerPlayer serverPlayer)
                    || !StatueWardData.get((ServerLevel) level).setActive(base, serverPlayer, active)) {
                    player.sendOverlayMessage(Component.translatable("message.warlockery.statue.owner_required")
                        .withStyle(ChatFormatting.RED));
                    return InteractionResult.FAIL;
                }
                setActive(level, base, state, active);
                show(player, StatueProfile.diagnose(profile.effect(), false, false, active));
            }
            return InteractionResult.SUCCESS;
        }
        if (profile.effect() == StatueProfile.Effect.PATRON_BLESSING) {
            if (level instanceof ServerLevel serverLevel) {
                if (com.kadamitas.warlockery.entity.goblin.GoblinColony.inspect(serverLevel, base, player)) {
                    return InteractionResult.SUCCESS;
                }
                final var binding = BoundStatueData.get(serverLevel).binding(base);
                if (binding.isPresent()) {
                    player.sendOverlayMessage(Component.translatable(
                        "message.warlockery.statue.patron_bound",
                        binding.orElseThrow().targetName()
                    ).withStyle(ChatFormatting.GREEN));
                } else {
                    show(player, UtilityDecision.failure("missing_binding"));
                }
            }
            return InteractionResult.SUCCESS;
        }
        final var activeHexes = HexState.active(player);
        final UtilityDecision decision = StatueProfile.diagnose(
            profile.effect(),
            !activeHexes.isEmpty(),
            false,
            false
        );
        if (!decision.success()) {
            show(player, decision);
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide()) {
            activeHexes.forEach(kind -> HexRuntime.remove(player, kind));
            show(player, UtilityDecision.success("cleansed"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void setPlacedBy(
        final Level level, final BlockPos pos, final BlockState state, final @Nullable LivingEntity placer,
        final ItemStack stack
    ) {
        final Part part = state.getValue(PART);
        if (!part.anchor() || level.getBlockState(pos) != state) {
            return;
        }
        if (part == Part.BASE) {
            for (final Part piece : extensions) {
                final BlockPos at = piece.position(pos, state.getValue(FACING));
                // Neighbor updates may have filled a cell since the initial clearance check.
                if (!level.getBlockState(at).canBeReplaced() || !level.setBlockAndUpdate(at, state.setValue(PART, piece))) {
                    level.removeBlock(pos, false);
                    if (level instanceof ServerLevel && !(placer instanceof Player player && player.preventsBlockDrops())) {
                        popResource(level, pos, stack.copyWithCount(1));
                    }
                    return;
                }
            }
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        final var wardKind = StatueWardData.WardKind.forProfile(profile);
        if (wardKind.isPresent()) {
            final boolean active = wardKind.orElseThrow() == StatueWardData.WardKind.HEXES;
            StatueWardData.get(serverLevel).register(
                pos,
                wardKind.orElseThrow(),
                placer instanceof Player player ? Optional.of(player.getUUID()) : Optional.empty(),
                active
            );
            if (state.getValue(ACTIVE) != active) {
                setActive(level, pos, state, active);
            }
        } else if (profile.effect() == StatueProfile.Effect.PATRON_BLESSING) {
            final BoundStatueData data = BoundStatueData.get(serverLevel);
            SympatheticBinding.read(stack).ifPresentOrElse(
                binding -> data.bind(pos, binding),
                () -> data.remove(pos)
            );
        }
    }

    private void setActive(final Level level, final BlockPos base, final BlockState state, final boolean active) {
        if (state.getValue(PART) == Part.SINGLE) {
            level.setBlockAndUpdate(base, state.setValue(ACTIVE, active));
            return;
        }
        final Direction facing = state.getValue(FACING);
        level.setBlockAndUpdate(base, state.setValue(PART, Part.BASE).setValue(ACTIVE, active));
        for (final Part part : extensions) {
            final BlockPos at = part.position(base, facing);
            final BlockState current = level.getBlockState(at);
            if (matches(current, part, facing)) {
                level.setBlockAndUpdate(at, current.setValue(ACTIVE, active));
            }
        }
    }

    private boolean matches(final BlockState state, final Part part, final Direction facing) {
        return state.is(this) && state.getValue(PART) == part && state.getValue(FACING) == facing;
    }

    @Override
    protected void affectNeighborsAfterRemoval(
        final BlockState state, final ServerLevel level, final BlockPos pos, final boolean moved
    ) {
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
        final Part part = state.getValue(PART);
        final Direction facing = state.getValue(FACING);
        if (!part.anchor()) {
            final BlockPos base = basePosition(state, pos);
            if (matches(level.getBlockState(base), Part.BASE, facing)) {
                level.removeBlock(base, false);
            }
            return;
        }
        if (StatueWardData.WardKind.forProfile(profile).isPresent()) {
            StatueWardData.get(level).remove(pos);
        } else if (profile.effect() == StatueProfile.Effect.PATRON_BLESSING) {
            BoundStatueData.get(level).remove(pos);
        }
        // Only the original broken section evaluates loot. The anchor clears its matching pieces silently.
        if (part == Part.BASE) {
            for (final Part piece : extensions) {
                final BlockPos at = piece.position(pos, facing);
                if (matches(level.getBlockState(at), piece, facing)) {
                    level.removeBlock(at, false);
                }
            }
        }
    }

    @Override
    protected List<ItemStack> getDrops(final BlockState state, final LootParams.Builder params) {
        final List<ItemStack> drops = super.getDrops(state, params);
        if (profile.effect() == StatueProfile.Effect.PATRON_BLESSING
            && params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof RelicBlockEntity relic) {
            relic.patronBinding().ifPresent(binding ->
                drops.stream().filter(stack -> stack.is(asItem())).forEach(binding::write));
        }
        return drops;
    }

    public enum Part implements StringRepresentable {
        SINGLE(0, 0),
        BASE(0, 0), BASE_LEFT(0, -1), BASE_RIGHT(0, 1),
        MIDDLE(1, 0), MIDDLE_LEFT(1, -1), MIDDLE_RIGHT(1, 1),
        TOP(2, 0), TOP_LEFT(2, -1), TOP_RIGHT(2, 1);

        private final int height;
        private final int side;

        Part(final int height, final int side) {
            this.height = height;
            this.side = side;
        }

        boolean anchor() {
            return this == BASE || this == SINGLE;
        }

        BlockPos position(final BlockPos base, final Direction facing) {
            return base.above(height).relative(facing.getClockWise(), side);
        }

        VoxelShape sideShape(final int width, final int height, final int depth) {
            final int start = side < 0 ? 16 - width : 0;
            return Block.box(start, 0, 8 - depth / 2, start + width, height, 8 + depth / 2);
        }

        Part mirrored() {
            return switch (this) {
                case BASE_LEFT -> BASE_RIGHT;
                case BASE_RIGHT -> BASE_LEFT;
                case MIDDLE_LEFT -> MIDDLE_RIGHT;
                case MIDDLE_RIGHT -> MIDDLE_LEFT;
                case TOP_LEFT -> TOP_RIGHT;
                case TOP_RIGHT -> TOP_LEFT;
                default -> this;
            };
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    @Override
    protected float getDestroyProgress(
        final BlockState state,
        final Player player,
        final BlockGetter level,
        final BlockPos pos
    ) {
        if (StatueWardData.WardKind.forProfile(profile).isPresent()
            && level instanceof ServerLevel serverLevel
            && player instanceof ServerPlayer serverPlayer
            && !StatueWardData.get(serverLevel).permits(basePosition(state, pos), serverPlayer)) {
            return 0.0F;
        }
        return super.getDestroyProgress(state, player, level, pos);
    }

    private static void show(final Player player, final UtilityDecision decision) {
        if (!player.level().isClientSide()) {
            player.sendOverlayMessage(Component.translatable(decision.messageKey("statue"))
                .withStyle(decision.success() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
    }
}
