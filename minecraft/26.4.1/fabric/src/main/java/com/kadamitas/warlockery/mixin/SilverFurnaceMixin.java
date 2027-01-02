package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.crafting.SilverFurnaceLedger;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Record the successful cook before a player can clear vanilla's XP ledger. */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class SilverFurnaceMixin {
    @Inject(method = "setRecipeUsed", at = @At("TAIL"))
    private void warlockery$recordSmelt(RecipeHolder<?> recipe, CallbackInfo ci) {
        if (recipe != null) {
            SilverFurnaceLedger.record((AbstractFurnaceBlockEntity) (Object) this, recipe);
        }
    }
}
