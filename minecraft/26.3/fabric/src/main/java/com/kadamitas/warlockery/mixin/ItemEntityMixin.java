package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.item.DroppedItemBehavior;
import com.kadamitas.warlockery.ritual.PriorIncarnationRuntime;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
    // The first discard removes an empty stack. The second is the age limit.
    @Inject(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/item/ItemEntity;discard()V", ordinal = 1))
    private void warlockery$rememberExpiredDrop(final CallbackInfo callback) {
        PriorIncarnationRuntime.remember((ItemEntity) (Object) this);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void warlockery$tickDroppedItem(final CallbackInfo callback) {
        final ItemEntity entity = (ItemEntity) (Object) this;
        final ItemStack stack = entity.getItem();
        if (stack.getItem() instanceof DroppedItemBehavior behavior
            && behavior.tickDroppedItem(stack, entity)) {
            callback.cancel();
        }
    }
}
