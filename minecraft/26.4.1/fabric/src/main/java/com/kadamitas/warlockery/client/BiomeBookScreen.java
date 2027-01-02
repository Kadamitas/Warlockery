package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.item.BiomeNoteState;
import com.kadamitas.warlockery.item.manual.BiomeBookSelection;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class BiomeBookScreen extends Screen {
    private final List<Identifier> biomes;
    private int page;

    private BiomeBookScreen(final List<Identifier> biomes, final int selected) {
        super(Component.translatable("item.warlockery.bookbiomes2"));
        this.biomes = biomes;
        this.page = Math.max(0, selected);
    }

    static boolean openIfCrouching(final Minecraft client) {
        final var player = client.player;
        if (player == null || client.level == null || !player.isShiftKeyDown()) return false;
        final var stack = BiomeBookSelection.extended(player.getMainHandItem())
            ? player.getMainHandItem() : player.getOffhandItem();
        if (!BiomeBookSelection.extended(stack)) return false;
        final var ids = client.level.registryAccess().lookupOrThrow(Registries.BIOME).keySet().stream().sorted().toList();
        if (ids.isEmpty()) return false;
        client.gui.setScreen(new BiomeBookScreen(ids, BiomeNoteState.read(stack).map(ids::indexOf).orElse(0)));
        return true;
    }

    @Override
    protected void init() {
        final int x = width / 2;
        final int y = height / 2;
        addRenderableWidget(Button.builder(Component.literal("<"), button -> turn(-1))
            .bounds(x - 142, y - 12, 24, 24).build());
        addRenderableWidget(Button.builder(BiomeNoteState.displayName(biomes.get(page)), button -> {
            final var player = Minecraft.getInstance().player;
            if (player != null) player.connection.sendCommand("warlockery biome_page " + biomes.get(page));
            onClose();
        }).bounds(x - 114, y - 12, 228, 24).build());
        addRenderableWidget(Button.builder(Component.literal(">"), button -> turn(1))
            .bounds(x + 118, y - 12, 24, 24).build());
        addRenderableWidget(Button.builder(Component.translatable("book.pageIndicator", page + 1, biomes.size()),
            button -> turn(1)).bounds(x - 65, y + 17, 130, 20).build());
    }

    private void turn(final int delta) {
        page = Math.floorMod(page + delta, biomes.size());
        rebuildWidgets();
    }
}
