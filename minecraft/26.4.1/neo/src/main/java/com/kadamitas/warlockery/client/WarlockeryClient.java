package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.fetish.FetishBlock;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.compat.neoforge.WarlockeryFluidClient;
import com.kadamitas.warlockery.compat.viewer.RecipeViewerCatalogSync;
import com.kadamitas.warlockery.compat.viewer.RecipeViewerRefreshSignal;
import com.kadamitas.warlockery.entity.CreatureVisualProfile;
import com.kadamitas.warlockery.item.manual.ManualScreenBridge;
import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModMenus;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.ClientRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn;
import net.neoforged.neoforge.event.TagsUpdatedEvent.ClientPacketReceived;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.TippableArrowRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.CommonColors;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.BlockTintSources;
import net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "warlockery", dist = Dist.CLIENT)
public final class WarlockeryClient {
    private static WolfFormAvatarRenderer wolfFormAvatarRenderer;
    private static WerewolfFormAvatarRenderer werewolfFormAvatarRenderer;

    public WarlockeryClient(IEventBus modBus) {
        modBus.addListener(WarlockeryClient::registerClientEntries);
        modBus.addListener(WarlockeryClient::addPlayerLayers);
        modBus.addListener(WarlockeryClient::registerKeyMappings);
        modBus.addListener(WarlockeryClient::registerBlockColors);
        modBus.addListener(WarlockeryClient::addHudLayers);
        modBus.addListener(WarlockeryFluidClient::registerModels);
        modBus.addListener(ModNetwork::registerClientPayloadHandlers);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel) {
                CoffinRenderer.restoreMissingLids(event.getChunk());
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Pre event) -> CrystalBallView.beforeInput(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.Opening event) -> {
            if (event.getNewScreen() != null) CrystalBallView.cancel(Minecraft.getInstance());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.InputEvent.Key event) -> {
            if (event.getKey() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE
                    && event.getAction() == com.mojang.blaze3d.platform.InputConstants.PRESS) {
                CrystalBallView.cancel(Minecraft.getInstance());
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre event) -> {
            if (ManualExplainControls.keyPressed(event.getScreen(), event.getKeyEvent())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre event) -> {
            if (ManualExplainControls.mousePressed(event.getScreen(), event.getButton())) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) ->
            ManualExplainControls.addHint(event.getItemStack(), event.getToolTip()));
        NeoForge.EVENT_BUS.addListener(WarlockeryClient::clientTick);
        NeoForge.EVENT_BUS.addListener(PreyDriveControls::suppressMovement);
        NeoForge.EVENT_BUS.addListener(WarlockeryClient::renderWolfAvatar);
        NeoForge.EVENT_BUS.addListener(WarlockeryClient::renderTransformedFirstPersonArm);
        NeoForge.EVENT_BUS.addListener(WarlockeryClient::clientLogout);
        NeoForge.EVENT_BUS.addListener((LoggingIn event) -> RecipeViewerCatalogSync.beginConnection(event.getConnection()));
        NeoForge.EVENT_BUS.addListener((ClientPacketReceived event) -> RecipeViewerRefreshSignal.publish());
        ClientSupernaturalState.register();
    }

    // Client registries can open before the corresponding game objects are bound.
    private static void registerClientEntries(RegisterEvent registration) {
        var key = registration.getRegistryKey();
        var event = new ClientRegistrations(registration);
        if (key.equals(ClientRegistries.MENU_SCREEN)) {
            registerMenuScreens(event);
        } else if (key.equals(ClientRegistries.BLOCK_ENTITY_RENDERER)) {
            registerBlockRenderers(event);
        } else if (key.equals(ClientRegistries.ENTITY_RENDERER)) {
            registerRenderers(event);
        }
    }

    public static void registerRenderers(ClientRegistrations event) {
        ModNetwork.setClientCatalogHandler(RecipeViewerCatalogSync::accept);
        ManualScreenBridge.setOpenHandler(ManualScreen::open);
        ModNetwork.setClientScreenHandler(payload -> ManualScreen.openOrUpdateRitual(payload.center(), payload.options(), payload.mayOpen()));
        ModNetwork.setClientDollHandler(DollStatusOverlay::activate);
        ModNetwork.setClientSupernaturalHandler(payload -> {
            SupernaturalStatusOverlay.update(payload);
            ClientSupernaturalState.update(payload);
        });
        ModNetwork.setClientPlayerWolfVisualHandler(PlayerWolfVisualState::update);
        ModNetwork.setClientTintHandler(BrewTintState::update);
        event.registerEntityRenderer(ModEntities.BROOM.getId(), BroomEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.VILLAGE_GUARD.getId(), VillageGuardRenderer::new);
        event.registerEntityRenderer(ModEntities.MIRROR_FOLLOWER.getId(), MirrorFollowerRenderer::new);
        event.registerEntityRenderer(ModEntities.VILLAGE_GUARD_ARROW.getId(), TippableArrowRenderer::new);
        event.registerEntityRenderer(ModEntities.HUNT_SPEAR.getId(), HuntSpearRenderer::new);
        event.registerEntityRenderer(ModEntities.POLTERGEIST_DEBRIS.getId(), PoltergeistDebrisRenderer::new);
        event.<com.kadamitas.warlockery.item.replication.ReplicationCharge>registerEntityRenderer(ModEntities.REPLICATION_CHARGE.getId(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.<com.kadamitas.warlockery.item.SunCharge>registerEntityRenderer(ModEntities.SUN_CHARGE.getId(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.BRANCH_BOLT.getId(), NoopRenderer::new);
        TexturedCreatureRenderers.registerNami(event, ModEntities.NAMI.getId());
        CreatureVisualProfile glassVisual = CreatureVisualProfile.forKind(ModEntities.kindFor("glass_doppelganger"));
        TexturedCreatureRenderers.registerArcane(
            event, ModEntities.ALL.get("glass_doppelganger").getId(), CreatureModelProfile.forEntity("glass_doppelganger", glassVisual)
        );
        DedicatedCreatureRenderers.registerAll(event);
    }

    private static void registerBlockRenderers(ClientRegistrations event) {
        event.registerBlockEntityRenderer(ModBlockEntities.MAGIC_MACHINE.getId(), MachineOverlayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WOLF_TRAP.getId(), WolfTrapOverlayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ALTAR.getId(), AltarOverlayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CIRCLE_HEART.getId(), CircleHeartRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DOLL_SHELF.getId(), DollShelfRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RELIC.getId(), RelicRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.COFFIN.getId(), CoffinRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.REFILLING_CHEST.getId(), RefillingChestRenderer::new);
    }

    public static void addPlayerLayers(AddLayers event) {
        wolfFormAvatarRenderer = new WolfFormAvatarRenderer(event.getContext());
        werewolfFormAvatarRenderer = new WerewolfFormAvatarRenderer(event.getContext());
    }

    private static void renderWolfAvatar(Pre<?> event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (wolfFormAvatarRenderer != null
            && werewolfFormAvatarRenderer != null
            && minecraft.level != null
            && minecraft.level.getEntity((event.getRenderState()).id) instanceof AbstractClientPlayer player) {
            CameraRenderState cameraState = new CameraRenderState();
            minecraft.gameRenderer.mainCamera().extractRenderState(cameraState, minecraft.getDeltaTracker());
            switch (PlayerWolfVisualState.shape(player.getUUID())) {
                case WOLF:
                    wolfFormAvatarRenderer.submitAvatar(
                        player, event.getRenderState(), event.getPoseStack(), event.getSubmitNodeCollector(), cameraState
                    );
                    break;
                case WOLFMAN:
                    werewolfFormAvatarRenderer.submitAvatar(
                        player, event.getRenderState(), event.getPoseStack(), event.getSubmitNodeCollector(), cameraState
                    );
                    break;
                case HUMAN:
                    return;
            }

            event.setCanceled(true);
        }
    }

    private static void renderTransformedFirstPersonArm(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        AvatarRenderState avatar = event.getPlayerState().avatarRenderState;
        if (event.getHand() == InteractionHand.MAIN_HAND
            && event.getItemStack().isEmpty()
            && minecraft.player != null
            && avatar != null
            && !avatar.isInvisible
            && !event.getPlayerState().firstPersonHandsAndItems.isScoping
            && wolfFormAvatarRenderer != null
            && werewolfFormAvatarRenderer != null) {
            switch (PlayerWolfVisualState.shape(minecraft.player.getUUID())) {
                case WOLF:
                    wolfFormAvatarRenderer.submitFirstPersonArm(
                        minecraft.player,
                        event.getPoseStack(),
                        event.getSubmitNodeCollector(),
                        event.getPackedLight(),
                        avatar.mainArm,
                        event.getSwingProgress(),
                        event.getEquipProgress()
                    );
                    break;
                case WOLFMAN:
                    werewolfFormAvatarRenderer.submitFirstPersonArm(
                        minecraft.player,
                        event.getPoseStack(),
                        event.getSubmitNodeCollector(),
                        event.getPackedLight(),
                        avatar.mainArm,
                        event.getSwingProgress(),
                        event.getEquipProgress()
                    );
                    break;
                case HUMAN:
                    return;
            }

            event.setCanceled(true);
        }
    }

    private static void clientLogout(LoggingOut event) {
        CrystalBallView.reset(Minecraft.getInstance());
        RecipeViewerCatalogSync.disconnect(event.getConnection());
        PlayerWolfVisualState.clear();
        ClientSupernaturalState.clear();
        SupernaturalStatusOverlay.clear();
    }

    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        SupernaturalControls.register(event);
        BroomControls.register(event);
        event.register(ManualExplainControls.EXPLAIN);
    }

    public static void registerBlockColors(BlockTintSources event) {
        event.register(
            List.of(state -> CommonColors.TEXTURE_TINT_COLORS.pick(state.getValue(FetishBlock.ROBE))), ModBlocks.ALL.get("scarecrow").get()
        );
        event.register(List.of(state -> -65485), ModBlocks.ALL.get("abyssal_portal").get());

        for (String id : ConnectedGlyphBlock.IDS) {
            event.register(List.of(state -> ChalkPalette.color(id)), ModBlocks.ALL.get(id).get());
        }
    }

    public static void registerMenuScreens(ClientRegistrations event) {
        ModMenus.MACHINES.values().forEach(type -> event.register(type.getId(), MachineScreen::new));
        event.register(ModMenus.DOLL_SHELF.getId(), DollShelfScreen::new);
    }

    public static void clientTick(Post event) {
        SupernaturalControls.tick(event);
        BroomControls.tick(event);
        CrystalBallView.tick(Minecraft.getInstance());
        EarmuffSound.tick(Minecraft.getInstance());
    }

    public static void addHudLayers(RegisterHudLayersEvent event) {
        event.registerAbove(VanillaHudLayers.FOOD_LEVEL, VampireBloodHud.LAYER, VampireBloodHud::extract);
        event.registerBelow(VanillaHudLayers.SLEEP_OVERLAY, DollStatusOverlay.LAYER, DollStatusOverlay::extract);
        event.registerBelow(VanillaHudLayers.SLEEP_OVERLAY, SupernaturalStatusOverlay.LAYER, SupernaturalStatusOverlay::extract);
    }
}
