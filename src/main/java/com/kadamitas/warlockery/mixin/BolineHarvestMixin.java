package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.item.BolineItem;
import com.kadamitas.warlockery.item.ResourceCompatibilityTags;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Block.class)
abstract class BolineHarvestMixin {
    // The vanilla shear predicate checks the item ID. Only substitute the loot tool, so the
    // normal break and loot hooks still run once, with the Boline's enchantments intact.
    @ModifyVariable(
        method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;"
            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemInstance;)Ljava/util/List;",
        at = @At("HEAD"), argsOnly = true
    )
    private static ItemInstance warlockery$bolineLoot(final ItemInstance tool, final BlockState state) {
        if (tool instanceof ItemStack stack && stack.getItem() instanceof BolineItem
            && (state.is(Blocks.COBWEB) || state.is(ResourceCompatibilityTags.Blocks.BOLINE_SHEARABLES))) {
            return stack.transmuteCopy(Items.SHEARS, 1);
        }
        return tool;
    }
}
