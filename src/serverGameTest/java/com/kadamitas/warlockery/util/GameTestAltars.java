package com.kadamitas.warlockery.util;

import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/** An altar can still power a neighboring test after its own test has finished. */
public final class GameTestAltars {
    private GameTestAltars() {
    }

    public static void place(final GameTestHelper helper, final BlockPos origin) {
        place(helper, BlockPos.betweenClosedStream(origin, origin.offset(2, 0, 1)).map(BlockPos::immutable).toList());
    }

    public static void place(final GameTestHelper helper, final List<BlockPos> positions) {
        final Runnable cleanup = () -> positions.forEach(position -> helper.setBlock(position, Blocks.AIR));
        GameTestCleanup.add(helper, passed -> cleanup.run());
        positions.forEach(position -> helper.setBlock(position, ModBlocks.ALTAR.get()));
    }
}
