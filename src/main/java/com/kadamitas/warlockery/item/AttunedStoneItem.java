package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.UseOnContext;

public final class AttunedStoneItem extends Item implements DroppedItemBehavior {
    private static final String POWER = "WarlockeryAltarPower";
    private static final int CAPACITY = 2_000;
    private static final int TRANSFER_RATE = 250;
    private final int defaultPower;

    public AttunedStoneItem(final Properties properties, final boolean charged) {
        super(properties.stacksTo(64));
        defaultPower = charged ? CAPACITY : 0;
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        if (!(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof AltarBlockEntity altar)) {
            return InteractionResult.PASS;
        }
        final ItemStack stack = context.getItemInHand();
        final int before = storedPower(stack);
        final boolean depositing = context.getPlayer() != null && context.getPlayer().isSecondaryUseActive();
        // Power reserved for a rite cannot be withdrawn.
        final int available = depositing
            ? Math.min(before, altar.getCapacity() - altar.getPower())
            : Math.min(CAPACITY - before, altar.availablePower());
        final int moved = Math.min(TRANSFER_RATE, available);
        if (moved <= 0) {
            if (context.getPlayer() != null && !context.getLevel().isClientSide()) {
                context.getPlayer().sendOverlayMessage(Component.translatable("message.warlockery.attuned_stone.no_power"));
            }
            return InteractionResult.FAIL;
        }
        if (!context.getLevel().isClientSide()) {
            final int transferred = depositing ? altar.receivePower(moved) : altar.consumePower(moved) ? moved : 0;
            if (transferred <= 0) return InteractionResult.FAIL;
            final int after = depositing ? before - transferred : before + transferred;
            // Identical stones stack. Transfer power to or from exactly one, never the whole stack.
            if (stack.getCount() == 1) {
                setStoredPower(stack, after);
            } else {
                final ItemStack changed = stack.split(1);
                setStoredPower(changed, after);
                final var player = context.getPlayer();
                if (player == null) {
                    net.minecraft.world.level.block.Block.popResource(context.getLevel(), context.getClickedPos().above(), changed);
                } else if (!player.getInventory().add(changed)) {
                    player.drop(changed, false, net.minecraft.util.Prediction.SERVER_ONLY);
                }
            }
            if (context.getPlayer() != null) {
                context.getPlayer().sendOverlayMessage(Component.translatable(
                    "message.warlockery.attuned_stone.power",
                    after,
                    CAPACITY
                ));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean tickDroppedItem(final ItemStack stack, final ItemEntity entity) {
        SpiritLocatorRuntime.tick(entity);
        return false;
    }

    public static int storedPower(final ItemStack stack) {
        final CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (data.contains(POWER)) {
            return Math.clamp(data.getIntOr(POWER, 0), 0, CAPACITY);
        }
        return stack.getItem() instanceof AttunedStoneItem stone ? stone.defaultPower : 0;
    }

    static void setStoredPower(final ItemStack stack, final int power) {
        final int bounded = Math.clamp(power, 0, CAPACITY);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.putInt(POWER, bounded));
        stack.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable(
            "tooltip.warlockery.attuned_stone.power",
            bounded,
            CAPACITY
        ))));
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return defaultPower > 0 || storedPower(stack) > 0 || super.isFoil(stack);
    }
}
