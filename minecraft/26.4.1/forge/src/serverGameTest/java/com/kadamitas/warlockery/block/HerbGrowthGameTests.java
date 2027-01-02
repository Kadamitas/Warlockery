package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ContentCatalog;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class HerbGrowthGameTests {
    private static final BlockPos BED = new BlockPos(5, 2, 8);
    private static final List<Herb> HERBS = List.of(
        new Herb("artichoke", "seedsartichoke", "ingredient_artichoke"),
        new Herb("belladonna", "seedsbelladonna", "ingredient_belladonna"),
        new Herb("garlicplant", "garlic", "garlic"),
        new Herb("mandrake", "seedsmandrake", "ingredient_mandrake_root"),
        new Herb("dreamroot", "seedsdreamroot", "seedsdreamroot"),
        new Herb("snowbell", "seedssnowbell", "snowball"),
        new Herb("wolfsbane", "seedswolfsbane", "ingredient_wolfsbane"),
        new Herb("wormwood", "seedswormwood", "ingredient_wormwood")
    );

    private record Herb(String crop, String seed, String produce) {}

    private HerbGrowthGameTests() {}

    public static void growthBonemealAndHarvest(final GameTestHelper helper) {
        helper.assertTrue(ContentCatalog.CROPS.size() == HERBS.size()
            && HERBS.stream().allMatch(herb -> ContentCatalog.CROPS.contains(herb.crop())), "cover every herb");
        for (int i = 0; i < HERBS.size(); i++) helper.setBlock(BED.east(i * 2).above(2), Blocks.GLOWSTONE);

        // Wait for lighting before planting. The whole growth check then runs within one server
        // tick, so ambient random ticks cannot interleave with the controlled growth rolls.
        helper.startSequence().thenWaitUntil(() -> {
            for (int i = 0; i < HERBS.size(); i++) {
                final BlockPos pos = helper.absolutePos(BED.east(i * 2));
                helper.assertTrue(helper.getLevel().getMaxLocalRawBrightness(pos.above()) >= 9, "waiting for grow lights");
            }
        }).thenExecute(() -> {
            for (int i = 0; i < HERBS.size(); i++) checkHerb(helper, BED.east(i * 2), HERBS.get(i));
        }).thenSucceed();
    }

    private static void checkHerb(final GameTestHelper helper, final BlockPos relative, final Herb herb) {
        final var level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(relative);
        final var wet = Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7);
        final boolean aquatic = herb.crop().equals("artichoke");
        final boolean twoStems = herb.crop().equals("wormwood");
        final int maturity = switch (herb.crop()) {
            case "wolfsbane" -> 7;
            case "garlicplant" -> 5;
            default -> 4;
        };
        helper.setBlock(relative.below(), wet);
        final var crop = (CropBlock) ModBlocks.ALL.get(herb.crop()).get();
        if (aquatic) {
            helper.assertTrue(!crop.defaultBlockState().canSurvive(level, pos), "artichokes need still water");
            helper.setBlock(relative.below(), Blocks.WATER);
        }
        final Item seed = ModItems.ALL.get(herb.seed()).get();
        final Item produce = herb.produce().equals("snowball") ? Items.SNOWBALL : ModItems.ALL.get(herb.produce()).get();
        final ItemStack planting = new ItemStack(seed);
        // The water item ray trace targets the air cell above a source. Ordinary seeds target the soil.
        final var use = new UseOnContext(level, null, InteractionHand.MAIN_HAND, planting,
            new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, aquatic ? pos : pos.below(), false));
        if (aquatic) ((BlockItem) seed).place(new BlockPlaceContext(use));
        else seed.useOn(use);
        final var fresh = level.getBlockState(pos);
        helper.assertTrue(fresh.is(crop) && fresh.getValue(CropBlock.AGE) == 0 && planting.isEmpty(),
            herb.seed() + " must plant one age-zero crop on its substrate");
        fresh.randomTick(level, pos, new GrowthRolls(true));
        helper.assertTrue(level.getBlockState(pos) == fresh, "a failed growth roll must leave the crop unchanged");

        final GrowthRolls success = new GrowthRolls(false);
        for (int age = 0; age < maturity; age++) {
            final var state = level.getBlockState(pos);
            final var immature = Block.getDrops(state, level, pos, null, null, ItemStack.EMPTY);
            helper.assertTrue(immature.size() == 1 && immature.getFirst().is(seed)
                && immature.getFirst().getCount() == 1, herb.crop() + " age " + age + " must return only its seed");
            state.randomTick(level, pos, success);
            helper.assertValueEqual(level.getBlockState(pos).getValue(CropBlock.AGE), age + 1,
                herb.crop() + " cannot skip a stage on a successful random tick");
        }
        final var mature = level.getBlockState(pos);
        mature.randomTick(level, pos, success);
        helper.assertTrue(mature.isRandomlyTicking() == twoStems && level.getBlockState(pos) == mature,
            herb.crop() + " must stop advancing at age " + maturity);
        if (twoStems) {
            helper.assertTrue(level.getBlockState(pos.above()) == fresh, "a mature Wormwood grows an upper shoot");
            helper.setBlock(relative.above(), Blocks.AIR);
        }

        helper.setBlock(relative, fresh);
        final ItemStack meal = new ItemStack(Items.BONE_MEAL, 8);
        while (level.getBlockState(pos).getValue(CropBlock.AGE) < maturity && !meal.isEmpty()) {
            final int before = meal.getCount();
            helper.assertTrue(BoneMealItem.growCrop(meal, level, pos) && meal.getCount() == before - 1,
                herb.crop() + " must accept and consume bone meal");
        }
        helper.assertTrue(level.getBlockState(pos) == mature && !BoneMealItem.growCrop(meal, level, pos),
            herb.crop() + " must reach the same mature state with bone meal and stop there");
        // Check produce directly so a successful Mandrake awakening cannot replace the loot under test.
        final var params = new LootParams.Builder(level)
            .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
            .withParameter(LootContextParams.BLOCK_STATE, mature)
            .withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
            .create(LootContextParamSets.BLOCK);
        final var table = level.getServer().reloadableRegistries().getLootTable(crop.getLootTable().orElseThrow());
        final var random = new LegacyRandomSource(74123L);
        final int maxBonus = herb.crop().equals("dreamroot") ? 1 : 3;
        boolean sawBonus = false;
        boolean sawNoBonus = false;
        for (int roll = 0; roll < 64; roll++) {
            final var harvest = table.getRandomItems(params, random);
            final int bonus = harvest.stream().filter(stack -> stack.is(seed)).mapToInt(ItemStack::getCount).sum()
                - (seed == produce ? 1 : 0);
            helper.assertTrue(harvest.stream().anyMatch(stack -> stack.is(produce))
                    && bonus >= 0 && bonus <= maxBonus, herb.crop() + " produced an invalid harvest");
            sawBonus |= bonus > 0;
            sawNoBonus |= bonus == 0;
        }
        helper.assertTrue(sawBonus && sawNoBonus, herb.crop() + " seed rolls must be optional");
    }

    /** Script only the growth rolls. Let Minecraft compute the growth speed and run the actual hooks. */
    private static final class GrowthRolls extends LegacyRandomSource {
        private boolean miss;

        GrowthRolls(final boolean missFirst) {
            super(0L);
            miss = missFirst;
        }

        @Override
        public int nextInt(final int bound) {
            if (!miss) return 0;
            miss = false;
            return bound - 1;
        }
    }
}
