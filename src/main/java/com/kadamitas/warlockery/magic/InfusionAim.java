package com.kadamitas.warlockery.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class InfusionAim {
    private InfusionAim() {
    }

    static boolean hostileTarget(final ServerPlayer player, final LivingEntity target) {
        return target != player && target.level() == player.level() && target.isAlive() && !target.isSpectator()
            && (!(target instanceof Player other) || !other.isCreative() && player.canHarmPlayer(other));
    }

    /** Trace once at release, stopping at the first obstacle or unloaded chunk. */
    static HitResult pick(final ServerPlayer player, final double reach) {
        final var level = player.level();
        final Vec3 from = player.getEyePosition();
        final Vec3 look = player.getLookAngle();
        double limit = reach;
        for (int distance = 1; distance <= reach; ++distance) {
            final var pos = BlockPos.containing(from.add(look.scale(distance)));
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
                limit = distance - 1;
                break;
            }
        }
        final Vec3 to = from.add(look.scale(limit));
        final var block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        final var end = block.getLocation();
        final var entity = ProjectileUtil.getEntityHitResult(player, from, end, new AABB(from, end).inflate(1),
            candidate -> candidate instanceof LivingEntity living && living.isAlive() && !living.isSpectator(),
            end.distanceToSqr(from));
        return entity == null ? block : entity;
    }
}
