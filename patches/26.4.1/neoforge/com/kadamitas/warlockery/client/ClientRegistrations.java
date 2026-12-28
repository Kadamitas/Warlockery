package com.kadamitas.warlockery.client;

import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.registries.RegisterEvent;

// A registry value has a single identity. Constructor references can be shared by
// the JVM, so even two IDs using the same renderer or screen need separate values.
record ClientRegistrations(RegisterEvent event) {
    <T extends Entity> void registerEntityRenderer(Identifier id, EntityRendererProvider<T> provider) {
        event.register(ClientRegistries.ENTITY_RENDERER, id, () -> new EntityRendererProvider<T>() {
            @Override
            public EntityRenderer<T, ?> create(EntityRendererProvider.Context context) {
                return provider.create(context);
            }
        });
    }

    <T extends BlockEntity, S extends BlockEntityRenderState> void registerBlockEntityRenderer(
        Identifier id, BlockEntityRendererProvider<T, S> provider
    ) {
        event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, id, () -> new BlockEntityRendererProvider<T, S>() {
            @Override
            public BlockEntityRenderer<T, S> create(BlockEntityRendererProvider.Context context) {
                return provider.create(context);
            }
        });
    }

    <T extends AbstractContainerMenu, U extends Screen & MenuAccess<T>> void register(Identifier id, ScreenConstructor<T, U> constructor) {
        event.register(ClientRegistries.MENU_SCREEN, id, () -> new ScreenConstructor<T, U>() {
            @Override
            public U create(T menu, Inventory inventory, Component title) {
                return constructor.create(menu, inventory, title);
            }
        });
    }
}
