package com.kadamitas.warlockery.block;

import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jspecify.annotations.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class MirrorBlock extends InteractiveUtilityBlock {
    static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    // SINGLE preserves compact mirrors already placed in saved worlds.
    enum Part implements StringRepresentable {
        SINGLE, LOWER, UPPER;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final String CHAMBER = "WarlockeryMirrorChamber";
    static final BooleanProperty SEALED = BooleanProperty.create("sealed");
    private static final VoxelShape NORTH_SOUTH = Block.box(0, 0, 6, 16, 16, 10);
    private static final VoxelShape EAST_WEST = Block.box(6, 0, 0, 10, 16, 16);
    private final boolean surface;

    MirrorBlock(final BlockBehaviour.Properties properties, final boolean surface) {
        super(properties.noOcclusion().pushReaction(PushReaction.IMMOVEABLE).explosionResistance(3_600_000.0F),
            UtilityDeviceProfile.MIRROR);
        this.surface = surface;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
            .setValue(SEALED, false).setValue(PART, Part.SINGLE));
    }

    static boolean sealed(final BlockState state) {
        return state.getBlock() instanceof MirrorBlock && state.getValue(SEALED);
    }

    static boolean wall(final BlockState state) {
        return state.getBlock() instanceof MirrorBlock block && block.surface && state.getValue(SEALED);
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SEALED, PART);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(final BlockPlaceContext context) {
        final Level level = context.getLevel();
        // Inside the glass a mirror is a passage. A carried entrance would lose its chamber here.
        if (level.dimension().equals(MirrorWorld.DIMENSION)
            && (context.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().contains(CHAMBER)
                || MagicMirrorMemory.hasMemory(context.getItemInHand()))) return null;
        final BlockPos top = context.getClickedPos().above();
        final BlockState state = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        if (!level.isInWorldBounds(top) || !level.getWorldBorder().isWithinBounds(top)
            || !level.getBlockState(top).canBeReplaced(context)
            || context.getPlayer() != null && !context.getPlayer().mayUseItemAt(top, context.getClickedFace(), context.getItemInHand())
            || !level.isUnobstructed(state.setValue(PART, Part.UPPER), top, CollisionContext.placementContext(context.getPlayer()))) {
            return null;
        }
        return state.setValue(PART, Part.LOWER);
    }

    static BlockPos base(final BlockState state, final BlockPos pos) {
        return state.getValueOrElse(PART, Part.SINGLE) == Part.UPPER ? pos.below() : pos.immutable();
    }

    static boolean linkedTo(final ItemStack stack, final BlockPos door) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
            .getLong(CHAMBER).filter(id -> id == door.asLong()).isPresent();
    }

    @Override
    public void setPlacedBy(final Level level, final BlockPos pos, final BlockState state,
                            final @Nullable LivingEntity placer, final ItemStack stack) {
        if (state.getValue(PART) != Part.LOWER || level.getBlockState(pos) != state) return;
        if (!level.getBlockState(pos.above()).canBeReplaced()
            || !level.setBlockAndUpdate(pos.above(), state.setValue(PART, Part.UPPER))) {
            level.destroyBlock(pos, !(placer instanceof Player player && player.preventsBlockDrops()));
            return;
        }
        if (level instanceof ServerLevel server && !server.dimension().equals(MirrorWorld.DIMENSION)) {
            MirrorRooms.get(server).placed(server, pos);
            MagicMirrorMemory.get(server).restoreItem(pos, stack);
            stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getLong(CHAMBER)
                .ifPresent(id -> MirrorRooms.get(server).reattach(server, pos, BlockPos.of(id)));
        }
    }

    @Override
    protected List<ItemStack> getDrops(final BlockState state, final LootParams.Builder params) {
        if (sealed(state)) return List.of();
        final List<ItemStack> drops = super.getDrops(state, params);
        final var origin = params.getOptionalParameter(LootContextParams.ORIGIN);
        if (origin != null && !drops.isEmpty()) {
            final ServerLevel level = params.getLevel();
            final BlockPos door = MirrorRooms.get(level).forDrop(level, base(state, BlockPos.containing(origin)));
            for (final ItemStack stack : drops) {
                if (!stack.is(asItem())) continue;
                MagicMirrorMemory.get(level).saveItem(level, base(state, BlockPos.containing(origin)), stack);
                if (door != null) CustomData.update(DataComponents.CUSTOM_DATA, stack,
                    tag -> tag.putLong(CHAMBER, door.asLong()));
            }
        }
        return drops;
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(final BlockState state, final Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos,
                                   final CollisionContext context) {
        if (wall(state)) return Shapes.block();
        final Direction face = state.getValue(FACING);
        if (!surface) return face.getAxis() == Direction.Axis.X ? EAST_WEST : NORTH_SOUTH;
        return switch (face) {
            case EAST -> Block.box(0, 0, 0, 2, 16, 16);
            case WEST -> Block.box(14, 0, 0, 16, 16, 16);
            case SOUTH -> Block.box(0, 0, 0, 16, 16, 2);
            default -> Block.box(0, 0, 14, 16, 16, 16);
        };
    }

    @Override
    protected VoxelShape getEntityInsideCollisionShape(final BlockState state, final BlockGetter level,
                                                        final BlockPos pos, final Entity entity) {
        return wall(state) ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected float getDestroyProgress(final BlockState state, final Player player, final BlockGetter level, final BlockPos pos) {
        return sealed(state) ? 0.0F : super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    protected void onPlace(final BlockState state, final Level level, final BlockPos pos,
                           final BlockState oldState, final boolean movedByPiston) {
        if (!level.isClientSide() && !level.dimension().equals(MirrorWorld.DIMENSION)
            && !sealed(state) && state.getValue(PART) != Part.UPPER) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos,
                        final net.minecraft.util.RandomSource random) {
        if (sealed(state) && !wall(state) && level.dimension().equals(MirrorWorld.DIMENSION)) {
            if (state.getValue(PART) != Part.UPPER) MirrorWorld.awaken(level, pos);
        } else if (state.getValue(PART) != Part.UPPER && !sealed(state) && MirrorWorld.inhabited(level, pos)) {
            MagicMirrorMemory.get(level).observe(level, pos, state);
            level.scheduleTick(pos, this, 40);
        }
    }

    @Override
    protected void entityInside(final BlockState state, final Level level, final BlockPos pos, final Entity entity,
                                final InsideBlockEffectApplier effects, final boolean precise) {
        if (!(level instanceof ServerLevel) || wall(state) || entity.isOnPortalCooldown()
            || entity.tickCount % 5 != 0 || entity.isSpectator() || !entity.isAlive()) return;
        if (entity instanceof LivingEntity) {
            if (entity.getDirection() != state.getValue(FACING).getOpposite() || entity.isShiftKeyDown()) return;
        } else if (!(entity instanceof ItemEntity)) {
            return;
        }
        MirrorWorld.enter(entity, base(state, pos));
    }

    @Override
    protected void affectNeighborsAfterRemoval(final BlockState state, final ServerLevel level,
                                                final BlockPos pos, final boolean moving) {
        super.affectNeighborsAfterRemoval(state, level, pos, moving);
        if (level.getBlockState(pos).is(this)) return;
        final Part part = state.getValue(PART);
        if (part != Part.SINGLE) {
            final boolean lower = part == Part.LOWER;
            final BlockPos other = lower ? pos.above() : pos.below();
            if (level.getBlockState(other) == state.setValue(PART, lower ? Part.UPPER : Part.LOWER)) {
                // Only the half that was broken produces a drop.
                level.removeBlock(other, false);
            }
        }
        if (!sealed(state) && part != Part.UPPER) {
            MagicMirrorMemory.get(level).remove(level, pos);
            MirrorWorld.unlink(level, pos);
        }
    }
}
