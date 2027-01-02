package com.kadamitas.warlockery.mixin.client;

import com.kadamitas.warlockery.client.CoffinPose;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
abstract class CoffinPoseStateMixin implements CoffinPose {
    @Unique private boolean warlockery$inCoffin;

    @Override
    public boolean warlockery$inCoffin() {
        return warlockery$inCoffin;
    }

    @Override
    public void warlockery$setInCoffin(final boolean inCoffin) {
        warlockery$inCoffin = inCoffin;
    }
}
