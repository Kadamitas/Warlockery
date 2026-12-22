package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.phys.Vec3;

public final class SupernaturalSummons {
    private static final String SUMMON_OWNER = "WarlockerySupernaturalSummonOwner";
    private static final String SUMMON_EXPIRES = "WarlockerySupernaturalSummonExpires";
    private static final String BAT_FORM_VISUAL = "WarlockeryBatFormVisual";
    private static final SupernaturalProgression.Path VAMPIRE = SupernaturalProgression.Path.VAMPIRE;
    private static final SupernaturalProgression.Path WEREWOLF = SupernaturalProgression.Path.WEREWOLF;

    private SupernaturalSummons() {
    }

    static boolean batSwarmForm(final ServerPlayer player) {
        dismissVisualBats(player);
        SupernaturalProgression.setValue(player, VAMPIRE, "bat_previous_flying",
            player.getAbilities().flying ? 1L : 0L);
        SupernaturalProgression.setValue(player, VAMPIRE, "bat_previous_mayfly",
            player.getAbilities().mayfly ? 1L : 0L);
        SupernaturalProgression.setValue(player, VAMPIRE, "bat_flight_active", 1L);
        // Blood sustains the form. Finite deadlines from older saves still expire normally.
        SupernaturalProgression.setBatSwarmUntil(player, Long.MAX_VALUE);
        SupernaturalProgression.setValue(player, VAMPIRE, "bat_next_payment", player.level().getGameTime() + 40L);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        refreshConcealment(player);
        IntStream.range(0, SupernaturalAbilityRules.BATSWARM_VISUAL_COUNT)
            .forEach(index -> spawnBat(player, 100L, true, 1.0 + index * 0.4));
        return true;
    }

    static boolean summonBats(final ServerPlayer player) {
        IntStream.range(0, SupernaturalAbilityRules.ATTACKING_BAT_COUNT)
            .forEach(index -> spawnBat(player, 300L, false, 3.0));
        return true;
    }

    static void summonWolves(final ServerPlayer player) {
        final int level = SupernaturalProgression.level(player, WEREWOLF);
        final int count = 2 + (level > 8 ? player.getRandom().nextInt(Math.min(3, level - 7)) : 0);
        for (int index = 0; index < count; index++) {
            final Wolf wolf = EntityTypes.WOLF.create(player.level(), EntitySpawnReason.MOB_SUMMONED);
            if (wolf == null) {
                continue;
            }
            wolf.setPos(player.getX() + index - 1.0, player.getY(), player.getZ() + 1.0);
            wolf.tame(player);
            WarlockeryEntityData.get(wolf).putString(SUMMON_OWNER, player.getStringUUID());
            WarlockeryEntityData.get(wolf).putLong(SUMMON_EXPIRES, player.level().getGameTime() + 200L);
            player.level().addFreshEntity(wolf);
        }
    }

    static boolean batSwarmActive(final ServerPlayer player) {
        return SupernaturalAbilityRules.batSwarmFormActive(
            SupernaturalProgression.level(player, VAMPIRE),
            SupernaturalProgression.batSwarmUntil(player),
            player.level().getGameTime()
        );
    }

    static boolean tryEndBatSwarm(final ServerPlayer player) {
        if (!batSwarmActive(player)) return false;
        endBatSwarm(player);
        return true;
    }

    private static void dismissVisualBats(final ServerPlayer player) {
        player.level().getEntitiesOfClass(
            Bat.class,
            player.getBoundingBox().inflate(96.0),
            bat -> isOwnSummon(player, bat) && WarlockeryEntityData.get(bat).getBooleanOr(BAT_FORM_VISUAL, false)
        ).forEach(Entity::discard);
    }

    private static void refreshConcealment(final ServerPlayer player) {
        final var effect = player.getEffect(MobEffects.INVISIBILITY);
        if (effect != null && (!ownsConcealment(player) || effect.getDuration() > 10)) return;
        if (player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 50, 0, true, false))) {
            SupernaturalProgression.setValue(player, VAMPIRE, "bat_concealment", 1L);
        }
    }

    private static boolean ownsConcealment(final ServerPlayer player) {
        final var effect = player.getEffect(MobEffects.INVISIBILITY);
        return effect != null && effect.isAmbient() && !effect.isVisible() && effect.getAmplifier() == 0
            && !effect.isInfiniteDuration() && effect.getDuration() <= 50
            && SupernaturalProgression.value(player, VAMPIRE, "bat_concealment") == 1L;
    }

    private static void tickBatFlight(final ServerPlayer player) {
        final boolean active = SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE
            && batSwarmActive(player);
        if (active) {
            final long now = player.level().getGameTime();
            if (now >= SupernaturalProgression.value(player, VAMPIRE, "bat_next_payment")) {
                SupernaturalProgression.spend(player, VAMPIRE, 1);
                SupernaturalProgression.setValue(player, VAMPIRE, "bat_next_payment", now + 40L);
            }
            if (SupernaturalProgression.resource(player, VAMPIRE) <= 0) {
                endBatSwarm(player);
                return;
            }
            if (player.tickCount % 5 == 0) refreshConcealment(player);
            if (!player.getAbilities().mayfly || !player.getAbilities().flying) {
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            }
            if (player.getPose() != Pose.SWIMMING) {
                player.setPose(Pose.SWIMMING);
                SupernaturalProgression.setValue(player, VAMPIRE, "bat_pose_active", 1L);
            }
            return;
        }
        endBatSwarm(player);
    }

    static void endBatSwarm(final ServerPlayer player) {
        if (SupernaturalProgression.value(player, VAMPIRE, "bat_flight_active") == 0L) return;
        SupernaturalProgression.setBatSwarmUntil(player, 0L);
        SupernaturalProgression.setValue(player, VAMPIRE, "bat_flight_active", 0L);
        if (ownsConcealment(player)) player.removeEffect(MobEffects.INVISIBILITY);
        SupernaturalProgression.setValue(player, VAMPIRE, "bat_concealment", 0L);
        dismissVisualBats(player);
        final boolean privileged = player.isCreative() || player.isSpectator();
        final boolean previous = SupernaturalProgression.value(player, VAMPIRE, "bat_previous_mayfly") == 1L;
        player.getAbilities().mayfly = privileged || previous;
        player.getAbilities().flying = player.isSpectator() || (player.getAbilities().mayfly
            && SupernaturalProgression.value(player, VAMPIRE, "bat_previous_flying") == 1L);
        player.onUpdateAbilities();
        if (SupernaturalProgression.value(player, VAMPIRE, "bat_pose_active") == 1L) {
            if (player.getPose() == Pose.SWIMMING && !player.isInWater()) {
                player.setPose(Pose.STANDING);
            }
            SupernaturalProgression.setValue(player, VAMPIRE, "bat_pose_active", 0L);
        }
    }

    public static String owner(final Entity entity) {
        if (!(entity instanceof Bat || entity instanceof Wolf)) {
            return "";
        }
        final var data = WarlockeryEntityData.getIfPresent(entity);
        return data == null ? "" : data.getStringOr(SUMMON_OWNER, "");
    }

    private static boolean isOwnSummon(final ServerPlayer player, final Entity entity) {
        return player.getStringUUID().equals(owner(entity));
    }

    private static LivingEntity commandTarget(final ServerPlayer player) {
        final LivingEntity gazedTarget = SupernaturalTargeting.lookedAt(player, 24.0)
            .filter(target -> !isOwnSummon(player, target))
            .orElse(null);
        final LivingEntity retaliationTarget = player.getLastHurtMob() != null
            ? player.getLastHurtMob()
            : player.getLastHurtByMob();
        return switch (SupernaturalAbilityRules.batCommandTarget(
            gazedTarget != null,
            retaliationTarget != null && retaliationTarget.isAlive()
        )) {
            case GAZE -> gazedTarget;
            case RETALIATION -> retaliationTarget;
            case NONE -> null;
        };
    }

    static void tick(final ServerPlayer player) {
        tickBatFlight(player);
        if (!EntityPresence.hasSummons(player.level(), player)) {
            return;
        }
        final List<Mob> summons = player.level().getEntitiesOfClass(
            Mob.class,
            player.getBoundingBox().inflate(96.0),
            entity -> isOwnSummon(player, entity)
        );
        if (summons.isEmpty()) {
            return;
        }
        final boolean commandWolves = player.tickCount % 20 == 0;
        final boolean needsTarget = summons.stream().anyMatch(entity -> entity instanceof Bat
            ? !WarlockeryEntityData.get(entity).getBooleanOr(BAT_FORM_VISUAL, false)
            : commandWolves);
        final LivingEntity commandedTarget = needsTarget ? commandTarget(player) : null;
        summons.forEach(entity -> {
            if (WarlockeryEntityData.get(entity).getLongOr(SUMMON_EXPIRES, 0L) <= player.level().getGameTime()) {
                entity.discard();
            } else if (entity instanceof Bat bat
                && WarlockeryEntityData.get(entity).getBooleanOr(BAT_FORM_VISUAL, false)) {
                if (batSwarmActive(player)) {
                    if (player.tickCount % 40 == 0) {
                        WarlockeryEntityData.get(bat).putLong(SUMMON_EXPIRES, player.level().getGameTime() + 100L);
                    }
                    orbitPlayer(player, bat);
                } else {
                    bat.discard();
                }
            } else if (entity instanceof Bat bat && commandedTarget != null) {
                pursueWithBat(player, bat, commandedTarget);
            } else if (commandWolves && commandedTarget != null && entity.canAttack(commandedTarget)) {
                entity.setTarget(commandedTarget);
            }
        });
    }

    private static void spawnBat(
        final ServerPlayer player,
        final long lifetime,
        final boolean formVisual,
        final double radius
    ) {
        final Entity entity = EntityTypes.BAT.create(player.level(), EntitySpawnReason.MOB_SUMMONED);
        if (!(entity instanceof Bat bat)) {
            return;
        }
        bat.setPos(
            player.getX() + player.getRandom().nextDouble() * radius * 2.0 - radius,
            player.getY() + 1.0 + player.getRandom().nextDouble() * Math.max(1.0, radius),
            player.getZ() + player.getRandom().nextDouble() * radius * 2.0 - radius
        );
        WarlockeryEntityData.get(bat).putString(SUMMON_OWNER, player.getStringUUID());
        WarlockeryEntityData.get(bat).putLong(SUMMON_EXPIRES, player.level().getGameTime() + lifetime);
        WarlockeryEntityData.get(bat).putBoolean(BAT_FORM_VISUAL, formVisual);
        player.level().addFreshEntity(bat);
    }

    private static void orbitPlayer(final ServerPlayer player, final Bat bat) {
        final double angle = player.level().getGameTime() * 0.16 + bat.getId() * 2.094;
        final Vec3 destination = player.position().add(
            Math.cos(angle) * 1.2,
            1.0 + Math.sin(angle * 0.7) * 0.35,
            Math.sin(angle) * 1.2
        );
        bat.setDeltaMovement(destination.subtract(bat.position()).scale(0.3).add(player.getDeltaMovement().scale(0.5)));
    }

    private static void pursueWithBat(
        final ServerPlayer player,
        final Bat bat,
        final LivingEntity target
    ) {
        final Vec3 pursuit = target.getEyePosition().subtract(bat.position());
        if (pursuit.lengthSqr() > 0.01) {
            bat.setDeltaMovement(pursuit.normalize().scale(0.6));
        }
        if (pursuit.lengthSqr() <= 4.0
            && Math.floorMod(bat.getId(), 20) == Math.floorMod(player.tickCount, 20)) {
            target.hurtServer(
                player.level(),
                player.damageSources().indirectMagic(bat, player),
                1.0F
            );
        }
    }
}
