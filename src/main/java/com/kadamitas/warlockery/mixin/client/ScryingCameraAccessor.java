package com.kadamitas.warlockery.mixin.client;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Camera.class)
public interface ScryingCameraAccessor {
    @Accessor("eyeHeight")
    void warlockery$setEyeHeight(float height);

    @Accessor("eyeHeightOld")
    void warlockery$setOldEyeHeight(float height);
}
