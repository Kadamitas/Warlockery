package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.block.fetish.FetishBlock;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.entity.CreatureVisualProfile;
import com.kadamitas.warlockery.item.manual.ManualScreenBridge;
import com.kadamitas.warlockery.menu.MachineMenu;
import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModFluids;
import com.kadamitas.warlockery.registry.ModMenus;
import com.kadamitas.warlockery.registry.ModFluids.RenderFamily;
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
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.client.renderer.block.FluidModel.Unbaked;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.TippableArrowRenderer;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.util.CommonColors;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;

public final class WarlockeryClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ModNetwork.init();
        ModClientNetwork.init();
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> CoffinRenderer.restoreMissingLids(chunk));
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (type == EntityTypes.PLAYER) {
                WolfFormAvatarRenderBridge.initialize(context);
            }
        });
        ManualScreenBridge.setOpenHandler(ManualScreen::open);
        // One constructor instance per menu ID, even when the screen class is shared.
        ModMenus.MACHINES.values().forEach(type -> registerMenu(type.get(),
            new ScreenConstructor<MachineMenu, MachineScreen>() {
                @Override
                public MachineScreen create(MachineMenu menu, Inventory inventory, Component title) {
                    return new MachineScreen(menu, inventory, title);
                }
            }));
        registerMenu(ModMenus.DOLL_SHELF.get(), DollShelfScreen::new);
        registerBlockRenderer(ModBlockEntities.MAGIC_MACHINE.get(), MachineOverlayRenderer::new);
        registerBlockRenderer(ModBlockEntities.WOLF_TRAP.get(), WolfTrapOverlayRenderer::new);
        registerBlockRenderer(ModBlockEntities.ALTAR.get(), AltarOverlayRenderer::new);
        registerBlockRenderer(ModBlockEntities.CIRCLE_HEART.get(), CircleHeartRenderer::new);
        registerBlockRenderer(ModBlockEntities.DOLL_SHELF.get(), DollShelfRenderer::new);
        registerBlockRenderer(ModBlockEntities.RELIC.get(), RelicRenderer::new);
        registerBlockRenderer(ModBlockEntities.COFFIN.get(), CoffinRenderer::new);
        registerBlockRenderer(ModBlockEntities.REFILLING_CHEST.get(), RefillingChestRenderer::new);
        registerRenderer(ModEntities.BROOM.get(), BroomEntityRenderer::new);
        registerRenderer(ModEntities.VILLAGE_GUARD.get(), VillageGuardRenderer::new);
        registerRenderer(ModEntities.MIRROR_FOLLOWER.get(), MirrorFollowerRenderer::new);
        registerRenderer(ModEntities.VILLAGE_GUARD_ARROW.get(), TippableArrowRenderer::new);
        registerRenderer(ModEntities.HUNT_SPEAR.get(), HuntSpearRenderer::new);
        registerRenderer(ModEntities.POLTERGEIST_DEBRIS.get(), PoltergeistDebrisRenderer::new);
        registerRenderer(ModEntities.REPLICATION_CHARGE.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        registerRenderer(ModEntities.SUN_CHARGE.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        registerRenderer(ModEntities.BRANCH_BOLT.get(), NoopRenderer::new);
        TexturedCreatureRenderers.registerNami(ModEntities.NAMI.get());
        CreatureVisualProfile glassVisual = CreatureVisualProfile.forKind(ModEntities.kindFor("glass_doppelganger"));
        TexturedCreatureRenderers.registerArcane(
            (EntityType<?>)ModEntities.ALL.get("glass_doppelganger").get(), CreatureModelProfile.forEntity("glass_doppelganger", glassVisual)
        );
        DedicatedCreatureRenderers.registerAll();
        SupernaturalControls.register();
        BroomControls.register();
        ManualExplainControls.register();
        BlockColorRegistry.register(
            List.of(state -> CommonColors.TEXTURE_TINT_COLORS.pick(state.getValue(FetishBlock.ROBE))), new Block[]{ModBlocks.ALL.get("scarecrow").get()}
        );
        BlockColorRegistry.register(List.of(state -> -65485), new Block[]{ModBlocks.ALL.get("abyssal_portal").get()});

        for (String id : ConnectedGlyphBlock.IDS) {
            BlockColorRegistry.register(List.of(state -> ChalkPalette.color(id)), new Block[]{ModBlocks.ALL.get(id).get()});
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
        HudElementRegistry.replaceElement(VanillaHudElements.FOOD_BAR, vanillaFood -> graphics -> {
            if (!VampireBloodHud.extract(graphics, graphics.deltaTracker())) {
                vanillaFood.extractRenderState(graphics);
            }
        });
        HudElementRegistry.attachElementBefore(
            VanillaHudElements.SLEEP, SupernaturalStatusOverlay.LAYER, graphics -> SupernaturalStatusOverlay.extract(graphics, graphics.deltaTracker())
        );
        HudElementRegistry.attachElementBefore(
            VanillaHudElements.SLEEP, DollStatusOverlay.LAYER, graphics -> DollStatusOverlay.extract(graphics, graphics.deltaTracker())
        );
    }

    private static <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void registerMenu(
        MenuType<M> type, ScreenConstructor<M, U> screen
    ) {
        Registry.register(BuiltInClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(type), screen);
    }

    private static <T extends Entity> void registerRenderer(EntityType<? extends T> type, EntityRendererProvider<T> provider) {
        Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(type), provider);
    }

    private static <T extends BlockEntity, S extends BlockEntityRenderState> void registerBlockRenderer(
        BlockEntityType<? extends T> type, BlockEntityRendererProvider<T, S> provider
    ) {
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type), provider);
    }

    private static void registerFluidRenderer(RenderFamily family) {
        Unbaked model = new Unbaked(
            new Material(family.stillTexture()),
            new Material(family.flowingTexture()),
            new Material(Identifier.withDefaultNamespace("block/water_overlay")),
            BlockTintSources.constant(family.tint())
        );
        FluidRenderingRegistry.register(family.source().get(), model);
    }
}
