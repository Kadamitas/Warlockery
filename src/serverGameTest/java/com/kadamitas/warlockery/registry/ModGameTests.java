package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.block.GrassDropsGameTests;
import com.kadamitas.warlockery.block.HerbGrowthGameTests;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphGameTests;
import com.kadamitas.warlockery.brew.CauldronChalkCircleGameTests;
import com.kadamitas.warlockery.brew.SolidifyingBrewGameTests;
import com.kadamitas.warlockery.dream.SpiritWorldGameTests;
import com.kadamitas.warlockery.entity.undead.CorpseGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinBuildingGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinMiningGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinDefenseGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinQuarrySuppliesGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinQuarryHaulingGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinQuarryCaveGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinQuarryGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinTransportGameTests;
import com.kadamitas.warlockery.entity.goblin.QuarryWorshipGameTests;
import com.kadamitas.warlockery.entity.goblin.StarterColonyGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinRescueGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinInventoryGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinProfessionGiftGameTests;
import com.kadamitas.warlockery.entity.goblin.HobgoblinForestryGameTests;
import com.kadamitas.warlockery.entity.goblin.HobgoblinTreeFarmGameTests;
import com.kadamitas.warlockery.entity.goblin.HobgoblinTimberGameTests;
import com.kadamitas.warlockery.entity.goblin.HobgoblinProcessingGameTests;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronGameTests;
import com.kadamitas.warlockery.entity.guardian.BossCombatGameTests;
import com.kadamitas.warlockery.entity.behavior.HazardEscapeGameTests;
import com.kadamitas.warlockery.entity.infernal.ImpGameTests;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyGameTests;
import com.kadamitas.warlockery.entity.lycan.LycanPackGameTests;
import com.kadamitas.warlockery.entity.lycan.LycanVillagerGameTests;
import com.kadamitas.warlockery.entity.plant.MandrakeGameTests;
import com.kadamitas.warlockery.entity.spectral.SpectralFamiliarGameTests;
import com.kadamitas.warlockery.entity.spirit.PoltergeistGameTests;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterGameTests;
import com.kadamitas.warlockery.entity.behavior.HellhoundLifeGameTests;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarGameTests;
import com.kadamitas.warlockery.item.BroomFlightGameTests;
import com.kadamitas.warlockery.item.BroomMotionGameTests;
import com.kadamitas.warlockery.item.CircleTalismanGameTests;
import com.kadamitas.warlockery.item.VeilWaystoneGameTests;
import com.kadamitas.warlockery.ritual.BiomeRitualGameTests;
import com.kadamitas.warlockery.ritual.HexMetalRitualGameTests;
import com.kadamitas.warlockery.ritual.NamiRitualGameTests;
import com.kadamitas.warlockery.ritual.RitualOutcomeGameTests;
import com.kadamitas.warlockery.ritual.SeerCovenGameTests;
import com.kadamitas.warlockery.ritual.WarlockeryGameTests;
import com.kadamitas.warlockery.transformation.SupernaturalProgressionGameTests;
import com.kadamitas.warlockery.world.GoblinEnclaveGameTests;
import com.kadamitas.warlockery.world.GoblinSettlementLifeGameTests;
import com.kadamitas.warlockery.world.GoblinVillageCaptureGameTests;
import com.kadamitas.warlockery.world.HippocampusSpawnGameTests;
import com.kadamitas.warlockery.world.HobgoblinCaravanGameTests;
import com.kadamitas.warlockery.world.HobgoblinJourneyGameTests;
import com.kadamitas.warlockery.world.SettlementFortificationGameTests;
import com.kadamitas.warlockery.world.VillageAssaultGameTests;
import com.kadamitas.warlockery.world.VillageGuardGameTests;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;

public final class ModGameTests {
    private static final List<RegistrationHandle<Consumer<GameTestHelper>>> TESTS = new ArrayList<>();
    private static final TestRegistrar REGISTRY = new TestRegistrar();

    static {
        REGISTRY.register("icy_slippers_freeze_footprint_and_activate_plate",
            () -> com.kadamitas.warlockery.item.SlipperGameTests::icySlippersFreezeFootprintAndActivatePlate);
        REGISTRY.register("seeping_shoes_cleanse_and_grow_exposed_crops",
            () -> com.kadamitas.warlockery.item.SlipperGameTests::seepingShoesCleanseAndGrowExposedCrops);
        REGISTRY.register("beast_speech_saves_animal_stock",
            () -> com.kadamitas.warlockery.item.divination.BeastSpeechGameTests::beastSpeechSavesAnimalStock);
        REGISTRY.register("silver_tongue_prices_and_wear",
            () -> com.kadamitas.warlockery.item.divination.BeastSpeechGameTests::silverTonguePricesAndWear);
        REGISTRY.register("bat_ball_craft_capture_throw_and_scatter",
            () -> com.kadamitas.warlockery.item.BatBallGameTests::batBallCraftCaptureThrowAndScatter);
        REGISTRY.register("moon_charm_shifts_and_spends_on_trigger",
            () -> com.kadamitas.warlockery.item.MoonCharmGameTests::moonCharmShiftsAndSpendsOnTrigger);
        REGISTRY.register("robes_prevent_hostile_target_acquisition",
            () -> com.kadamitas.warlockery.item.GarbGameTests::robesPreventHostileTargetAcquisition);
        REGISTRY.register("drawn_cane_guards_without_spear_retaliation",
            () -> com.kadamitas.warlockery.item.GarbGameTests::drawnCaneGuardsWithoutSpearRetaliation);
        REGISTRY.register("fixed_brew_frogs_tongue_pull",
            () -> com.kadamitas.warlockery.brew.FixedBrewGameTests::frogsTonguePull);
        REGISTRY.register("fixed_brew_kettle_inputs",
            () -> com.kadamitas.warlockery.brew.FixedBrewGameTests::kettleInputs);
        REGISTRY.register("dolls_cover_hazards_and_emergency_repairs",
            () -> com.kadamitas.warlockery.item.DollProtectionGameTests::dollsCoverHazardsAndEmergencyRepairs);
        REGISTRY.register("grave_feeds_only_direct_kills",
            () -> com.kadamitas.warlockery.item.ConsumableGameTests::graveFeedsOnlyDirectKills);
        REGISTRY.register("blood_initiates_advances_and_replenishes",
            () -> com.kadamitas.warlockery.item.ConsumableGameTests::bloodInitiatesAdvancesAndReplenishes);
        REGISTRY.register("food_and_reagents_restore_original_effects",
            () -> com.kadamitas.warlockery.item.ConsumableGameTests::foodAndReagentsRestoreOriginalEffects);
        REGISTRY.register("contract_and_wicker_blood",
            () -> com.kadamitas.warlockery.item.divination.BeastSpeechGameTests::contractAndWickerBlood);
        REGISTRY.register("crystal_ball_views_without_moving",
            () -> com.kadamitas.warlockery.item.ItemInteractionGameTests::crystalBallViewsWithoutMoving);
        REGISTRY.register("quicklime_throws_blinds_and_recovers",
            () -> com.kadamitas.warlockery.item.ItemInteractionGameTests::quicklimeThrowsBlindsAndRecovers);
        REGISTRY.register("ruby_slippers_travel_only_on_success",
            () -> com.kadamitas.warlockery.item.ItemInteractionGameTests::rubySlippersTravelOnlyOnSuccess);
        REGISTRY.register("dispenser_pours_one_measure",
            () -> com.kadamitas.warlockery.brew.BrewDispenserGameTests::dispenserPoursOneMeasure);
        REGISTRY.register("camera_recovery_is_isolated",
            () -> com.kadamitas.warlockery.item.ItemInteractionGameTests::cameraRecoveryIsIsolated);
        REGISTRY.register("vials_bind_shelved_blood_links_and_needles",
            () -> com.kadamitas.warlockery.item.SympatheticMagicGameTests::vialsBindShelvedBloodLinksAndNeedles);
        REGISTRY.register("handbow_cycles_bolts_and_captures_its_shot",
            () -> com.kadamitas.warlockery.item.HunterEquipmentGameTests::handbowCyclesBoltsAndCapturesItsShot);
        REGISTRY.register("hunter_suit_and_dose_crafts",
            () -> com.kadamitas.warlockery.item.HunterEquipmentGameTests::hunterSuitAndDoseCrafts);
        REGISTRY.register("heart_and_wolfsbane",
            () -> com.kadamitas.warlockery.item.HerbAndReagentGameTests::heartAndWolfsbane);
        REGISTRY.register("verdant_mutations_and_slabs",
            () -> com.kadamitas.warlockery.item.HerbAndReagentGameTests::verdantMutationsAndSlabs);
        REGISTRY.register("torn_pages_and_distant_biomes",
            () -> com.kadamitas.warlockery.item.BookAndWeaverGameTests::tornPagesAndDistantBiomes);
        REGISTRY.register("nearby_weaves_stack_and_corrupt",
            () -> com.kadamitas.warlockery.item.BookAndWeaverGameTests::nearbyWeavesStackAndCorrupt);
        REGISTRY.register("records_and_keys_preserve_bindings",
            () -> com.kadamitas.warlockery.item.DivinationGameTests::recordsAndKeysPreserveBindings);
        REGISTRY.register("chalk_and_diviners_spend_one_use",
            () -> com.kadamitas.warlockery.item.DivinationGameTests::chalkAndDivinersSpendOneUse);
        REGISTRY.register("waystones_bind_and_follow_creatures",
            () -> com.kadamitas.warlockery.item.DivinationGameTests::waystonesBindAndFollowCreatures);
        REGISTRY.register("coffin_lining_survives_placement",
            () -> com.kadamitas.warlockery.block.CoffinDyeGameTests::liningSurvivesPlacement);
        REGISTRY.register("coffin_rest_completes_at_night",
            () -> com.kadamitas.warlockery.item.BookAndWeaverGameTests::coffinRestCompletesAtNight);
        REGISTRY.register("coffin_vampires_wait_for_both_sleepers",
            () -> com.kadamitas.warlockery.block.CoffinSleepGameTests::vampiresWaitForBothSleepers);
        REGISTRY.register("coffin_and_bed_share_vote",
            () -> com.kadamitas.warlockery.block.CoffinSleepGameTests::coffinAndBedShareVote);
        REGISTRY.register("coffin_interrupted_rest",
            () -> com.kadamitas.warlockery.block.CoffinSleepGameTests::interruptedCoffinReleasesSleeper);
        REGISTRY.register("coffin_respects_frozen_time",
            () -> com.kadamitas.warlockery.block.CoffinSleepGameTests::coffinRespectsFrozenTime);
        REGISTRY.register("placed_doors_drop_keys_and_hold_on_ice",
            () -> com.kadamitas.warlockery.item.BookAndWeaverGameTests::placedDoorsDropKeysAndHoldOnIce);
        REGISTRY.register("vial_views_follow_and_release_on_logout",
            () -> com.kadamitas.warlockery.item.VialScryingGameTests::vialViewsFollowAndReleaseOnLogout);
        REGISTRY.register("loaded_louse_round_trip",
            () -> com.kadamitas.warlockery.item.ParasyticLouseGameTests::loadedLouseRoundTrip);
        REGISTRY.register("replication_staff_large_rotations",
            () -> com.kadamitas.warlockery.item.replication.ReplicationGameTests::largeRotations);
        REGISTRY.register("sun_charge_survives_reload",
            () -> com.kadamitas.warlockery.item.SunChargeGameTests::survivesReload);
        REGISTRY.register("mystic_branch_drawing_and_costs",
            () -> com.kadamitas.warlockery.magic.BranchMagicGameTests::drawingAndCosts);
        REGISTRY.register("mystic_branch_living_impacts",
            () -> com.kadamitas.warlockery.magic.BranchMagicGameTests::livingImpacts);
        REGISTRY.register("mystic_branch_terrain_impacts",
            () -> com.kadamitas.warlockery.magic.BranchMagicGameTests::terrainImpacts);
        REGISTRY.register("seer_stone_reads_learned_magic",
            () -> com.kadamitas.warlockery.item.divination.SeerStoneGameTests::readsLearnedMagic);
        REGISTRY.register("hunter_armor_resists_its_prey_without_wear",
            () -> com.kadamitas.warlockery.item.HunterEquipmentGameTests::hunterArmorResistsItsPreyWithoutWear);
        REGISTRY.register("hunter_arrows_and_death_robe_before_armor",
            () -> com.kadamitas.warlockery.item.HunterEquipmentGameTests::hunterArrowsAndDeathRobeBeforeArmor);
        REGISTRY.register("listening_ring_summons_temporary_guide",
            () -> com.kadamitas.warlockery.item.SpiritLocatorGameTests::summonsTemporaryGuide);
        REGISTRY.register("veil_waystone_retries_after_recharge",
            () -> com.kadamitas.warlockery.item.VeilWaystoneGameTests::retriesAfterRecharge);
        REGISTRY.register("veil_waystone_protects_failed_offerings",
            () -> com.kadamitas.warlockery.item.VeilWaystoneGameTests::protectsFailedOfferings);
        REGISTRY.register("building_variants_and_recipes",
            () -> com.kadamitas.warlockery.block.ConstructionGameTests::buildingVariantsAndRecipes);
        REGISTRY.register("shaded_glass_tracks_power",
            () -> com.kadamitas.warlockery.block.ConstructionGameTests::shadedGlassTracksPower);
        REGISTRY.register("disguised_mines_keep_payloads",
            () -> com.kadamitas.warlockery.block.trap.PlantMineGameTests::disguisedMinesKeepPayloads);
        REGISTRY.register("preloaded_mines_trigger_once",
            () -> com.kadamitas.warlockery.block.trap.PlantMineGameTests::preloadedMinesTriggerOnce);
        REGISTRY.register("replication_charge_binding_reload",
            () -> com.kadamitas.warlockery.item.replication.ReplicationGameTests::chargeBindingReload);
        REGISTRY.register("mystic_unguent_kettle",
            () -> com.kadamitas.warlockery.magic.BranchMagicGameTests::mysticUnguentKettle);
        REGISTRY.register("wood_construction_fire_odds",
            () -> com.kadamitas.warlockery.block.WoodFireGameTests::woodFireOdds);
        REGISTRY.register("standing_mirror_restores_memory_and_chamber",
            () -> com.kadamitas.warlockery.block.MirrorPlacementGameTests::restoresMemoryAndChamber);
        REGISTRY.register("brew_bag_dyes_preserve_pockets",
            () -> com.kadamitas.warlockery.item.BrewBagDyeGameTests::dyesPreservePockets);
        REGISTRY.register("coffin_respawn_finds_safe_exit",
            () -> com.kadamitas.warlockery.block.CoffinRespawnGameTests::coffinRespawnFindsSafeExit);
        REGISTRY.register("silver_dust_brews_against_werewolves",
            () -> com.kadamitas.warlockery.brew.custom.SilverDustGameTests::silverDustBrewsAgainstWerewolves);
        REGISTRY.register("utility_brew_grades",
            () -> com.kadamitas.warlockery.brew.UtilityBrewGameTests::grades);
        REGISTRY.register("dreamroot_bulb_toss_and_expiry",
            () -> com.kadamitas.warlockery.item.MinedrakeBulbGameTests::tossAndExpiry);
        REGISTRY.register("verdant_catalyst_cauldron_recipes",
            () -> com.kadamitas.warlockery.brew.VerdantCatalystGameTests::cauldronRecipes);
        REGISTRY.register("cauldron_item_offerings",
            () -> com.kadamitas.warlockery.brew.CauldronOfferingGameTests::itemOfferings);
        REGISTRY.register("cauldron_loose_ingredients",
            () -> com.kadamitas.warlockery.brew.CauldronOfferingGameTests::looseIngredients);
        REGISTRY.register("silver_vat_same_tick_output",
            () -> com.kadamitas.warlockery.block.SilverVatGameTests::sameTickOutput);
        REGISTRY.register("wolf_trap_upgrades",
            () -> com.kadamitas.warlockery.brew.CauldronOfferingGameTests::wolfTrapUpgrades);
        REGISTRY.register("storm_simian_waystone_travel",
            () -> com.kadamitas.warlockery.entity.wildlife.StormSimianWaystoneGameTests::stormSimianWaystoneTravel);
        REGISTRY.register("wicker_figure_awakening",
            () -> com.kadamitas.warlockery.magic.BranchMagicGameTests::wickerFigureAwakening);
        REGISTRY.register("direct_brew_ingredients",
            () -> com.kadamitas.warlockery.brew.custom.DirectBrewIngredientGameTests::recipes);
        REGISTRY.register("sprig_chest_mutations",
            () -> com.kadamitas.warlockery.mutation.SprigMutationGameTests::chestMutations);
        REGISTRY.register("sprig_bramble_columns",
            () -> com.kadamitas.warlockery.mutation.SprigMutationGameTests::brambleColumns);
        REGISTRY.register("sprig_critter_snares",
            () -> com.kadamitas.warlockery.mutation.SprigMutationGameTests::critterSnares);
        REGISTRY.register("sprig_storm_simian",
            () -> com.kadamitas.warlockery.mutation.SprigMutationGameTests::stormSimian);
        REGISTRY.register("sprig_parasytic_louse",
            () -> com.kadamitas.warlockery.mutation.SprigMutationGameTests::parasyticLouse);
        REGISTRY.register("sprig_paired_snares",
            () -> com.kadamitas.warlockery.mutation.SprigMutationGameTests::pairedSnares);
        REGISTRY.register("bramble_harvest_variants",
            () -> com.kadamitas.warlockery.mutation.SprigMutationGameTests::brambleHarvestVariants);
        REGISTRY.register("repair_and_dye_clothing",
            () -> com.kadamitas.warlockery.item.GarbGameTests::repairAndDyeClothing);
        REGISTRY.register("boline_harvests_webs_and_leaves",
            () -> com.kadamitas.warlockery.item.GarbGameTests::bolineHarvestsWebsAndLeaves);
        REGISTRY.register("dominated_zombie_love",
            () -> com.kadamitas.warlockery.magic.BranchMagicGameTests::dominatedZombieLove);
        REGISTRY.register("stew_and_catalyst_foods",
            () -> com.kadamitas.warlockery.item.WorkshopRecipesGameTests::cooking);
        REGISTRY.register("potion_crafting_grids",
            () -> com.kadamitas.warlockery.item.WorkshopRecipesGameTests::brewingGrid);
        REGISTRY.register("workshop_crafting_grids",
            () -> com.kadamitas.warlockery.item.WorkshopRecipesGameTests::workshop);
        REGISTRY.register("infusion_kettle_recipes",
            () -> com.kadamitas.warlockery.brew.InfusionKettleGameTests::recipes);
        REGISTRY.register("hex_sapling_native_bonemeal_grows_tree",
            () -> com.kadamitas.warlockery.block.LegacyPlantGameTests::hexSaplingNativeBonemealGrowsExistingWoodAndDecayableLeaves);
        REGISTRY.register("placed_mirrors_travel_to_exact_nearest_usable_partner",
            () -> com.kadamitas.warlockery.block.PlacedMirrorGameTests::crouchUseArrivesAtNearestUsablePlacedMirror);
        REGISTRY.register("statues_share_wards_bindings_and_one_drop",
            () -> com.kadamitas.warlockery.block.StatueGameTests::statuesShareWardsBindingsAndOneDrop);
        REGISTRY.register("dolls_keep_realm_across_shelves_saving_and_waking",
            () -> com.kadamitas.warlockery.dream.DollSpiritBoundaryGameTests::craftedDollsKeepTheirRealmAcrossShelvesSavingAndWaking);
        REGISTRY.register("doll_remote_actions_cannot_cross_dream",
            () -> com.kadamitas.warlockery.dream.DollSpiritBoundaryGameTests::remoteDollHexesAndDamageLinksCannotCrossTheDream);
        REGISTRY.register("overworld_magnet_respects_ritual_offerings",
            () -> com.kadamitas.warlockery.magic.MagicPathOfferingGameTests::paidExtractionPreservesOfferingsAndResumesAfterHeartRemoval);
        REGISTRY.register("spectral_familiar_owner_defense_interrupts_then_returns",
            () -> SpectralFamiliarGameTests::spectralFamiliarOwnerDefenseInterruptsThenReturns);
        REGISTRY.register("grass_drops_herbs_and_keeps_vanilla_seeds",
            () -> GrassDropsGameTests::grassDropsHerbsAndKeepsVanillaSeeds);
        REGISTRY.register("herb_growth_preserves_age_bonemeal_and_harvest",
            () -> HerbGrowthGameTests::growthBonemealAndHarvest);
        REGISTRY.register("mandrake_wail_respects_sight_range_and_cooldown",
            () -> MandrakeGameTests::wailRespectsSightRangeAndCooldown);
        REGISTRY.register("poltergeist_throws_drops_before_orbiting_props",
            () -> PoltergeistGameTests::throwsDropsBeforeOrbitingProps);
        REGISTRY.register("familiar_owner_defence_is_one_lease_and_reload_never_replays",
            () -> AnimalFamiliarGameTests::familiarOwnerDefenceIsOneLeaseAndReloadNeverReplays);
        REGISTRY.register("familiar_binding_converts_vanilla_cat_and_frog_transactionally",
            () -> AnimalFamiliarGameTests::familiarBindingConvertsVanillaCatAndFrogTransactionally);
        REGISTRY.register("ritual_catalog_loads", () -> RitualOutcomeGameTests::ritualCatalogLoads);
        REGISTRY.register("ritual_guarding_seats_one_keeper",
            () -> RitualOutcomeGameTests::guardingSeatsOneKeeperAndProtectsResidents);
        REGISTRY.register("ritual_heat_metal_target_reaches_persistent_hex",
            () -> HexMetalRitualGameTests::heatMetalRitualTargetReachesThePersistentHex);
        REGISTRY.register("ritual_heat_metal_cure_clears_hex",
            () -> HexMetalRitualGameTests::heatMetalCureRitualClearsTheHex);
        REGISTRY.register("ritual_severance_consumes_one_ring_on_success",
            () -> RitualOutcomeGameTests::severanceConsumesOneRingOnlyWhenAMarriageEnds);
        // Keep the registered fixture ID stable for existing launch filters.
        REGISTRY.register("ritual_unresolvable_binding_falls_back_to_radius",
            () -> RitualOutcomeGameTests::unresolvedVialSparesBystanders);
        REGISTRY.register("ritual_failed_terminal_effect_does_not_strand_session",
            () -> RitualOutcomeGameTests::aFailingTerminalEffectDoesNotStrandTheSession);
        REGISTRY.register("ritual_presence_only_mob_is_never_consumed",
            () -> RitualOutcomeGameTests::aPresenceOnlyMobIsNeverEatenByAConsumingRequirement);
        REGISTRY.register("ritual_counts_only_the_casters_coven",
            () -> SeerCovenGameTests::aRiteCountsOnlyTheCovenOfThePlayerWhoStartedIt);
        REGISTRY.register("ritual_escrowed_power_returns_exactly_once",
            () -> RitualOutcomeGameTests::escrowedPowerIsReturnedExactlyOnceAndSettledOnlyOnce);
        REGISTRY.register("ritual_cancellation_reaches_caster_outside_level",
            () -> RitualOutcomeGameTests::aCancelledCastReachesACasterOutsideItsLevel);
        REGISTRY.register("climate_shift_uses_bound_book_target",
            () -> BiomeRitualGameTests::climateShiftUsesBoundBookTarget);
        REGISTRY.register("blood_audience_transforms_unmarried_nami",
            () -> NamiRitualGameTests::bloodAudienceTransformsUnmarriedNami);
        REGISTRY.register("broom_mount_stores_damages_and_returns_exact_stack",
            () -> BroomFlightGameTests::mountStoresDamagesAndReturnsTheExactBroom);
        REGISTRY.register("broom_logout_returns_stack_before_player_save",
            () -> BroomFlightGameTests::logoutReturnsBroomBeforePlayerSave);
        REGISTRY.register("broom_death_uses_vanilla_drop_keep_and_vanishing_rules",
            () -> BroomFlightGameTests::deathUsesVanillaDropKeepAndVanishingRules);
        REGISTRY.register("broom_mount_moves_forward_and_keeps_its_rider",
            () -> BroomMotionGameTests::mountedBroomMovesForwardAndKeepsItsRider);
        REGISTRY.register("ritual_sessions_reject_duplicate_centers",
            () -> WarlockeryGameTests::ritualSessionsRejectDuplicateCenters);
        REGISTRY.register("drinkable_custom_brew_applies_its_formula",
            () -> WarlockeryGameTests::drinkableCustomBrewAppliesItsFormula);
        REGISTRY.register("cauldron_reads_exact_independent_chalk_rings",
            () -> CauldronChalkCircleGameTests::cauldronReadsExactIndependentChalkRings);
        REGISTRY.register("sanctity_ward_repels_hostiles_immediately",
            () -> WarlockeryGameTests::sanctityWardRepelsHostilesImmediately);
        REGISTRY.register("murderous_flock_spawns_targeted_hex_bats",
            () -> WarlockeryGameTests::murderousFlockSpawnsTargetedHexBats);
        REGISTRY.register("fertility_grows_and_cures",
            () -> WarlockeryGameTests::fertilityGrowsAndCures);
        REGISTRY.register("all_registered_creatures_instantiate",
            () -> WarlockeryGameTests::allRegisteredCreaturesInstantiate);
        REGISTRY.register("goblin_hut_consumes_materials_and_respects_persistent_caps",
            () -> GoblinSettlementLifeGameTests::goblinHutConsumesMaterialsAndRespectsPersistentCaps);
        REGISTRY.register("goblin_tunnel_is_single_bounded_and_protects_containers",
            () -> GoblinSettlementLifeGameTests::goblinTunnelIsSingleBoundedAndProtectsContainers);
        REGISTRY.register("goblin_enclave_identity_schedule_and_migration",
            () -> GoblinEnclaveGameTests::goblinEnclaveIdentityScheduleAndMigration);
        REGISTRY.register("goblin_enclave_work_transactions_and_caps",
            () -> GoblinEnclaveGameTests::goblinEnclaveWorkTransactionsAndCaps);
        REGISTRY.register("goblin_enclave_hazard_navigation_and_population_bounds",
            () -> GoblinEnclaveGameTests::goblinEnclaveHazardNavigationAndPopulationBounds);
        REGISTRY.register("hobgoblin_journey_identity_village_exclusion_and_migration",
            () -> HobgoblinJourneyGameTests::hobgoblinJourneyIdentityVillageExclusionAndMigration);
        REGISTRY.register("hobgoblin_journey_trade_contract_and_relations",
            () -> HobgoblinJourneyGameTests::hobgoblinJourneyTradeContractAndRelations);
        REGISTRY.register("hobgoblin_journey_caravan_family_and_camp_lifecycle",
            () -> HobgoblinJourneyGameTests::hobgoblinJourneyCaravanFamilyAndCampLifecycle);
        REGISTRY.register("hobgoblin_journey_work_hazard_defense_and_cleanup",
            () -> HobgoblinJourneyGameTests::hobgoblinJourneyWorkHazardDefenseAndCleanup);
        REGISTRY.register("goblin_natural_founders_share_one_kit",
            () -> GoblinBuildingGameTests::naturalFoundersShareOneKit);
        REGISTRY.register("goblin_hut_commits_on_last_strike",
            () -> GoblinBuildingGameTests::hutCommitsOnLastStrike);
        REGISTRY.register("goblin_hut_aborts_on_obstruction",
            () -> GoblinBuildingGameTests::hutAbortsOnObstruction);
        REGISTRY.register("hobgoblin_wilderness_caravan_packs_at_dawn",
            () -> HobgoblinCaravanGameTests::wildernessCaravanPacksAtDawn);
        REGISTRY.register("hobgoblin_camp_build_and_teardown",
            () -> GoblinBuildingGameTests::campBuildAndTeardown);
        REGISTRY.register("goblin_family_cooperation",
            () -> GoblinBuildingGameTests::familyCooperation);
        REGISTRY.register("goblin_professions_and_pick_offers",
            () -> GoblinMiningGameTests::professionsAndPickOffers);
        REGISTRY.register("goblin_mining_windup_and_revalidation",
            () -> GoblinMiningGameTests::miningWindupAndRevalidation);
        REGISTRY.register("goblin_defends_crew",
            () -> GoblinDefenseGameTests::goblinDefendsCrew);
        REGISTRY.register("goblin_quarry_stock_and_seal",
            () -> GoblinQuarrySuppliesGameTests::stockAndSeal);
        REGISTRY.register("goblin_quarry_haul_to_rim",
            () -> GoblinQuarryHaulingGameTests::deliverToRim);
        REGISTRY.register("goblin_quarry_digs_and_persists",
            () -> GoblinQuarryGameTests::quarryDigsAndPersists);
        REGISTRY.register("goblin_quarry_crosses_cave",
            () -> GoblinQuarryCaveGameTests::crossCaveAndHaul);
        REGISTRY.register("goblin_quarry_repairs_return_stairs",
            () -> GoblinQuarryCaveGameTests::repairStairsOnReturn);
        REGISTRY.register("goblin_transport_and_bind",
            () -> GoblinTransportGameTests::rideAndBind);
        REGISTRY.register("quarry_worship_and_patrons",
            () -> QuarryWorshipGameTests::prayerAndPatrons);
        REGISTRY.register("goblin_colony_starter",
            () -> GoblinQuarryGameTests::starterColony);
        REGISTRY.register("starter_colony_mine_to_ingots",
            () -> StarterColonyGameTests::mineToIngots);
        REGISTRY.register("goblin_smith_at_chest_corner",
            () -> StarterColonyGameTests::smithAtChestCorner);
        REGISTRY.register("goblin_quarry_crew",
            () -> StarterColonyGameTests::crewMineAndSmelt);
        REGISTRY.register("goblin_rescue",
            () -> GoblinRescueGameTests::freeTheirKin);
        REGISTRY.register("goblin_profession_gifts",
            () -> GoblinProfessionGiftGameTests::changeProfession);
        REGISTRY.register("goblin_sided_automation",
            () -> GoblinInventoryGameTests::sidedAutomation);
        REGISTRY.register("hobgoblin_harvest_and_replant",
            () -> HobgoblinForestryGameTests::harvestAndReplant);
        REGISTRY.register("hobgoblin_tree_families",
            () -> HobgoblinTreeFarmGameTests::harvestTreeFamilies);
        REGISTRY.register("hobgoblin_chest_limit",
            () -> HobgoblinTimberGameTests::limitedChests);
        REGISTRY.register("hobgoblin_process_and_store",
            () -> HobgoblinProcessingGameTests::processAndStore);
        REGISTRY.register("huntsman_calls_six_wolves",
            () -> BossCombatGameTests::huntCallsSixWolves);
        REGISTRY.register("huntsman_avoids_blocked_flank",
            () -> BossCombatGameTests::huntAvoidsBlockedFlank);
        REGISTRY.register("huntsman_horn_needs_space",
            () -> BossCombatGameTests::hornNeedsSpace);
        REGISTRY.register("huntsman_circle_needs_space",
            () -> BossCombatGameTests::circleNeedsSpace);
        REGISTRY.register("huntsman_effigy_needs_space",
            () -> BossCombatGameTests::effigyNeedsSpace);
        REGISTRY.register("huntsman_cleave_exposes_recovery",
            () -> BossCombatGameTests::cleaveExposesRecovery);
        REGISTRY.register("huntsman_skewer_keeps_the_warned_lane",
            () -> BossCombatGameTests::skewerKeepsWarnedLane);
        REGISTRY.register("huntsman_spear_requires_contact",
            () -> BossCombatGameTests::spearRequiresContact);
        REGISTRY.register("huntsman_spear_stops_at_cover",
            () -> BossCombatGameTests::spearStopsAtCover);
        REGISTRY.register("huntsman_cancels_when_player_becomes_creative",
            () -> BossCombatGameTests::cancelForCreativePlayer);
        REGISTRY.register("huntsman_death_stops_pending_strike",
            () -> BossCombatGameTests::deathStopsPendingStrike);
        REGISTRY.register("statue_forgewarden_slam_can_be_dodged",
            () -> BossCombatGameTests::statueSlamCanBeDodged);
        REGISTRY.register("statue_stonebroker_deadeye_can_be_dodged",
            () -> BossCombatGameTests::stonebrokerDeadeyeCanBeDodged);
        REGISTRY.register("statue_stonebroker_fan_fires_three_arrows",
            () -> BossCombatGameTests::stonebrokerFanFiresThreeArrows);
        REGISTRY.register("hostile_stonebroker_uses_bow",
            () -> BossCombatGameTests::hostileStonebrokerUsesBow);
        REGISTRY.register("arch_tidefiend_crash_can_be_dodged",
            () -> BossCombatGameTests::tidefiendCrashCanBeDodged);
        REGISTRY.register("huntsman_net_pins_quarry_at_half_health",
            () -> BossCombatGameTests::netSlowsAtHalfHealth);
        REGISTRY.register("bramble_colossus_roots_leave_counter_opening",
            () -> BossCombatGameTests::brambleRootsCanBeDodged);
        REGISTRY.register("ironbound_sentinel_chime_keeps_the_warned_lane",
            () -> BossCombatGameTests::sentinelChimeCanBeDodged);
        REGISTRY.register("goblin_patrons_identity_offerings_and_migration",
            () -> GoblinPatronGameTests::goblinPatronsIdentityOfferingsAndMigration);
        REGISTRY.register("goblin_patrons_accord_navigation_and_cleanup",
            () -> GoblinPatronGameTests::goblinPatronsAccordNavigationAndCleanup);
        REGISTRY.register("goblin_raid_wave_is_grouped_and_coordinated",
            () -> VillageGuardGameTests::goblinRaidWaveIsGroupedAndCoordinated);
        REGISTRY.register("goblin_raid_claims_vacated_homes",
            () -> GoblinVillageCaptureGameTests::goblinRaidClaimsVacatedHomes);
        REGISTRY.register("vulnerable_mob_routes_away_from_contact_hazards",
            () -> HazardEscapeGameTests::vulnerableMobRoutesAwayFromContactHazards);
        REGISTRY.register("repeated_fortification_does_not_stack_or_duplicate_guards",
            () -> SettlementFortificationGameTests::repeatedFortificationDoesNotStackOrDuplicateGuards);
        REGISTRY.register("protected_village_blocks_survive_fortification",
            () -> SettlementFortificationGameTests::protectedVillageBlocksSurviveFortification);
        REGISTRY.register("infected_villager_transforms_and_restores_with_identity",
            () -> VillageAssaultGameTests::infectedVillagerTransformsAndRestoresWithIdentity);
        REGISTRY.register("low_health_raiders_escape_as_bat_and_wolf",
            () -> VillageAssaultGameTests::lowHealthRaidersEscapeAsBatAndWolf);
        REGISTRY.register("approach_forms_cross_closed_fortification_and_reveal_inside",
            () -> VillageAssaultGameTests::approachFormsCrossClosedFortificationAndRevealInside);
        REGISTRY.register("blood_drained_trade_lock_uses_fabric_interaction_callback",
            () -> VillageAssaultGameTests::bloodDrainedTradeLockUsesFabricInteractionCallback);
        REGISTRY.register("only_raid_contributors_receive_settlement_rewards",
            () -> VillageAssaultGameTests::onlyRaidContributorsReceiveSettlementRewards);
        REGISTRY.register("compact_waves_preserve_counts_powers_and_settlement_variants",
            () -> VillageAssaultGameTests::compactWavesPreserveCountsPowersAndSettlementVariants);
        REGISTRY.register("assault_objectives_rewards_and_cleanup_remain_isolated",
            () -> VillageAssaultGameTests::assaultObjectivesRewardsAndCleanupRemainIsolated);
        REGISTRY.register("wolf_altar_final_trial_completes_once",
            () -> WarlockeryGameTests::wolfAltarFinalTrialCompletesOnce);
        REGISTRY.register("death_guard_restores_full_health_without_totem_effects",
            () -> WarlockeryGameTests::deathGuardRestoresFullHealthWithoutTotemEffects);
        REGISTRY.register("shelved_mending_dolls_repair_once_per_second",
            () -> WarlockeryGameTests::shelvedMendingDollsRepairOncePerSecond);
        REGISTRY.register("attuned_stone_transfers_through_normal_block_use",
            () -> WarlockeryGameTests::attunedStoneTransfersThroughNormalBlockUse);
        REGISTRY.register("altar_attachments_install_render_and_shift_remove",
            () -> WarlockeryGameTests::altarAttachmentsInstallRenderAndShiftRemove);
        REGISTRY.register("diagonal_chalk_updates_both_endpoints_and_preserves_cardinal_rules",
            () -> ConnectedGlyphGameTests::diagonalChalkUpdatesBothEndpointsAndPreservesCardinalRules);
        REGISTRY.register("circle_talisman_rejects_invalid_destinations_atomically",
            () -> CircleTalismanGameTests::circleTalismanRejectsInvalidDestinationsAtomically);
        REGISTRY.register("malformed_chalk_ring_is_rejected_even_with_the_right_counts",
            () -> WarlockeryGameTests::malformedChalkRingIsRejectedEvenWithTheRightCounts);
        REGISTRY.register("hex_guard_blocks_hostile_hex",
            () -> WarlockeryGameTests::hexGuardBlocksHostileHex);
        REGISTRY.register("machine_profile_processes_a_real_inventory",
            () -> WarlockeryGameTests::machineProfileProcessesARealInventory);
        REGISTRY.register("common_material_and_wood_tags_are_populated",
            () -> WarlockeryGameTests::commonMaterialAndWoodTagsArePopulated);
        REGISTRY.register("pipe_automation_uses_sided_item_handlers",
            () -> WarlockeryGameTests::pipeAutomationUsesSidedItemHandlers);
        REGISTRY.register("fluid_pipes_connect_to_liquid_machines",
            () -> WarlockeryGameTests::fluidPipesConnectToLiquidMachines);
        REGISTRY.register("veil_ring_transposes_living_and_dropped_travellers",
            () -> VeilWaystoneGameTests::veilRingTransposesLivingAndDroppedTravellers);
        REGISTRY.register("solidifying_brews_convert_source_and_flowing_hollow_tears",
            () -> SolidifyingBrewGameTests::solidifyingBrewsConvertSourceAndFlowingHollowTears);
        REGISTRY.register("solidifying_erosion_clears_terrain_below_every_hollow_tears_state",
            () -> SolidifyingBrewGameTests::erosionClearsTerrainBelowEveryHollowTearsState);
        REGISTRY.register("vampire_path_initiates_diagnoses_and_advances",
            () -> SupernaturalProgressionGameTests::vampirePathInitiatesDiagnosesAndAdvances);
        REGISTRY.register("vampire_creation_rejects_foreign_goblet_then_completes_path",
            () -> SupernaturalProgressionGameTests::vampireCreationRejectsForeignGobletThenCompletesPath);
        REGISTRY.register("werewolf_curse_passes_on_the_attackers_coat",
            () -> SupernaturalProgressionGameTests::werewolfCursePassesOnTheAttackersCoat);
        REGISTRY.register("werewolf_altar_diagnoses_and_advances",
            () -> SupernaturalProgressionGameTests::werewolfAltarDiagnosesAndAdvances);
        REGISTRY.register("vampire_blood_replaces_hunger_and_regenerates",
            () -> SupernaturalProgressionGameTests::vampireBloodReplacesHungerAndRegenerates);
        REGISTRY.register("vampire_sunlight_ignores_fire_resistance",
            () -> SupernaturalProgressionGameTests::vampireSunlightIgnoresFireResistance);
        REGISTRY.register("spirit_world_manifestation_preserves_body_and_inventory_boundary",
            () -> com.kadamitas.warlockery.dream.SpiritWorldGameTests::manifestationKeepsOneBodyAndSeparatesBoundaryInventories);
        REGISTRY.register("spirit_world_canceled_external_transfer_rolls_back",
            () -> com.kadamitas.warlockery.dream.SpiritWorldGameTests::canceledExternalTransferRestoresBodyPortalAndInventory);
        REGISTRY.register("spirit_world_canceled_external_exit_restores_inventory",
            () -> com.kadamitas.warlockery.dream.SpiritWorldGameTests::canceledExternalExitRestoresTheDreamInventory);
        REGISTRY.register("spirit_world_canceled_boundary_does_not_replay_spent_items",
            () -> com.kadamitas.warlockery.dream.SpiritWorldGameTests::canceledBoundaryDoesNotReplayDroppedOrConsumedItems);
        REGISTRY.register("spirit_world_carry_in_and_exports_restore_without_duplication",
            () -> SpiritWorldGameTests::carryInAndExportsRestoreWithoutDuplication);
        REGISTRY.register("fatal_dream_damage_wakes_before_death",
            () -> SpiritWorldGameTests::fatalDreamDamageWakesBeforeDeath);
        REGISTRY.register("spirit_world_inhibits_every_circle_ritual",
            () -> SpiritWorldGameTests::spiritWorldInhibitsEveryCircleRitual);
        REGISTRY.register("lycan_signature_offers_survive_profession_and_reload", () -> LycanVillagerGameTests::signatureOffersSurviveProfessionAndReload);
        REGISTRY.register("wolf_trap_bite_requires_a_live_captive",
            () -> LycanPackGameTests::wolfTrapBiteRequiresALiveCaptive);
        REGISTRY.register("werewolf_trap_hunt_assault_and_infection_contracts_remain_exact",
            () -> LycanPackGameTests::werewolfTrapHuntAssaultAndInfectionContractsRemainExact);
        REGISTRY.register("silver_hunt_transaction_deduplicates_and_rolls_back",
            () -> WerewolfHunterGameTests::silverHuntTransactionDeduplicatesAndRollsBack);
        REGISTRY.register("demon_conflicting_owners_preserve_direct_pact",
            () -> InfernalHierarchyGameTests::demonConflictingOwnersPreserveDirectPact);
        REGISTRY.register("infernal_save_reload_truncates_and_migrates_state",
            () -> InfernalHierarchyGameTests::infernalSaveReloadTruncatesAndMigratesState);
        REGISTRY.register("imp_familiar_bind_recall_and_owner_conflict_remain_exact",
            () -> ImpGameTests::impFamiliarBindRecallAndOwnerConflictRemainExact);
        REGISTRY.register("imp_projectile_allies_griefing_and_protected_blocks_are_safe",
            () -> ImpGameTests::impProjectileAlliesGriefingAndProtectedBlocksAreSafe);
        REGISTRY.register("corpse_raise_dead_identity_owner_and_acquisition_are_preserved",
            () -> CorpseGameTests::corpseRaiseDeadIdentityOwnerAndAcquisitionArePreserved);
        REGISTRY.register("hippocampus_spawns_in_ocean_water",
            () -> HippocampusSpawnGameTests::spawnsInOceanWater);
        REGISTRY.register("hellhound_cure_is_transactional_and_preserves_exact_rules",
            () -> HellhoundLifeGameTests::cureIsTransactionalAndPreservesExactRules);
    }

    private ModGameTests() {
    }

    public static void register() {
        TESTS.forEach(test -> test.register(BuiltInRegistries.TEST_FUNCTION));
    }

    private static final class TestRegistrar {
        private void register(final String id, final Supplier<Consumer<GameTestHelper>> factory) {
            TESTS.add(RegistrationHandle.create(id, factory));
        }
    }
}
