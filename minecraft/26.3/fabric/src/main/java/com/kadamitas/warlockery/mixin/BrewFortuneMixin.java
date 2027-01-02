package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.brew.BrewFortune;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
abstract class BrewFortuneMixin {
    @Inject(method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;"
        + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;"
        + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemInstance;)Ljava/util/List;",
        at = @At("RETURN"), cancellable = true)
    private static void warlockery$applyHarvestFortune(final BlockState state, final ServerLevel level,
                                                       final BlockPos pos, final @Nullable BlockEntity blockEntity,
                                                       final @Nullable Entity breaker, final ItemInstance tool,
                                                       final CallbackInfoReturnable<List<ItemStack>> callback) {
        if (blockEntity == null && !callback.getReturnValue().isEmpty()) {
            final var replacement = BrewFortune.reroll(level, pos, state, breaker, tool);
            if (replacement != null) {
                callback.setReturnValue(replacement);
            }
        }
    }
}
