package com.kadamitas.warlockery;

import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.block.MirrorDisguise;
import com.kadamitas.warlockery.block.StatueWardData;
import com.kadamitas.warlockery.block.VoidBrambleOwnershipData;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverRuntime;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphChunkRefresh;
import com.kadamitas.warlockery.brew.BrewPersistentRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewDefinitionManager;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.compat.neoforge.WarlockeryCapabilities;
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
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.slf4j.Logger;

@Mod(Warlockery.MOD_ID)
public final class Warlockery {
    public static final String MOD_ID = "warlockery";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Warlockery(final IEventBus modBus, final ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, WarlockeryConfig.SPEC);
        ModFluids.TYPES.register(modBus);
        ModFluids.REGISTRY.register(modBus);
        ModEntities.REGISTRY.register(modBus);
        ModEffects.REGISTRY.register(modBus);
        ModItems.registerSpawnEggs(ModEntities.ALL);
        ModBlocks.REGISTRY.register(modBus);
        ModItems.REGISTRY.register(modBus);
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) -> {
            event.enqueueWork(com.kadamitas.warlockery.brew.BrewDispensers::register);
        });
        ModVillagers.POI_TYPES.register(modBus);
        ModVillagers.PROFESSIONS.register(modBus);
        ModSounds.REGISTRY.register(modBus);
        ModMenus.REGISTRY.register(modBus);
        ModBlockEntities.REGISTRY.register(modBus);
        ModChunkTickets.REGISTRY.register(modBus);
        MirrorDisguise.ATTACHMENTS.register(modBus);
        ModCreativeTabs.REGISTRY.register(modBus);
        ModRecipeSerializers.REGISTRY.register(modBus);
        modBus.addListener(ModEntities::registerAttributes);
        modBus.addListener(ModEntities::registerSpawnPlacements);
        modBus.addListener(WarlockeryCapabilities::register);
        ModNetwork.init(modBus);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent event) -> {
            com.kadamitas.warlockery.command.WarlockeryTestCommands.register(event.getDispatcher());
            HomewardSlippersItem.registerCommand(event.getDispatcher());
            com.kadamitas.warlockery.item.manual.BiomeBookSelection.register(event.getDispatcher());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.OnDatapackSyncEvent event) ->
            ModNetwork.queueRecipeViewerCatalog(event.getPlayerList().getServer(), event.getRelevantPlayers().toList()));
        EntityPresence.registerEvents();
        BrewPersistentRuntime.registerEvents();
        SpiritWorldRuntime.registerEvents();
        MagicPathRuntime.registerEvents();
        com.kadamitas.warlockery.item.ArcaneFocusEntityInteraction.registerEvents();
        SupernaturalProgressionRuntime.registerEvents();
        VillageGuardRuntime.registerEvents();
        VillageAssaultRuntime.registerEvents();
        com.kadamitas.warlockery.entity.plant.EntRuntime.registerEvents();
        NeoForge.EVENT_BUS.addListener(VoidBrambleOwnershipData::handleBreak);
        NeoForge.EVENT_BUS.addListener((AddServerReloadListenersEvent event) -> {
            event.addListener(Identifier.fromNamespaceAndPath(MOD_ID, "rituals"), RitualManager.INSTANCE);
            event.addListener(Identifier.fromNamespaceAndPath(MOD_ID, "machine_recipes"), MachineRecipeManager.INSTANCE);
            event.addListener(Identifier.fromNamespaceAndPath(MOD_ID, "custom_brews"), CustomBrewDefinitionManager.INSTANCE);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                ConnectedGlyphChunkRefresh.queue(level, event.getChunk().getPos());
                if (event.isNewChunk()) {
                    com.kadamitas.warlockery.world.WildernessSites.queue(level, event.getChunk().getPos());
                    com.kadamitas.warlockery.dream.DreamSites.queue(level, event.getChunk().getPos());
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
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
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            EquipmentSetEffects.tick(event.getEntity());
            InfernalPactEffects.tick(event.getEntity());
            MarriageRuntime.tick(event.getEntity());
            if (event.getEntity() instanceof ServerPlayer player) {
                ImpContractRuntime.tick(player);
                Fortunes.tick(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> EquipmentSetEffects.applyOffensiveEquipment(event));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingIncomingDamageEvent event) ->
            DollItem.protectWornArmor(event.getEntity(), event.getSource(), event.getAmount()));
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event) -> {
            if (event.getNewDamage() > 0 && event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                com.kadamitas.warlockery.item.BatBallItem.dropOnHit(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event) -> CreatureCombat.handleDamage(event));
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event) -> EquipmentSetEffects.handleDamage(event));
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event) -> FancifulCharmRuntime.handleDamage(event));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) -> {
            if (HandOfDeathItem.attack(event.getEntity(), event.getTarget())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.ServerChatEvent event) ->
            HomewardSlippersItem.chant(event.getPlayer(), event.getRawText()));
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event) -> RitualWardData.handleDamage(event));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, DollItem::handleDamage);
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.LeftClickBlock event) -> {
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
                DollItem.protectHeldTool(event.getEntity());
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            DollItem.protectHeldTool(event.getEntity());
            final var player = event.getEntity();
            if (!player.isSpectator() && com.kadamitas.warlockery.item.SympatheticVialItem.sampleBed(
                    player, event.getItemStack(), event.getPos())) {
                event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem event) -> DollItem.protectHeldTool(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((LivingGetProjectileEvent event) -> EquipmentSetEffects.handleGetProjectile(event));
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> EquipmentSetEffects.handleEntityJoinLevel(event));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> SeerCovenRuntime.handleDeath(event));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> FlyingBroomItem.handleDeath(event));
        NeoForge.EVENT_BUS.addListener((EntityTickEvent.Pre event) -> {
            if (event.getEntity() instanceof net.minecraft.world.entity.LivingEntity living
                    && living.level() instanceof ServerLevel level) {
                BranchDomination.tick(level, living);
                FortuneEncounters.tick(level, living);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent event) -> {
            if (event.getEntity() instanceof net.minecraft.world.entity.Mob mob && event.getNewAboutToBeSetTarget() != null
                    && (BranchDomination.protects(mob, event.getNewAboutToBeSetTarget())
                        || EquipmentSetEffects.robesPreventTargeting(mob, event.getNewAboutToBeSetTarget()))) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((EntityTickEvent.Post event) -> HexRuntime.tick(event));
        NeoForge.EVENT_BUS.addListener((EntityTickEvent.Post event) -> WarlockVillagerFarming.handleTick(event));
        NeoForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Finish event) -> CustomBrewRuntime.handleFinishUse(event));
        NeoForge.EVENT_BUS.addListener((LivingDropsEvent event) -> ResourceInteractionEvents.handleDrops(event));
        NeoForge.EVENT_BUS.addListener((LivingDropsEvent event) -> HexRuntime.handleDrops(event));
        NeoForge.EVENT_BUS.addListener((LivingDropsEvent event) -> PriorIncarnationRuntime.handleDrops(event));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PriorIncarnationRuntime::handleExpiration);
        NeoForge.EVENT_BUS.addListener((ProjectileImpactEvent event) -> ResourceInteractionEvents.handleProjectileImpact(event));
        NeoForge.EVENT_BUS.addListener((PlayerWakeUpEvent event) -> DreamWeaverRuntime.handleWake(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> HexState.copyAfterClone(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> Fortunes.copyAfterClone(event.getOriginal(), event.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> FlyingBroomItem.handleLogin(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> MirrorDisguise.migrate(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> FlyingBroomItem.handleLogout(event));
        LOGGER.info("Loading Warlockery for Minecraft 26.3 on NeoForge");
    }

}
