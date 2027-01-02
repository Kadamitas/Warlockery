package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import com.kadamitas.warlockery.entity.goblin.GoblinVillageHomes;
import com.kadamitas.warlockery.entity.lycan.LycanPackRuntime;
import com.kadamitas.warlockery.entity.vampire.VampireCourtEntity;
import com.kadamitas.warlockery.entity.vampire.VampireCourtRules;
import com.kadamitas.warlockery.entity.vampire.VampireCourtRuntime;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.world.VillageAssaultData.AssaultState;
import com.kadamitas.warlockery.world.VillageAssaultRules.AssaultKind;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import com.kadamitas.warlockery.world.VillageAssaultTargets.SettlementTarget;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class VillageAssaultRuntime {
    public static final String RAIDER_MARKER = "WarlockeryVillageAssaultRaider";
    public static final String ASSAULT_KIND = "WarlockeryVillageAssaultKind";
    public static final String SETTLEMENT_KIND = "WarlockeryVillageAssaultSettlement";
    public static final String ASSAULT_CENTER = "WarlockeryVillageAssaultCenter";
    public static final String ASSAULT_WAVE = "WarlockeryVillageAssaultWave";
    public static final String ASSAULT_LEADER = "WarlockeryVillageAssaultLeader";
    public static final String HOBGOBLIN_VARIANT = "WarlockeryHobgoblinAssaultVariant";
    public static final String SETTLEMENT_GUARD = "WarlockerySettlementGuard";
    public static final String BLOOD_DRAINED_UNTIL = "WarlockeryBloodDrainedUntil";
    public static final long BLOOD_DRAINED_TICKS = 72_000L;
    private static final String ESCAPED_FORM = "WarlockeryAssaultEscapeForm";
    private static final String ESCAPE_EXPIRES = "WarlockeryAssaultEscapeExpires";
    static final String APPROACH_FORM = "WarlockeryAssaultApproachForm";
    static final String APPROACH_REVEAL_POSITION = "WarlockeryAssaultApproachRevealPosition";
    private static final double ASSAULT_SEARCH_RADIUS = 192.0;

    private VillageAssaultRuntime() {
    }

    public static void registerEvents() {
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event) -> handleDamage(event));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> handleDeath(event));
        NeoForge.EVENT_BUS.addListener(
            (PlayerInteractEvent.EntityInteract event) -> handleVillagerInteraction(event)
        );
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> handleEntityJoin(event));
    }

    public static boolean isAssignedVampireObjective(
        final VampireCourtEntity member,
        final LivingEntity target
    ) {
        if (!(target instanceof AbstractVillager villager) || !(member.level() instanceof ServerLevel level)
            || target.level() != level || member.courtState().targetExpiresAt() <= level.getGameTime()
            || !VampireCourtRules.mayAttackAssaultObjective(
                member.creatureKind(), member.courtState().assaultRole(),
                member.getPersistentData().getBooleanOr(ASSAULT_LEADER, false),
                member.courtState().targetId().filter(target.getUUID()::equals).isPresent()
            )) {
            return false;
        }
        return matchingAssault(VillageAssaultData.get(level), member, AssaultKind.VAMPIRE)
            .filter(state -> !state.raidersRetreating())
            .filter(state -> VillageAssaultTargets.freshObjective(level, state, villager))
            .isPresent();
    }

    public static boolean protectsFromPreyDrive(final LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return false;
        }
        return VillageAssaultData.get(level).active().map(state -> {
            final boolean objectiveResident = target instanceof AbstractVillager resident
                && VillageAssaultTargets.freshObjective(level, state, resident);
            final boolean withinObjectiveArea = VillageAssaultTargets.objectiveArea(state).contains(target.position());
            return protectsPreyTarget(
                state, target.getStringUUID(), objectiveResident, withinObjectiveArea
            );
        }).orElse(false);
    }

    static boolean protectsPreyTarget(
        final AssaultState state,
        final String entityId,
        final boolean objectiveResident,
        final boolean withinObjectiveArea
    ) {
        return state.participants().contains(entityId)
            || state.objectiveVictims().contains(entityId)
            || state.raiderIds().contains(entityId)
            || objectiveResident && withinObjectiveArea;
    }

    public static Optional<String> requestAssault(final ServerPlayer player, final AssaultKind kind) {
        final ServerLevel level = player.level();
        if (player.isSpectator()) return Optional.of("Leave spectator mode before starting a settlement assault.");
        if (!WarlockeryConfig.villageAssaults()) return Optional.of("Village assaults are disabled in the server configuration.");
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return Optional.of("Settlement assaults require a difficulty above Peaceful.");
        }
        final VillageAssaultData data = VillageAssaultData.get(level);
        if (data.active().isPresent()) return Optional.of("A settlement assault is already active in this dimension.");
        final Optional<SettlementTarget> target = VillageAssaultTargets.near(level, player.blockPosition());
        if (target.isEmpty()) return Optional.of("Stand in or near an inhabited human village first.");
        final SettlementTarget settlement = target.orElseThrow();
        if (!level.hasChunkAt(settlement.center()) || !level.getWorldBorder().isWithinBounds(settlement.center())) {
            return Optional.of("The settlement center must be loaded and inside the world border.");
        }
        if (!VillageAssaultRules.allowedAt(kind, settlement.kind(), isNight(level), isFullMoon(level, settlement.center()))) {
            return Optional.of(switch (kind) {
                case GOBLIN -> "Goblin raids require an inhabited human village.";
                case VAMPIRE -> "Vampire attacks require night (time 13000 through 23000).";
                case WEREWOLF -> "Werewolf attacks require night (time 13000 through 23000) and a full moon.";
            });
        }
        return data.begin(settlement.center(), kind, settlement.kind(), level.getGameTime())
            ? Optional.empty() : Optional.of("A settlement assault is already active in this dimension.");
    }

    public static void tick(final ServerLevel level) {
        WerewolfVillagerInfectionRuntime.tick(level);
        final long gameTime = level.getGameTime();
        if (gameTime % VillageAssaultRules.CHECK_INTERVAL_TICKS != 0L) {
            return;
        }
        final VillageAssaultData data = VillageAssaultData.get(level);
        if (!WarlockeryConfig.villageAssaults()) {
            data.active().ifPresent(state -> finishAssault(level, data, state, gameTime));
            return;
        }
        if (data.active().isPresent()) {
            tickActive(level, data, data.active().orElseThrow(), gameTime);
            return;
        }
        if (data.nextAttempt() == 0L) {
            data.scheduleNext(gameTime, level.getRandom().nextLong(), WarlockeryConfig.villageAssaultFrequency());
            return;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL || gameTime < data.nextAttempt()) {
            return;
        }
        final Optional<SettlementTarget> target = VillageAssaultTargets.nearRandomPlayer(level);
        data.scheduleNext(gameTime, level.getRandom().nextLong(), WarlockeryConfig.villageAssaultFrequency());
        if (target.isEmpty()) {
            return;
        }
        final SettlementTarget settlement = target.orElseThrow();
        final boolean night = isNight(level);
        final boolean fullMoon = isFullMoon(level, settlement.center());
        if (!VillageAssaultRules.canStart(
            level.getDifficulty(), settlement.kind(), false, gameTime, gameTime, night, fullMoon
        )) {
            return;
        }
        final List<AssaultKind> eligible = VillageAssaultRules.eligibleKinds(settlement.kind(), night, fullMoon);
        final AssaultKind kind = eligible.get(level.getRandom().nextInt(eligible.size()));
        data.begin(settlement.center(), kind, settlement.kind(), gameTime);
    }

    public static void markRaider(
        final Mob raider,
        final BlockPos center,
        final int wave,
        final AssaultKind kind,
        final SettlementKind settlement,
        final boolean hobgoblinVariant,
        final boolean leader
    ) {
        final var marker = raider.getPersistentData();
        marker.putBoolean(RAIDER_MARKER, true);
        marker.putString(ASSAULT_KIND, kind.serializedName());
        marker.putString(SETTLEMENT_KIND, settlement.serializedName());
        marker.putLong(ASSAULT_CENTER, center.asLong());
        marker.putInt(ASSAULT_WAVE, wave);
        marker.putBoolean(ASSAULT_LEADER, leader);
        marker.putBoolean(HOBGOBLIN_VARIANT, hobgoblinVariant);
        // Goblins derive persistence from current raid duty or an actual home.
        if (!(raider instanceof GoblinEntity)) raider.setPersistenceRequired();
        if (raider instanceof ArcaneMob arcane) {
            arcane.setHobgoblinAssaultVariant(hobgoblinVariant);
        }
        if (raider instanceof GoblinEntity exactGoblin && kind == AssaultKind.GOBLIN) {
            exactGoblin.joinVillageAssault(center, wave, leader);
        }
        if (kind == AssaultKind.VAMPIRE && raider instanceof VampireCourtEntity courtMember) {
            if (leader) VampireCourtRuntime.markAssaultLeader(courtMember);
        }
        if (hobgoblinVariant) {
            raider.setCustomName(Component.translatable(kind == AssaultKind.VAMPIRE
                ? "entity.warlockery.vampire.hobgoblin_variant"
                : "entity.warlockery.werewolf.hobgoblin_variant"));
            raider.setCustomNameVisible(true);
        }
    }

    public static boolean isAssaultRaider(final Entity entity) {
        return entity.getPersistentData().getBooleanOr(RAIDER_MARKER, false);
    }

    public static boolean isHobgoblinVariant(final Entity entity) {
        return entity instanceof ArcaneMob arcane
            ? arcane.isHobgoblinAssaultVariant()
            : entity.getPersistentData().getBooleanOr(HOBGOBLIN_VARIANT, false);
    }

    public static void markSettlementGuard(final Mob guard, final SettlementKind settlement) {
        guard.addTag(SettlementFortificationRuntime.GUARD_TAG);
        guard.addTag(settlement == SettlementKind.HUMAN
            ? SettlementFortificationRuntime.HUMAN_GUARD_TAG
            : SettlementFortificationRuntime.HOBGOBLIN_GUARD_TAG);
        guard.setPersistenceRequired();
    }

    public static boolean isSilverGuard(final Entity entity) {
        if (entity == null) {
            return false;
        }
        if (VillageGuardRuntime.isSettlementGuard(entity)) {
            return true;
        }
        return entity instanceof ArcaneCreature creature && guardKindQualifies(creature.creatureKind());
    }

    public static boolean guardKindQualifies(final ArcaneCreature.CreatureKind kind) {
        return kind == ArcaneCreature.CreatureKind.FORGEWARDEN
            || kind == ArcaneCreature.CreatureKind.STONEBROKER;
    }

    public static boolean isBloodDrained(final AbstractVillager villager, final long gameTime) {
        return VillageAssaultRules.tradeLocked(gameTime, bloodDrainedUntil(villager));
    }

    public static long bloodDrainedUntil(final AbstractVillager villager) {
        return villager.getPersistentData().getLongOr(BLOOD_DRAINED_UNTIL, 0L);
    }

    public static boolean clearExpiredTradeLock(final AbstractVillager villager, final long gameTime) {
        final long expires = bloodDrainedUntil(villager);
        if (expires == 0L || VillageAssaultRules.tradeLocked(gameTime, expires)) {
            return false;
        }
        villager.getPersistentData().remove(BLOOD_DRAINED_UNTIL);
        return true;
    }

    static int spawnWave(
        final ServerLevel level,
        final BlockPos center,
        final int wave,
        final AssaultKind kind,
        final SettlementKind settlement,
        final int radius
    ) {
        return new VillageAssaultWave(level, center, wave, kind, settlement).spawn(radius);
    }

    static int spawnCompactWave(
        final ServerLevel level,
        final BlockPos center,
        final int wave,
        final AssaultKind kind,
        final SettlementKind settlement
    ) {
        return new VillageAssaultWave(level, center, wave, kind, settlement).spawnCompact();
    }

    static Mob spawnApproachMember(
        final ServerLevel level,
        final BlockPos position,
        final BlockPos center,
        final int wave,
        final AssaultKind kind,
        final SettlementKind settlement,
        final boolean leader
    ) {
        return new VillageAssaultWave(level, center, wave, kind, settlement).spawnApproachMember(position, leader);
    }

    static Mob spawnRaidMember(
        final ServerLevel level,
        final BlockPos position,
        final BlockPos center,
        final int wave,
        final AssaultKind kind,
        final SettlementKind settlement,
        final boolean leader
    ) {
        return new VillageAssaultWave(level, center, wave, kind, settlement).spawnRaidMember(position, leader);
    }

    static Optional<? extends Mob> transformForEscape(
        final ServerLevel level,
        final Mob raider,
        final boolean forced
    ) {
        final AssaultKind kind = assaultKind(raider).orElse(AssaultKind.GOBLIN);
        final boolean alreadyEscaped = raider.getPersistentData().getBooleanOr(ESCAPED_FORM, false);
        if (kind == AssaultKind.GOBLIN || alreadyEscaped || !forced && !VillageAssaultRules.shouldEscape(
            kind, raider.getHealth(), raider.getMaxHealth(), false
        )) {
            return Optional.empty();
        }
        final Mob escaped = VillageAssaultWave.spawnAnimalForm(
            level, raider.blockPosition(), kind, EntitySpawnReason.CONVERSION
        );
        if (escaped == null) {
            return Optional.empty();
        }
        escaped.snapTo(raider.getX(), raider.getY(), raider.getZ(), raider.getYRot(), raider.getXRot());
        copyRaidMarker(raider, escaped);
        escaped.getPersistentData().putBoolean(ESCAPED_FORM, true);
        escaped.getPersistentData().putLong(
            ESCAPE_EXPIRES,
            level.getGameTime() + VillageAssaultRules.ESCAPE_LIFETIME_TICKS
        );
        escaped.setPersistenceRequired();
        final Vec3 away = escapeDirection(raider);
        escaped.setDeltaMovement(away.x, kind == AssaultKind.VAMPIRE ? 0.45 : 0.15, away.z);
        if (isHobgoblinVariant(raider)) {
            escaped.setCustomName(raider.getCustomName());
            escaped.setCustomNameVisible(true);
            escaped.setGlowingTag(true);
        }
        replaceRaidMember(level, raider, escaped);
        raider.discard();
        return Optional.of(escaped);
    }

    public static void beginMemberRetreat(final ServerLevel level, final Mob raider) {
        if (isAssaultRaider(raider) && transformForEscape(level, raider, true).isEmpty()) {
            navigateAway(raider);
        }
    }

    static Optional<Mob> transformApproachForm(
        final ServerLevel level,
        final Mob approach,
        final AssaultState state,
        final boolean forced
    ) {
        if (!approach.getPersistentData().getBooleanOr(APPROACH_FORM, false)
            || !isAssaultRaider(approach)) {
            return Optional.empty();
        }
        final int revealRadius = 1;
        final BlockPos revealPosition = approach.blockPosition();
        final long revealX = revealPosition.getX() - state.center().getX();
        final long revealZ = revealPosition.getZ() - state.center().getZ();
        final long revealDistance = revealX * revealX + revealZ * revealZ;
        if (!forced && revealDistance > (double) revealRadius * revealRadius) {
            return Optional.empty();
        }
        final AssaultKind kind = assaultKind(approach).orElse(AssaultKind.GOBLIN);
        if (kind == AssaultKind.GOBLIN) {
            return Optional.empty();
        }
        final boolean leader = approach.getPersistentData().getBooleanOr(ASSAULT_LEADER, false);
        final Mob revealed = VillageAssaultWave.spawnRaider(level, approach.blockPosition(), kind, leader);
        if (revealed == null) {
            return Optional.empty();
        }
        revealed.snapTo(
            approach.getX(), approach.getY(), approach.getZ(), approach.getYRot(), approach.getXRot()
        );
        final int wave = Math.clamp(
            approach.getPersistentData().getIntOr(ASSAULT_WAVE, 1),
            1,
            VillageAssaultRules.WAVE_COUNT
        );
        markRaider(
            revealed,
            state.center(),
            wave,
            kind,
            state.settlement(),
            isHobgoblinVariant(approach),
            leader
        );
        revealed.getPersistentData().putLong(APPROACH_REVEAL_POSITION, approach.blockPosition().asLong());
        VillageAssaultPowers.apply(revealed, kind, wave);
        replaceRaidMember(level, approach, revealed);
        approach.discard();
        if (kind == AssaultKind.VAMPIRE) {
            reconcileVampireCourt(level, state.center(), wave);
        }
        if (approach instanceof Wolf) {
            closeApproachGatesIfUnused(level, state, approach);
        }
        return Optional.of(revealed);
    }

    static FeedResult feedOnVillager(
        final ServerLevel level,
        final Mob vampire,
        final AbstractVillager victim,
        final float proposedDamage
    ) {
        if (!(vampire instanceof VampireCourtEntity court)
            || !isAssignedVampireObjective(court, victim)
                && !assignVampireObjective(level, court, victim)) {
            return new FeedResult(0.0F, false, bloodDrainedUntil(victim), false);
        }
        return feedOnAssignedVillager(level, court, victim, proposedDamage);
    }

    private static FeedResult feedOnAssignedVillager(
        final ServerLevel level,
        final VampireCourtEntity vampire,
        final AbstractVillager victim,
        final float proposedDamage
    ) {
        if (!isAssignedVampireObjective(vampire, victim)) {
            return new FeedResult(0.0F, false, bloodDrainedUntil(victim), false);
        }
        final float damage = VillageAssaultRules.nonlethalFeedingDamage(victim.getHealth(), proposedDamage);
        if (damage <= 0.0F) {
            return new FeedResult(0.0F, false, bloodDrainedUntil(victim), false);
        }
        final VillageAssaultData data = VillageAssaultData.get(level);
        final Optional<AssaultState> active = matchingAssault(data, vampire, AssaultKind.VAMPIRE)
            .filter(state -> !state.raidersRetreating());
        if (active.isEmpty() || !VillageAssaultTargets.eligibleObjectiveResident(active.orElseThrow(), victim)) {
            return new FeedResult(0.0F, false, bloodDrainedUntil(victim), false);
        }
        final AssaultState before = active.orElseThrow();
        final AssaultState recorded = before.recordObjectiveVictim(victim.getStringUUID());
        if (recorded == before) {
            return new FeedResult(damage, false, bloodDrainedUntil(victim), before.raidersRetreating());
        }
        final long expires = level.getGameTime() + BLOOD_DRAINED_TICKS;
        victim.getPersistentData().putLong(BLOOD_DRAINED_UNTIL, expires);
        victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600, 1));
        victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 600, 0));
        vampire.heal(6.0F);
        VampireCourtRuntime.afterAssaultFeed(vampire, level.getGameTime());
        final AssaultState updated = recorded.objectiveSatisfied()
            ? recorded.beginRaiderRetreat(level.getGameTime())
            : recorded;
        data.update(updated);
        return new FeedResult(damage, true, expires, updated.raidersRetreating());
    }

    static boolean infectVillagerFromRaider(
        final ServerLevel level,
        final Mob werewolf,
        final AbstractVillager victim
    ) {
        if (!VillageAssaultRules.canInfectVillager(
            AssaultKind.WEREWOLF,
            victim.getType() == EntityTypes.VILLAGER,
            false
        ) || !(victim instanceof Villager human)
            || matchingAssault(VillageAssaultData.get(level), werewolf, AssaultKind.WEREWOLF)
                .filter(state -> VillageAssaultTargets.eligibleObjectiveResident(state, human)).isEmpty()) {
            return false;
        }
        final var coat = raiderCoat(werewolf).flatMap(Holder::unwrapKey);
        if (coat.isEmpty() || !WerewolfVillagerInfectionRuntime.markInfected(human, coat.orElseThrow())) {
            return false;
        }
        return recordWerewolfObjective(level, werewolf, victim);
    }

    static boolean recordWerewolfObjective(
        final ServerLevel level,
        final Mob werewolf,
        final AbstractVillager victim
    ) {
        final VillageAssaultData data = VillageAssaultData.get(level);
        final Optional<AssaultState> active = matchingAssault(data, werewolf, AssaultKind.WEREWOLF);
        if (active.isEmpty() || !VillageAssaultTargets.eligibleObjectiveResident(active.orElseThrow(), victim)) {
            return false;
        }
        final AssaultState before = active.orElseThrow();
        final AssaultState recorded = before.recordObjectiveVictim(victim.getStringUUID());
        if (recorded == before) {
            return false;
        }
        data.update(recorded.objectiveSatisfied()
            ? recorded.beginRaiderRetreat(level.getGameTime())
            : recorded);
        return true;
    }

    /** Resolve a capture only from an actual kill, never from the periodic missing-residents check. */
    public static void onGoblinKill(final ServerLevel level, final GoblinEntity attacker, final LivingEntity victim) {
        if (victim.getType() != EntityTypes.VILLAGER || !WarlockeryConfig.villageAssaults()
            || level.getDifficulty() == Difficulty.PEACEFUL) return;
        final VillageAssaultData data = VillageAssaultData.get(level);
        final var active = matchingAssault(data, attacker, AssaultKind.GOBLIN);
        if (active.isEmpty()) return;
        final AssaultState state = active.get();
        final long now = level.getGameTime();
        if (state.settlement() != SettlementKind.HUMAN || !state.awaitingClear()
            || state.wave() != attacker.assaultWave() || now >= state.expiresAt()
            || !state.raiderIds().contains(attacker.getStringUUID()) || !level.isLoaded(state.center())
            || !VillageAssaultTargets.objectiveArea(state).intersects(victim.getBoundingBox())
            || VillageAssaultTargets.settlementPresent(level, state)) return;

        final List<GoblinEntity> settlers = activeRaiders(level, state.center()).stream()
            .filter(GoblinEntity.class::isInstance).map(GoblinEntity.class::cast)
            .filter(goblin -> goblin.assaultWave() == state.wave() && !goblin.isBaby()
                && goblin.assaultCenter().filter(state.center()::equals).isPresent()
                && state.raiderIds().contains(goblin.getStringUUID())
                && VillageAssaultTargets.objectiveArea(state).intersects(goblin.getBoundingBox()))
            .toList();
        if (!settlers.contains(attacker)) return;
        finishAssault(level, data, state, now);
        GoblinVillageHomes.settle(level, state.center(), victim.blockPosition(), settlers);
    }

    static void completeDefense(
        final ServerLevel level,
        final VillageAssaultData data,
        final AssaultState state,
        final long gameTime
    ) {
        applyDefenseReward(level, state);
        finishAssault(level, data, state, gameTime);
    }

    private static void finishAssault(
        final ServerLevel level,
        final VillageAssaultData data,
        final AssaultState state,
        final long gameTime
    ) {
        clearRaidMarkers(level, state.center());
        data.finish(gameTime, level.getRandom().nextLong(), WarlockeryConfig.villageAssaultFrequency());
    }

    static void applyDefenseReward(final ServerLevel level, final AssaultState state) {
        VillageAssaultDefense.rewardDefenders(level, state);
    }

    private static void tickActive(
        final ServerLevel level,
        final VillageAssaultData data,
        final AssaultState state,
        final long gameTime
    ) {
        if (level.getDifficulty() == Difficulty.PEACEFUL
            || gameTime >= state.expiresAt()
            || !VillageAssaultTargets.settlementPresent(level, state)) {
            finishAssault(level, data, state, gameTime);
            return;
        }
        final List<Entity> raiders = activeRaiders(level, state.center());
        final AssaultState reconciled = data.active().orElse(state).addRaiders(
            raiders.stream().map(Entity::getStringUUID).collect(Collectors.toSet())
        );
        if (reconciled != data.active().orElse(state)) {
            data.update(reconciled);
        }
        for (final Entity entity : raiders) {
            tickRaider(level, reconciled, entity, gameTime);
        }
        // A raider may have just changed form. Check the current wolves after all transitions.
        SettlementFortificationRuntime.setGatesOpen(
            level, reconciled.center(), hasWolfPassage(level, reconciled.center(), null)
        );
        final AssaultState current = data.active().orElse(state);
        if (current.raidersRetreating()) {
            if (current.raiderIds().isEmpty() || gameTime >= current.nextWaveTime()) {
                finishAssault(level, data, current, gameTime);
            }
            return;
        }
        if (current.awaitingClear()) {
            if (current.raiderIds().isEmpty()) {
                if (current.wave() >= VillageAssaultRules.WAVE_COUNT) {
                    completeDefense(level, data, current, gameTime);
                } else {
                    data.update(current.waveCleared(gameTime));
                }
            }
            return;
        }
        if (gameTime < current.nextWaveTime()) {
            return;
        }
        if (current.wave() >= VillageAssaultRules.WAVE_COUNT) {
            completeDefense(level, data, current, gameTime);
            return;
        }
        final int wave = current.wave() + 1;
        final int spawnRadius = Math.max(
            VillageAssaultRules.SPAWN_RADIUS,
            SettlementFortificationRuntime.approachRadius(
                level,
                current.center(),
                current.settlement()
            ) + 8
        );
        final int spawned = spawnWave(
            level,
            current.center(),
            wave,
            current.kind(),
            current.settlement(),
            spawnRadius
        );
        final AssaultState postSpawn = data.active().orElse(current);
        data.update(spawned == 0 ? postSpawn.retryAt(gameTime) : postSpawn.waveSpawned(wave));
    }

    private static void tickRaider(
        final ServerLevel level,
        final AssaultState state,
        final Entity entity,
        final long gameTime
    ) {
        if (entity.getPersistentData().getBooleanOr(APPROACH_FORM, false)) {
            if (entity instanceof Mob approach) {
                if (state.raidersRetreating()) {
                    approach.getPersistentData().remove(APPROACH_FORM);
                    approach.getPersistentData().putBoolean(ESCAPED_FORM, true);
                    approach.getPersistentData().putLong(
                        ESCAPE_EXPIRES,
                        gameTime + VillageAssaultRules.ESCAPE_LIFETIME_TICKS
                    );
                    approach.setPersistenceRequired();
                    tickEscapeForm(level, state, approach);
                } else {
                    tickApproachForm(level, state, approach);
                }
            }
            return;
        }
        if (entity.getPersistentData().getBooleanOr(ESCAPED_FORM, false)) {
            if (gameTime >= entity.getPersistentData().getLongOr(ESCAPE_EXPIRES, 0L)) {
                removeRaidMember(level, entity);
                entity.discard();
            } else if (entity instanceof Mob escaped) {
                tickEscapeForm(level, state, escaped);
            }
            return;
        }
        if (!(entity instanceof Mob raider)) {
            return;
        }
        if (state.raidersRetreating()) {
            if (transformForEscape(level, raider, true).isEmpty()) {
                navigateAway(raider);
            }
            return;
        }
        if (transformForEscape(level, raider, false).isPresent()) {
            return;
        }
        coordinate(raider, level, state);
        VillageAssaultPowers.apply(raider, state.kind(), Math.max(1, state.wave()));
    }

    static void tickApproachForm(
        final ServerLevel level,
        final AssaultState state,
        final Mob approach
    ) {
        if (transformApproachForm(level, approach, state, false).isPresent()) {
            return;
        }
        final double flightY = SettlementFortificationRuntime.registeredLayout(level, state.center())
            .map(layout -> layout.deckY() + 3.0)
            .orElse(state.center().getY() + 5.0);
        final Vec3 flightTarget = new Vec3(
            state.center().getX() + 0.5,
            flightY,
            state.center().getZ() + 0.5
        );
        if (approach instanceof Bat bat) {
            bat.setResting(false);
            final Vec3 stagedTarget = bat.getY() < flightY - 0.25
                ? new Vec3(bat.getX(), flightY, bat.getZ())
                : flightTarget;
            final Vec3 direction = stagedTarget.subtract(bat.position());
            if (direction.lengthSqr() > 1.0E-4) {
                bat.setDeltaMovement(direction.scale(Math.min(0.42 / direction.length(), 1.0)));
            }
            return;
        }
        SettlementFortificationRuntime.setGatesOpen(level, state.center(), true);
        final BlockPos groundTarget = SettlementFortificationRuntime.nearestGate(
            level,
            state.center(),
            approach.blockPosition()
        ).filter(gate -> horizontalDistanceSqr(approach, gate) > 6.25)
            .orElse(state.center());
        approach.getNavigation().moveTo(
            groundTarget.getX() + 0.5,
            groundTarget.getY(),
            groundTarget.getZ() + 0.5,
            1.25
        );
        final Vec3 groundDirection = Vec3.atBottomCenterOf(groundTarget)
            .subtract(approach.position())
            .multiply(1.0, 0.0, 1.0);
        if (groundDirection.lengthSqr() > 1.0E-4) {
            final Vec3 steering = groundDirection.normalize().scale(0.16);
            approach.setDeltaMovement(steering.x, approach.getDeltaMovement().y, steering.z);
        }
    }

    private static void tickEscapeForm(
        final ServerLevel level,
        final AssaultState state,
        final Mob escaped
    ) {
        if (escaped instanceof Bat bat) {
            bat.setResting(false);
            final Vec3 away = escapeDirection(bat);
            bat.setDeltaMovement(away.x, 0.35, away.z);
            return;
        }
        SettlementFortificationRuntime.setGatesOpen(level, state.center(), true);
        final Optional<BlockPos> gate = SettlementFortificationRuntime.nearestGate(
            level,
            state.center(),
            escaped.blockPosition()
        );
        final BlockPos destination = gate
            .filter(position -> horizontalDistanceSqr(escaped, position) > 6.25)
            .orElseGet(() -> outsideEscapePoint(level, state, escaped));
        escaped.getNavigation().moveTo(
            destination.getX() + 0.5,
            destination.getY(),
            destination.getZ() + 0.5,
            1.35
        );
    }

    private static BlockPos outsideEscapePoint(
        final ServerLevel level,
        final AssaultState state,
        final Entity escaped
    ) {
        final int radius = SettlementFortificationRuntime.approachRadius(
            level,
            state.center(),
            state.settlement()
        ) + 10;
        final Vec3 away = escapeDirection(escaped).normalize();
        final BlockPos outside = state.center().offset(
            (int) Math.round(away.x * radius), 0, (int) Math.round(away.z * radius)
        );
        return level.hasChunkAt(outside) ? VillageAssaultWave.surface(level, outside) : escaped.blockPosition();
    }

    private static void coordinate(
        final Mob raider,
        final ServerLevel level,
        final AssaultState state
    ) {
        if (state.kind() == AssaultKind.VAMPIRE && raider instanceof VampireCourtEntity courtMember) {
            reconcileVampireCourt(level, state.center(), state.wave());
            if (courtMember.courtState().intent() == VampireCourtRules.Intent.SEEK_SHELTER) {
                return;
            }
            if (!mayUseVampireObjective(
                raider.getPersistentData().getBooleanOr(ASSAULT_LEADER, false),
                courtMember.creatureKind() == ArcaneCreature.CreatureKind.VAMPIRE
            )) {
                if (raider.getTarget() instanceof AbstractVillager) raider.setTarget(null);
                return;
            }
        }
        final Optional<AbstractVillager> victim = selectObjectiveResident(level, raider, state);
        if (state.kind() == AssaultKind.WEREWOLF
            && raider instanceof WerewolfEntity werewolf
            && LycanPackRuntime.exactWerewolf(werewolf)) {
            LycanPackRuntime.coordinateAssaultPressure(
                level, werewolf,
                victim.filter(Villager.class::isInstance).map(Villager.class::cast).orElse(null),
                state.center()
            );
            return;
        }
        if (victim.isPresent()) {
            final AbstractVillager assigned = victim.orElseThrow();
            assignVampireObjective(level, raider, assigned);
            return;
        }
        if (raider.getTarget() instanceof AbstractVillager) {
            raider.setTarget(null);
        }
        if (raider.distanceToSqr(Vec3.atCenterOf(state.center())) > 16.0) {
            raider.getNavigation().moveTo(
                state.center().getX() + 0.5,
                state.center().getY(),
                state.center().getZ() + 0.5,
                1.05
            );
        }
    }

    public static boolean assignVampireObjective(
        final ServerLevel level,
        final Mob raider,
        final AbstractVillager objective
    ) {
        final Optional<AssaultState> active = matchingAssault(
            VillageAssaultData.get(level), raider, AssaultKind.VAMPIRE
        );
        if (!(raider instanceof VampireCourtEntity courtMember)
            || active.isEmpty() || !VillageAssaultTargets.eligibleObjectiveResident(active.orElseThrow(), objective)
            || !mayUseVampireObjective(
                raider.getPersistentData().getBooleanOr(ASSAULT_LEADER, false),
                courtMember.creatureKind() == ArcaneCreature.CreatureKind.VAMPIRE
            )) {
            return false;
        }
        VampireCourtRuntime.acceptAssaultObjective(courtMember, objective, level.getGameTime());
        return true;
    }

    static Optional<AbstractVillager> selectObjectiveResident(
        final ServerLevel level,
        final Mob raider,
        final AssaultState state
    ) {
        if (state.kind() == AssaultKind.VAMPIRE && isAssaultRaider(raider) && !mayUseVampireObjective(
            raider.getPersistentData().getBooleanOr(ASSAULT_LEADER, false),
            raider instanceof VampireCourtEntity court
                && court.creatureKind() == ArcaneCreature.CreatureKind.VAMPIRE
        )) {
            return Optional.empty();
        }
        return VillageAssaultTargets.nearestObjective(level, state, raider);
    }

    public static void handleDamage(final LivingDamageEvent.Pre event) {
        if (event.getNewDamage() <= 0.0F) {
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            VillageAssaultDefense.recordContribution(player, event.getEntity());
        }
        if (!(event.getSource().getEntity() instanceof Mob raider)
            || !isAssaultRaider(raider)) {
            return;
        }
        if (raider.level() instanceof ServerLevel assaultLevel
            && VillageAssaultData.get(assaultLevel).active()
                .filter(state -> state.center().asLong() == raider.getPersistentData().getLongOr(
                    ASSAULT_CENTER,
                    Long.MIN_VALUE
                ))
                .filter(AssaultState::raidersRetreating)
                .isPresent()) {
            event.setNewDamage(0.0F);
            return;
        }
        VillageAssaultPowers.applyAttack(event, raider, assaultKind(raider).orElse(AssaultKind.GOBLIN));
        if (!(event.getEntity() instanceof AbstractVillager victim)
            || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        final AssaultKind kind = assaultKind(raider).orElse(AssaultKind.GOBLIN);
        if (kind == AssaultKind.VAMPIRE) {
            event.setNewDamage(raider instanceof VampireCourtEntity court
                ? feedOnAssignedVillager(level, court, victim, event.getNewDamage()).damage()
                : 0.0F);
        } else if (kind == AssaultKind.WEREWOLF
            && victim.getType() == EntityTypes.VILLAGER
            && level.getRandom().nextInt(8) == 0) {
            infectVillagerFromRaider(level, raider, victim);
        }
    }

    public static void handleDeath(final LivingDeathEvent event) {
        if (isAssaultRaider(event.getEntity())
            && event.getEntity().level() instanceof ServerLevel assaultLevel) {
            removeRaidMember(assaultLevel, event.getEntity());
            if (event.getEntity() instanceof Wolf
                && event.getEntity().getPersistentData().getBooleanOr(APPROACH_FORM, false)) {
                VillageAssaultData.get(assaultLevel).active()
                    .filter(state -> state.center().asLong() == event.getEntity().getPersistentData().getLongOr(
                        ASSAULT_CENTER,
                        Long.MIN_VALUE
                    ))
                    .ifPresent(state -> closeApproachGatesIfUnused(assaultLevel, state, event.getEntity()));
            }
        }
        if (!(event.getEntity() instanceof AbstractVillager victim)
            || !(event.getSource().getEntity() instanceof Mob raider)
            || assaultKind(raider).orElse(AssaultKind.GOBLIN) != AssaultKind.WEREWOLF
            || !(victim.level() instanceof ServerLevel level)) {
            return;
        }
        recordWerewolfObjective(level, raider, victim);
    }

    static boolean handleVillagerInteraction(final PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof AbstractVillager villager)
            || !(event.getEntity() instanceof ServerPlayer player)) {
            return false;
        }
        final long gameTime = player.level().getGameTime();
        if (!shouldDenyVillagerInteraction(villager, gameTime)) {
            clearExpiredTradeLock(villager, gameTime);
            return false;
        }
        player.sendOverlayMessage(Component.translatable("message.warlockery.villager.blood_drained")
            .withStyle(ChatFormatting.DARK_RED));
        event.setCancellationResult(InteractionResult.FAIL);
        return true;
    }

    static boolean shouldDenyVillagerInteraction(final AbstractVillager villager, final long gameTime) {
        return isBloodDrained(villager, gameTime);
    }

    private static boolean handleEntityJoin(final EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isAssaultRaider(event.getEntity())) {
            return false;
        }
        final Entity entity = event.getEntity();
        final long center = entity.getPersistentData().getLongOr(ASSAULT_CENTER, Long.MIN_VALUE);
        final VillageAssaultData data = VillageAssaultData.get(level);
        final Optional<AssaultState> active = data.active()
            .filter(state -> state.center().asLong() == center);
        if (active.isPresent()) {
            final AssaultState reconciled = active.orElseThrow().addRaiders(Set.of(entity.getStringUUID()));
            if (reconciled != active.orElseThrow()) {
                data.update(reconciled);
            }
            return false;
        }
        if (entity.getPersistentData().getBooleanOr(APPROACH_FORM, false)
            || entity.getPersistentData().getBooleanOr(ESCAPED_FORM, false)) {
            return true;
        }
        clearRaidMarker(entity);
        return false;
    }

    private static Optional<AssaultState> matchingAssault(
        final VillageAssaultData data,
        final Mob raider,
        final AssaultKind expectedKind
    ) {
        return data.active()
            .filter(state -> state.kind() == expectedKind)
            .filter(state -> isAssaultRaider(raider))
            .filter(state -> assaultKind(raider).filter(expectedKind::equals).isPresent())
            .filter(state -> raider.getPersistentData().getLongOr(ASSAULT_CENTER, Long.MIN_VALUE)
                == state.center().asLong());
    }

    static String vampireRaiderId(final boolean leader) {
        return leader ? "vampire" : "blood_thrall";
    }

    static boolean mayUseVampireObjective(final boolean leaderMarker, final boolean fullVampire) {
        return leaderMarker && fullVampire;
    }

    private static void reconcileVampireCourt(
        final ServerLevel level,
        final BlockPos center,
        final int wave
    ) {
        final long packedCenter = center.asLong();
        final List<VampireCourtEntity> members = BoundedEntityQuery.collect(
            level, VampireCourtEntity.class, assaultArea(center),
            member -> activeRaiderAt(member, packedCenter)
                && member.getPersistentData().getIntOr(ASSAULT_WAVE, -1) == wave,
            VampireCourtRules.MAX_COURT_MEMBERS
        );
        final Optional<VampireCourtEntity> leader = members.stream()
            .filter(member -> member.creatureKind() == ArcaneCreature.CreatureKind.VAMPIRE)
            .filter(member -> member.getPersistentData().getBooleanOr(ASSAULT_LEADER, false))
            .findFirst();
        if (leader.isEmpty()) return;
        VampireCourtRuntime.markAssaultLeader(leader.orElseThrow());
        members.stream()
            .filter(member -> member.creatureKind() == ArcaneCreature.CreatureKind.BLOOD_THRALL)
            .forEach(member -> VampireCourtRuntime.bindAssaultMember(member, leader.orElseThrow()));
    }

    private static Optional<AssaultKind> assaultKind(final Entity entity) {
        return entity.getPersistentData().getString(ASSAULT_KIND)
            .map(AssaultKind::fromSerializedName);
    }

    private static AABB assaultArea(final BlockPos center) {
        return new AABB(center).inflate(ASSAULT_SEARCH_RADIUS, 80.0, ASSAULT_SEARCH_RADIUS);
    }

    private static boolean activeRaiderAt(final Entity entity, final long center) {
        return entity.isAlive() && isAssaultRaider(entity)
            && entity.getPersistentData().getLongOr(ASSAULT_CENTER, Long.MIN_VALUE) == center;
    }

    private static List<Entity> activeRaiders(final ServerLevel level, final BlockPos center) {
        final long packedCenter = center.asLong();
        return level.getEntities((Entity) null, assaultArea(center), entity -> activeRaiderAt(entity, packedCenter));
    }

    private static Optional<Holder<WolfVariant>> raiderCoat(final Entity entity) {
        return entity instanceof WerewolfEntity raider
            ? Optional.of(raider.wolfVariant())
            : Optional.ofNullable(entity.get(DataComponents.WOLF_VARIANT));
    }

    private static void replaceRaidMember(
        final ServerLevel level,
        final Entity previous,
        final Entity replacement
    ) {
        if (replacement instanceof WerewolfEntity raider) {
            raiderCoat(previous).ifPresent(raider::setWolfVariant);
        } else if (replacement instanceof Wolf wolf) {
            raiderCoat(previous).ifPresent(coat -> wolf.setComponent(DataComponents.WOLF_VARIANT, coat));
        }
        final VillageAssaultData data = VillageAssaultData.get(level);
        data.active()
            .filter(state -> state.center().asLong() == previous.getPersistentData().getLongOr(
                ASSAULT_CENTER,
                Long.MIN_VALUE
            ))
            .map(state -> state.replaceRaider(previous.getStringUUID(), replacement.getStringUUID()))
            .filter(updated -> data.active().orElseThrow() != updated)
            .ifPresent(data::update);
    }

    private static void removeRaidMember(final ServerLevel level, final Entity member) {
        final VillageAssaultData data = VillageAssaultData.get(level);
        data.active()
            .filter(state -> state.center().asLong() == member.getPersistentData().getLongOr(
                ASSAULT_CENTER,
                Long.MIN_VALUE
            ))
            .map(state -> state.removeRaider(member.getStringUUID()))
            .filter(updated -> data.active().orElseThrow() != updated)
            .ifPresent(data::update);
    }

    private static void clearRaidMarkers(final ServerLevel level, final BlockPos center) {
        SettlementFortificationRuntime.setGatesOpen(level, center, false);
        activeRaiders(level, center).forEach(entity -> {
            if (entity.getPersistentData().getBooleanOr(ESCAPED_FORM, false)
                || entity.getPersistentData().getBooleanOr(APPROACH_FORM, false)) {
                entity.discard();
                return;
            }
            clearRaidMarker(entity);
        });
    }

    private static void clearRaidMarker(final Entity entity) {
        entity.getPersistentData().remove(RAIDER_MARKER);
        entity.getPersistentData().remove(ASSAULT_KIND);
        entity.getPersistentData().remove(SETTLEMENT_KIND);
        entity.getPersistentData().remove(ASSAULT_CENTER);
        entity.getPersistentData().remove(ASSAULT_WAVE);
        entity.getPersistentData().remove(ASSAULT_LEADER);
        entity.getPersistentData().remove(HOBGOBLIN_VARIANT);
        if (entity instanceof ArcaneMob arcane) {
            arcane.setHobgoblinAssaultVariant(false);
        }
        // Releases target, combat role, enclave claims, and the derived persistence reason so a
        // timed-out or unloaded survivor can never stay permanently persistent.
        if (entity instanceof GoblinEntity exactGoblin) {
            exactGoblin.leaveVillageAssault();
        }
    }

    private static void closeApproachGatesIfUnused(
        final ServerLevel level,
        final AssaultState state,
        final Entity excluded
    ) {
        if (!hasWolfPassage(level, state.center(), excluded)) {
            SettlementFortificationRuntime.setGatesOpen(level, state.center(), false);
        }
    }

    private static boolean hasWolfPassage(final ServerLevel level, final BlockPos center, final Entity excluded) {
        final long packedCenter = center.asLong();
        return BoundedEntityQuery.any(level, Wolf.class, assaultArea(center), wolf ->
            wolf != excluded && activeRaiderAt(wolf, packedCenter)
                && (wolf.getPersistentData().getBooleanOr(APPROACH_FORM, false)
                    || wolf.getPersistentData().getBooleanOr(ESCAPED_FORM, false)));
    }

    private static double horizontalDistanceSqr(final Entity entity, final BlockPos position) {
        final double x = entity.getX() - (position.getX() + 0.5);
        final double z = entity.getZ() - (position.getZ() + 0.5);
        return x * x + z * z;
    }

    private static void copyRaidMarker(final Entity source, final Entity destination) {
        destination.getPersistentData().putBoolean(RAIDER_MARKER, true);
        source.getPersistentData().getString(ASSAULT_KIND)
            .ifPresent(value -> destination.getPersistentData().putString(ASSAULT_KIND, value));
        source.getPersistentData().getString(SETTLEMENT_KIND)
            .ifPresent(value -> destination.getPersistentData().putString(SETTLEMENT_KIND, value));
        destination.getPersistentData().putLong(
            ASSAULT_CENTER,
            source.getPersistentData().getLongOr(ASSAULT_CENTER, Long.MIN_VALUE)
        );
        destination.getPersistentData().putInt(
            ASSAULT_WAVE,
            source.getPersistentData().getIntOr(ASSAULT_WAVE, 0)
        );
        destination.getPersistentData().putBoolean(
            ASSAULT_LEADER,
            source.getPersistentData().getBooleanOr(ASSAULT_LEADER, false)
        );
        destination.getPersistentData().putBoolean(HOBGOBLIN_VARIANT, isHobgoblinVariant(source));
    }

    private static Vec3 escapeDirection(final Entity entity) {
        final BlockPos center = BlockPos.of(entity.getPersistentData().getLongOr(
            ASSAULT_CENTER,
            entity.blockPosition().asLong()
        ));
        final Vec3 away = entity.position().subtract(Vec3.atCenterOf(center)).multiply(1.0, 0.0, 1.0);
        return away.lengthSqr() < 1.0E-4 ? new Vec3(0.4, 0.0, 0.0) : away.normalize().scale(0.55);
    }

    private static void navigateAway(final Mob raider) {
        final Vec3 direction = escapeDirection(raider);
        raider.getNavigation().moveTo(
            raider.getX() + direction.x * 32.0,
            raider.getY(),
            raider.getZ() + direction.z * 32.0,
            1.3
        );
    }

    private static boolean isNight(final ServerLevel level) {
        final long time = level.getOverworldClockTime() % 24_000L;
        return time >= 13_000L && time <= 23_000L;
    }

    private static boolean isFullMoon(final ServerLevel level, final BlockPos center) {
        return level.environmentAttributes().getValue(
            EnvironmentAttributes.MOON_PHASE,
            Vec3.atCenterOf(center)
        ) == MoonPhase.FULL_MOON;
    }

    public record FeedResult(
        float damage,
        boolean newlyCounted,
        long tradeLockExpiresAt,
        boolean retreatStarted
    ) {
    }
}
