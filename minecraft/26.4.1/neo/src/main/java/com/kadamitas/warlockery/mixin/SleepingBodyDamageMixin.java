package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class SleepingBodyDamageMixin {
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void warlockery$protectSleepingBody(ServerLevel level, DamageSource source, float damage,
                                                CallbackInfoReturnable<Boolean> result) {
        if (!((Object) this instanceof Mannequin body)
            || source.getDirectEntity() instanceof Player player && player.isCreative()) return;
        var dreamer = SpiritWorldRuntime.bodyDreamer(body);
        if (dreamer.isPresent() && level.getServer().getPlayerList().getPlayer(dreamer.get()) == null) {
            result.setReturnValue(false);
        }
    }
}
