package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;

public final class CircleTalismanItem extends Item {
    public CircleTalismanItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final Optional<CircleTalismanState> state = CircleTalismanState.read(context.getItemInHand());
        if (state.isEmpty()) {
            if (!context.getLevel().isClientSide() && context.getPlayer() != null) {
                context.getPlayer().sendOverlayMessage(Component.translatable("message.warlockery.circle_talisman.empty"));
            }
            return InteractionResult.FAIL;
        }
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        final BlockPos clicked = context.getClickedPos();
        final BlockPos center = level.getBlockState(clicked).is(ModBlocks.ALL.get("circle").get()) ? clicked : clicked.above();
        final CircleTalismanState.RestoreResult result = state.orElseThrow().restore(level, center, context.getPlayer());
        if (!result.success()) {
            if (context.getPlayer() != null) {
                context.getPlayer().sendOverlayMessage(
                    Component.translatable("message.warlockery.circle_talisman.blocked", result.blocked())
                );
            }
            return InteractionResult.FAIL;
        }
        final ItemStack held = context.getItemInHand();
        final ItemStack empty = held.getCount() > 1 ? held.split(1) : held;
        CircleTalismanState.clear(empty);
        empty.remove(DataComponents.LORE);
        if (empty != held && (context.getPlayer() == null || !context.getPlayer().getInventory().add(empty))) {
            net.minecraft.world.level.block.Block.popResource(level, center, empty);
        }
        level.playSound(null, center, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.8F, 1.2F);
        if (context.getPlayer() != null) {
            context.getPlayer().sendOverlayMessage(
                Component.translatable("message.warlockery.circle_talisman.restored", state.orElseThrow().glyphs().size())
            );
        }
        return InteractionResult.SUCCESS;
    }

    public static boolean captureFromRitual(final ServerLevel level, final BlockPos center) {
        return captureFromRitual(level, center, null);
    }

    public static boolean captureFromRitual(final ServerLevel level, final BlockPos center,
                                             final @Nullable Player caster) {
        final Optional<CircleTalismanState> state = CircleTalismanState.capture(level, center);
        if (state.isEmpty()) {
            return false;
        }
        final Optional<ItemEntity> talisman = level.getEntitiesOfClass(
                ItemEntity.class,
                new AABB(center).inflate(6.0),
                entity -> entity.isAlive()
                    && entity.getItem().is(ModItems.ALL.get("circletalisman").get())
                    && CircleTalismanState.read(entity.getItem()).isEmpty()
            )
            .stream()
            .findFirst();
        if (talisman.isEmpty() || !state.orElseThrow().removeCaptured(level, center, caster)) {
            return false;
        }
        final ItemStack stack = talisman.orElseThrow().getItem().copy();
        if (stack.getCount() > 1) {
            net.minecraft.world.level.block.Block.popResource(level, center, stack.split(stack.getCount() - 1));
        }
        state.orElseThrow().write(stack);
        stack.set(DataComponents.LORE, new ItemLore(java.util.List.of(
            Component.translatable("tooltip.warlockery.circle_talisman.bound", state.orElseThrow().glyphs().size())
        )));
        talisman.orElseThrow().setItem(stack);
        talisman.orElseThrow().setPos(center.getX(), center.getY() + 0.05, center.getZ());
        return true;
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return CircleTalismanState.read(stack).isPresent() || super.isFoil(stack);
    }
}
