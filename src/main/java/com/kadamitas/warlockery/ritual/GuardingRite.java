package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelEntity;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelRules;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** A guarding circle seats a single keeper on a clear post inside its innermost ring. */
final class GuardingRite {
    private GuardingRite() {
    }

    record Site(String requirement, Optional<BlockPos> station) {
    }

    static Site inspect(final ServerLevel level, final BlockPos center, final @Nullable Player caster) {
        if (caster == null || caster.level() != level || !caster.isAlive() || caster.isSpectator()) {
            return new Site("caster_present", Optional.empty());
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return new Site("guarding_peaceful", Optional.empty());
        }
        // The keeper may have moved out to its tether. Its post, not its current feet, owns the ward.
        final double search = IronboundSentinelRules.WARD_HORIZONTAL + IronboundSentinelRules.TETHER;
        if (BoundedEntityQuery.any(level, IronboundSentinelEntity.class, new AABB(center).inflate(search),
            guard -> guard.isAlive() && protects(guard.station().orElse(guard.blockPosition()), center))) {
            return new Site("guarding_station", Optional.empty());
        }
        final EntityType<?> type = ModEntities.ALL.get("ironbound_sentinel").get();
        for (final Direction direction : Direction.Plane.HORIZONTAL) {
            final BlockPos post = center.relative(direction, 2);
            if (safePost(level, post, type)) {
                return new Site("guarding_space", Optional.of(post));
            }
        }
        return new Site("guarding_space", Optional.empty());
    }

    private static boolean protects(final BlockPos post, final BlockPos center) {
        return IronboundSentinelRules.insideWard(
            post.getX() - center.getX(), post.getY() - center.getY(), post.getZ() - center.getZ()
        );
    }

    private static boolean safePost(final ServerLevel level, final BlockPos post, final EntityType<?> type) {
        final BlockPos floor = post.below();
        if (!level.isInWorldBounds(floor) || !level.isInWorldBounds(post.above(2)) || !level.isLoaded(post)
            || !level.getWorldBorder().isWithinBounds(post)) {
            return false;
        }
        final var support = level.getBlockState(floor);
        if (!support.isFaceSturdy(level, floor, Direction.UP) || type.isBlockDangerous(support)) {
            return false;
        }
        for (int y = 0; y < 3; y++) {
            if (!level.isEmptyBlock(post.above(y))) {
                return false;
            }
        }
        final AABB body = type.getSpawnAABB(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
        return level.noCollision(null, body)
            && !BoundedEntityQuery.any(level, LivingEntity.class, body, entity -> entity.isAlive() && !entity.isSpectator());
    }

    static boolean summon(final ServerLevel level, final BlockPos center, final @Nullable Player caster) {
        // Recheck here as well: a second circle may have finished during the same server tick.
        final Optional<BlockPos> station = inspect(level, center, caster).station();
        if (caster == null || station.isEmpty()) {
            return false;
        }
        final var created = ModEntities.ALL.get("ironbound_sentinel").get().create(level, EntitySpawnReason.EVENT);
        if (!(created instanceof IronboundSentinelEntity guard)) {
            return false;
        }
        final BlockPos post = station.orElseThrow();
        guard.snapTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
        guard.bindGuard(caster.getUUID(), post);
        return level.addFreshEntity(guard);
    }
}
