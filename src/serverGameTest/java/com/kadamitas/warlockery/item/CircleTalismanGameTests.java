package com.kadamitas.warlockery.item;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class CircleTalismanGameTests {

    private CircleTalismanGameTests() {
    }

    public static void circleTalismanRejectsInvalidDestinationsAtomically(final GameTestHelper helper) {
        final BlockPos center = new BlockPos(4, 2, 4);
        final BlockPos destination = helper.absolutePos(center);
        final CircleTalismanState state = threeGlyphState();
        helper.setBlock(center.below(), Blocks.STONE);
        helper.setBlock(center.east().below(), Blocks.STONE);

        final var unsupported = state.restore(helper.getLevel(), destination);
        helper.assertFalse(unsupported.success(), "a destination with missing support must reject the circle");
        helper.assertValueEqual(unsupported.blocked(), 1, "unsupported glyph count");
        assertTargetsUnchanged(helper, center, Blocks.AIR, "missing support");

        helper.setBlock(center.west().below(), Blocks.STONE);
        helper.setBlock(center.east(), Blocks.COBBLESTONE);
        final var occupied = state.restore(helper.getLevel(), destination);
        helper.assertFalse(occupied.success(), "an occupied target must reject the circle");
        helper.assertValueEqual(occupied.blocked(), 1, "occupied glyph count");
        assertTargetsUnchanged(helper, center, Blocks.COBBLESTONE, "occupied target");
        helper.succeed();
    }

    private static CircleTalismanState threeGlyphState() {
        return new CircleTalismanState(List.of(
            new CircleTalismanState.Glyph(0, 0, 0, "warlockery:circle"),
            new CircleTalismanState.Glyph(1, 0, 0, "warlockery:circleglyphritual"),
            new CircleTalismanState.Glyph(-1, 0, 0, "warlockery:circleglyphinfernal")
        ));
    }

    private static void assertTargetsUnchanged(
        final GameTestHelper helper,
        final BlockPos center,
        final Block eastBlock,
        final String reason
    ) {
        helper.assertTrue(helper.getBlockState(center).is(Blocks.AIR), reason + " changed the center target");
        helper.assertTrue(helper.getBlockState(center.east()).is(eastBlock), reason + " changed the east target");
        helper.assertTrue(helper.getBlockState(center.west()).is(Blocks.AIR), reason + " changed the west target");
    }
}
