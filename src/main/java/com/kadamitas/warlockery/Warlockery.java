package com.kadamitas.warlockery;

import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.block.StatueWardData;
import com.kadamitas.warlockery.block.VoidBrambleOwnershipData;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverRuntime;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphChunkRefresh;
import com.kadamitas.warlockery.brew.BrewPersistentRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewDefinitionManager;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.entity.CreatureCombat;
import com.kadamitas.warlockery.item.divination.FortuneEncounters;
import com.kadamitas.warlockery.item.divination.Fortunes;
import com.kadamitas.warlockery.item.DollItem;
import com.kadamitas.warlockery.item.EquipmentSetEffects;
import com.kadamitas.warlockery.item.FancifulCharmRuntime;
import com.kadamitas.warlockery.item.FlyingBroomItem;
import com.kadamitas.warlockery.item.InfernalPactEffects;
import com.kadamitas.warlockery.item.HandOfDeathItem;
import com.kadamitas.warlockery.item.HomewardSlippersItem;
import com.kadamitas.warlockery.item.ResourceInteractionEvents;
import com.kadamitas.warlockery.item.divination.SeerCovenRuntime;
import com.kadamitas.warlockery.magic.ImpContractRuntime;
import com.kadamitas.warlockery.magic.MagicPathRuntime;
import com.kadamitas.warlockery.magic.BranchDomination;
import com.kadamitas.warlockery.magic.BranchSouls;
import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModChunkTickets;
import com.kadamitas.warlockery.registry.ModCreativeTabs;
import com.kadamitas.warlockery.registry.ModRecipeSerializers;
import com.kadamitas.warlockery.registry.ModEffects;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModFluids;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.ModMenus;
import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.registry.ModVillagers;
import com.kadamitas.warlockery.ritual.HellRiftData;
import com.kadamitas.warlockery.ritual.PriorIncarnationRuntime;
import com.kadamitas.warlockery.ritual.RitualEclipseData;
import com.kadamitas.warlockery.ritual.RitualManager;
import com.kadamitas.warlockery.ritual.RitualSessionData;
import com.kadamitas.warlockery.ritual.RitualWardData;
import com.kadamitas.warlockery.ritual.hex.HexRuntime;
import com.kadamitas.warlockery.ritual.hex.HexState;
import com.kadamitas.warlockery.ritual.marriage.MarriageRuntime;
import com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime;
import com.kadamitas.warlockery.world.CreatureWorldIntegration;
import com.kadamitas.warlockery.world.VillageAssaultRuntime;
import com.kadamitas.warlockery.world.VillageGuardRuntime;
import com.kadamitas.warlockery.world.WarlockVillagerFarming;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingGetProjectileEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(Warlockery.MOD_ID)
public final class Warlockery {
    public static final String MOD_ID = "warlockery";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Warlockery(final FMLJavaModLoadingContext context) {
        final var modBus = context.getModBusGroup();
        context.registerConfig(ModConfig.Type.SERVER, WarlockeryConfig.SPEC);
        ModFluids.TYPES.register(modBus);
        ModFluids.REGISTRY.register(modBus);
        ModEntities.REGISTRY.register(modBus);
        ModEffects.REGISTRY.register(modBus);
        com.kadamitas.warlockery.brew.BrewFortuneDrops.REGISTRY.register(modBus);
        ModItems.registerSpawnEggs(ModEntities.ALL);
        ModBlocks.REGISTRY.register(modBus);
        ModItems.REGISTRY.register(modBus);
        net.minecraftforge.registries.MissingMappingsEvent.BUS.addListener(ModItems::remapLegacyGear);
        net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent.getBus(modBus).addListener(event -> {
            event.enqueueWork(com.kadamitas.warlockery.brew.BrewDispensers::register);
        });
        ModVillagers.POI_TYPES.register(modBus);
        ModVillagers.PROFESSIONS.register(modBus);
        ModSounds.REGISTRY.register(modBus);
        ModMenus.REGISTRY.register(modBus);
        ModBlockEntities.REGISTRY.register(modBus);
        ModChunkTickets.REGISTRY.register(modBus);
        ModCreativeTabs.REGISTRY.register(modBus);
        ModRecipeSerializers.REGISTRY.register(modBus);
        EntityAttributeCreationEvent.BUS.addListener(ModEntities::registerAttributes);
        SpawnPlacementRegisterEvent.BUS.addListener(ModEntities::registerSpawnPlacements);
        ModNetwork.init();
        net.minecraftforge.event.RegisterCommandsEvent.BUS.addListener(event -> {
            com.kadamitas.warlockery.command.WarlockeryTestCommands.register(event.getDispatcher());
            com.kadamitas.warlockery.item.manual.BiomeBookSelection.register(event.getDispatcher());
        });
        net.minecraftforge.event.OnDatapackSyncEvent.BUS.addListener(event ->
            ModNetwork.queueRecipeViewerCatalog(event.getPlayerList().getServer(), event.getPlayers()));
        EntityPresence.registerEvents();
        BrewPersistentRuntime.registerEvents();
        SpiritWorldRuntime.registerEvents();
        MagicPathRuntime.registerEvents();
        com.kadamitas.warlockery.item.ArcaneFocusEntityInteraction.registerEvents();
        SupernaturalProgressionRuntime.registerEvents();
        VillageGuardRuntime.registerEvents();
        VillageAssaultRuntime.registerEvents();
        com.kadamitas.warlockery.entity.plant.EntRuntime.registerEvents();
        net.minecraftforge.event.level.BlockEvent.BreakEvent.BUS.addListener(VoidBrambleOwnershipData::handleBreak);
        AddReloadListenerEvent.BUS.addListener(event -> {
            event.addListener(RitualManager.INSTANCE);
            event.addListener(MachineRecipeManager.INSTANCE);
            event.addListener(CustomBrewDefinitionManager.INSTANCE);
        });
        net.minecraftforge.event.level.ChunkEvent.Load.BUS.addListener(event -> {
            if (event.getLevel() instanceof ServerLevel level) {
                ConnectedGlyphChunkRefresh.queue(level, event.getChunk().getPos());
                if (event.isNewChunk()) {
                    com.kadamitas.warlockery.world.WildernessSites.queue(level, event.getChunk().getPos());
                    com.kadamitas.warlockery.dream.DreamSites.queue(level, event.getChunk().getPos());
                }
            }
        });
        TickEvent.LevelTickEvent.Post.BUS.addListener(event -> {
            if (event.level() instanceof ServerLevel level) {
                BranchSouls.tick(level);
                ConnectedGlyphChunkRefresh.tick(level);
                RitualSessionData.get(level).tick(level);
                RitualWardData.get(level).tick(level);
                RitualEclipseData.get(level).tick(level);
                HellRiftData.get(level).tick(level);
                BoundStatueData.get(level).tick(level);
                StatueWardData.get(level).tick(level);
                CreatureWorldIntegration.tick(level);
            }
        });
        TickEvent.PlayerTickEvent.Post.BUS.addListener(event -> {
            EquipmentSetEffects.tick(event.player());
            InfernalPactEffects.tick(event.player());
            MarriageRuntime.tick(event.player());
            if (event.player() instanceof ServerPlayer player) {
                ImpContractRuntime.tick(player);
                Fortunes.tick(player);
            }
        });
        LivingHurtEvent.BUS.addListener(EquipmentSetEffects::applyOffensiveEquipment);
        LivingHurtEvent.BUS.addListener(Priority.LOWEST, event -> {
            DollItem.protectWornArmor(event.getEntity(), event.getSource(), event.getAmount());
        });
        LivingDamageEvent.BUS.addListener(event -> {
            if (event.getAmount() > 0 && event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                com.kadamitas.warlockery.item.BatBallItem.dropOnHit(player);
            }
        });
        LivingDamageEvent.BUS.addListener(CreatureCombat::handleDamage);
        LivingDamageEvent.BUS.addListener(EquipmentSetEffects::handleDamage);
        LivingDamageEvent.BUS.addListener(FancifulCharmRuntime::handleDamage);
        net.minecraftforge.event.entity.player.AttackEntityEvent.BUS.addListener(event -> {
            return HandOfDeathItem.attack(event.getEntity(), event.getTarget());
        });
        net.minecraftforge.event.ServerChatEvent.BUS.addListener(event -> {
            HomewardSlippersItem.chant(event.getPlayer(), event.getRawText());
            return false;
        });
        LivingDamageEvent.BUS.addListener(RitualWardData::handleDamage);
        LivingDamageEvent.BUS.addListener(Priority.LOWEST, DollItem::handleDamage);
        PlayerInteractEvent.LeftClickBlock.BUS.addListener(event -> {
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
                DollItem.protectHeldTool(event.getEntity());
            }
        });
        PlayerInteractEvent.RightClickBlock.BUS.addListener(event -> {
            DollItem.protectHeldTool(event.getEntity());
            final var player = event.getEntity();
            if (!player.isSpectator() && com.kadamitas.warlockery.item.SympatheticVialItem.sampleBed(
                    player, event.getItemStack(), event.getPos())) {
                event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                return true;
            }
            return false;
        });
        PlayerInteractEvent.RightClickItem.BUS.addListener(event -> {
            DollItem.protectHeldTool(event.getEntity());
        });
        LivingGetProjectileEvent.BUS.addListener(EquipmentSetEffects::handleGetProjectile);
        EntityJoinLevelEvent.BUS.addListener(EquipmentSetEffects::handleEntityJoinLevel);
        LivingDeathEvent.BUS.addListener(SeerCovenRuntime::handleDeath);
        LivingDeathEvent.BUS.addListener(Priority.HIGHEST, FlyingBroomItem::handleDeath);
        LivingEvent.LivingTickEvent.BUS.addListener(event -> {
            if (event.getEntity().level() instanceof ServerLevel level) {
                BranchDomination.tick(level, event.getEntity());
                FortuneEncounters.tick(level, event.getEntity());
            }
        });
        net.minecraftforge.event.entity.living.LivingChangeTargetEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof net.minecraft.world.entity.Mob mob && event.getNewTarget() != null
                    && (BranchDomination.protects(mob, event.getNewTarget())
                        || EquipmentSetEffects.robesPreventTargeting(mob, event.getNewTarget()))) event.setNewTarget(null);
        });
        LivingEvent.LivingTickEvent.BUS.addListener(HexRuntime::tick);
        LivingEvent.LivingTickEvent.BUS.addListener(WarlockVillagerFarming::handleTick);
        LivingEntityUseItemEvent.Finish.BUS.addListener(CustomBrewRuntime::handleFinishUse);
        LivingDropsEvent.BUS.addListener(ResourceInteractionEvents::handleDrops);
        LivingDropsEvent.BUS.addListener(HexRuntime::handleDrops);
        LivingDropsEvent.BUS.addListener(PriorIncarnationRuntime::handleDrops);
        // Forge EventBus 7.0.5 skips the monitor list if there is no ordinary subscriber.
        // Keep the bus active, then archive only after all mods have decided whether to extend the drop's life.
        net.minecraftforge.event.entity.item.ItemExpireEvent.BUS.addListener(event -> {});
        net.minecraftforge.event.entity.item.ItemExpireEvent.BUS.addListener(PriorIncarnationRuntime::handleExpiration);
        ProjectileImpactEvent.BUS.addListener(ResourceInteractionEvents::handleProjectileImpact);
        PlayerWakeUpEvent.BUS.addListener(DreamWeaverRuntime::handleWake);
        net.minecraftforge.event.entity.player.SleepingTimeCheckEvent.BUS.addListener(
            com.kadamitas.warlockery.block.CoffinRest::allowDaytimeRest);
        PlayerEvent.Clone.BUS.addListener(HexState::copyAfterClone);
        PlayerEvent.Clone.BUS.addListener(event -> Fortunes.copyAfterClone(event.getOriginal(), event.getEntity()));
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(FlyingBroomItem::handleLogin);
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(FlyingBroomItem::handleLogout);
        LOGGER.info("Loading Warlockery for Minecraft 26.3");
    }

}
