package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.mojang.math.Transformation;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Vector3f;

public final class GrassperBlock extends BushBlock {
    public static final BooleanProperty OCCUPIED = BooleanProperty.create("occupied");
    private static final String ANCHOR = "WarlockeryGrassperAnchor";

    public GrassperBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(OCCUPIED, false));
    }

    @Override
    protected InteractionResult useItemOn(
        final ItemStack stack,
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final InteractionHand hand,
        final BlockHitResult hitResult
    ) {
        // Recover a stale display if an older save lost its plant and one was replanted here.
        if (state.getValue(OCCUPIED) || level instanceof ServerLevel server && storedDisplay(server, pos).isPresent()) {
            return returnStored(level, pos, state, player);
        }
        if (stack.isEmpty()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (level instanceof ServerLevel serverLevel) {
            final Display.ItemDisplay display = EntityTypes.ITEM_DISPLAY.create(serverLevel, EntitySpawnReason.EVENT);
            if (display == null) {
                player.sendOverlayMessage(Component.translatable("message.warlockery.grassper.cannot_hold"));
                return InteractionResult.FAIL;
            }
            poseDisplay(display, pos, stack);
            WarlockeryEntityData.get(display).putLong(ANCHOR, pos.asLong());
            if (!display.getSlot(0).set(stack.copyWithCount(1))
                || !serverLevel.addFreshEntity(display)
                || !level.setBlockAndUpdate(pos, state.setValue(OCCUPIED, true))) {
                display.discard();
                player.sendOverlayMessage(Component.translatable("message.warlockery.grassper.cannot_hold"));
                return InteractionResult.FAIL;
            }
            stack.consume(1, player);
            player.sendOverlayMessage(Component.translatable("message.warlockery.grassper.holding"));
        }
        return InteractionResult.SUCCESS;
    }

    private static void poseDisplay(final Display.ItemDisplay display, final BlockPos pos, final ItemStack stack) {
        final boolean block = stack.getItem() instanceof BlockItem;
        final float scale = (block ? 7.0F : 8.0F) / 16.0F;
        // Vanilla exposes display transforms through its save format. Configure before loading the slot.
        final CompoundTag pose = new CompoundTag();
        pose.store(Display.TAG_TRANSFORMATION, Transformation.CODEC,
            new Transformation(null, null, new Vector3f(scale), null));
        if (!block) {
            pose.store(Display.TAG_BILLBOARD, Display.BillboardConstraints.CODEC, Display.BillboardConstraints.VERTICAL);
        }
        display.load(TagValueInput.create(ProblemReporter.DISCARDING, display.registryAccess(), pose));
        // Rest the bottom edge on the central pad between the leaves.
        display.snapTo(pos.getX() + 0.5, pos.getY() + 1.52 / 16.0 + scale / 2, pos.getZ() + 0.5);
    }

    @Override
    protected InteractionResult useWithoutItem(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final BlockHitResult hitResult
    ) {
        if (!state.getValue(OCCUPIED)) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.warlockery.grassper.missing_item"));
            }
            return InteractionResult.FAIL;
        }
        return returnStored(level, pos, state, player);
    }

    private static InteractionResult returnStored(
        final Level level,
        final BlockPos pos,
        final BlockState state,
        final Player player
    ) {
        if (level instanceof ServerLevel serverLevel) {
            final Optional<ItemStack> stack = takeStoredItem(serverLevel, pos);
            if (stack.isEmpty()) {
                level.setBlockAndUpdate(pos, state.setValue(OCCUPIED, false));
                player.sendOverlayMessage(Component.translatable("message.warlockery.grassper.stored_item_missing"));
                return InteractionResult.FAIL;
            }
            player.getInventory().placeItemBackInInventory(stack.orElseThrow(), net.minecraft.util.Prediction.SERVER_ONLY);
            player.sendOverlayMessage(Component.translatable("message.warlockery.grassper.returned"));
        }
        return InteractionResult.SUCCESS;
    }

    public static Optional<ItemStack> storedItem(final ServerLevel level, final BlockPos pos) {
        return storedDisplay(level, pos)
            .map(display -> display.getSlot(0).get())
            .filter(stack -> !stack.isEmpty())
            .map(ItemStack::copy);
    }

    public static Optional<ItemStack> takeStoredItem(final ServerLevel level, final BlockPos pos) {
        final Optional<Display.ItemDisplay> display = storedDisplay(level, pos);
        if (display.isEmpty()) {
            return Optional.empty();
        }
        final ItemStack stored = display.orElseThrow().getSlot(0).get().copy();
        display.orElseThrow().discard();
        final BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof GrassperBlock && state.getValue(OCCUPIED)) {
            level.setBlockAndUpdate(pos, state.setValue(OCCUPIED, false));
        }
        return stored.isEmpty() ? Optional.empty() : Optional.of(stored);
    }

    @Override
    protected void affectNeighborsAfterRemoval(
        final BlockState state, final ServerLevel level, final BlockPos pos, final boolean moved
    ) {
        takeStoredItem(level, pos).ifPresent(stack ->
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack));
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
    }

    private static Optional<Display.ItemDisplay> storedDisplay(final ServerLevel level, final BlockPos pos) {
        return level.getEntitiesOfClass(
            Display.ItemDisplay.class,
            new AABB(pos).inflate(1.0),
            display -> WarlockeryEntityData.get(display).getLongOr(ANCHOR, Long.MIN_VALUE) == pos.asLong()
        ).stream().findFirst();
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OCCUPIED);
    }
}
