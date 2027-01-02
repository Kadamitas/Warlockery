package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.block.CoffinBlock;
import com.kadamitas.warlockery.block.CoffinRest;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge calls the vanilla bed exit search for custom beds too. Use our dry, safe exit for coffins. */
@Mixin(AbstractBedBlock.class)
abstract class CoffinSleeperMixin {
    @Inject(method = "findStandUpPosition", at = @At("HEAD"), cancellable = true)
    private static void warlockery$coffinExit(final EntityType<?> type, final CollisionGetter world,
                                              final BlockPos pos, final Direction facing, final float yaw,
                                              final CallbackInfoReturnable<Optional<Vec3>> callback) {
        if (type == EntityTypes.PLAYER && world instanceof ServerLevel level
            && level.getBlockState(pos).getBlock() instanceof CoffinBlock) {
            callback.setReturnValue(CoffinRest.findRespawnPosition(level, pos, yaw));
        }
    }
}
