package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarMob;
import com.kadamitas.warlockery.entity.undead.DeathRuntime;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class RitualSummons {
    private static final Set<String> SUMMONS = Set.of(
        "warlockery:demon", "warlockery:imp", "warlockery:spectral_familiar", "warlockery:echo_shade",
        "minecraft:wither", "minecraft:witch"
    );
    private static final Set<String> BANISHED = Set.of(
        "warlockery:demon", "warlockery:death", "warlockery:abyssal_regent", "warlockery:imp", "warlockery:echo_shade"
    );

    private RitualSummons() {}

    static boolean standard(final RitualDefinition definition) {
        return SUMMONS.contains(definition.target());
    }

    /** One peripheral obstruction is tolerated. The old stencil stops short of its last southern row. */
    static int obstructions(final ServerLevel level, final BlockPos center) {
        int count = 0;
        for (int dz = -3; dz <= 2; dz++) {
            final int width = Math.min(3, 4 - Math.abs(dz));
            for (int dx = -width; dx <= width; dx++) {
                for (int dy = 1; dy <= 3; dy++) {
                    final BlockPos pos = center.offset(dx, dy, dz);
                    if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                        count += dx == 0 && dz == 0 ? 100 : 1;
                    }
                }
            }
        }
        return count;
    }

    static boolean summon(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                          final RitualDefinition definition) {
        if (obstructions(level, center) > 1) return false;
        final String id = definition.target();
        if ("warlockery:imp".equals(id) && RitualManager.helpers(level, center, caster) < 1) return false;
        final var type = BuiltInRegistries.ENTITY_TYPE.get(Identifier.parse(id)).orElseThrow().value();
        if (!(type.create(level, EntitySpawnReason.TRIGGERED) instanceof Mob mob)) return false;
        mob.snapTo(center.getX() + 0.5, center.getY() + 1, center.getZ() + 0.5, 1, 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(center), EntitySpawnReason.TRIGGERED, null);
        if ("warlockery:demon".equals(id)) {
            mob.setPersistenceRequired();
            mob.addTag("warlockery_player_created");
        } else if ("warlockery:spectral_familiar".equals(id)) {
            if (caster == null || !CreatureBehaviorState.bind(mob, caster.getUUID())) return false;
            mob.setTarget(null);
            mob.setPersistenceRequired();
        }
        if (!level.addFreshEntity(mob)) return false;
        level.sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getY(), mob.getZ(), 16, 0.5, 1, 0.5, 0.04);
        fizz(level, center);
        return true;
    }

    static boolean banish(final ServerLevel level, final BlockPos center, final int radius) {
        final Vec3 origin = Vec3.atLowerCornerOf(center);
        fizz(level, center);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(origin, origin).inflate(radius))) {
            if (mob.distanceToSqr(origin) >= (double) radius * radius
                || !BANISHED.contains(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString())) continue;
            level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY(), mob.getZ(), 16, 1, 2, 1, 0.05);
            mob.discard();
        }
        return true;
    }

    static void consumeSpirit(final ServerLevel level, final Mob spirit) {
        level.sendParticles(ParticleTypes.PORTAL, spirit.getX(), spirit.getY(), spirit.getZ(), 16, 1, 2, 1, 0.05);
        level.playSound(null, spirit.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 1, 1);
        spirit.discard();
    }

    static boolean callDeath(final ServerLevel level, final BlockPos center) {
        final Player wearer = level.players().stream().filter(player ->
            player.isAlive() && !player.isSpectator() && DeathRuntime.isComplete(player)).findFirst().orElse(null);
        if (wearer != null) {
            wearer.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        } else {
            final var type = ModEntities.ALL.get("death").get();
            if (!(type.create(level, EntitySpawnReason.TRIGGERED) instanceof Mob death)) return false;
            death.snapTo(center.getX() + 0.5, center.getY() + 0.1, center.getZ() + 0.5, 0, 0);
            death.setPersistenceRequired();
            if (!level.addFreshEntity(death)) return false;
        }
        level.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1), center.getX() + 0.5, center.getY() + 0.1,
            center.getZ() + 0.5, 16, 0.5, 1.5, 0.5, 0);
        level.playSound(null, center, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1, 1);
        return true;
    }

    static void fizz(final ServerLevel level, final BlockPos center) {
        level.playSound(null, center, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1, 1);
    }

    /** Only the pets' own keepers may form a bond. A vanilla frog lacks a tame state. */
    static boolean bindFamiliars(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                                 final RitualDefinition definition, final boolean apply) {
        final int radius = definition.radius();
        final Vec3 origin = Vec3.atLowerCornerOf(center);
        final Set<UUID> bound = new HashSet<>();
        for (Mob mob : level.getEntitiesOfClass(Mob.class, circleFloor(center, radius), Mob::isAlive)) {
            if (mob.distanceToSqr(origin) > radius * radius) continue;
            final Player player;
            if (mob instanceof Cat cat && cat.isTame() && cat.getOwnerReference() != null) {
                player = level.getPlayerByUUID(cat.getOwnerReference().getUUID());
            } else if (mob instanceof AnimalFamiliarMob) {
                player = CreatureBehaviorState.owner(mob).map(level::getPlayerByUUID).orElse(null);
            } else if (mob instanceof Frog) {
                player = caster;
            } else continue;
            if (player == null || !player.isAlive() || player.isSpectator() || player.level() != level
                || player.distanceToSqr(origin) > radius * radius || bound.contains(player.getUUID())
                || !AnimalFamiliarMob.eligible(mob, player.getUUID())) continue;
            if (!apply) return true;
            if (!AnimalFamiliarMob.bind(level, mob, player, definition.duration())) continue;
            bound.add(player.getUUID());
            EntityPresence.familiarBody(level, player.getUUID()).ifPresent(body -> {
                final var health = body.getAttribute(Attributes.MAX_HEALTH);
                if (health != null) {
                    health.setBaseValue(50);
                    body.setHealth(50);
                }
                if (!body.hasCustomName()) {
                    final String[] names = {"Clover", "Cinder", "Sorrel", "Nettle", "Rowan", "Tansy", "Briar", "Pip"};
                    body.setCustomName(net.minecraft.network.chat.Component.literal(names[level.getRandom().nextInt(names.length)]));
                }
            });
        }
        if (bound.isEmpty()) return false;
        level.sendParticles(ParticleTypes.HEART, center.getX(), center.getY(), center.getZ(), 16, 3, 3, 3, 0);
        fizz(level, center);
        return true;
    }

    private static AABB circleFloor(final BlockPos c, final int radius) {
        return new AABB(c.getX() - radius, c.getY(), c.getZ() - radius,
            c.getX() + radius, c.getY() + 1, c.getZ() + radius);
    }

    private static List<Player> keepers(final ServerLevel level, final BlockPos center) {
        return level.getEntitiesOfClass(Player.class, circleFloor(center, 7), p -> p.isAlive() && !p.isSpectator());
    }

    static boolean canCallFamiliar(final ServerLevel level, final BlockPos center) {
        return keepers(level, center).stream().anyMatch(player -> EntityPresence.canRecall(level, player.getUUID()));
    }

    static boolean callFamiliars(final ServerLevel level, final BlockPos center) {
        boolean called = false;
        for (Player player : keepers(level, center)) {
            final var owner = player.getUUID();
            final Mob familiar = EntityPresence.familiarBody(level, owner).orElse(null);
            if (familiar == null) {
                called |= EntityPresence.recallDismissed(level, owner, center);
                continue;
            }
            final var arrived = familiar.teleport(new TeleportTransition(level, player.position(), Vec3.ZERO,
                familiar.getYRot(), familiar.getXRot(), TeleportTransition.DO_NOTHING));
            if (arrived != null) {
                EntityPresence.onBondChange(arrived, owner, true);
                called = true;
            }
        }
        if (called) {
            fizz(level, center);
            level.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1), center.getX(), center.getY(), center.getZ(), 16, 1, 2, 1, 0);
        }
        return called;
    }

    /** Eight alternating 128-block quadrants above and below the circle. Stage one starts northwest. */
    static void allure(final ServerLevel level, final BlockPos center, final int radius, final int stage) {
        final int sector = stage % 8;
        final boolean west = sector == 1 || sector == 3 || sector == 4 || sector == 6;
        final boolean north = sector == 0 || sector == 1 || sector == 4 || sector == 7;
        final BlockPos low = center.offset(west ? -radius : 0, sector < 4 ? -10 : 1, north ? -radius : 0);
        final BlockPos high = center.offset(west ? 0 : radius, sector < 4 ? 0 : 10, north ? 0 : radius);
        final AABB box = new AABB(Vec3.atLowerCornerOf(low), Vec3.atLowerCornerOf(high));
        int count = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, box, Mob::isAlive)) {
            final var type = mob.getType();
            if (type != EntityTypes.PIG && type != EntityTypes.CHICKEN && type != EntityTypes.COW
                && type != EntityTypes.SHEEP && type != EntityTypes.MOOSHROOM && type != EntityTypes.WOLF
                && type != EntityTypes.OCELOT) continue;
            if (mob.distanceToSqr(Vec3.atLowerCornerOf(center)) <= 32 || BrewMarkerState.inhibitsTeleport(mob, 0)) continue;
            final BlockPos target = center.offset(level.getRandom().nextInt(5) - 2, 0, level.getRandom().nextInt(5) - 2);
            if (!level.isLoaded(target) || !level.getWorldBorder().isWithinBounds(target)) continue;
            mob.teleportTo(target.getX(), target.getY(), target.getZ());
            mob.getNavigation().stop();
            level.sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getY(), mob.getZ(), 16, 0.5, 1, 0.5, 0);
            if (++count == 2) return;
        }
    }
}
