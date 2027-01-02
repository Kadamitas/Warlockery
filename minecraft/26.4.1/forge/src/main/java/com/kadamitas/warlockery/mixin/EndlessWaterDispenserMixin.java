package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.brew.BrewDispensers;
import com.kadamitas.warlockery.brew.BrewItem;
import com.kadamitas.warlockery.brew.BrewKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraftforge.items.VanillaInventoryCodeHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge 68 also runs the dropper transfer hook before a dispenser's item behavior. */
@Mixin(value = VanillaInventoryCodeHooks.class, remap = false)
abstract class EndlessWaterDispenserMixin {
    @Inject(method = "dropperInsertHook", at = @At("HEAD"), cancellable = true)
    private static void warlockery$pourBeforeInsertion(final Level level, final BlockPos pos,
                                                        final DispenserBlockEntity source, final int slot,
                                                        final ItemStack stack, final CallbackInfoReturnable<Boolean> ci) {
        if (!(stack.getItem() instanceof BrewItem brew) || brew.kind() != BrewKind.ENDLESS_WATER
            || !source.getBlockState().is(Blocks.DISPENSER)) return;
        final var behaviors = stack.get(DataComponents.DISPENSE_BEHAVIOR);
        // Returning true leaves the stack in the dispenser and lets its registered behavior handle it.
        if (behaviors != null && behaviors.is(BrewDispensers.POUR)) ci.setReturnValue(true);
    }
}
