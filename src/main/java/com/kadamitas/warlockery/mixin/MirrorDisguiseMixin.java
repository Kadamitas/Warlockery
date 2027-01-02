package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.block.MirrorDisguise;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class MirrorDisguiseMixin implements MirrorDisguise.Wearer {
    @Unique private static final String WARLOCKERY_MIRROR_KEY = "warlockery:mirror_disguise";
    @Unique private static final EntityDataAccessor<ResolvableProfile> WARLOCKERY_MIRROR_PROFILE =
        SynchedEntityData.defineId(Player.class, EntityDataSerializers.RESOLVABLE_PROFILE);

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void warlockery$defineMirrorProfile(final SynchedEntityData.Builder builder, final CallbackInfo ci) {
        builder.define(WARLOCKERY_MIRROR_PROFILE, MirrorDisguise.NONE);
    }

    @Override
    public ResolvableProfile warlockery$mirrorProfile() {
        return ((Player) (Object) this).getEntityData().get(WARLOCKERY_MIRROR_PROFILE);
    }

    @Override
    public void warlockery$setMirrorProfile(final ResolvableProfile profile) {
        ((Player) (Object) this).getEntityData().set(WARLOCKERY_MIRROR_PROFILE, profile);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void warlockery$saveMirrorProfile(final ValueOutput output, final CallbackInfo ci) {
        final ResolvableProfile profile = warlockery$mirrorProfile();
        if (profile.name().isPresent()) output.store(WARLOCKERY_MIRROR_KEY, ResolvableProfile.CODEC, profile);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void warlockery$loadMirrorProfile(final ValueInput input, final CallbackInfo ci) {
        final var profile = input.read(WARLOCKERY_MIRROR_KEY, ResolvableProfile.CODEC);
        warlockery$setMirrorProfile(profile.orElseGet(() -> MirrorDisguise.migrate((Player) (Object) this)));
    }
}
