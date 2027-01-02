package com.kadamitas.warlockery.item;

import java.util.List;
import java.util.function.IntPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

public final class BatBallItem extends Item {
    private static final String CAPTURED_BATS = "WarlockeryCapturedBats";
    private static final int CAPACITY = 8;

    public BatBallItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(
        final ItemStack stack,
        final Player player,
        final LivingEntity target,
        final InteractionHand hand
    ) {
        if (!(target instanceof Bat) || !target.isAlive() || captured(stack) >= CAPACITY) {
            if (!player.level().isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.warlockery.bat_ball.cannot_capture"));
            }
            return InteractionResult.FAIL;
        }
        if (!player.level().isClientSide()) {
            final int count = captured(stack) + 1;
            setCaptured(stack, count);
            target.discard();
            player.sendOverlayMessage(Component.translatable("message.warlockery.bat_ball.captured", count, CAPACITY));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        final ItemStack stack = player.getItemInHand(hand);
        final int count = captured(stack);
        if (count == 0) return throwBall(server, player, stack);

        final var spawn = player.blockPosition().relative(player.getDirection(), 2).above();
        final int released = releaseBats(count, index -> {
            final var pos = spawn.offset(index % 3 - 1, index / 3, index % 2);
            if (!server.isInWorldBounds(pos) || !server.isLoaded(pos)
                || !server.getWorldBorder().isWithinBounds(pos) || !server.getFluidState(pos).isEmpty()) return false;
            final Bat bat = EntityTypes.BAT.create(server, EntitySpawnReason.EVENT);
            if (bat == null) return false;
            bat.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            bat.setResting(false);
            return server.noCollision(bat) && server.addFreshEntity(bat);
        });
        if (released > 0) {
            setCaptured(stack, count - released);
            server.playSound(null, player.blockPosition(), SoundEvents.BAT_TAKEOFF, SoundSource.NEUTRAL, 1.0F, 1.0F);
        }
        player.sendOverlayMessage(Component.translatable("message.warlockery.bat_ball.released", released));
        return InteractionResult.SUCCESS;
    }

    static int releaseBats(final int count, final IntPredicate spawn) {
        int released = 0;
        for (int index = 0; index < count; index++) {
            if (spawn.test(index)) released++;
        }
        return released;
    }

    private static InteractionResult throwBall(final ServerLevel level, final Player player, final ItemStack stack) {
        final double yaw = Math.toRadians(player.getYRot());
        final ItemEntity ball = new ItemEntity(level, player.getX() - Math.cos(yaw) * 0.16,
            player.getEyeY() - 0.1, player.getZ() - Math.sin(yaw) * 0.16, stack.copyWithCount(1));
        ball.setPickUpDelay(5);
        final var random = level.getRandom();
        ball.setDeltaMovement(player.getLookAngle().normalize().add(random.nextGaussian() * 0.0075,
            random.nextGaussian() * 0.0075, random.nextGaussian() * 0.0075));
        if (!level.addFreshEntity(ball)) return InteractionResult.FAIL;
        // Transfer the actual ball, even in Creative, so repeated throws cannot copy it.
        stack.shrink(1);
        return InteractionResult.SUCCESS;
    }

    /** A hit scatters every ball in the main inventory and hotbar, preserving any captured bats. */
    public static void dropOnHit(final ServerPlayer player) {
        final var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getNonEquipmentItems().size(); slot++) {
            final ItemStack stack = inventory.getItem(slot);
            if (!(stack.getItem() instanceof BatBallItem)) continue;
            final ItemEntity ball = player.createItemStackToDrop(stack.copy(), true, false);
            if (ball != null && player.level().addFreshEntity(ball)) {
                inventory.setItem(slot, ItemStack.EMPTY);
                inventory.setChanged();
            }
        }
    }

    public static int captured(final ItemStack stack) {
        return captured(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
    }

    static int captured(final CompoundTag data) {
        return Math.clamp(data.getIntOr(CAPTURED_BATS, 0), 0, CAPACITY);
    }

    static void setCaptured(final ItemStack stack, final int count) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> setCaptured(data, count));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
            Component.translatable(
                count == 0 ? "tooltip.warlockery.bat_ball.empty" : "tooltip.warlockery.bat_ball.bound",
                count,
                CAPACITY
            )
        )));
    }

    static void setCaptured(final CompoundTag data, final int count) {
        if (count == 0) {
            data.remove(CAPTURED_BATS);
        } else {
            data.putInt(CAPTURED_BATS, Math.clamp(count, 0, CAPACITY));
        }
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return captured(stack) > 0 || super.isFoil(stack);
    }
}
