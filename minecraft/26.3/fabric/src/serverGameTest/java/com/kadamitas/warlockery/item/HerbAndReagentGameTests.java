package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class HerbAndReagentGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final BlockPos CENTER = new BlockPos(8, 3, 8);

    private HerbAndReagentGameTests() {}

    private static ItemStack give(final ServerPlayer player, final String id, final int count) {
        final var stack = new ItemStack(ModItems.ALL.get(id).get(), count);
        player.setItemInHand(HAND, stack);
        return stack;
    }

    private static UseOnContext top(final ServerPlayer player, final BlockPos pos) {
        return new UseOnContext(player, HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    public static void heartAndWolfsbane(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var center = helper.absolutePos(CENTER);
        player.setPos(Vec3.atBottomCenterOf(center.south()));
        final ItemStack heart = give(player, "demonheart", 2);
        helper.assertTrue(heart.getItem() instanceof DemonHeartItem, "the placeable heart is edible");
        heart.getItem().use(level, player, HAND);
        helper.assertTrue(player.isUsingItem() && player.getUseItemRemainingTicks() == 32,
            "the heart can be eaten even at full hunger");
        heart.getItem().finishUsingItem(heart, level, player);
        player.stopUsingItem();
        helper.assertValueEqual(heart.getCount(), 1, "one heart spent");
        helper.assertValueEqual(player.getRemainingFireTicks(), 52800, "the heart burns for 2640 seconds");
        helper.assertValueEqual(player.getEffect(MobEffects.HEALTH_BOOST).getAmplifier(), 4, "Health Boost V");
        helper.assertValueEqual(player.getEffect(MobEffects.FIRE_RESISTANCE).getDuration(), 2400, "two minutes of fire protection");
        helper.assertValueEqual(player.getEffect(MobEffects.HUNGER).getDuration(), 3600, "three minutes of hunger");
        player.clearFire();
        final var support = center.east(2).below();
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        player.setShiftKeyDown(true);
        heart.getItem().useOn(top(player, support));
        helper.assertTrue(level.getBlockState(support.above()).is(ModBlocks.ALL.get("demonheart").get()), "crouch to place a heart");
        player.setShiftKeyDown(false);

        final var sheep = helper.spawn(EntityTypes.SHEEP, CENTER, EntitySpawnReason.EVENT);
        final var herb = give(player, "ingredient_wolfsbane", 3);
        herb.getItem().interactLivingEntity(herb, player, sheep, HAND);
        helper.assertValueEqual(herb.getCount(), 2, "testing an innocent creature costs one herb");
        sheep.discard();
        final var wolf = (net.minecraft.world.entity.LivingEntity)
            helper.spawn(ModEntities.ALL.get("werewolf").get(), CENTER, EntitySpawnReason.EVENT);
        herb.getItem().interactLivingEntity(herb, player, wolf, HAND);
        helper.assertTrue(wolf.hasEffect(MobEffects.WEAKNESS) && herb.getCount() == 1, "positive test and debuff");
        player.setPos(Vec3.atBottomCenterOf(center.south(5)));
        herb.getItem().interactLivingEntity(herb, player, wolf, HAND);
        helper.assertValueEqual(herb.getCount(), 1, "no charge outside two blocks");
        wolf.discard();
        helper.succeed();
    }

    public static void verdantMutationsAndSlabs(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var level = helper.getLevel();
        final var center = helper.absolutePos(CENTER);
        player.setPos(Vec3.atBottomCenterOf(center.south(3)));
        final var sapling = Blocks.OAK_SAPLING.defaultBlockState();
        final var choices = VerdantCatalystItem.choices(sapling, false, false);
        helper.assertTrue(!choices.contains(Blocks.OAK_SAPLING) && choices.contains(Blocks.BIRCH_SAPLING)
            && choices.contains(ModBlocks.ALL.get("rowan_sapling").get()), "mutation offers both families and excludes its input");
        final var wheat = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
        final var young = ModBlocks.ALL.get("belladonna").get().defaultBlockState();
        helper.assertValueEqual(VerdantCatalystItem.inheritedGrowth(wheat, young, true, false).getValue(CropBlock.AGE),
            4, "age inherited up to the new crop's maturity");
        level.setBlockAndUpdate(center.below(), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(center, wheat);
        for (var direction : Direction.Plane.HORIZONTAL) {
            final BlockPos plant = center.relative(direction);
            level.setBlockAndUpdate(plant, ModBlocks.ALL.get("somniancotton").get().defaultBlockState());
            level.setBlockAndUpdate(plant.relative(direction.getClockWise()).below(), Blocks.WATER.defaultBlockState());
        }
        final var sprig = give(player, "mutator", 1);
        helper.assertTrue(WormwoodMutation.matches(level, center), "the mature wheat pattern is complete");
        helper.assertValueEqual(sprig.getItem().useOn(top(player, center)), InteractionResult.SUCCESS, "sprig reacts to wheat");
        helper.assertTrue(level.getBlockState(center).is(ModBlocks.ALL.get("wormwood").get())
            && sprig.getDamageValue() == 1, "one use produces young Wormwood");
        for (var direction : Direction.Plane.HORIZONTAL) {
            helper.assertTrue(level.getBlockState(center.relative(direction)).isAir(), "all four plants are spent");
        }
        final var floor = center.east(3).below();
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        for (var id : List.of("hexwooddoubleslab", "icedoubleslab", "snowdoubleslab")) {
            give(player, id, 1);
            final var placed = ModBlocks.ALL.get(id).get().getStateForPlacement(new BlockPlaceContext(top(player, floor)));
            helper.assertTrue(placed != null && placed.getValue(SlabBlock.TYPE) == SlabType.DOUBLE, id + " places a full block");
        }
        final var seed = give(player, "ingredient_bramble_colossus_seed", 2);
        helper.assertValueEqual(seed.getItem().useOn(top(player, floor)), InteractionResult.FAIL, "stone cannot support the seed");
        level.setBlockAndUpdate(floor, Blocks.DIRT.defaultBlockState());
        helper.assertValueEqual(seed.getItem().useOn(top(player, floor)), InteractionResult.SUCCESS, "dirt supports a guardian");
        helper.assertTrue(level.getBlockState(floor.above()).is(Blocks.SHORT_GRASS) && seed.getCount() == 1,
            "only successful planting spends the seed and leaves grass");
        helper.succeed();
    }
}
