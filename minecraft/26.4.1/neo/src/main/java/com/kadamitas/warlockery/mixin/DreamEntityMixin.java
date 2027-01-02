package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.dream.SpiritWorldRules;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reject excluded mobs before a fresh spawn, transfer or saved chunk can start tracking them. */
@Mixin(PersistentEntitySectionManager.class)
abstract class DreamEntityMixin {
    @Inject(method = "addEntityUuid", at = @At("HEAD"), cancellable = true)
    private void warlockery$checkDreamEntry(final EntityAccess candidate,
                                           final CallbackInfoReturnable<Boolean> result) {
        if (candidate instanceof Entity entity && SpiritWorldRuntime.isSpiritWorld(entity.level())
            && SpiritWorldRules.excludesFromSpiritWorld(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()))) {
            result.setReturnValue(false);
        }
    }
}
