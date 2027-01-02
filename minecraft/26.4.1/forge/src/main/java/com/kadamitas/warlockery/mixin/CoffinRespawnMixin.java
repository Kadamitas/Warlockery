package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.block.CoffinRest;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla has already tried its own beds and anchors before it reaches this fallback. */
@Mixin(ServerPlayer.class)
abstract class CoffinRespawnMixin {
    @Inject(method = "findRespawnPositionAndUseSpawnBlock", cancellable = true,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/portal/TeleportTransition;missingRespawnBlock("
            + "Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/portal/TeleportTransition$PostTeleportTransition;)"
            + "Lnet/minecraft/world/level/portal/TeleportTransition;"))
    private void warlockery$coffinRespawn(
        final boolean consumeSpawnBlock, final TeleportTransition.PostTeleportTransition after,
        final CallbackInfoReturnable<TeleportTransition> callback
    ) {
        final var player = (ServerPlayer) (Object) this;
        final var config = player.getRespawnConfig();
        if (config == null || config.forced()) return;
        final var spawn = config.respawnData();
        final var level = player.level().getServer().getLevel(spawn.dimension());
        if (level == null) return;
        final Vec3 exit = CoffinRest.findRespawnPosition(level, spawn.pos(), spawn.yaw()).orElse(null);
        if (exit == null) return;
        final Vec3 look = Vec3.atBottomCenterOf(spawn.pos()).subtract(exit);
        final float yaw = (float) Mth.wrapDegrees(Math.toDegrees(Mth.atan2(look.z, look.x)) - 90.0);
        callback.setReturnValue(new TeleportTransition(level, exit, Vec3.ZERO, yaw, 0.0F, after));
    }
}
