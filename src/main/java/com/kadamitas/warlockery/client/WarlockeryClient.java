package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.fetish.FetishBlock;
import com.kadamitas.warlockery.entity.CreatureVisualProfile;
import com.kadamitas.warlockery.item.manual.ManualScreenBridge;
import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModFluids;
import com.kadamitas.warlockery.registry.ModMenus;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderingRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;

public final class WarlockeryClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ModNetwork.init();
        ModClientNetwork.init();
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> CoffinRenderer.restoreMissingLids(chunk));
        // Fabric supplies the same renderer context for both vanilla player model variants.
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (type == EntityTypes.PLAYER) {
                WolfFormAvatarRenderBridge.initialize(context);
            }
        });
        ManualScreenBridge.setOpenHandler(ManualScreen::open);
        ModMenus.MACHINES.values().forEach(type -> MenuScreens.register(type.get(), MachineScreen::new));
        MenuScreens.register(ModMenus.DOLL_SHELF.get(), DollShelfScreen::new);
        BlockEntityRenderers.register(ModBlockEntities.MAGIC_MACHINE.get(), MachineOverlayRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.WOLF_TRAP.get(), WolfTrapOverlayRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.ALTAR.get(), AltarOverlayRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.CIRCLE_HEART.get(), CircleHeartRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.DOLL_SHELF.get(), DollShelfRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.RELIC.get(), RelicRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.COFFIN.get(), CoffinRenderer::new);
        BlockEntityRenderers.register(ModBlockEntities.REFILLING_CHEST.get(), RefillingChestRenderer::new);
        EntityRenderers.register(ModEntities.BROOM.get(), BroomEntityRenderer::new);
        EntityRenderers.register(ModEntities.VILLAGE_GUARD.get(), VillageGuardRenderer::new);
        EntityRenderers.register(ModEntities.MIRROR_FOLLOWER.get(), MirrorFollowerRenderer::new);
        EntityRenderers.register(ModEntities.VILLAGE_GUARD_ARROW.get(), net.minecraft.client.renderer.entity.TippableArrowRenderer::new);
        EntityRenderers.register(ModEntities.HUNT_SPEAR.get(), HuntSpearRenderer::new);
        EntityRenderers.register(ModEntities.POLTERGEIST_DEBRIS.get(), PoltergeistDebrisRenderer::new);
        EntityRenderers.register(ModEntities.REPLICATION_CHARGE.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        EntityRenderers.register(ModEntities.SUN_CHARGE.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        EntityRenderers.register(ModEntities.BRANCH_BOLT.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        TexturedCreatureRenderers.registerNami(ModEntities.NAMI.get());
        final CreatureVisualProfile glassVisual = CreatureVisualProfile.forKind(
            ModEntities.kindFor("glass_doppelganger")
        );
        TexturedCreatureRenderers.registerArcane(
            ModEntities.ALL.get("glass_doppelganger").get(),
            CreatureModelProfile.forEntity("glass_doppelganger", glassVisual)
        );
        DedicatedCreatureRenderers.registerAll();
        SupernaturalControls.register();
        BroomControls.register();
        ManualExplainControls.register();
        BlockColorRegistry.register(
            List.of((BlockTintSource) state -> state.getValue(FetishBlock.ROBE).getTextureDiffuseColor()),
            ModBlocks.ALL.get("scarecrow").get()
        );
        BlockColorRegistry.register(java.util.List.of((BlockTintSource) state -> 0xFFFF0033),
            ModBlocks.ALL.get("abyssal_portal").get());
        for (String id : com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock.IDS) {
            BlockColorRegistry.register(java.util.List.of((BlockTintSource) state -> ChalkPalette.color(id)), ModBlocks.ALL.get(id).get());
        }
        ModFluids.families().forEach(WarlockeryClient::registerFluidRenderer);
        ClientTickEvents.START_CLIENT_TICK.register(PreyDriveControls::tick);
        ClientTickEvents.START_CLIENT_TICK.register(CrystalBallView::beforeInput);
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.BEFORE_INIT.register(
            (minecraft, screen, width, height) -> CrystalBallView.cancel(minecraft));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register(
            (minecraft, level) -> CrystalBallView.reset(minecraft));
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            SupernaturalControls.tick(minecraft);
            BroomControls.tick(minecraft);
            CrystalBallView.tick(minecraft);
            EarmuffSound.tick(minecraft);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, minecraft) -> {
            CrystalBallView.reset(minecraft);
            PreyDriveControls.disconnect();
            ClientSupernaturalState.clear();
            PlayerWolfVisualState.clear();
        });
        HudElementRegistry.replaceElement(
            VanillaHudElements.FOOD_BAR,
            vanillaFood -> (graphics, deltaTracker) -> {
                if (!VampireBloodHud.extract(graphics, deltaTracker)) {
                    vanillaFood.extractRenderState(graphics, deltaTracker);
                }
            }
        );
        HudElementRegistry.attachElementBefore(
            VanillaHudElements.SLEEP,
            SupernaturalStatusOverlay.LAYER,
            SupernaturalStatusOverlay::extract
        );
        HudElementRegistry.attachElementBefore(
            VanillaHudElements.SLEEP,
            DollStatusOverlay.LAYER,
            DollStatusOverlay::extract
        );
    }

    private static void registerFluidRenderer(final ModFluids.RenderFamily family) {
        FluidRenderingRegistry.register(
            family.source().get(),
            family.flowing().get(),
            new FluidModel.Unbaked(
                new Material(family.stillTexture()),
                new Material(family.flowingTexture()),
                new Material(Identifier.withDefaultNamespace("block/water_overlay")),
                BlockTintSources.constant(family.tint())
            )
        );
    }
}
