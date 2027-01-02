package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.block.CoffinBlock;
import com.kadamitas.warlockery.block.CoffinRest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.3 checks for AbstractBedBlock directly. Its two-part property cannot read the legacy
 * single-block coffins. Supply just the missing bed operations for a player at a coffin.
 */
@Mixin(LivingEntity.class)
abstract class CoffinSleeperMixin {
    @Shadow
    private void setPosToBed(final double height, final BlockPos pos) {
        throw new AssertionError();
    }

    @Inject(method = "startSleeping", at = @At("HEAD"), cancellable = true)
    private void warlockery$lieDown(final BlockPos pos, final CallbackInfoReturnable<Boolean> ci) {
        if (!((Object) this instanceof Player player)) return;
        final var state = player.level().getBlockState(pos);
        if (!CoffinRest.canLieDown(state)) return;
        if (player.isPassenger()) player.stopRiding();
        setPosToBed(CoffinRest.mattress(state), pos);
        if (player.level() instanceof ServerLevel level) CoffinRest.occupy(level, pos, state);
        player.setPose(Pose.SLEEPING);
        player.setSleepingPos(pos);
        player.setDeltaMovement(Vec3.ZERO);
        player.needsSync = true;
        ci.setReturnValue(true);
    }

    @Inject(method = "setPosToBed(Lnet/minecraft/core/BlockPos;)Z", at = @At("HEAD"), cancellable = true)
    private void warlockery$positionSleeper(final BlockPos pos, final CallbackInfoReturnable<Boolean> ci) {
        if (!((Object) this instanceof Player player)) return;
        final var state = player.level().getBlockState(pos);
        if (!CoffinRest.canLieDown(state)) return;
        setPosToBed(CoffinRest.mattress(state), pos);
        ci.setReturnValue(true);
    }

    @Inject(method = "checkBedExists", at = @At("HEAD"), cancellable = true)
    private void warlockery$checkCoffin(final CallbackInfoReturnable<Boolean> ci) {
        if (!((Object) this instanceof Player player)) return;
        final var pos = player.getSleepingPos().orElse(null);
        if (pos != null && CoffinRest.canLieDown(player.level().getBlockState(pos))) ci.setReturnValue(true);
    }

    @Inject(method = "getBedOrientation", at = @At("HEAD"), cancellable = true)
    private void warlockery$coffinOrientation(final CallbackInfoReturnable<Direction> ci) {
        if (!((Object) this instanceof Player player)) return;
        final var pos = player.getSleepingPos().orElse(null);
        if (pos == null) return;
        final var state = player.level().getBlockState(pos);
        if (state.getBlock() instanceof CoffinBlock) ci.setReturnValue(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
    }

    @Inject(method = "stopSleeping", at = @At("HEAD"))
    private void warlockery$standUp(final CallbackInfo ci) {
        if (!((Object) this instanceof Player player) || !(player.level() instanceof ServerLevel level)) return;
        final var pos = player.getSleepingPos().orElse(null);
        if (pos == null || !level.isLoaded(pos) || !(level.getBlockState(pos).getBlock() instanceof CoffinBlock)) return;
        CoffinRest.release(level, pos);
        final Vec3 exit = CoffinRest.findRespawnPosition(level, pos, player.getYRot())
            .orElseGet(() -> Vec3.atBottomCenterOf(pos.above()).add(0.0, 0.1, 0.0));
        player.setPos(exit);
        final Vec3 look = Vec3.atBottomCenterOf(pos).subtract(exit);
        player.setYRot((float) Math.toDegrees(Math.atan2(look.z, look.x)) - 90.0F);
        player.setXRot(0.0F);
    }
}
