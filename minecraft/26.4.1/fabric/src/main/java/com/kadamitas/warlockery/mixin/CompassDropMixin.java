package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.item.PlayerCompassItem;
import com.kadamitas.warlockery.item.ShelfCompassItem;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class CompassDropMixin {
    @Inject(method = "setItem", at = @At("HEAD"))
    private void warlockery$clearCompassReading(final ItemStack stack, final CallbackInfo callback) {
        if (stack.getItem() instanceof ShelfCompassItem) ShelfCompassItem.clearSignal(stack);
        if (stack.getItem() instanceof PlayerCompassItem && stack.has(DataComponents.LODESTONE_TRACKER)) {
            stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.empty(), false));
        }
    }
}
