package com.kadamitas.warlockery.brew;

import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

record BrewImpact(
    ServerLevel level,
    Vec3 center,
    float radius,
    float potency,
    @Nullable Entity directSource,
    @Nullable Entity owner,
    @Nullable LivingEntity target,
    @Nullable HitResult hit,
    boolean custom,
    int strength,
    float durationScale,
    boolean skipBlocks,
    boolean skipEntities,
    int color,
    boolean cloud,
    boolean uncappedDamage,
    @Nullable Identifier biome,
    @Nullable BrewCast cast
) {
    private static final int MAX_AREA_BLOCKS = 2_048;
    static final int MAX_CONNECTED_BLOCKS = 256;

    boolean ritual() {
        return cast != null;
    }

    boolean ritualCallback() {
        return cast != null && cast.ritualCallback();
    }

    boolean taglock() {
        return ritualCallback() && target != null;
    }

    boolean waypoint() {
        return cast != null && cast.waypoint();
    }

    @Nullable GlobalPos destination() {
        return cast == null ? null : cast.destination();
    }

    BlockPos cauldron() {
        return cast == null ? blockCenter() : cast.cauldron();
    }

    int covenSize() {
        return cast == null ? 0 : cast.covenSize();
    }

    int pulse() {
        return cast == null ? 0 : cast.pulse();
    }

    float ritualPower() {
        return ritual() ? 1.0F : potency;
    }

    boolean direct(final LivingEntity entity) {
        return entity == target || hit instanceof EntityHitResult struck && struck.getEntity() == entity;
    }

    float scale(final LivingEntity entity) {
        if (cloud) {
            return 0.25F;
        }
        if (ritual() || !custom || direct(entity)) {
            return 1.0F;
        }
        return Math.max(0.0F, 1.0F - (float) entity.position().distanceTo(center) / radius);
    }

    int duration(final LivingEntity entity, final int baseTicks) {
        final float intensity = custom && target == null ? scale(entity) : 1.0F;
        return (int) Math.ceil(baseTicks * durationScale * intensity);
    }

    BlockPos blockCenter() {
        if (hit instanceof BlockHitResult block) {
            return block.getBlockPos();
        }
        return BlockPos.containing(center);
    }

    int blockRadius() {
        return (int) Math.ceil(radius);
    }

    AABB bounds() {
        return AABB.ofSize(center, radius * 2.0, radius * (custom ? 2.0 : 1.5), radius * 2.0);
    }

    List<LivingEntity> targets() {
        return targets(LivingEntity.class);
    }

    <T extends LivingEntity> List<T> targets(final Class<T> type) {
        if (skipEntities) {
            return List.of();
        }
        if (target != null) {
            return type.isInstance(target) && target.isAlive() ? List.of(type.cast(target)) : List.of();
        }
        final double radiusSquared = radius * radius;
        return level.getEntitiesOfClass(type, bounds(),
            entity -> entity.isAlive() && entity.distanceToSqr(center) <= radiusSquared);
    }

    boolean canAffectOwner(final LivingEntity entity) {
        return target != null || entity != owner;
    }

    int changeBlocks(final BiPredicate<BlockPos, BlockState> change) {
        return changeBlocks(MAX_AREA_BLOCKS, change);
    }

    int changeBlocks(final int limit, final BiPredicate<BlockPos, BlockState> change) {
        if (skipBlocks) {
            return 0;
        }
        final BlockPos origin = blockCenter();
        final List<BlockPos> positions = BrewArea.sphere(origin, blockRadius())
            .sorted(Comparator.comparingDouble(pos -> pos.distSqr(origin)))
            .limit(MAX_AREA_BLOCKS)
            .toList();
        int changed = 0;
        for (BlockPos pos : positions) {
            if (changed >= limit) {
                break;
            }
            if (BrewGrowthActions.canEdit(level, pos, owner) && change.test(pos, level.getBlockState(pos))) {
                changed++;
            }
        }
        return changed;
    }
}
