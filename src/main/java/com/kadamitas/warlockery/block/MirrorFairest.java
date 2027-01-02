package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.entity.illusion.MirrorFollower;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** A mortal singled out by the glass. Never generate terrain just to obtain an answer. */
final class MirrorFairest {
    private static final String[] WOMEN = {"Rose", "Alice", "Isabel", "Anne", "Clara", "Lucy", "Grace", "Jane"};
    private static final String[] MEN = {"Henry", "Thomas", "Edmund", "James", "Arthur", "Simon", "William", "Robert"};
    private static final String[] SURNAMES = {"Miller", "Baker", "Smith", "Hill", "Carter", "West", "Bennett", "Field"};

    private MirrorFairest() {}

    static @Nullable LivingEntity find(final ServerLevel level, final BlockPos eye, final Optional<UUID> id) {
        if (id.isEmpty() || !(level.getEntity(id.get()) instanceof LivingEntity rival) || !rival.isAlive()) return null;
        // Continue tracking an existing rival from a save that used a villager carrying the heart.
        if (rival instanceof MirrorFollower follower) {
            if (follower.followerType() == MirrorFollower.REPLICA) return null;
        } else if (!(rival instanceof Villager) || !rival.getItemBySlot(EquipmentSlot.CHEST)
            .is(ModItems.ALL.get("ingredient_heartofgold").get())) return null;
        final AABB bounds = new AABB(eye.getX() - 100, eye.getY() - 32, eye.getZ() - 100,
            eye.getX() + 100, eye.getY() + 32, eye.getZ() + 100);
        return bounds.intersects(rival.getBoundingBox()) ? rival : null;
    }

    static @Nullable MirrorFollower spawn(final ServerLevel level, final BlockPos eye, final RandomSource random) {
        final int type = 1 + random.nextInt(4);
        final String[] names = type == 4 ? MEN : WOMEN;
        final String name = names[random.nextInt(names.length)] + " " + SURNAMES[random.nextInt(SURNAMES.length)];
        final int minY = Math.max(eye.getY() - 20, level.getMinY());
        final int maxY = Math.min(eye.getY() + 20, level.getMaxY() - 2);
        final MirrorFollower rival = ModEntities.MIRROR_FOLLOWER.get().create(level, EntitySpawnReason.EVENT);
        if (rival == null) return null;
        for (int i = 0; i < 25; i++) {
            final int x = eye.getX() + offset(random);
            final int z = eye.getZ() + offset(random);
            final BlockPos column = new BlockPos(x, maxY, z);
            if (!level.hasChunkAt(column) || !level.getWorldBorder().isWithinBounds(column)) continue;
            for (int y = maxY; y >= minY; y--) {
                final BlockPos floor = new BlockPos(x, y, z);
                if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                    || !level.isEmptyBlock(floor.above()) || !level.isEmptyBlock(floor.above(2))) continue;
                rival.snapTo(x + 0.5, y + 1.01, z + 0.5, 0, 0);
                if (!level.noCollision(rival)) continue;
                rival.asRival(type, name);
                return level.addFreshEntity(rival) ? rival : null;
            }
        }
        return null;
    }

    private static int offset(final RandomSource random) {
        return (random.nextBoolean() ? 1 : -1) * (50 + random.nextInt(50));
    }
}
