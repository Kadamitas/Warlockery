package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.fetish.FetishBlock;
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
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderAvatarEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Warlockery.MOD_ID, value = Dist.CLIENT)
public final class WarlockeryClient {
    private static WolfFormAvatarRenderer wolfFormAvatarRenderer;
    private static WerewolfFormAvatarRenderer werewolfFormAvatarRenderer;

    private WarlockeryClient() {
    }

    @SubscribeEvent
    public static void onCoffinChunkLoad(final net.minecraftforge.event.level.ChunkEvent.Load event) {
        if (event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel
            && event.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk) {
            CoffinRenderer.restoreMissingLids(chunk);
        }
    }

    @SubscribeEvent
    public static void registerRenderers(final net.minecraftforge.registries.RegisterEvent registration) {
        final var event = new ClientRegistrations(registration);
        if (registration.getRegistryKey().equals(net.minecraft.client.core.registries.ClientRegistries.MENU_SCREEN)) {
            ModMenus.MACHINES.values().forEach(type -> event.registerMenu(type.get(), MachineScreen::new));
            event.registerMenu(ModMenus.DOLL_SHELF.get(), DollShelfScreen::new);
            return;
        }
        if (registration.getRegistryKey().equals(net.minecraft.client.core.registries.ClientRegistries.BLOCK_ENTITY_RENDERER)) {
            registerBlockRenderers(event);
            return;
        }
        if (!registration.getRegistryKey().equals(net.minecraft.client.core.registries.ClientRegistries.ENTITY_RENDERER)) return;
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

    private static void registerBlockRenderers(final ClientRegistrations event) {
        event.registerBlockEntityRenderer(ModBlockEntities.MAGIC_MACHINE.get(), MachineOverlayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WOLF_TRAP.get(), WolfTrapOverlayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ALTAR.get(), AltarOverlayRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CIRCLE_HEART.get(), CircleHeartRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DOLL_SHELF.get(), DollShelfRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RELIC.get(), RelicRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.COFFIN.get(), CoffinRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.REFILLING_CHEST.get(), RefillingChestRenderer::new);
    }

    @SubscribeEvent
    public static void addPlayerLayers(final EntityRenderersEvent.AddLayers event) {
        wolfFormAvatarRenderer = new WolfFormAvatarRenderer(event.getContext());
        werewolfFormAvatarRenderer = new WerewolfFormAvatarRenderer(event.getContext());
    }

    @SubscribeEvent
    public static boolean renderWolfAvatar(final RenderAvatarEvent.Pre event) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (wolfFormAvatarRenderer == null
            || werewolfFormAvatarRenderer == null
            || minecraft.level == null
            || !(minecraft.level.getEntity(event.getState().id) instanceof AbstractClientPlayer player)) {
            return false;
        }
        return switch (PlayerWolfVisualState.shape(player.getUUID())) {
            case WOLF -> {
                wolfFormAvatarRenderer.submitAvatar(
                    player,
                    event.getState(),
                    event.getPoseStack(),
                    event.getNodeCollector(),
                    event.getCameraState()
                );
                yield true;
            }
            case WOLFMAN -> {
                werewolfFormAvatarRenderer.submitAvatar(
                    player,
                    event.getState(),
                    event.getPoseStack(),
                    event.getNodeCollector(),
                    event.getCameraState()
                );
                yield true;
            }
            case HUMAN -> false;
        };
    }

    @SubscribeEvent
    public static boolean renderTransformedFirstPersonArm(final RenderHandEvent event) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (event.getHand() != InteractionHand.MAIN_HAND
            || !event.getItemStack().isEmpty()
            || minecraft.player == null
            || minecraft.player.isInvisible()
            || minecraft.player.isScoping()
            || wolfFormAvatarRenderer == null
            || werewolfFormAvatarRenderer == null) {
            return false;
        }
        return switch (PlayerWolfVisualState.shape(minecraft.player.getUUID())) {
            case WOLF -> {
                wolfFormAvatarRenderer.submitFirstPersonArm(
                    minecraft.player,
                    event.getPoseStack(),
                    event.getNodeCollector(),
                    event.getPackedLight(),
                    minecraft.player.getMainArm(),
                    event.getSwingProgress(),
                    event.getEquipProgress()
                );
                yield true;
            }
            case WOLFMAN -> {
                werewolfFormAvatarRenderer.submitFirstPersonArm(
                    minecraft.player,
                    event.getPoseStack(),
                    event.getNodeCollector(),
                    event.getPackedLight(),
                    minecraft.player.getMainArm(),
                    event.getSwingProgress(),
                    event.getEquipProgress()
                );
                yield true;
            }
            case HUMAN -> false;
        };
    }

    @SubscribeEvent
    public static void registerKeyMappings(final RegisterKeyMappingsEvent event) {
        SupernaturalControls.register(event);
        BroomControls.register(event);
        event.register(ManualExplainControls.EXPLAIN);
    }

    @SubscribeEvent
    public static boolean explainItemKey(final net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre event) {
        return ManualExplainControls.keyPressed(event.getScreen(), event.getInfo());
    }

    @SubscribeEvent
    public static boolean explainItemMouse(final net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Pre event) {
        return ManualExplainControls.mousePressed(event.getScreen(), event.getButton());
    }

    @SubscribeEvent
    public static void explainItemHint(final net.minecraftforge.event.entity.player.ItemTooltipEvent event) {
        ManualExplainControls.addHint(event.getItemStack(), event.getToolTip());
    }

    @SubscribeEvent
    public static void registerBlockColors(final RegisterColorHandlersEvent.Block event) {
        event.register(java.util.List.of((BlockTintSource) state ->
            net.minecraft.util.CommonColors.TEXTURE_TINT_COLORS.pick(state.getValue(FetishBlock.ROBE))
        ), ModBlocks.ALL.get("scarecrow").get());
        event.register(java.util.List.of((BlockTintSource) state -> 0xFFFF0033),
            ModBlocks.ALL.get("abyssal_portal").get());
        for (String id : com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock.IDS) {
            event.register(java.util.List.of((BlockTintSource) state -> ChalkPalette.color(id)), ModBlocks.ALL.get(id).get());
        }
    }

    @SubscribeEvent
    public static void beforeInput(final TickEvent.ClientTickEvent.Pre event) {
        CrystalBallView.beforeInput(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static boolean onScreenOpening(final net.minecraftforge.client.event.ScreenEvent.Opening event) {
        if (event.getNewScreen() != null) CrystalBallView.cancel(Minecraft.getInstance());
        return false;
    }

    @SubscribeEvent
    public static void onKey(final net.minecraftforge.client.event.InputEvent.Key event) {
        if (event.getKey() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE
                && event.getAction() == com.mojang.blaze3d.platform.InputConstants.PRESS) {
            CrystalBallView.cancel(Minecraft.getInstance());
        }
    }

    @SubscribeEvent
    public static void clientTick(final TickEvent.ClientTickEvent.Post event) {
        SupernaturalControls.tick(event);
        BroomControls.tick(event);
        CrystalBallView.tick(Minecraft.getInstance());
        EarmuffSound.tick(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void suppressPreyDriveInput(final MovementInputUpdateEvent event) {
        PreyDriveControls.suppressMovement(event);
    }

    @SubscribeEvent
    public static void clientLogin(final ClientPlayerNetworkEvent.LoggingIn event) {
        RecipeViewerCatalogSync.beginConnection(event.getConnection());
    }

    @SubscribeEvent
    public static void clientTagsUpdated(final net.minecraftforge.event.TagsUpdatedEvent event) {
        if (event.getUpdateCause() == net.minecraftforge.event.TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
            RecipeViewerRefreshSignal.publish();
        }
    }

    @SubscribeEvent
    public static void clientLogout(final ClientPlayerNetworkEvent.LoggingOut event) {
        CrystalBallView.reset(Minecraft.getInstance());
        RecipeViewerCatalogSync.disconnect(event.getConnection());
        PlayerWolfVisualState.clear();
        ClientSupernaturalState.clear();
        SupernaturalStatusOverlay.clear();
    }

    @SubscribeEvent
    public static void addHudLayers(final AddGuiOverlayLayersEvent event) {
        if (event.getLayeredDraw().getName().equals(ForgeLayeredDraw.VANILLA_ROOT)) {
            event.getLayeredDraw().addAbove(
                ForgeLayeredDraw.HOTBAR_AND_DECOS,
                VampireBloodHud.LAYER,
                ForgeLayeredDraw.HEALTH_BAR,
                VampireBloodHud::extract
            );
            event.getLayeredDraw().add(
                ForgeLayeredDraw.PRE_SLEEP_STACK,
                DollStatusOverlay.LAYER,
                DollStatusOverlay::extract
            );
            event.getLayeredDraw().add(
                ForgeLayeredDraw.PRE_SLEEP_STACK,
                SupernaturalStatusOverlay.LAYER,
                SupernaturalStatusOverlay::extract
            );
        }
    }
}
