package com.kadamitas.warlockery.block.trap;

import com.kadamitas.warlockery.item.BolineItem;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class PlantMineBlock extends BushBlock {
    public static final EnumProperty<PlantMinePayload> PAYLOAD = EnumProperty.create("payload", PlantMinePayload.class);

    private static final VoxelShape TRIGGER = Block.box(4.8, 0.0, 4.8, 11.2, 9.6, 11.2);
    private final boolean disguised;

    public PlantMineBlock(final BlockBehaviour.Properties properties) {
        this(properties, PlantMinePayload.UNARMED);
    }

    public static PlantMineBlock preloaded(final String id, final BlockBehaviour.Properties properties) {
        final String charge = id.substring(id.lastIndexOf('_') + 1);
        final PlantMinePayload payload = PlantMinePayload.valueOf(charge.toUpperCase(Locale.ROOT));
        return new PlantMineBlock(properties.noCollision().noOcclusion().randomTicks()
            .strength(6.0F, 1000.0F).sound(BlockSoundSets.GRASS).noLootTable(), payload);
    }

    private PlantMineBlock(final BlockBehaviour.Properties properties, final PlantMinePayload payload) {
        super(properties);
        disguised = payload.isArmed();
        registerDefaultState(stateDefinition.any().setValue(PAYLOAD, payload));
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        return disguised ? TRIGGER : super.getShape(state, level, pos, context);
    }

    @Override
    protected VoxelShape getEntityInsideCollisionShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final Entity entity
    ) {
        return disguised ? TRIGGER : super.getEntityInsideCollisionShape(state, level, pos, entity);
    }

    @Override
    protected boolean mayPlaceOn(final BlockState floor, final BlockGetter level, final BlockPos pos) {
        return super.mayPlaceOn(floor, level, pos) || disguised
            && (floor.is(Blocks.SAND) || floor.is(Blocks.MYCELIUM) || floor.is(Blocks.FARMLAND));
    }

    @Override
    protected boolean canSurvive(final BlockState state, final LevelReader level, final BlockPos pos) {
        return super.canSurvive(state, level, pos)
            && (!disguised || level.canSeeSky(pos) || level.getMaxLocalRawBrightness(pos) >= 8);
    }

    @Override
    protected void randomTick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        if (!state.canSurvive(level, pos)) {
            level.removeBlock(pos, false);
        }
    }

    @Override
    public boolean isValidBonemealTarget(
        final LevelReader level, final BlockPos pos, final BlockState state, final BonemealSource source
    ) {
        return !disguised && super.isValidBonemealTarget(level, pos, state, source);
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PAYLOAD);
    }

    @Override
    protected List<ItemStack> getDrops(final BlockState state, final LootParams.Builder params) {
        final var tool = params.getOptionalParameter(LootContextParams.TOOL);
        if (tool == null || !(tool.typeHolder().value() instanceof BolineItem)) {
            return super.getDrops(state, params);
        }
        final ItemStack recovered = new ItemStack(this);
        // Disguised mines encode the charge in the block ID. Hand-loaded mines need
        // their current payload on the item so replanting restores the same state.
        if (state.getValue(PAYLOAD) != defaultBlockState().getValue(PAYLOAD)) {
            recovered.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(PAYLOAD, state));
        }
        return List.of(recovered);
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
        final PlantMinePayload current = state.getValue(PAYLOAD);
        final var offered = PlantMinePayload.from(itemStack);
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (offered.isEmpty() || (current.isArmed() && offered.orElseThrow() != current)) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.plant_mine.wrong", payloadName(current))
                .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        if (current.isArmed()) {
            show(player, current);
            return InteractionResult.SUCCESS;
        }
        final PlantMinePayload payload = offered.orElseThrow();
        level.setBlockAndUpdate(pos, state.setValue(PAYLOAD, payload));
        if (!player.hasInfiniteMaterials()) {
            itemStack.shrink(1);
        }
        show(player, payload);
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
            final PlantMinePayload payload = state.getValue(PAYLOAD);
            show(player, payload);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void entityInside(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Entity entity,
        final InsideBlockEffectApplier effectApplier,
        final boolean isPrecise
    ) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        final PlantMinePayload payload = state.getValue(PAYLOAD);
        // Consume the original state first. Two entities may touch it on the same tick,
        // and the charge can leave another block in the very same cell.
        if (!payload.isArmed() || !PlantMineEffects.canTrigger(entity, disguised)
            || serverLevel.getBlockState(pos) != state || !serverLevel.removeBlock(pos, false)) {
            return;
        }
        if (entity instanceof Player player) {
            player.sendOverlayMessage(Component.translatable(
                "message.warlockery.plant_mine.triggered",
                payloadName(payload)
            ).withStyle(ChatFormatting.GOLD));
        }
        PlantMineEffects.activate(serverLevel, pos, payload, entity, disguised);
    }

    private static void show(final Player player, final PlantMinePayload payload) {
        final String key = payload.isArmed() ? "message.warlockery.plant_mine.ready" : "message.warlockery.plant_mine.unarmed";
        player.sendOverlayMessage(Component.translatable(key, payloadName(payload))
            .withStyle(payload.isArmed() ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
    }

    private static Component payloadName(final PlantMinePayload payload) {
        return Component.translatable("plant_mine_payload.warlockery." + payload.getSerializedName());
    }
}
