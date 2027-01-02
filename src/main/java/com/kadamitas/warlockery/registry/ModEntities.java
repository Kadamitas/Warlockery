package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.BroomEntity;
import com.kadamitas.warlockery.item.SunCharge;
import com.kadamitas.warlockery.item.replication.ReplicationCharge;
import com.kadamitas.warlockery.magic.BranchBolt;
import com.kadamitas.warlockery.entity.CreatureVisualProfile;
import com.kadamitas.warlockery.entity.SpiritMob;
import com.kadamitas.warlockery.entity.WingedArcaneMob;
import com.kadamitas.warlockery.entity.court.NaamahEntity;
import com.kadamitas.warlockery.entity.court.NamiEntity;
import com.kadamitas.warlockery.entity.coven.CircleMageEntity;
import com.kadamitas.warlockery.entity.coven.HedgeCroneEntity;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarMob;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronEntity;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules;
import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import com.kadamitas.warlockery.entity.goblin.HobgoblinEntity;
import com.kadamitas.warlockery.entity.guard.VillageGuardArrow;
import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.entity.guardian.BrambleColossusEntity;
import com.kadamitas.warlockery.entity.guardian.EldritchWatcherEntity;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelEntity;
import com.kadamitas.warlockery.entity.guardian.HuntSpear;
import com.kadamitas.warlockery.entity.guardian.ThornedPursuerEntity;
import com.kadamitas.warlockery.entity.guardian.UmbralSigilEntity;
import com.kadamitas.warlockery.entity.guardian.UmbralSigilRules;
import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.entity.illusion.MirrorFollower;
import com.kadamitas.warlockery.entity.illusion.MimicryRules;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules;
import com.kadamitas.warlockery.entity.infernal.HellhoundEntity;
import com.kadamitas.warlockery.entity.infernal.ImpEntity;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.entity.lycan.LycanVillagerEntity;
import com.kadamitas.warlockery.entity.lycan.LycanVillagerRules;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterEntity;
import com.kadamitas.warlockery.entity.plant.DreamrootEntity;
import com.kadamitas.warlockery.entity.plant.EntEntity;
import com.kadamitas.warlockery.entity.plant.MandrakeEntity;
import com.kadamitas.warlockery.entity.spectral.SpectralFamiliarEntity;
import com.kadamitas.warlockery.entity.spectral.SpectralSteedEntity;
import com.kadamitas.warlockery.entity.spirit.BansheeEntity;
import com.kadamitas.warlockery.entity.spirit.EchoShadeEntity;
import com.kadamitas.warlockery.entity.spirit.LostSoulEntity;
import com.kadamitas.warlockery.entity.spirit.PoltergeistDebris;
import com.kadamitas.warlockery.entity.spirit.PoltergeistEntity;
import com.kadamitas.warlockery.entity.spirit.SpectreEntity;
import com.kadamitas.warlockery.entity.spirit.SpiritEntity;
import com.kadamitas.warlockery.entity.undead.CorpseEntity;
import com.kadamitas.warlockery.entity.undead.DeathEntity;
import com.kadamitas.warlockery.entity.vampire.VampireCourtEntity;
import com.kadamitas.warlockery.entity.wildlife.HexBatEntity;
import com.kadamitas.warlockery.entity.wildlife.HexBatRules;
import com.kadamitas.warlockery.entity.wildlife.ParasyticLouseEntity;
import com.kadamitas.warlockery.entity.wildlife.StormSimianEntity;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.Heightmap;

public final class ModEntities {
    private static final String BROOM_ID = "broom";
    private static final String POLTERGEIST_DEBRIS_ID = "poltergeist_debris";
    private static final String HUNT_SPEAR_ID = "hunt_spear";
    private static final Map<String, RegistrationHandle<? extends EntityType<?>>> MUTABLE = new LinkedHashMap<>();

    private static final Map<String, CreatureKind> ARCANE_KINDS = Map.ofEntries(
        Map.entry("hex_bat", CreatureKind.HEX_BAT), Map.entry("hedge_crone", CreatureKind.HEDGE_CRONE),
        Map.entry("banshee", CreatureKind.BANSHEE), Map.entry("familiar_cat", CreatureKind.CAT),
        Map.entry("corpse", CreatureKind.CORPSE), Map.entry("circle_mage", CreatureKind.CIRCLE_MAGE),
        Map.entry("umbral_sigil", CreatureKind.UMBRAL_SIGIL), Map.entry("death", CreatureKind.DEATH),
        Map.entry("pale_steed", CreatureKind.PALE_STEED), Map.entry("demon", CreatureKind.DEMON),
        Map.entry("eldritch_watcher", CreatureKind.ELDRITCH_WATCHER), Map.entry("spectral_familiar", CreatureKind.FAMILIAR),
        Map.entry("blood_thrall", CreatureKind.BLOOD_THRALL), Map.entry("hellhound", CreatureKind.HELLHOUND),
        Map.entry("thorned_pursuer", CreatureKind.THORNED_PURSUER),
        Map.entry("illusion_creeper", CreatureKind.ILLUSION_CREEPER),
        Map.entry("illusion_spider", CreatureKind.ILLUSION_SPIDER),
        Map.entry("illusion_zombie", CreatureKind.ILLUSION_ZOMBIE), Map.entry("imp", CreatureKind.IMP),
        Map.entry("emberhorn_archfiend", CreatureKind.EMBERHORN_ARCHFIEND), Map.entry("naamah", CreatureKind.NAAMAH),
        Map.entry("abyssal_regent", CreatureKind.ABYSSAL_REGENT), Map.entry("lost_soul", CreatureKind.LOST_SOUL),
        Map.entry("parasytic_louse", CreatureKind.LOUSE), Map.entry("mandrake", CreatureKind.MANDRAKE),
        Map.entry("dreamroot", CreatureKind.DREAMROOT), Map.entry("glass_doppelganger", CreatureKind.GLASS_DOPPELGANGER),
        Map.entry("nightmare", CreatureKind.NIGHTMARE), Map.entry("owl", CreatureKind.OWL),
        Map.entry("poltergeist", CreatureKind.POLTERGEIST), Map.entry("echo_shade", CreatureKind.ECHO_SHADE),
        Map.entry("spectre", CreatureKind.SPECTRE), Map.entry("spirit", CreatureKind.SPIRIT),
        Map.entry("toad", CreatureKind.TOAD), Map.entry("bramble_colossus", CreatureKind.BRAMBLE_COLOSSUS),
        Map.entry("vampire", CreatureKind.VAMPIRE), Map.entry("ironbound_sentinel", CreatureKind.IRONBOUND_SENTINEL),
        Map.entry("lycan_villager", CreatureKind.LYCAN_VILLAGER), Map.entry("storm_simian", CreatureKind.STORM_SIMIAN),
        Map.entry("feral_lycan", CreatureKind.WEREWOLF)
    );
    private static final Map<String, CreatureKind> SPECIAL_KINDS = Map.of(
        "ent", CreatureKind.ENT,
        "werewolf", CreatureKind.WEREWOLF,
        "werewolf_hunter", CreatureKind.WEREWOLF_HUNTER,
        "hobgoblin", CreatureKind.HOBGOBLIN,
        "goblin", CreatureKind.GOBLIN,
        "stonebroker", CreatureKind.STONEBROKER,
        "forgewarden", CreatureKind.FORGEWARDEN
    );
    private static final Set<CreatureKind> PASSIVE_GROUND_KINDS = Set.of(
        CreatureKind.OWL,
        CreatureKind.TOAD,
        CreatureKind.CAT
    );
    private static final Set<CreatureKind> FIRE_IMMUNE_GROUND_KINDS = Set.of(
        CreatureKind.DEMON,
        CreatureKind.HELLHOUND,
        CreatureKind.EMBERHORN_ARCHFIEND,
        CreatureKind.ABYSSAL_REGENT
    );
    private static final Map<CreatureKind, ContentFactory<EntityRegistration, EntityType<?>>> SPECIAL_ARCANE_FACTORIES = Map.ofEntries(
        Map.entry(CreatureKind.ELDRITCH_WATCHER, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createEldritchWatcher),
        Map.entry(CreatureKind.WEREWOLF, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createWerewolf),
        Map.entry(CreatureKind.IMP, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createImp),
        Map.entry(CreatureKind.STORM_SIMIAN, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createStormSimian),
        Map.entry(CreatureKind.LYCAN_VILLAGER, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createLycanVillager),
        Map.entry(CreatureKind.NAAMAH, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createNaamah),
        Map.entry(CreatureKind.VAMPIRE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createVampireCourt),
        Map.entry(CreatureKind.BLOOD_THRALL, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createVampireCourt),
        Map.entry(CreatureKind.CORPSE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createCorpse),
        Map.entry(CreatureKind.DEMON, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createInfernal),
        Map.entry(CreatureKind.EMBERHORN_ARCHFIEND, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createInfernal),
        Map.entry(CreatureKind.ABYSSAL_REGENT, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createInfernal),
        Map.entry(CreatureKind.HELLHOUND, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createHellhound),
        Map.entry(CreatureKind.HEX_BAT, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createHexBat),
        Map.entry(CreatureKind.BANSHEE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createBanshee),
        Map.entry(CreatureKind.DEATH, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createDeath),
        Map.entry(CreatureKind.LOST_SOUL, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createLostSoul),
        Map.entry(CreatureKind.SPIRIT, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createLocalSpirit),
        Map.entry(CreatureKind.HEDGE_CRONE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createHedgeCrone),
        Map.entry(CreatureKind.CIRCLE_MAGE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createCircleMage),
        Map.entry(CreatureKind.POLTERGEIST, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createPoltergeist),
        Map.entry(CreatureKind.ECHO_SHADE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createEchoShade),
        Map.entry(CreatureKind.SPECTRE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createSpectre),
        Map.entry(CreatureKind.FAMILIAR, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createSpectralFamiliar),
        Map.entry(CreatureKind.LOUSE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createParasyticLouse),
        Map.entry(CreatureKind.IRONBOUND_SENTINEL, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createIronboundSentinel),
        Map.entry(CreatureKind.UMBRAL_SIGIL, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createUmbralSigil),
        Map.entry(CreatureKind.THORNED_PURSUER, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createThornedPursuer),
        Map.entry(CreatureKind.MANDRAKE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createMandrake),
        Map.entry(CreatureKind.DREAMROOT, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createDreamroot),
        Map.entry(CreatureKind.BRAMBLE_COLOSSUS, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createBrambleColossus),
        Map.entry(CreatureKind.PALE_STEED, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createSpectralSteed),
        Map.entry(CreatureKind.NIGHTMARE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createSpectralSteed),
        Map.entry(CreatureKind.ILLUSION_CREEPER, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createMimic),
        Map.entry(CreatureKind.ILLUSION_SPIDER, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createMimic),
        Map.entry(CreatureKind.ILLUSION_ZOMBIE, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createMimic),
        Map.entry(CreatureKind.GLASS_DOPPELGANGER, (ContentFactory<EntityRegistration, EntityType<?>>) ModEntities::createMimic)
    );
    public static final Set<String> SPIRIT_IDS = ARCANE_KINDS.entrySet().stream()
        .filter(entry -> isSpiritKind(entry.getValue()))
        .map(Map.Entry::getKey)
        .collect(java.util.stream.Collectors.toUnmodifiableSet());
    private static final Set<String> WINGED_ATTRIBUTE_IDS = Set.of("imp", "storm_simian");
    private static final Set<String> VILLAGER_ATTRIBUTE_IDS = Set.of("hobgoblin", "nami");
    private static final Set<String> NATURAL_SPAWN_IDS = Set.of(
        "ent",
        "goblin",
        "hobgoblin",
        "spirit",
        "hellhound",
        "mandrake",
        "dreamroot",
        "owl"
    );
    private static final Set<String> PASSIVE_SPAWN_IDS = Set.of("ent", "goblin", "hobgoblin", "spirit", "owl");
    private static final List<AttributeFactoryRule> ATTRIBUTE_FACTORY_RULES = List.of(
        AttributeFactoryRule.exact("village_guard", _ -> VillageGuardEntity.createAttributes().build()),
        AttributeFactoryRule.exact("corpse", _ -> CorpseEntity.createAttributes().build()),
        AttributeFactoryRule.exact("death", _ -> DeathEntity.createAttributes().build()),
        AttributeFactoryRule.exact("parasytic_louse", _ -> ParasyticLouseEntity.createAttributes().build()),
        AttributeFactoryRule.exact("ent", _ -> Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, EntEntity.BASE_MAX_HEALTH)
            .add(Attributes.ATTACK_DAMAGE, EntEntity.BASE_ATTACK_DAMAGE)
            .add(Attributes.MOVEMENT_SPEED, EntEntity.BASE_MOVEMENT_SPEED)
            .add(Attributes.ARMOR, EntEntity.BASE_ARMOR)
            .add(Attributes.FOLLOW_RANGE, EntEntity.BASE_FOLLOW_RANGE)
            .add(Attributes.KNOCKBACK_RESISTANCE, EntEntity.BASE_KNOCKBACK_RESISTANCE)
            .add(Attributes.STEP_HEIGHT, EntEntity.BASE_STEP_HEIGHT)
            .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D)
            .build()),
        AttributeFactoryRule.exact("thorned_pursuer", _ -> Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, ThornedPursuerEntity.BASE_MAX_HEALTH)
            .add(Attributes.ATTACK_DAMAGE, ThornedPursuerEntity.BASE_ATTACK_DAMAGE)
            .add(Attributes.ARMOR, ThornedPursuerEntity.BASE_ARMOR)
            .add(Attributes.FOLLOW_RANGE, ThornedPursuerEntity.BASE_FOLLOW_RANGE)
            .add(Attributes.MOVEMENT_SPEED, ThornedPursuerEntity.BASE_MOVEMENT_SPEED)
            .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, ThornedPursuerEntity.BASE_REINFORCEMENT_CHANCE)
            .build()),
        AttributeFactoryRule.exact("mandrake", _ -> MandrakeEntity.createAttributes().build()),
        AttributeFactoryRule.exact("dreamroot", _ -> DreamrootEntity.createAttributes().build()),
        AttributeFactoryRule.exact("bramble_colossus", _ -> Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, BrambleColossusEntity.BASE_MAX_HEALTH)
            .add(Attributes.ATTACK_DAMAGE, BrambleColossusEntity.BASE_ATTACK_DAMAGE)
            .add(Attributes.MOVEMENT_SPEED, BrambleColossusEntity.BASE_MOVEMENT_SPEED)
            .add(Attributes.FOLLOW_RANGE, 35.0D)
            .add(Attributes.ARMOR, 2.0D)
            .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D)
            .build()),
        AttributeFactoryRule.exact("forgewarden", _ -> patronAttributes(CreatureKind.FORGEWARDEN)),
        AttributeFactoryRule.exact("stonebroker", _ -> patronAttributes(CreatureKind.STONEBROKER)),
        AttributeFactoryRule.exact("hobgoblin", _ -> Villager.createAttributes()
            .add(Attributes.ATTACK_DAMAGE, 3.0)
            .build()),
        AttributeFactoryRule.exact("goblin", _ -> Villager.createAttributes()
            .add(Attributes.ATTACK_DAMAGE, 3.0)
            .add(Attributes.FOLLOW_RANGE, 24.0)
            .build()),
        AttributeFactoryRule.exact("lycan_villager", _ -> Villager.createAttributes()
            .add(Attributes.MAX_HEALTH, LycanVillagerRules.MAX_HEALTH)
            .add(Attributes.MOVEMENT_SPEED, LycanVillagerRules.MOVEMENT_SPEED)
            .add(Attributes.FOLLOW_RANGE, LycanVillagerRules.FOLLOW_RANGE)
            .add(Attributes.ATTACK_DAMAGE, LycanVillagerRules.ATTACK_DAMAGE)
            .build()),
        new AttributeFactoryRule(VILLAGER_ATTRIBUTE_IDS::contains, _ -> Villager.createAttributes().build()),
        AttributeFactoryRule.exact("werewolf_hunter", _ -> Pillager.createAttributes().build()),
        new AttributeFactoryRule(WINGED_ATTRIBUTE_IDS::contains, id ->
            WingedArcaneMob.createAttributes(kindFor(id)).build()),
        AttributeFactoryRule.exact("hex_bat", _ -> Vex.createAttributes()
            .add(Attributes.FLYING_SPEED, HexBatRules.FLYING_SPEED)
            .build()),
        AttributeFactoryRule.exact("banshee", _ -> Vex.createAttributes()
            .add(Attributes.FLYING_SPEED, com.kadamitas.warlockery.entity.spirit.BansheeRules.FLYING_SPEED)
            .build()),
        AttributeFactoryRule.exact("spectre", _ -> Vex.createAttributes()
            .add(Attributes.FLYING_SPEED, com.kadamitas.warlockery.entity.spirit.SpectreRules.FLYING_SPEED)
            .build()),
        AttributeFactoryRule.exact("umbral_sigil", _ -> Vex.createAttributes()
            .add(Attributes.FLYING_SPEED, UmbralSigilRules.FLYING_SPEED)
            .build()),
        new AttributeFactoryRule(Set.of("lost_soul", "poltergeist", "spirit")::contains, _ -> Vex.createAttributes()
            .add(Attributes.FLYING_SPEED, 0.34D)
            .build()),
        new AttributeFactoryRule(SPIRIT_IDS::contains, _ -> Vex.createAttributes().build())
    );

    public static final RegistrationHandle<EntityType<EntEntity>> ENT = register("ent",
        () -> {
            final CreatureVisualProfile visual = CreatureVisualProfile.forKind(CreatureKind.ENT);
            return EntityType.Builder.of(EntEntity::new, MobCategory.CREATURE)
                .sized(visual.width(), visual.height()).build(entityKey("ent"));
        });
    public static final RegistrationHandle<EntityType<BroomEntity>> BROOM = RegistrationHandle.create(BROOM_ID,
        () -> EntityType.Builder.of(BroomEntity::new, MobCategory.MISC)
            .sized(1.45F, 0.35F)
            .clientTrackingRange(10)
            .updateInterval(1)
            .noSummon()
            .build(entityKey(BROOM_ID)));
    public static final RegistrationHandle<EntityType<PoltergeistDebris>> POLTERGEIST_DEBRIS = RegistrationHandle.create(POLTERGEIST_DEBRIS_ID,
        () -> EntityType.Builder.of(PoltergeistDebris::new, MobCategory.MISC)
            .sized(0.25F, 0.25F)
            .clientTrackingRange(8)
            .updateInterval(1)
            .noSave()
            .noSummon()
            .build(entityKey(POLTERGEIST_DEBRIS_ID)));
    public static final RegistrationHandle<EntityType<HuntSpear>> HUNT_SPEAR = RegistrationHandle.create(HUNT_SPEAR_ID,
        () -> EntityType.Builder.of(HuntSpear::new, MobCategory.MISC)
            .sized(0.25F, 0.25F)
            .clientTrackingRange(8)
            .updateInterval(1)
            .noLootTable()
            .noSave()
            .noSummon()
            .build(entityKey(HUNT_SPEAR_ID)));
    public static final RegistrationHandle<EntityType<ReplicationCharge>> REPLICATION_CHARGE = RegistrationHandle.create("replication_charge",
        () -> EntityType.Builder.of(ReplicationCharge::new, MobCategory.MISC)
            .sized(0.25F, 0.25F)
            .clientTrackingRange(8)
            .updateInterval(1)
            .noLootTable()
            .noSummon()
            .build(entityKey("replication_charge")));
    public static final RegistrationHandle<EntityType<SunCharge>> SUN_CHARGE = RegistrationHandle.create("sun_charge",
        () -> EntityType.Builder.of(SunCharge::new, MobCategory.MISC)
            .sized(0.25F, 0.25F)
            .clientTrackingRange(8)
            .updateInterval(1)
            .noLootTable()
            .noSummon()
            .build(entityKey("sun_charge")));
    public static final RegistrationHandle<EntityType<BranchBolt>> BRANCH_BOLT = RegistrationHandle.create("branch_bolt",
        () -> EntityType.Builder.of(BranchBolt::new, MobCategory.MISC)
            .sized(1.0F, 1.0F)
            .clientTrackingRange(10)
            .updateInterval(1)
            .noSave()
            .build(entityKey("branch_bolt")));
    public static final RegistrationHandle<EntityType<MirrorFollower>> MIRROR_FOLLOWER = RegistrationHandle.create("mirror_follower",
        () -> EntityType.Builder.of(MirrorFollower::new, MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .clientTrackingRange(8)
            .noLootTable()
            .build(entityKey("mirror_follower")));
    public static final RegistrationHandle<EntityType<VillageGuardArrow>> VILLAGE_GUARD_ARROW = RegistrationHandle.create("village_guard_arrow",
        () -> EntityType.Builder.of(VillageGuardArrow::new, MobCategory.MISC)
            .sized(0.6F, 1.8F)
            .clientTrackingRange(4)
            .updateInterval(20)
            .build(entityKey("village_guard_arrow")));
    public static final RegistrationHandle<EntityType<WerewolfEntity>> WEREWOLF = register("werewolf",
        () -> {
            final CreatureVisualProfile visual = CreatureVisualProfile.forKind(CreatureKind.WEREWOLF);
            return EntityType.Builder.of(WerewolfEntity::new, MobCategory.MONSTER)
                .sized(visual.width(), visual.height()).notInPeaceful().build(entityKey("werewolf"));
        });
    public static final RegistrationHandle<EntityType<WerewolfHunterEntity>> WEREWOLF_HUNTER = register("werewolf_hunter",
        () -> {
            final CreatureVisualProfile visual = CreatureVisualProfile.forKind(CreatureKind.WEREWOLF_HUNTER);
            return EntityType.Builder.of(WerewolfHunterEntity::new, MobCategory.MONSTER)
                .sized(visual.width(), visual.height()).notInPeaceful().build(entityKey("werewolf_hunter"));
        });
    public static final RegistrationHandle<EntityType<HobgoblinEntity>> HOBGOBLIN = register("hobgoblin",
        () -> {
            final CreatureVisualProfile visual = CreatureVisualProfile.forKind(CreatureKind.HOBGOBLIN);
            return EntityType.Builder.of(HobgoblinEntity::new, MobCategory.CREATURE)
                .sized(visual.width(), visual.height())
                .build(entityKey("hobgoblin"));
        });
    public static final RegistrationHandle<EntityType<GoblinEntity>> GOBLIN = register("goblin",
        () -> {
            final CreatureVisualProfile visual = CreatureVisualProfile.forKind(CreatureKind.GOBLIN);
            return EntityType.Builder.of(GoblinEntity::new, MobCategory.MONSTER)
                .sized(visual.width(), visual.height())
                .notInPeaceful()
                .build(entityKey("goblin"));
        });
    public static final RegistrationHandle<EntityType<GoblinPatronEntity>> STONEBROKER = register("stonebroker",
        () -> {
            final CreatureVisualProfile visual = CreatureVisualProfile.forKind(CreatureKind.STONEBROKER);
            return EntityType.Builder.of(GoblinPatronEntity::stonebroker, MobCategory.MONSTER)
                .sized(visual.width(), visual.height())
                .notInPeaceful()
                .build(entityKey("stonebroker"));
        });
    public static final RegistrationHandle<EntityType<GoblinPatronEntity>> FORGEWARDEN = register("forgewarden",
        () -> {
            final CreatureVisualProfile visual = CreatureVisualProfile.forKind(CreatureKind.FORGEWARDEN);
            return EntityType.Builder.of(GoblinPatronEntity::forgewarden, MobCategory.MONSTER)
                .sized(visual.width(), visual.height())
                .notInPeaceful()
                .build(entityKey("forgewarden"));
        });
    public static final RegistrationHandle<EntityType<NamiEntity>> NAMI = register("nami",
        () -> EntityType.Builder.of(NamiEntity::new, MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .clientTrackingRange(10)
            .build(entityKey("nami")));
    public static final RegistrationHandle<EntityType<VillageGuardEntity>> VILLAGE_GUARD = register("village_guard",
        () -> EntityType.Builder.of(VillageGuardEntity::new, MobCategory.CREATURE)
            .sized(0.6F, 1.8F)
            .eyeHeight(1.8F * 0.85F)
            .clientTrackingRange(10)
            .build(entityKey("village_guard")));

    public static final Map<String, RegistrationHandle<? extends EntityType<?>>> ALL;

    static {
        ARCANE_KINDS.forEach((id, kind) -> register(id, () -> createArcaneType(id, kind)));
        ALL = Collections.unmodifiableMap(new LinkedHashMap<>(MUTABLE));
    }

    private ModEntities() {
    }

    private static EntityType<?> createArcaneType(final String id, final CreatureKind kind) {
        final EntityRegistration registration = new EntityRegistration(id, kind, CreatureVisualProfile.forKind(kind));
        return Optional.ofNullable(SPECIAL_ARCANE_FACTORIES.get(kind))
            .orElseGet(() -> isSpiritKind(kind) ? ModEntities::createSpirit : ModEntities::createGround)
            .create(registration);
    }

    private static EntityType<?> createWerewolf(final EntityRegistration registration) {
        final boolean feral = "feral_lycan".equals(registration.id());
        final EntityType.EntityFactory<WerewolfEntity> factory = feral
            ? WerewolfEntity::feral
            : WerewolfEntity::new;
        return EntityType.Builder.of(factory, MobCategory.MONSTER)
            .sized(feral ? 0.95F : registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createImp(final EntityRegistration registration) {
        return EntityType.Builder.of(ImpEntity::new, MobCategory.MONSTER)
            .sized(registration.width(), registration.height())
            .fireImmune()
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createStormSimian(final EntityRegistration registration) {
        return EntityType.Builder.of(StormSimianEntity::new, MobCategory.CREATURE)
            .sized(registration.width(), registration.height())
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createLycanVillager(final EntityRegistration registration) {
        return EntityType.Builder.of(LycanVillagerEntity::new, MobCategory.CREATURE)
            .sized(registration.width(), registration.height())
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createNaamah(final EntityRegistration registration) {
        return EntityType.Builder.of(NaamahEntity::new, MobCategory.MONSTER)
            .sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createHexBat(final EntityRegistration registration) {
        return EntityType.Builder.of(HexBatEntity::new, MobCategory.MONSTER)
            .sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createVampireCourt(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<VampireCourtEntity> type, net.minecraft.world.level.Level level) ->
                new VampireCourtEntity(type, level, registration.kind()),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createBanshee(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<BansheeEntity> type, net.minecraft.world.level.Level level) ->
                new BansheeEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createLostSoul(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<LostSoulEntity> type, net.minecraft.world.level.Level level) ->
                new LostSoulEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createLocalSpirit(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<SpiritEntity> type, net.minecraft.world.level.Level level) ->
                new SpiritEntity(type, level),
            MobCategory.CREATURE
        ).sized(registration.width(), registration.height())
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createPoltergeist(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<PoltergeistEntity> type, net.minecraft.world.level.Level level) ->
                new PoltergeistEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createEchoShade(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<EchoShadeEntity> type, net.minecraft.world.level.Level level) ->
                new EchoShadeEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createSpectre(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<SpectreEntity> type, net.minecraft.world.level.Level level) ->
                new SpectreEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createMimic(final EntityRegistration registration) {
        final var species = MimicryRules.speciesOf(registration.kind()).orElseThrow();
        return EntityType.Builder.<MimicEntity>of((type, level) -> new MimicEntity(type, level, species), MobCategory.MONSTER)
            .sized(registration.width(), registration.height()).notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createParasyticLouse(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<ParasyticLouseEntity> type, net.minecraft.world.level.Level level) ->
                new ParasyticLouseEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createUmbralSigil(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<UmbralSigilEntity> type, net.minecraft.world.level.Level level) ->
                new UmbralSigilEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createCorpse(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<CorpseEntity> type, net.minecraft.world.level.Level level) ->
                new CorpseEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createDeath(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<DeathEntity> type, net.minecraft.world.level.Level level) ->
                new DeathEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createHedgeCrone(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<HedgeCroneEntity> type, net.minecraft.world.level.Level level) ->
                new HedgeCroneEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createIronboundSentinel(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<IronboundSentinelEntity> type, net.minecraft.world.level.Level level) ->
                new IronboundSentinelEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createCircleMage(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<CircleMageEntity> type, net.minecraft.world.level.Level level) ->
                new CircleMageEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createEldritchWatcher(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<EldritchWatcherEntity> type, net.minecraft.world.level.Level level) ->
                new EldritchWatcherEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createInfernal(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<InfernalHierarchyEntity> type, net.minecraft.world.level.Level level) ->
                new InfernalHierarchyEntity(type, level, registration.kind()),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .fireImmune()
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createHellhound(final EntityRegistration registration) {
        return EntityType.Builder.of(HellhoundEntity::new, MobCategory.MONSTER)
            .sized(registration.width(), registration.height())
            .fireImmune()
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createGround(final EntityRegistration registration) {
        final boolean passive = PASSIVE_GROUND_KINDS.contains(registration.kind());
        final EntityType.EntityFactory<ArcaneMob> factory = switch (registration.kind()) {
            case CAT, OWL, TOAD -> (type, level) -> new AnimalFamiliarMob(type, level, registration.kind());
            default -> (EntityType<ArcaneMob> type, net.minecraft.world.level.Level level) ->
                new ArcaneMob(type, level, registration.kind());
        };
        final var builder = EntityType.Builder.of(
            factory,
            passive ? MobCategory.CREATURE : MobCategory.MONSTER
        ).sized(registration.width(), registration.height());
        if (!passive) {
            builder.notInPeaceful();
        }
        if (FIRE_IMMUNE_GROUND_KINDS.contains(registration.kind())) {
            builder.fireImmune();
        }
        return builder.build(entityKey(registration.id()));
    }

    private static EntityType<?> createThornedPursuer(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<ThornedPursuerEntity> type, net.minecraft.world.level.Level level) ->
                new ThornedPursuerEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createMandrake(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<MandrakeEntity> type, net.minecraft.world.level.Level level) ->
                new MandrakeEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createDreamroot(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<DreamrootEntity> type, net.minecraft.world.level.Level level) ->
                new DreamrootEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createBrambleColossus(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<BrambleColossusEntity> type, net.minecraft.world.level.Level level) ->
                new BrambleColossusEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createSpectralSteed(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<SpectralSteedEntity> type, net.minecraft.world.level.Level level) ->
                new SpectralSteedEntity(type, level, registration.kind()),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static EntityType<?> createSpirit(final EntityRegistration registration) {
        final boolean passive = registration.kind() == CreatureKind.SPIRIT;
        final var builder = EntityType.Builder.of(
            (EntityType<SpiritMob> type, net.minecraft.world.level.Level level) ->
                new SpiritMob(type, level, registration.kind()),
            passive ? MobCategory.CREATURE : MobCategory.MONSTER
        ).sized(registration.width(), registration.height());
        if (!passive) {
            builder.notInPeaceful();
        }
        return builder.build(entityKey(registration.id()));
    }

    private static EntityType<?> createSpectralFamiliar(final EntityRegistration registration) {
        return EntityType.Builder.of(
            (EntityType<SpectralFamiliarEntity> type, net.minecraft.world.level.Level level) ->
                new SpectralFamiliarEntity(type, level),
            MobCategory.MONSTER
        ).sized(registration.width(), registration.height())
            .notInPeaceful()
            .build(entityKey(registration.id()));
    }

    private static <T extends EntityType<?>> RegistrationHandle<T> register(final String id, final Supplier<T> factory) {
        final RegistrationHandle<T> handle = RegistrationHandle.create(id, factory);
        MUTABLE.put(id, handle);
        return handle;
    }

    private static ResourceKey<EntityType<?>> entityKey(final String id) {
        return ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, id));
    }

    public static boolean isSpiritKind(final CreatureKind kind) {
        return CreatureVisualProfile.forKind(kind).archetype() == CreatureVisualProfile.Archetype.SPIRIT;
    }

    public static CreatureKind kindFor(final String id) {
        return Optional.ofNullable(SPECIAL_KINDS.get(id))
            .or(() -> Optional.ofNullable(ARCANE_KINDS.get(id)))
            .orElseThrow(() -> new IllegalArgumentException("Unknown Warlockery creature id: " + id));
    }

    // ALL contains creatures with attribute suppliers. Projectiles and vehicles also participate in tags.
    static final List<RegistrationHandle<? extends EntityType<?>>> NON_LIVING = List.of(
        BROOM, POLTERGEIST_DEBRIS, HUNT_SPEAR, REPLICATION_CHARGE, SUN_CHARGE, BRANCH_BOLT, VILLAGE_GUARD_ARROW
    );

    public static void register() {
        NON_LIVING.forEach(ModEntities::registerType);
        registerType(MIRROR_FOLLOWER);
        FabricDefaultAttributeRegistry.register(MIRROR_FOLLOWER.get(), MirrorFollower.attributes());
        ALL.values().forEach(ModEntities::registerType);
        ALL.forEach(ModEntities::registerAttributes);
        registerSpawnPlacements();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerType(final RegistrationHandle<? extends EntityType<?>> handle) {
        ((RegistrationHandle) handle).register(BuiltInRegistries.ENTITY_TYPE);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerAttributes(final String id, final RegistrationHandle<? extends EntityType<?>> handle) {
        FabricDefaultAttributeRegistry.register((EntityType) handle.get(), attributesFor(id));
    }

    private static AttributeSupplier attributesFor(final String id) {
        return ATTRIBUTE_FACTORY_RULES.stream()
            .filter(rule -> rule.supports(id))
            .findFirst()
            .map(rule -> rule.create(id))
            .orElseGet(() -> groundAttributes(id).build());
    }

    private static net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder groundAttributes(final String id) {
        final var attributes = Zombie.createAttributes();
        return switch (id) {
            case "abyssal_regent" -> attributes
                .add(Attributes.MAX_HEALTH, InfernalHierarchyRules.MAX_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, InfernalHierarchyRules.ATTACK_DAMAGE)
                .add(Attributes.ARMOR, InfernalHierarchyRules.ARMOR)
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
            case "emberhorn_archfiend" -> attributes.add(Attributes.MAX_HEALTH, 100)
                .add(Attributes.ATTACK_DAMAGE, 11)
                .add(Attributes.ARMOR, 8)
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
            case "naamah" -> attributes.add(Attributes.MAX_HEALTH, 100).add(Attributes.ATTACK_DAMAGE, 11)
                .add(Attributes.ARMOR, 8).add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
            case "illusion_creeper", "illusion_spider", "illusion_zombie", "glass_doppelganger" ->
                attributes.add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
            case "hedge_crone" -> attributes.add(Attributes.MAX_HEALTH, 60).add(Attributes.ATTACK_DAMAGE, 9).add(Attributes.ARMOR, 6);
            case "demon" -> attributes.add(Attributes.MAX_HEALTH, 100)
                .add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.ARMOR, 6)
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
            case "werewolf", "feral_lycan" -> attributes
                .add(Attributes.MAX_HEALTH, 42)
                .add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
            case "vampire", "blood_thrall" -> attributes
                .add(Attributes.MAX_HEALTH, 36)
                .add(Attributes.ATTACK_DAMAGE, 7)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
            case "hellhound" ->
                attributes.add(Attributes.MAX_HEALTH, 36).add(Attributes.ATTACK_DAMAGE, 7).add(Attributes.MOVEMENT_SPEED, 0.3)
                    .add(Attributes.SPAWN_REINFORCEMENTS_CHANCE, 0.0D);
            case "owl" -> attributes.add(Attributes.FLYING_SPEED,
                AnimalFamiliarMob.OWL_FLYING_SPEED);
            default -> attributes;
        };
    }

    private static net.minecraft.world.entity.ai.attributes.AttributeSupplier patronAttributes(final CreatureKind kind) {
        final GoblinPatronRules.CombatProfile profile = GoblinPatronRules.combatProfile(kind).orElseThrow();
        return Villager.createAttributes()
            .add(Attributes.MAX_HEALTH, profile.health())
            .add(Attributes.ATTACK_DAMAGE, profile.attack())
            .add(Attributes.ARMOR, profile.armor())
            .add(Attributes.MOVEMENT_SPEED, profile.speed())
            .build();
    }

    @SuppressWarnings("unchecked")
    private static void registerSpawnPlacements() {
        SpawnPlacements.register(
            HOBGOBLIN.get(),
            SpawnPlacementTypes.ON_GROUND,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            HobgoblinEntity::checkNaturalSpawnRules
        );
        SpawnPlacements.register(
            GOBLIN.get(),
            SpawnPlacementTypes.ON_GROUND,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            GoblinEntity::checkNaturalSpawnRules
        );
        SpawnPlacements.register(
            (EntityType<HellhoundEntity>) ALL.get("hellhound").get(),
            SpawnPlacementTypes.IN_WATER,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            HippocampusSpawning::canSpawn
        );
        NATURAL_SPAWN_IDS.stream().filter(id -> !"hobgoblin".equals(id) && !"goblin".equals(id) && !"hellhound".equals(id)).forEach(id -> {
            registerSpawnPlacement(id, ALL.get(id).get());
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void registerSpawnPlacement(final String id, final EntityType<?> type) {
        SpawnPlacements.register(
            (EntityType) type,
            SpawnPlacementTypes.ON_GROUND,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            PASSIVE_SPAWN_IDS.contains(id) ? Mob::checkMobSpawnRules : Monster::checkMonsterSpawnRules
        );
    }

    private record EntityRegistration(
        String id,
        CreatureKind kind,
        CreatureVisualProfile visual
    ) {
        private float width() {
            return visual.width();
        }

        private float height() {
            return visual.height();
        }
    }

    private record AttributeFactoryRule(
        Predicate<String> selector,
        Function<String, AttributeSupplier> factory
    ) {
        private static AttributeFactoryRule exact(
            final String id,
            final Function<String, AttributeSupplier> factory
        ) {
            return new AttributeFactoryRule(id::equals, factory);
        }

        private boolean supports(final String id) {
            return selector.test(id);
        }

        private AttributeSupplier create(final String id) {
            return factory.apply(id);
        }
    }

}
