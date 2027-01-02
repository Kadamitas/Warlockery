package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.item.divination.Fortunes.Fate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

final class FortuneTerrain {
    private FortuneTerrain() {}

    static boolean harvest(final ServerPlayer player, final Fate fate, final long age,
                           final BlockPos pos, final BlockState state) {
        final boolean stone = state.is(Blocks.STONE);
        final boolean matches = switch (fate) {
            case COAL -> state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE) || (stone && age > 36000);
            case IRON -> state.is(BlockTags.IRON_ORES) || (stone && age > 36000);
            case DIAMOND, EMERALD -> stone;
            case TREASURE -> pos.getY() > player.level().getMinY() + 6 && (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT)
                || state.is(Blocks.SAND) || state.is(Blocks.MYCELIUM));
            default -> false;
        };
        if (!matches) return false;
        final int due = fate == Fate.IRON ? 1212 : fate == Fate.TREASURE ? 1210 : 1208;
        final var random = player.getRandom();
        if (random.nextDouble() >= (age > due ? 0.05 : 0.01)) return false;
        if (fate == Fate.TREASURE) return bury(player, pos.below());
        final ItemStack bonus = switch (fate) {
            case COAL -> new ItemStack(Items.COAL, 11 + random.nextInt(10));
            case IRON -> new ItemStack(Blocks.IRON_ORE, 9 + random.nextInt(12));
            case DIAMOND -> new ItemStack(Items.DIAMOND);
            case EMERALD -> new ItemStack(Items.EMERALD);
            default -> throw new IllegalStateException("Unexpected mining fortune " + fate);
        };
        Block.popResource(player.level(), pos, bonus);
        return true;
    }

    private static boolean bury(final ServerPlayer player, final BlockPos pos) {
        final ServerLevel level = player.level();
        for (final Direction direction : Direction.values()) {
            if (direction == Direction.UP) continue;
            final BlockPos neighbor = pos.relative(direction);
            if (!level.isLoaded(neighbor) || level.isEmptyBlock(neighbor)) return false;
        }
        if (!MagicBlockProtection.mayReplace(level, pos, player) || level.getBlockEntity(pos) != null
            || !level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState())) return false;
        if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return false;
        chest.setLootTable(BuiltInLootTables.ABANDONED_MINESHAFT);
        chest.setLootTableSeed(player.getRandom().nextLong());
        chest.setChanged();
        return true;
    }

    static boolean collapse(final ServerPlayer player, final boolean wet) {
        final var level = player.level();
        final BlockPos floor = player.blockPosition().below();
        // Measure clearance from the build floor, which can now be below zero.
        if (floor.getY() <= level.getMinY() + (wet ? 5 : 8)
            || (wet && level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, floor))) {
            return false;
        }
        final BlockPos min = floor.offset(-1, wet ? -2 : -5, -1);
        final BlockPos max = floor.offset(1, 0, 1);
        // Check the whole pit before exposing a single protected block or inventory.
        for (final BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!level.isLoaded(pos)) return false;
            final BlockState state = level.getBlockState(pos);
            if (pos.getY() == floor.getY() && !state.is(BlockTags.DIRT)) return false;
            if ((!state.isAir() || wet) && !MagicBlockProtection.mayExcavate(level, pos, player)) return false;
        }
        final BlockState fill = (wet ? Blocks.WATER : Blocks.AIR).defaultBlockState();
        for (final BlockPos pos : BlockPos.betweenClosed(min, max)) {
            level.setBlockAndUpdate(pos, pos.getY() == floor.getY() ? Blocks.GRAVEL.defaultBlockState() : fill);
        }
        return true;
    }
}
