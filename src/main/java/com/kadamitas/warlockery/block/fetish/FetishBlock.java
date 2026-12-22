package com.kadamitas.warlockery.block.fetish;

import com.kadamitas.warlockery.block.WitchcraftCompatibilityTags;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public class FetishBlock extends Block {
    public static final MapCodec<FetishBlock> CODEC = simpleCodec(FetishBlock::new);
    public static final EnumProperty<FetishMode> MODE = EnumProperty.create("mode", FetishMode.class);
    public static final BooleanProperty ENABLED = BooleanProperty.create("enabled");
    public static final BooleanProperty ALARM = BooleanProperty.create("alarm");
    public static final BooleanProperty BOUND = BooleanProperty.create("bound");
    public static final EnumProperty<DyeColor> ROBE = EnumProperty.create("robe", DyeColor.class);

    public FetishBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        final BlockState base = stateDefinition.any()
            .setValue(FetishProjection.LINK, FetishProjection.Role.LOCAL)
            .setValue(MODE, FetishMode.DISORIENTATION)
            .setValue(ENABLED, false)
            .setValue(ALARM, false)
            .setValue(BOUND, false);
        registerDefaultState(base.hasProperty(ROBE) ? base.setValue(ROBE, DyeColor.BROWN) : base);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (!state.getValue(ENABLED) || !state.getValue(BOUND) || !state.getValue(ALARM)) return;
        // The shrieking alarm throws sparks from both carved eyes.
        for (int side = -1; side <= 1; side += 2) {
            level.addParticle(ParticleTypes.SMALL_FLAME,
                pos.getX() + 0.5 + side * 0.065, pos.getY() + 0.75, pos.getZ() + 0.32,
                side * 0.012, 0.012 + random.nextDouble() * 0.014, -0.025);
        }
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FetishProjection.LINK, MODE, ENABLED, ALARM, BOUND);
        addVesselProperties(builder);
    }

    protected void addVesselProperties(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ROBE);
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        return FetishBindingState.read(context.getItemInHand())
            .map(mode -> defaultBlockState()
                .setValue(MODE, mode)
                .setValue(ENABLED, true)
                .setValue(BOUND, true))
            .orElse(defaultBlockState());
    }

    @Override
    public void setPlacedBy(final Level level, final BlockPos pos, final BlockState state,
                            final @Nullable LivingEntity placer, final ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        FetishProjection.placed(level, pos, state, placer);
    }

    @Override
    protected void affectNeighborsAfterRemoval(final BlockState state, final ServerLevel level,
                                               final BlockPos pos, final boolean moving) {
        super.affectNeighborsAfterRemoval(state, level, pos, moving);
        FetishProjection.removed(level, pos, state);
    }

    @Override
    protected VoxelShape getCollisionShape(final BlockState state, final BlockGetter level,
                                            final BlockPos pos, final CollisionContext context) {
        return FetishProjection.isSpectral(state) ? Shapes.empty() : super.getCollisionShape(state, level, pos, context);
    }

    @Override
    protected float getDestroyProgress(final BlockState state, final Player player, final BlockGetter level, final BlockPos pos) {
        return FetishProjection.isSpectral(state) ? 0.0F : super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    protected java.util.List<ItemStack> getDrops(final BlockState state,
            final net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        return FetishProjection.isSpectral(state) ? java.util.List.of() : super.getDrops(state, builder);
    }

    @Override
    protected void onPlace(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final BlockState oldState,
        final boolean movedByPiston
    ) {
        if (!level.isClientSide() && (state.getValue(BOUND) ? state.getValue(ENABLED) : state.hasProperty(ROBE))) {
            level.scheduleTick(pos, this, FetishMode.TICK_INTERVAL);
        }
    }

    @Override
    protected InteractionResult useItemOn(
        final ItemStack itemStack,
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final InteractionHand hand,
        final BlockHitResult hitResult
    ) {
        if (itemStack.isEmpty()) {
            // An empty hand reads the block through useWithoutItem, as the guide promises.
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (FetishProjection.isSpectral(state)) return InteractionResult.FAIL;
        if (state.getValue(BOUND) && FetishWatch.isTool(itemStack)) {
            return FetishWatch.configure(level, pos, state, player, hand, itemStack);
        }
        final boolean focus = itemStack.is(WitchcraftCompatibilityTags.CONFIGURATION_FOCI);
        final boolean dye = state.hasProperty(ROBE) && itemStack.getItem() instanceof DyeItem;
        if (level.isClientSide()) {
            return focus || dye ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        if (dye && itemStack.getItem() instanceof DyeItem dyeItem) {
            final String dyeId = BuiltInRegistries.ITEM.getKey(dyeItem).getPath();
            final String colorName = dyeId.endsWith("_dye") ? dyeId.substring(0, dyeId.length() - 4) : dyeId;
            final BlockState tinted = state.setValue(ROBE, DyeColor.byName(colorName, DyeColor.BROWN));
            level.setBlockAndUpdate(pos, tinted);
            FetishProjection.changed(level, pos, tinted, player);
            if (!player.hasInfiniteMaterials()) {
                itemStack.shrink(1);
            }
            return InteractionResult.SUCCESS;
        }
        if (!focus) {
            show(player, FetishMode.Diagnostic.WRONG_FOCUS, state.getValue(MODE));
            return InteractionResult.FAIL;
        }
        if (!state.getValue(BOUND)) {
            show(player, FetishMode.Diagnostic.UNBOUND, state.getValue(MODE));
            return InteractionResult.FAIL;
        }
        final BlockState next;
        final FetishMode.Diagnostic diagnostic;
        if (player.isSecondaryUseActive()) {
            final FetishMode mode = state.getValue(MODE).next();
            next = state.setValue(MODE, mode).setValue(ENABLED, true).setValue(ALARM, false);
            diagnostic = FetishMode.Diagnostic.READY;
        } else {
            final boolean enabled = !state.getValue(ENABLED);
            next = state.setValue(ENABLED, enabled).setValue(ALARM, false);
            diagnostic = enabled ? FetishMode.Diagnostic.WILL_ENABLE : FetishMode.Diagnostic.WILL_DISABLE;
        }
        level.setBlockAndUpdate(pos, next);
        FetishProjection.changed(level, pos, next, player);
        if (next.getValue(ENABLED)) {
            level.scheduleTick(pos, this, FetishMode.TICK_INTERVAL);
        }
        show(player, diagnostic, next.getValue(MODE));
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final BlockHitResult hitResult
    ) {
        if (!level.isClientSide()) {
            show(player, FetishMode.diagnostic(
                state.getValue(BOUND),
                state.getValue(ENABLED),
                state.getValue(MODE),
                state.getValue(ALARM),
                false,
                true
            ), state.getValue(MODE));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void tick(
        final BlockState state,
        final ServerLevel level,
        final BlockPos pos,
        final RandomSource random
    ) {
        if (!state.getValue(BOUND)) {
            if (!state.hasProperty(ROBE)) return;
            FetishRuntime.attractZombies(level, pos);
            level.scheduleTick(pos, this, FetishMode.TICK_INTERVAL);
            return;
        }
        if (!state.getValue(ENABLED)) {
            return;
        }
        final FetishRuntime.Pulse pulse = FetishRuntime.pulse(level, pos, state.getValue(MODE), false);
        final boolean alarm = pulse.alarm();
        if (alarm != state.getValue(ALARM)) {
            level.setBlockAndUpdate(pos, state.setValue(ALARM, alarm));
            level.updateNeighborsAt(pos, this);
        }
        level.scheduleTick(pos, this, pulse.delay());
    }

    @Override
    protected boolean isSignalSource(final BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(
        final BlockState state,
        final BlockGetter level,
        final BlockPos pos,
        final Direction direction
    ) {
        return state.getValue(ENABLED)
            && state.getValue(MODE) == FetishMode.SHRIEKING
            && state.getValue(ALARM) ? 15 : 0;
    }

    @Override
    public void playerDestroy(
        final Level level,
        final Player player,
        final BlockPos pos,
        final BlockState state,
        final net.minecraft.world.level.block.entity.BlockEntity blockEntity,
        final ItemStack destroyedWith
    ) {
        if (FetishProjection.isSpectral(state)) return;
        player.awardStat(Stats.BLOCK_MINED.get(this));
        player.causeFoodExhaustion(0.005F);
        if (player.hasInfiniteMaterials()) {
            return;
        }
        final ItemStack dropped = new ItemStack(this);
        if (state.getValue(BOUND)) {
            FetishBindingState.write(dropped, state.getValue(MODE));
        }
        popResource(level, pos, dropped);
    }

    private static void show(
        final Player player,
        final FetishMode.Diagnostic diagnostic,
        final FetishMode mode
    ) {
        final String key = switch (diagnostic) {
            case UNBOUND -> "message.warlockery.fetish.unbound";
            case DISABLED -> "message.warlockery.fetish.disabled";
            case WRONG_FOCUS -> "message.warlockery.fetish.wrong_focus";
            case WILL_ENABLE -> "message.warlockery.fetish.enabled";
            case WILL_DISABLE -> "message.warlockery.fetish.disabled";
            case READY -> "message.warlockery.fetish.ready";
            case ALARM -> "message.warlockery.fetish.alarm";
        };
        final ChatFormatting color = switch (diagnostic) {
            case READY, WILL_ENABLE -> ChatFormatting.GREEN;
            case DISABLED, WILL_DISABLE -> ChatFormatting.YELLOW;
            case UNBOUND, WRONG_FOCUS, ALARM -> ChatFormatting.RED;
        };
        player.sendOverlayMessage(Component.translatable(
            key,
            Component.translatable("fetish_mode.warlockery." + mode.getSerializedName())
        ).withStyle(color));
    }
}
