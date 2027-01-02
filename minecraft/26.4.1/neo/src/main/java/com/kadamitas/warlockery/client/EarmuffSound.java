package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;

final class EarmuffSound {
    private static boolean dampened;

    private EarmuffSound() {}

    static void tick(final Minecraft minecraft) {
        final var player = minecraft.player;
        final boolean wearing = player != null && player.getItemBySlot(EquipmentSlot.HEAD)
            .is(WarlockeryTags.Items.SOUND_DAMPENING_ARMOR);
        if (wearing == dampened) return;
        dampened = wearing;
        // Runtime gain is independent of the player's saved sound sliders.
        for (final var channel : SoundSource.values()) {
            minecraft.getSoundManager().updateCategoryVolume(channel, wearing ? 0.0F : 1.0F);
        }
    }
}
