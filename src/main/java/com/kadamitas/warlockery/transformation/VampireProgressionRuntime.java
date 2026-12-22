package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.entity.guard.VillageReputation;
import com.kadamitas.warlockery.item.BloodGobletItem;
import com.kadamitas.warlockery.item.BloodGobletState;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.manual.ManualItem;
import com.kadamitas.warlockery.item.manual.ManualProgress;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

final class VampireProgressionRuntime {
    private static final String BLOOD_REMAINING = VampireVillagerBlood.REMAINING;
    static int remainingHumanBlood(final Player target) {
        return Math.clamp(WarlockeryEntityData.get(target).getIntOr(BLOOD_REMAINING, 500), 0, 500);
    }

    private static final String CREATION_TARGET_DRAINED = VampireVillagerBlood.DRAINED;
    private static final SupernaturalProgression.Path VAMPIRE = SupernaturalProgression.Path.VAMPIRE;

    private VampireProgressionRuntime() {
    }

    static void tick(final ServerPlayer player) {
        tickZombieRespect(player);
        if (SupernaturalState.getForm(player) != SupernaturalForm.VAMPIRE) {
            return;
        }
        final int level = SupernaturalProgression.level(player, VAMPIRE);
        final ManualState manual = observations(player);
        SupernaturalProgression.setCounter(
            player,
            VAMPIRE,
            VampireProgressionRules.Metric.OBSERVATIONS_MANUAL_OWNED,
            manual.owned() ? 1 : 0
        );
        SupernaturalProgression.setCounter(
            player,
            VAMPIRE,
            VampireProgressionRules.Metric.TORN_PAGES_INSERTED,
            manual.pages()
        );
        if (level == 1) {
            SupernaturalProgression.setCounter(
                player,
                VAMPIRE,
                VampireProgressionRules.Metric.BLOOD_STORED,
                SupernaturalProgression.resource(player, VAMPIRE)
            );
        }
        if (SupernaturalAdvancement.advanceVampireIfReady(player).advanced()) {
            return;
        }
        if (level == 3) {
            tickVampireNight(player, manual);
        }
        if (level == 7 && SupernaturalProgression.batSwarmUntil(player) > player.level().getGameTime()) {
            VillageReputation.villageAt(player.level(), player.blockPosition()).ifPresent(village -> {
                // Count the settlement's center chunk, never the chunk occupied by a moving swarm.
                final BlockPos center = village.center();
                final String identity = player.level().dimension().identifier() + ":"
                    + SectionPos.blockToSectionCoord(center.getX()) + ":" + SectionPos.blockToSectionCoord(center.getZ());
                SupernaturalAdvancement.recordUniqueVampire(
                    player, VampireProgressionRules.Metric.DISTINCT_VILLAGES_REACHED_IN_BATSWARM_FORM, identity
                );
            });
        }
        player.removeEffect(MobEffects.POISON);
        player.setAirSupply(player.getMaxAirSupply());
        if (SupernaturalProgression.resource(player, VAMPIRE) == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 3, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1, true, false));
            player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 60, 1, true, false));
        }
    }

    private static void tickVampireNight(final ServerPlayer player, final ManualState manual) {
        if (!manual.owned() || manual.pages() < 3) {
            breakNightStreak(player);
            return;
        }
        trackNight(player, player.level().getOverworldClockTime());
    }

    static void trackNight(final ServerPlayer player, final long clock) {
        final long day = Math.floorDiv(clock, 24_000L);
        final long time = Math.floorMod(clock, 24_000L);
        // Day zero is a real night. Missing markers must not look like completed or started nights.
        final long completed = SupernaturalProgression.value(player, VAMPIRE, "night_completed", -1L);
        if (completed == day) return;
        if (time >= 13_000L && time < 13_100L
            && SupernaturalProgression.value(player, VAMPIRE, "night_started", -1L) != day) {
            if (completed != day - 1L) breakNightStreak(player);
            SupernaturalProgression.setValue(player, VAMPIRE, "night_started", day);
            SupernaturalProgression.setValue(player, VAMPIRE, "night_in_progress", day);
            SupernaturalProgression.setValue(player, VAMPIRE, "night_last_seen", clock);
        }
        final long active = SupernaturalProgression.value(player, VAMPIRE, "night_in_progress", -1L);
        if (active == -1L) return;
        final long elapsed = clock - SupernaturalProgression.value(player, VAMPIRE, "night_last_seen", clock);
        // We sample once per second. A skipped night, a long absence, or a clock rewind breaks it.
        if (active != day || elapsed < 0L || elapsed > 100L) {
            breakNightStreak(player);
        } else if (time >= 23_000L) {
            SupernaturalProgression.setValue(player, VAMPIRE, "night_completed", day);
            SupernaturalProgression.setValue(player, VAMPIRE, "night_in_progress", -1L);
            SupernaturalAdvancement.recordVampire(
                player, VampireProgressionRules.Metric.CONSECUTIVE_FULL_NIGHTS_SURVIVED, 1
            );
        } else {
            SupernaturalProgression.setValue(player, VAMPIRE, "night_last_seen", clock);
        }
    }

    private static void breakNightStreak(final ServerPlayer player) {
        final var nights = VampireProgressionRules.Metric.CONSECUTIVE_FULL_NIGHTS_SURVIVED;
        SupernaturalProgression.setValue(player, VAMPIRE, "night_in_progress", -1L);
        if (SupernaturalProgression.counter(player, VAMPIRE, nights) > 0) {
            SupernaturalProgression.setCounter(player, VAMPIRE, nights, 0);
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.vampire_progression.night_streak_broken");
        }
    }

    private static ManualState observations(final Player player) {
        return IntStream.range(0, player.getInventory().getContainerSize())
            .mapToObj(player.getInventory()::getItem)
            .filter(stack -> stack.getItem() instanceof ManualItem manual
                && ManualProgress.isObservations(manual.profile()))
            .map(stack -> {
                final ManualItem manual = (ManualItem) stack.getItem();
                return new ManualState(
                    true,
                    ManualProgress.insertedTornPages(manual.profile(), stack)
                );
            })
            .max(Comparator.comparingInt(ManualState::pages))
            .orElse(new ManualState(false, 0));
    }

    private static void tickZombieRespect(final ServerPlayer player) {
        if (SupernaturalState.getForm(player) != SupernaturalForm.VAMPIRE
            || SupernaturalProgression.level(player, VAMPIRE) < 10) {
            return;
        }
        player.level().getEntitiesOfClass(
            Zombie.class,
            player.getBoundingBox().inflate(24.0),
            zombie -> zombie.getTarget() == player
        ).forEach(zombie -> zombie.setTarget(null));
    }

    static void drinkBlood(final ServerPlayer player, final LivingEntity target) {
        if (target == player || !target.isAlive()) {
            return;
        }
        if (target instanceof Player targetPlayer
            && SupernaturalState.getForm(targetPlayer) == SupernaturalForm.WEREWOLF) {
            player.hurtServer(player.level(), player.damageSources().magic(), 4.0F);
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.vampire_progression.werewolf_blood");
            return;
        }
        final boolean batSwarmForm = SupernaturalSummons.batSwarmActive(player);
        final int amount;
        final int after;
        if (target instanceof VillageGuardEntity || target instanceof Villager) {
            if (SupernaturalTargeting.isTransfixed(player)) return;
            final boolean paralyzed = BrewMarkerState.isActive(target, BrewMarkerKind.PARALYSIS);
            final float range = paralyzed ? 2.1F : 1.3F;
            if (target.distanceToSqr(player.getX(), target.getY(), player.getZ()) > range * range) return;
            final int sip = batSwarmForm ? 2 : SupernaturalTargeting.lightVampirePieces(player) >= 2 ? 15 : 10;
            if (target instanceof VillageGuardEntity guard) {
                // Even an empty guard takes bite damage and can be seen by witnesses.
                amount = guard.takeBlood(sip, player);
                after = guard.getBlood();
            } else {
                final Villager villager = (Villager) target;
                amount = VampireVillagerBlood.take(villager, player, sip);
                after = VampireVillagerBlood.remaining(villager);
                if (amount > 0 && after == 0 && SupernaturalProgression.level(player, VAMPIRE) >= 9) {
                    VampireVillagerBlood.data(villager).putBoolean(CREATION_TARGET_DRAINED, true);
                }
            }
            if (amount > 0 || target instanceof VillageGuardEntity) {
                bloodEffect(player.level(), target, target.getY(0.8), 0.5, 0.2);
            }
        } else {
            final boolean human = target instanceof Player;
            final int maximum = human ? 500 : 100;
            final int remaining = target instanceof Player other ? remainingHumanBlood(other)
                : WarlockeryEntityData.get(target).getIntOr(BLOOD_REMAINING, maximum);
            if (remaining <= 0) {
                SupernaturalProgressionDisplay.showError(player, "message.warlockery.vampire_progression.target_drained");
                return;
            }
            amount = Math.min(remaining, SupernaturalAbilityRules.bloodSipAmount(human ? 10 : 2, batSwarmForm));
            after = remaining - amount;
            WarlockeryEntityData.get(target).putInt(BLOOD_REMAINING, after);
            if (target.getHealth() > 1.0F) {
                target.hurtServer(player.level(), target.damageSources().playerAttack(player), 1.0F);
            }
            if (SupernaturalProgression.level(player, VAMPIRE) == 9 && after == 0) {
                WarlockeryEntityData.get(target).putBoolean(CREATION_TARGET_DRAINED, true);
            }
        }
        SupernaturalProgression.addResource(player, VAMPIRE, amount);
        if (target instanceof VillageGuardEntity || target instanceof Villager) {
            player.level().getEntitiesOfClass(
                VillageGuardEntity.class, target.getBoundingBox().inflate(16.0, 8.0, 16.0),
                witness -> witness.isAlive() && !BrewMarkerState.isActive(witness, BrewMarkerKind.PARALYSIS)
                    && witness.hasLineOfSight(target)
            ).forEach(witness -> witness.setTarget(player));
        }
        if (amount == 0) {
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.vampire_progression.target_drained");
            return;
        }
        if (target instanceof Villager villager && villager.isAlive()) {
            recordFeeding(player, villager, after);
        }
        if (SupernaturalProgression.level(player, VAMPIRE) == 1) {
            SupernaturalAdvancement.recordVampireValue(
                player,
                VampireProgressionRules.Metric.BLOOD_STORED,
                SupernaturalProgression.resource(player, VAMPIRE)
            );
        }
        final var message = Component.translatable(
            "message.warlockery.vampire_progression.drank_blood",
            amount,
            SupernaturalProgression.resource(player, VAMPIRE),
            SupernaturalProgression.maximumResource(VAMPIRE, SupernaturalProgression.level(player, VAMPIRE))
        ).withStyle(ChatFormatting.DARK_RED);
        if (target instanceof Villager villager) {
            message.append("  ").append(villager.getDisplayName()).append(" " + after + "/" + VampireVillagerBlood.CAPACITY);
        }
        player.sendOverlayMessage(message);
        SupernaturalProgressionDisplay.sync(player);
    }

    private static void bloodEffect(final ServerLevel level, final LivingEntity victim,
                                    final double y, final double width, final double height) {
        level.sendParticles(new DustParticleOptions(0xFF0000, 1.0F),
            victim.getX(), y + height * 0.5, victim.getZ(), 20, width * 0.5, height * 0.25, width * 0.5, 0.0);
        victim.playSound(SoundEvents.GENERIC_DRINK.value(), 0.5F, 0.4F / (victim.getRandom().nextFloat() * 0.4F + 0.8F));
    }

    private static void recordFeeding(final ServerPlayer player, final Villager villager, final int after) {
        final VampireProgressionRules.Metric metric;
        final int level = SupernaturalProgression.level(player, VAMPIRE);
        if (level == 2) {
            metric = VampireProgressionRules.Metric.DISTINCT_VILLAGERS_HALF_DRAINED;
        } else if (level == 8 && VampireVillagerBlood.isCaged(villager)) {
            metric = VampireProgressionRules.Metric.DISTINCT_CAGED_VILLAGERS_HALF_DRAINED;
        } else {
            return;
        }
        if (after >= 250 && after <= 280) {
            SupernaturalAdvancement.recordUniqueVampire(player, metric, villager.getStringUUID());
        } else if (after < 240 && SupernaturalProgression.counter(player, VAMPIRE, metric) > 0) {
            SupernaturalProgression.clearUnique(player, VAMPIRE, metric);
        }
    }

    static boolean createVampire(final ServerPlayer player) {
        final LivingEntity target = SupernaturalTargeting.lookedAt(player, 8.0).orElse(null);
        if (target == null) {
            return false;
        }
        final ItemStack goblet = fullGoblet(player).orElse(null);
        return goblet != null && tryCreateVampire(player, target, goblet);
    }

    static boolean tryCreateVampire(
        final ServerPlayer creator,
        final LivingEntity target,
        final ItemStack goblet
    ) {
        final boolean watch = target instanceof VillageGuardEntity;
        if (!BloodGobletState.isFull(goblet) || !coffinNear(creator.level(), target.blockPosition(), watch)) return false;
        final boolean ownBlood = SupernaturalState.getForm(creator) == SupernaturalForm.VAMPIRE
            && SympatheticBinding.read(goblet).filter(binding -> binding.targets(creator)).isPresent();
        if (!watch && (!ownBlood || SupernaturalProgression.level(creator, VAMPIRE) < 9)) return false;
        if (target instanceof Villager || target instanceof VillageGuardEntity) {
            if (target instanceof VillageGuardEntity guard) {
                // Blood can regenerate and mesmerism can break. Both must still hold at the offering.
                if (!guard.isAlive() || guard.getBlood() != 0
                    || !BrewMarkerState.isActive(guard, BrewMarkerKind.PARALYSIS)
                    || BrewMarkerState.strength(guard, BrewMarkerKind.PARALYSIS) < 5) return false;
            } else if (!(target instanceof Villager villager) || !villager.isAlive()
                || VampireVillagerBlood.remaining(villager) != 0
                || !VampireVillagerBlood.data(villager).getBooleanOr(CREATION_TARGET_DRAINED, false)
                || !SupernaturalTargeting.isMesmerizedBy(target, creator)) {
                return false;
            }
            final EntitySpawnReason reason = target instanceof VillageGuardEntity
                ? EntitySpawnReason.CONVERSION : EntitySpawnReason.MOB_SUMMONED;
            final Entity converted = ModEntities.ALL.get("vampire").get().create(creator.level(), reason);
            if (!(converted instanceof Mob vampire)) {
                return false;
            }
            vampire.setPersistenceRequired();
            if (target instanceof VillageGuardEntity guard) {
                // A turned guard becomes an independent vampire.
                vampire.snapTo(guard.getX(), guard.getY(), guard.getZ(), guard.getYRot(), guard.getXRot());
                vampire.finalizeSpawn(creator.level(), creator.level().getCurrentDifficultyAt(guard.blockPosition()), reason, null);
            } else {
                vampire.setPos(target.position());
                vampire.setYRot(target.getYRot());
                CreatureBehaviorState.bind(vampire, creator.getUUID());
            }
            if (!creator.level().addFreshEntity(vampire)) {
                return false;
            }
            if (target instanceof VillageGuardEntity guard) {
                creator.level().playSound(null, guard.blockPosition(), SoundEvents.ZOMBIE_INFECT, SoundSource.HOSTILE, 1.0F, 1.0F);
                bloodEffect(creator.level(), guard, guard.getY(), guard.getBbWidth(), guard.getBbHeight());
            }
            target.discard();
        } else if (target instanceof Player targetPlayer
            && targetPlayer.isShiftKeyDown()
            && SupernaturalState.getForm(targetPlayer) == SupernaturalForm.NONE
            && WarlockeryEntityData.get(targetPlayer).getBooleanOr(CREATION_TARGET_DRAINED, false)
            && SupernaturalTargeting.isMesmerizedBy(targetPlayer, creator)) {
            SupernaturalAdvancement.beginVampire(targetPlayer);
        } else {
            return false;
        }
        BloodGobletState.setFull(goblet, false);
        if (watch && (!ownBlood || SupernaturalProgression.level(creator, VAMPIRE) != 9)) return true;
        SupernaturalAdvancement.recordVampire(creator, VampireProgressionRules.Metric.CREATION_TARGET_FULLY_DRAINED, 1);
        SupernaturalAdvancement.recordVampire(creator, VampireProgressionRules.Metric.CREATION_TARGET_MESMERIZED, 1);
        SupernaturalAdvancement.recordVampire(creator, VampireProgressionRules.Metric.OWN_BLOOD_GOBLET_OFFERED, 1);
        SupernaturalAdvancement.recordVampire(creator, VampireProgressionRules.Metric.COFFIN_WITHIN_FOUR_BLOCKS, 1);
        SupernaturalAdvancement.recordVampire(creator, VampireProgressionRules.Metric.VAMPIRE_CREATED_NEAR_COFFIN, 1);
        SupernaturalProgressionDisplay.sync(creator);
        return true;
    }

    private static Optional<ItemStack> fullGoblet(final Player player) {
        return IntStream.range(0, player.getInventory().getContainerSize())
            .mapToObj(player.getInventory()::getItem)
            .filter(stack -> stack.getItem() instanceof BloodGobletItem
                && BloodGobletState.isFull(stack)
                && SympatheticBinding.read(stack).filter(binding -> binding.targets(player)).isPresent())
            .findFirst();
    }

    private static boolean coffinNear(final ServerLevel level, final BlockPos center, final boolean guard) {
        return BlockPos.betweenClosedStream(center.offset(-4, guard ? -4 : -2, -4), center.offset(4, guard ? 4 : 3, 4))
            .anyMatch(pos -> level.getBlockState(pos).is(ModBlocks.ALL.get("coffinblock").get()));
    }

    private record ManualState(boolean owned, int pages) {
    }
}
