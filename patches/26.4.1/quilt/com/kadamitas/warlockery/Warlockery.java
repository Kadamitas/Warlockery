package com.kadamitas.warlockery;

import com.kadamitas.warlockery.block.glyph.ConnectedGlyphChunkRefresh;
import com.kadamitas.warlockery.command.WarlockeryTestCommands;
import com.kadamitas.warlockery.compat.fabric.FabricEnergyCompatibility;
import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.dream.DreamSites;
import com.kadamitas.warlockery.fabric.WarlockeryFabricEvents;
import com.kadamitas.warlockery.fabric.WarlockeryWorldGeneration;
import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModChunkTickets;
import com.kadamitas.warlockery.registry.ModCreativeTabs;
import com.kadamitas.warlockery.registry.ModEffects;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModFluids;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.ModMenus;
import com.kadamitas.warlockery.registry.ModRecipeSerializers;
import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.registry.ModVillagers;
import com.kadamitas.warlockery.world.WildernessSites;
import com.mojang.logging.LogUtils;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.slf4j.Logger;

public final class Warlockery implements ModInitializer {
    public static final String MOD_ID = "warlockery";
    public static final Logger LOGGER = LogUtils.getLogger();

    @Override
    public void onInitialize() {
        WarlockeryConfig.initialize();
        CommandRegistrationCallback.EVENT
            .register((dispatcher, registryAccess, environment) -> WarlockeryTestCommands.register(dispatcher));
        WarlockeryEntityData.initialize();
        ModNetwork.init();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> ModNetwork.queueRecipeViewerCatalog(server, List.of(handler.getPlayer())));
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) {
                ModNetwork.queueRecipeViewerCatalog(server, server.getPlayerList().getPlayers());
            }
        });
        FabricEnergyCompatibility.initialize();
        ModFluids.register();
        ModEntities.register();
        ModEffects.register();
        ModItems.registerSpawnEggs(ModEntities.ALL);
        ModBlocks.register();
        ModItems.register();
        ModVillagers.register();
        ModSounds.register();
        ModMenus.register();
        ModBlockEntities.register();
        ModChunkTickets.register();
        ModCreativeTabs.register();
        ModRecipeSerializers.register();
        WarlockeryWorldGeneration.initialize();
        WarlockeryFabricEvents.initialize();
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, newChunk) -> {
            ConnectedGlyphChunkRefresh.queue(level, chunk.getPos());
            if (newChunk) {
                WildernessSites.queue(level, chunk.getPos());
                DreamSites.queue(level, chunk.getPos());
            }
        });
        ServerTickEvents.END_LEVEL_TICK.register(ConnectedGlyphChunkRefresh::tick);
        LOGGER.info("Loading Warlockery for Minecraft 26.4.1 on Quilt");
    }
}
