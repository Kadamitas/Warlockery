package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

final class MirrorSounds {
    private MirrorSounds() {}

    static void refusal(final ServerLevel level, final Vec3 at) {
        play(level, at, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.RECORDS);
    }

    static void crossing(final ServerLevel level, final Vec3 at) {
        play(level, at, ModSounds.MIRROR_SPLASH.get(), SoundSource.NEUTRAL);
    }

    static void play(final ServerLevel level, final Vec3 at, final SoundEvent sound, final SoundSource category) {
        final float pitch = 0.4F / (0.8F + (float) level.getRandom().nextDouble() * 0.4F);
        level.playSound(null, at.x, at.y, at.z, sound, category, 0.5F, pitch);
    }
}
