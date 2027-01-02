package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.fetish.FetishBlock;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = Warlockery.MOD_ID, dist = Dist.CLIENT)
public final class WarlockeryClient {
    private static WolfFormAvatarRenderer wolfFormAvatarRenderer;
    private static WerewolfFormAvatarRenderer werewolfFormAvatarRenderer;

    public WarlockeryClient(final IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel) {
                CoffinRenderer.restoreMissingLids(event.getChunk());
            }
        });
        modBus.addListener(WarlockeryClient::registerRenderers);
        modBus.addListener(WarlockeryClient::addPlayerLayers);
        modBus.addListener(WarlockeryClient::registerKeyMappings);
        modBus.addListener(WarlockeryClient::registerBlockColors);
        modBus.addListener(WarlockeryClient::registerMenuScreens);
        modBus.addListener(WarlockeryClient::addHudLayers);
        modBus.addListener(WarlockeryFluidClient::registerModels);
        modBus.addListener(ModNetwork::registerClientPayloadHandlers);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> CrystalBallView.beforeInput(Minecraft.getInstance()));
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
        NeoForge.EVENT_BUS.addListener((MovementInputUpdateEvent event) ->
            PreyDriveControls.suppressMovement(event));
        NeoForge.EVENT_BUS.addListener((RenderPlayerEvent.Pre<?> event) -> renderWolfAvatar(event));
        NeoForge.EVENT_BUS.addListener((RenderHandEvent event) -> renderTransformedFirstPersonArm(event));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clientLogout(event));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) ->
            RecipeViewerCatalogSync.beginConnection(event.getConnection()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.TagsUpdatedEvent.ClientPacketReceived event) ->
            RecipeViewerRefreshSignal.publish());
        ClientSupernaturalState.register();
    }

    public static void registerRenderers(final EntityRenderersEvent.RegisterRenderers event) {
        ModNetwork.setClientCatalogHandler(RecipeViewerCatalogSync::accept);
        ManualScreenBridge.setOpenHandler(ManualScreen::open);
        ModNetwork.setClientScreenHandler(payload ->
            ManualScreen.openOrUpdateRitual(payload.center(), payload.options(), payload.mayOpen()));
        ModNetwork.setClientDollHandler(DollStatusOverlay::activate);
        ModNetwork.setClientSupernaturalHandler(payload -> {
            SupernaturalStatusOverlay.update(payload);
            ClientSupernaturalState.update(payload);
        });
        ModNetwork.setClientPlayerWolfVisualHandler(PlayerWolfVisualState::update);
        ModNetwork.setClientTintHandler(BrewTintState::update);
        event.registerBlockEntityRenderer(ModBlockEntities.MAGIC_MACHINE.get(), MachineOverlayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WOLF_TRAP.get(), WolfTrapOverlayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ALTAR.get(), AltarOverlayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CIRCLE_HEART.get(), CircleHeartRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DOLL_SHELF.get(), DollShelfRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RELIC.get(), RelicRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.COFFIN.get(), CoffinRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.REFILLING_CHEST.get(), RefillingChestRenderer::new);
        event.registerEntityRenderer(ModEntities.BROOM.get(), BroomEntityRenderer::new);
        event.registerEntityRenderer(ModEntities.VILLAGE_GUARD.get(), VillageGuardRenderer::new);
        event.registerEntityRenderer(ModEntities.MIRROR_FOLLOWER.get(), MirrorFollowerRenderer::new);
        event.registerEntityRenderer(ModEntities.VILLAGE_GUARD_ARROW.get(), net.minecraft.client.renderer.entity.TippableArrowRenderer::new);
        event.registerEntityRenderer(ModEntities.HUNT_SPEAR.get(), HuntSpearRenderer::new);
        event.registerEntityRenderer(ModEntities.POLTERGEIST_DEBRIS.get(), PoltergeistDebrisRenderer::new);
        event.registerEntityRenderer(ModEntities.REPLICATION_CHARGE.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.SUN_CHARGE.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.BRANCH_BOLT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        TexturedCreatureRenderers.registerNami(event, ModEntities.NAMI.get());
        final CreatureVisualProfile glassVisual = CreatureVisualProfile.forKind(
            ModEntities.kindFor("glass_doppelganger")
        );
        TexturedCreatureRenderers.registerArcane(
            event,
            ModEntities.ALL.get("glass_doppelganger").get(),
            CreatureModelProfile.forEntity("glass_doppelganger", glassVisual)
        );
        DedicatedCreatureRenderers.registerAll(event);
    }

    public static void addPlayerLayers(final EntityRenderersEvent.AddLayers event) {
        wolfFormAvatarRenderer = new WolfFormAvatarRenderer(event.getContext());
        werewolfFormAvatarRenderer = new WerewolfFormAvatarRenderer(event.getContext());
    }

    private static void renderWolfAvatar(final RenderPlayerEvent.Pre<?> event) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (wolfFormAvatarRenderer == null
            || werewolfFormAvatarRenderer == null
            || minecraft.level == null
            || !(minecraft.level.getEntity(event.getRenderState().id) instanceof AbstractClientPlayer player)) {
            return;
        }
        final CameraRenderState cameraState = new CameraRenderState();
        minecraft.gameRenderer.mainCamera().extractRenderState(cameraState, minecraft.getDeltaTracker());
        switch (PlayerWolfVisualState.shape(player.getUUID())) {
            case WOLF -> wolfFormAvatarRenderer.submitAvatar(
                player,
                event.getRenderState(),
                event.getPoseStack(),
                event.getSubmitNodeCollector(),
                cameraState
            );
            case WOLFMAN -> werewolfFormAvatarRenderer.submitAvatar(
                player,
                event.getRenderState(),
                event.getPoseStack(),
                event.getSubmitNodeCollector(),
                cameraState
            );
            case HUMAN -> {
                return;
            }
        }
        event.setCanceled(true);
    }

    private static void renderTransformedFirstPersonArm(final RenderHandEvent event) {
        final Minecraft minecraft = Minecraft.getInstance();
        final var avatar = event.getPlayerState().avatarRenderState;
        if (event.getHand() != InteractionHand.MAIN_HAND
            || !event.getItemStack().isEmpty()
            || minecraft.player == null
            || avatar == null
            || avatar.isInvisible
            || event.getPlayerState().firstPersonHandsAndItems.isScoping
            || wolfFormAvatarRenderer == null
            || werewolfFormAvatarRenderer == null) {
            return;
        }
        switch (PlayerWolfVisualState.shape(minecraft.player.getUUID())) {
            case WOLF -> wolfFormAvatarRenderer.submitFirstPersonArm(
                minecraft.player,
                event.getPoseStack(),
                event.getSubmitNodeCollector(),
                event.getPackedLight(),
                avatar.mainArm,
                event.getSwingProgress(),
                event.getEquipProgress()
            );
            case WOLFMAN -> werewolfFormAvatarRenderer.submitFirstPersonArm(
                minecraft.player,
                event.getPoseStack(),
                event.getSubmitNodeCollector(),
                event.getPackedLight(),
                avatar.mainArm,
                event.getSwingProgress(),
                event.getEquipProgress()
            );
            case HUMAN -> {
                return;
            }
        }
        event.setCanceled(true);
    }

    private static void clientLogout(final ClientPlayerNetworkEvent.LoggingOut event) {
        CrystalBallView.reset(Minecraft.getInstance());
        RecipeViewerCatalogSync.disconnect(event.getConnection());
        PlayerWolfVisualState.clear();
        ClientSupernaturalState.clear();
        SupernaturalStatusOverlay.clear();
    }

    public static void registerKeyMappings(final RegisterKeyMappingsEvent event) {
        SupernaturalControls.register(event);
        BroomControls.register(event);
        event.register(ManualExplainControls.EXPLAIN);
    }

    public static void registerBlockColors(final RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(java.util.List.of((BlockTintSource) state ->
            state.getValue(FetishBlock.ROBE).getTextureDiffuseColor()
        ), ModBlocks.ALL.get("scarecrow").get());
        event.register(java.util.List.of((BlockTintSource) state -> 0xFFFF0033),
            ModBlocks.ALL.get("abyssal_portal").get());
        for (String id : com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock.IDS) {
            event.register(java.util.List.of((BlockTintSource) state -> ChalkPalette.color(id)), ModBlocks.ALL.get(id).get());
        }
    }

    public static void registerMenuScreens(final RegisterMenuScreensEvent event) {
        ModMenus.MACHINES.values().forEach(type -> event.register(type.get(), MachineScreen::new));
        event.register(ModMenus.DOLL_SHELF.get(), DollShelfScreen::new);
    }

    public static void clientTick(final ClientTickEvent.Post event) {
        SupernaturalControls.tick(event);
        BroomControls.tick(event);
        CrystalBallView.tick(Minecraft.getInstance());
        EarmuffSound.tick(Minecraft.getInstance());
    }

    public static void addHudLayers(final RegisterGuiLayersEvent event) {
        event.registerAbove(
            VanillaGuiLayers.FOOD_LEVEL,
            VampireBloodHud.LAYER,
            VampireBloodHud::extract
        );
        event.registerBelow(
            VanillaGuiLayers.SLEEP_OVERLAY,
            DollStatusOverlay.LAYER,
            DollStatusOverlay::extract
        );
        event.registerBelow(
            VanillaGuiLayers.SLEEP_OVERLAY,
            SupernaturalStatusOverlay.LAYER,
            SupernaturalStatusOverlay::extract
        );
    }
}
