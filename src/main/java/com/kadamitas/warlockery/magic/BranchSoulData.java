package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.Warlockery;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class BranchSoulData extends SavedData {
    private record Mark(UUID display, Vec3 point, int age) {
        static final Codec<Mark> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("display").forGetter(Mark::display),
            Vec3.CODEC.fieldOf("point").forGetter(Mark::point),
            Codec.INT.fieldOf("age").forGetter(Mark::age)
        ).apply(instance, Mark::new));
    }

    private static final Codec<BranchSoulData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Mark.CODEC.listOf().fieldOf("marks").forGetter(data -> data.marks),
        Codec.unboundedMap(Codec.STRING, Codec.LONG).fieldOf("cooldowns").forGetter(data -> data.cooldowns)
    ).apply(instance, BranchSoulData::new));
    private static final SavedDataType<BranchSoulData> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "branch_souls"),
        () -> new BranchSoulData(List.of(), Map.of()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );
    private final List<Mark> marks;
    private final Map<String, Long> cooldowns;

    private BranchSoulData(final List<Mark> marks, final Map<String, Long> cooldowns) {
        this.marks = new ArrayList<>(marks);
        this.cooldowns = new HashMap<>(cooldowns);
    }

    static BranchSoulData get(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    // Banishment measures elapsed time even while the caster is offline, including server restarts.
    int remaining(final ServerPlayer caster) {
        final long end = cooldowns.getOrDefault(caster.getStringUUID(), 0L);
        return Math.clamp(end - System.currentTimeMillis() / 50L, 0, 36_000);
    }

    void startCooldown(final ServerPlayer caster) {
        cooldowns.put(caster.getStringUUID(), System.currentTimeMillis() / 50L + 36_000);
        setDirty();
    }

    boolean summon(final ServerLevel level, final Vec3 point) {
        final var display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
        display.setPos(point.add(0, 1, 0));
        display.setPermanentlyInvulnerable(true);
        display.setNoGravity(true);
        display.getSlot(0).set(new ItemStack(Items.WITHER_SKELETON_SKULL));
        if (!level.addFreshEntity(display)) return false;
        marks.add(new Mark(display.getUUID(), point, 0));
        setDirty();
        return true;
    }

    void tick(final ServerLevel level) {
        if (!cooldowns.isEmpty() && level.getGameTime() % 1_200 == 0) {
            final long now = System.currentTimeMillis() / 50L;
            if (cooldowns.values().removeIf(until -> until <= now)) setDirty();
        }
        if (marks.isEmpty()) return;
        final var iterator = marks.listIterator();
        while (iterator.hasNext()) {
            final Mark mark = iterator.next();
            final Vec3 point = mark.point();
            if (!level.isLoaded(BlockPos.containing(point))) continue;
            if (!(level.getEntity(mark.display()) instanceof Display.ItemDisplay display)) {
                if (level.areEntitiesLoaded(ChunkPos.pack(BlockPos.containing(point)))) {
                    iterator.remove();
                    setDirty();
                }
                continue;
            }
            setDirty();
            final int age = mark.age() + 1;
            if (age > 6_000) {
                display.discard();
                iterator.remove();
                continue;
            }
            iterator.set(new Mark(mark.display(), point, age));
            level.sendParticles(ParticleTypes.LARGE_SMOKE, point.x, point.y + 1, point.z, 5, 0.7, 0.5, 0.7, 0.0);
            if (age % 80 == 0) {
                level.playSound(null, BlockPos.containing(point), SoundEvents.WITCH_AMBIENT, SoundSource.HOSTILE, 0.8F, 1);
            }
            if (age % 4 == 0) {
                final var witness = level.getNearestPlayer(display, 16.0);
                if (witness != null) {
                    display.setYRot((float) Math.toDegrees(Math.atan2(point.x - witness.getX(), witness.getZ() - point.z)));
                }
                repel(level, point);
            }
        }
    }

    private static void repel(final ServerLevel level, final Vec3 point) {
        // The mark projects a vertical cylinder. The repulsion itself has a six-block cutoff.
        final AABB bounds = new AABB(point.x - 6, level.getMinY(), point.z - 6,
            point.x + 6, level.getMaxY(), point.z + 6);
        for (PathfinderMob mob : level.getEntitiesOfClass(PathfinderMob.class, bounds)) {
            final double dx = mob.getX() - point.x;
            final double dz = mob.getZ() - point.z;
            if (dx * dx + dz * dz <= 36.0) {
                mob.addDeltaMovement(new Vec3(0.22 * Math.signum(dx), 0, 0.22 * Math.signum(dz)));
                mob.syncVelocity = true;
            }
        }
    }
}
