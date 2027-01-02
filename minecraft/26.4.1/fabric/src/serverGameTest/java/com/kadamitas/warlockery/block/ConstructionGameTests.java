package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

public final class ConstructionGameTests {
    private ConstructionGameTests() {}

    private static Block block(final String id) {
        return ModBlocks.ALL.get(id).get();
    }

    private static Item item(final String id) {
        return ModItems.ALL.get(id).get();
    }

    private static void expect(
        final GameTestHelper helper, final String id, final int count, final int width, final Item... ingredients
    ) {
        final var level = helper.getLevel();
        final List<ItemStack> grid = new ArrayList<>();
        for (Item item : ingredients) {
            grid.add(item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item));
        }
        final CraftingInput input = CraftingInput.of(width, ingredients.length / width, grid);
        final var holder = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
        helper.assertTrue(holder.isPresent(), "Missing native recipe for " + id);
        final var result = holder.orElseThrow().value().assemble(input);
        helper.assertTrue(result.is(block(id).asItem()) && result.getCount() == count,
            "Expected " + count + " " + id + ", got " + result);
    }

    private static void stairs(final GameTestHelper helper, final String id, final Item base) {
        expect(helper, id, 4, 3, base, Items.AIR, Items.AIR, base, base, Items.AIR, base, base, base);
    }

    private static void stockade(final GameTestHelper helper, final String id, final Item log) {
        expect(helper, id, 9, 3, Items.AIR, log, Items.AIR, log, item("ingredient_exhale_of_the_horned_one"),
            log, log, log, log);
        final var state = block(id).defaultBlockState();
        helper.assertTrue(state.getBlock() instanceof StockadeBlock && state.is(BlockTags.WOODEN_FENCES),
            id + " needs fence connections and a pointed top");
    }

    public static void buildingVariantsAndRecipes(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(7, 4, 7));
        for (String wood : List.of("rowan", "alder", "hawthorn")) {
            final Item plank = item(wood + "_planks");
            stairs(helper, "stairswood" + wood, plank);
            final String id = wood + "_slab";
            expect(helper, id, 6, 3, plank, plank, plank);
            final var single = block(id).defaultBlockState();
            helper.assertTrue(single.is(BlockTags.WOODEN_SLABS) && single.getValue(SlabBlock.TYPE) == SlabType.BOTTOM,
                id + " is a native wooden slab");
            final var both = single.setValue(SlabBlock.TYPE, SlabType.DOUBLE);
            final var drops = Block.getDrops(both, level, pos, null, null, ItemStack.EMPTY);
            helper.assertTrue(drops.stream().allMatch(s -> s.is(item(id))) &&
                drops.stream().mapToInt(ItemStack::getCount).sum() == 2, "Two matching slabs should drop from " + id);
            stockade(helper, wood + "_stockade", item(wood + "_log"));
        }
        stockade(helper, "stockade", Items.OAK_LOG);
        stockade(helper, "spruce_stockade", Items.SPRUCE_LOG);
        stockade(helper, "birch_stockade", Items.BIRCH_LOG);
        stockade(helper, "jungle_stockade", Items.JUNGLE_LOG);
        stockade(helper, "acacia_stockade", Items.ACACIA_LOG);
        stockade(helper, "dark_oak_stockade", Items.DARK_OAK_LOG);
        final var post = block("spruce_stockade").defaultBlockState();
        level.setBlockAndUpdate(pos, post);
        helper.assertTrue(Math.abs(post.getShape(level, pos).max(Direction.Axis.Y) - 0.9) < 0.0001,
            "An isolated stake has a lower outline than an ordinary fence");
        level.setBlockAndUpdate(pos.east(), block("alder_stockade").defaultBlockState());
        final var row = level.getBlockState(pos);
        helper.assertTrue(row.getValue(BlockStateProperties.EAST)
            && Math.abs(row.getShape(level, pos).max(Direction.Axis.X) - 0.95) < 0.0001
            && Math.abs(row.getCollisionShape(level, pos).max(Direction.Axis.Y) - 0.9) < 0.0001,
            "A straight row connects different logs and can be jumped onto");
        level.setBlockAndUpdate(pos.north(), block("rowan_stockade").defaultBlockState());
        final var crossing = level.getBlockState(pos);
        helper.assertTrue(crossing.getShape(level, pos).max(Direction.Axis.Y) == 1.0
            && crossing.getCollisionShape(level, pos).max(Direction.Axis.Y) == 1.0,
            "Intersecting rows bring both the outline and collision up to a full block");
        final var cow = helper.spawn(EntityTypes.COW, new BlockPos(8, 6, 9));
        final float before = cow.getHealth();
        post.getBlock().stepOn(level, pos, post, cow);
        helper.assertTrue(cow.getHealth() == before - 3.0F, "Stockade contact must damage a living creature");
        stairs(helper, "snowstairs", Items.SNOW_BLOCK);
        final Item layer = Items.SNOW;
        expect(helper, "snowslab", 6, 3, layer, layer, layer, layer, layer, layer);
        expect(helper, "snowpressureplate", 1, 2, Items.SNOW_BLOCK, Items.SNOW_BLOCK);
        final var plate = block("snowpressureplate").defaultBlockState();
        final BlockPos floor = pos.south(3);
        level.setBlockAndUpdate(floor.below(), Blocks.SNOW_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(floor, plate);
        final var dropped = helper.spawnItem(Items.STICK, new BlockPos(7, 4, 10));
        plate.entityInside(level, floor, dropped, InsideBlockEffectApplier.NOOP, true);
        helper.assertTrue(level.getBlockState(floor).getValue(BlockStateProperties.POWERED),
            "A dropped item should trigger the snow plate without slippers");
        helper.succeed();
    }

    public static void shadedGlassTracksPower(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(10, 5, 10));
        for (DyeColor dye : DyeColor.values()) {
            final String id = dye.getName() + "_shaded_glass";
            final Item g = Items.STAINED_GLASS.pick(dye);
            expect(helper, id, 8, 3, g, g, g, g, Items.REDSTONE, g, g, g, g);
            final var clear = block(id).defaultBlockState();
            level.setBlockAndUpdate(pos, clear);
            helper.assertTrue(clear.propagatesSkylightDown() && clear.getLightDampening() == 0
                && clear.getLightEmission() == 0, id + " must start clear without emitting light");
            level.setBlockAndUpdate(pos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            final var dark = level.getBlockState(pos);
            helper.assertTrue(dark.is(block(id)) && dark.getValue(BlockStateProperties.POWERED)
                && dark.getLightDampening() == 15 && !dark.propagatesSkylightDown(), id + " must darken in place");
            level.removeBlock(pos.west(), false);
            helper.assertTrue(level.getBlockState(pos) == clear, id + " lost its dye when power stopped");
        }
        level.setBlockAndUpdate(pos, block("shadedglass").defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        helper.assertTrue(level.getBlockState(pos).is(block("shadedglass_active")), "Existing glass still darkens");
        level.removeBlock(pos.above(), false);
        helper.assertTrue(level.getBlockState(pos).is(block("shadedglass")), "Existing glass still clears");
        helper.succeed();
    }
}
