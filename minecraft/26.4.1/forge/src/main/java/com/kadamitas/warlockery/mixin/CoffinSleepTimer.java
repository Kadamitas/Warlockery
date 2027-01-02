package com.kadamitas.warlockery.mixin;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Player.class)
public interface CoffinSleepTimer {
    // A normal wake leaves this at 100 for the fade. Every new coffin vote must start at zero.
    @Accessor("sleepCounter")
    void warlockery$setSleepCounter(int ticks);
}
