package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.List;
import net.fabricmc.fabric.api.registry.FlammableBlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

public final class WoodFireGameTests {
    private static final BlockPos WOOD = new BlockPos(3, 3, 3);

    private WoodFireGameTests() {
    }

    public static void woodFireOdds(final GameTestHelper helper) {
        for (final String wood : List.of("rowan", "alder", "hawthorn")) {
            final var slab = ModBlocks.ALL.get(wood + "_slab").get().defaultBlockState();
            final var stairs = ModBlocks.ALL.get("stairswood" + wood).get().defaultBlockState();
            check(helper, slab, 5, 20);
            check(helper, slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE), 5, 20);
            final boolean hawthorn = wood.equals("hawthorn");
            check(helper, stairs, hawthorn ? 1 : 5, hawthorn ? 1 : 20);
            check(helper, slab.setValue(BlockStateProperties.WATERLOGGED, true), 0, 0);
            check(helper, stairs.setValue(BlockStateProperties.WATERLOGGED, true), 0, 0);
        }
        helper.succeed();
    }

    private static void check(final GameTestHelper helper, final BlockState state, final int spread, final int burn) {
        helper.setBlock(WOOD, state);
        final var level = helper.getLevel();
        final var pos = helper.absolutePos(WOOD);
        if (!state.getValue(BlockStateProperties.WATERLOGGED)) {
            final var entry = FlammableBlockRegistry.getDefaultInstance().get(state.getBlock());
            helper.assertTrue(entry != null && entry.getIgniteOdds() == spread && entry.getBurnOdds() == burn,
                "Incorrect fire odds for " + state);
        }
        helper.assertTrue(Blocks.FIRE.defaultBlockState().canSurvive(level, pos.east()) == (spread > 0),
            "Only dry wood should support fire on its side: " + state);
    }
}
