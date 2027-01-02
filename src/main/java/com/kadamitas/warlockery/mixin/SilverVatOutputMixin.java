package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.block.MagicMachineBlock;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fabric has no equivalent of Forge's block-entity neighbor change callback. */
@Mixin(Level.class)
abstract class SilverVatOutputMixin {
    @Inject(method = "updateNeighbourForOutputSignal", at = @At("HEAD"))
    private void warlockery$observeSidedOutput(final BlockPos pos, final Block block, final CallbackInfo ci) {
        if (!(block instanceof EntityBlock) || !((Object) this instanceof ServerLevel level) || !level.isLoaded(pos)
            || !(level.getBlockEntity(pos) instanceof WorldlyContainer)) return;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            final BlockPos adjacent = pos.relative(direction);
            if (level.isLoaded(adjacent) && level.getBlockState(adjacent).getBlock() instanceof MagicMachineBlock
                && level.getBlockEntity(adjacent) instanceof MagicMachineBlockEntity machine) {
                machine.neighborOutputChanged(level, pos);
            }
        }
    }
}
