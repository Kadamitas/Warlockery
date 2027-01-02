package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.entity.CookingFuels;
import com.kadamitas.warlockery.brew.custom.CauldronBatch;
import com.kadamitas.warlockery.brew.custom.CustomBrewFailure;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class UtilityBrewGameTests {
    private static final List<Integer> USES = List.of(5, 20, 50, 100);
    private static final List<Integer> FUEL = List.of(2_400, 5_000, 10_000, 50_000);
    private static final List<Integer> POWER = List.of(0, 50, 150, 300);

    private UtilityBrewGameTests() {}

    public static void grades(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var target = helper.absolutePos(new BlockPos(7, 2, 7));
        player.teleportTo(target.getX() + 0.5, target.getY(), target.getZ() - 1.5);
        final var furnace = new SimpleContainer(3);
        for (int grade = 0; grade < 4; grade++) {
            final ItemStack fuel = brew(helper, grade, false);
            final String id = grade == 0 ? "brew_combustion" : "brew_combustion_" + (grade + 1);
            helper.assertTrue(fuel.is(item(id)) && fuel.getMaxStackSize() == 64, "correct stackable fuel grade");
            helper.assertValueEqual(CookingFuels.burnDuration(helper.getLevel(), fuel, furnace),
                FUEL.get(grade), "native fuel duration in ticks");

            final ItemStack water = brew(helper, grade, true);
            helper.assertTrue(water.is(item("brew_endless_water")) && water.getMaxStackSize() == 1
                && water.getMaxDamage() == 100 && !CookingFuels.isFuel(water), "one durable water bottle");
            final int uses = USES.get(grade);
            checkMeasures(helper, player, water, uses);
            player.setItemInHand(InteractionHand.MAIN_HAND, water);
            final var hit = new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false);
            final var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
            helper.getLevel().setBlockAndUpdate(target, Blocks.CAULDRON.defaultBlockState());
            water.getItem().useOn(context);
            final var filled = helper.getLevel().getBlockState(target);
            helper.assertTrue(filled.is(Blocks.WATER_CAULDRON) && filled.getValue(LayeredCauldronBlock.LEVEL) == 3,
                "one pour fills a cauldron to the brim");
            checkMeasures(helper, player, water, uses - 1);
            water.getItem().useOn(context);
            checkMeasures(helper, player, water, uses - 1);
        }

        final ItemStack legacy = new ItemStack(item("brew.water"));
        legacy.setDamageValue(99);
        checkMeasures(helper, player, legacy, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, legacy);
        helper.getLevel().setBlockAndUpdate(target, Blocks.CAULDRON.defaultBlockState());
        legacy.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false)));
        helper.assertTrue(legacy.isEmpty(), "the last pour uses up an old bottle");
        final var oldFuel = new ItemStack(item("brew.fuel"));
        helper.assertTrue(oldFuel.hasFoil() && CookingFuels.burnDuration(helper.getLevel(), oldFuel, furnace) == 2_400,
            "the legacy fuel id retains the first grade");
        helper.succeed();
    }

    private static ItemStack brew(final GameTestHelper helper, final int grade, final boolean water) {
        final var starter = water ? Items.NETHER_WART : item("ingredient_mandrake_root");
        final var trigger = water ? Items.SNOW_BLOCK : Items.CHARCOAL;
        final var upgrades = List.of(Items.GLOWSTONE_DUST, Items.BLAZE_ROD, item("ingredient_attuned_stone_charged"));
        final var batch = new CauldronBatch();
        helper.assertTrue(batch.dissolve(new ItemStack(starter), BrewRitual.WATER), "accept the starter");
        for (int i = 0; i < grade; i++) {
            helper.assertTrue(batch.dissolve(new ItemStack(upgrades.get(i)), BrewRitual.WATER),
                "accept each booster before the final ingredient");
        }
        if (grade == 3) {
            final var wrong = batch.inputs(List.of());
            wrong.set(3, new ItemStack(item("ingredient_attuned_stone")));
            wrong.add(new ItemStack(trigger));
            helper.assertFalse(BrewRitual.prepare(wrong, BrewRitual.WATER, true, true, 50_000,
                CauldronChalkCircles.State.EMPTY).ready(), "an uncharged stone cannot make the top grade");
        }
        helper.assertTrue(batch.dissolve(new ItemStack(trigger), BrewRitual.WATER), "finish with snow or charcoal");
        final var inputs = batch.inputs(List.of());
        final var rings = CauldronChalkCircles.State.EMPTY;
        final int base = (water ? 3_050 : 0) + POWER.get(grade);
        final int required = (int) Math.ceil(base * rings.ritualPowerMultiplier());
        if (required > 0) {
            final var shortfall = BrewRitual.prepare(inputs, BrewRitual.WATER, true, true, required - 1, rings);
            helper.assertValueEqual(shortfall.state().failure(), CustomBrewFailure.MISSING_POWER,
                "one unit short keeps the ritual waiting");
        }
        final var plan = BrewRitual.prepare(inputs, BrewRitual.WATER, true, true, required, rings);
        helper.assertTrue(plan.ready() && plan.state().requiredPower() == required, "exact power is sufficient");
        final var pot = new BlockPos(3 + grade * 3, 2, water ? 10 : 3);
        helper.setBlock(pot, ModBlocks.ALL.get("cauldron").get());
        final var pos = helper.absolutePos(pot);
        helper.assertValueEqual(BrewRitual.cast(helper.getLevel(), pos, plan, 0), BrewRitual.Status.FINISHED,
            "the ritual produces a bottle without a glass input");
        final var drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos.above()));
        helper.assertValueEqual(drops.size(), 1, "one bottle above the pot");
        final var result = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        helper.assertTrue(result.getCount() == 1 && result.hasFoil(), "each utility bottle glints");
        return result;
    }

    private static Item item(final String id) {
        return ModItems.ALL.get(id).get();
    }

    private static void checkMeasures(final GameTestHelper helper, final ServerPlayer player,
                                      final ItemStack bottle, final int expected) {
        helper.assertValueEqual(bottle.getMaxDamage() - bottle.getDamageValue(), expected, "remaining pours");
        helper.assertTrue(bottle.hasFoil() && bottle.getTooltipLines(Item.TooltipContext.of(helper.getLevel()),
            player, TooltipFlag.NORMAL).stream().anyMatch(line -> line.getString().equals(expected + "/100")),
            "the glint and remaining measures are visible without advanced tooltips");
    }
}
