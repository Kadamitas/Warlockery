package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

public final class GoblinQuarrySuppliesGameTests {
    private GoblinQuarrySuppliesGameTests() {}

    public static void stockAndSeal(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos feet = new BlockPos(7, 6, 7);
        helper.setBlock(feet.below(), Blocks.STONE);
        final BlockPos center = helper.absolutePos(feet);
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.snapTo(center.getX() + .5, center.getY(), center.getZ() + 2.5);
        final GoblinEntity miner = helper.spawn(ModEntities.GOBLIN.get(), feet, EntitySpawnReason.EVENT);
        miner.setAge(0);
        miner.setGoblinProfession(GoblinProfession.MINER);
        final var stock = miner.getInventory();
        stock.clearContent();
        final BlockPos heart = center.south(4);
        level.setBlockAndUpdate(heart.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        final var data = BoundStatueData.get(level);
        data.bind(heart, SympatheticBinding.from(player));
        GameTestCleanup.add(helper, passed -> data.remove(heart));
        helper.assertTrue(miner.colony().bind(miner, level, heart, player.getUUID(), GoblinColony.Role.MINE),
            "a fitted collar authorizes quarry supplies");

        final BlockPos step = center.east().below();
        helper.assertTrue(!GoblinQuarrySupplies.place(miner, level, step) && level.isEmptyBlock(step),
            "an empty inventory cannot build steps");
        stock.setItem(0, new ItemStack(Items.COBBLESTONE, 30));
        stock.setItem(1, new ItemStack(Items.COBBLESTONE, 32));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COBBLESTONE, 8));
        player.interactOn(miner, InteractionHand.MAIN_HAND, Vec3.ZERO);
        helper.assertValueEqual(player.getMainHandItem().getCount(), 6, "the miner accepts only the missing two");
        helper.assertValueEqual(stock.countItem(Items.COBBLESTONE), 64, "one full stack in reserve");
        stock.getItem(1).grow(5);
        helper.assertValueEqual(GoblinQuarrySupplies.transferable(miner, 0), 0, "first partial stack reserved");
        helper.assertValueEqual(GoblinQuarrySupplies.transferable(miner, 1), 5, "only excess cobble can be hauled");

        final BlockPos gap = center.west();
        level.setBlockAndUpdate(gap, Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        helper.assertTrue(!GoblinQuarrySupplies.seal(miner, level, gap) && level.getBlockState(gap).is(Blocks.OAK_SLAB),
            "sealing preserves waterlogged builds");
        helper.assertTrue(!GoblinQuarrySupplies.place(miner, level, center), "a stair cannot bury the worker");
        helper.assertTrue(!GoblinQuarrySupplies.place(miner, level, center.east(5)), "no remote construction");
        helper.assertTrue(!GoblinQuarrySupplies.seal(miner, level, step), "a drained leak needs no plug");
        helper.assertValueEqual(stock.countItem(Items.COBBLESTONE), 69, "failed edits cost nothing");

        for (var fluid : List.of(Blocks.WATER, Blocks.LAVA)) {
            level.setBlockAndUpdate(gap, fluid.defaultBlockState());
            helper.assertTrue(GoblinQuarrySupplies.adjacentFluid(level, center).filter(gap::equals).isPresent(),
                "the worker can detect " + fluid);
            helper.assertTrue(GoblinQuarrySupplies.seal(miner, level, gap)
                && level.getBlockState(gap).is(Blocks.COBBLESTONE), "the worker blocks " + fluid);
        }
        helper.assertTrue(GoblinQuarrySupplies.place(miner, level, step) && level.getBlockState(step).is(Blocks.COBBLESTONE),
            "the miner lays a step into an air gap");
        helper.assertValueEqual(stock.countItem(Items.COBBLESTONE), 66, "two plugs and one stair consume three blocks");
        helper.succeed();
    }
}
