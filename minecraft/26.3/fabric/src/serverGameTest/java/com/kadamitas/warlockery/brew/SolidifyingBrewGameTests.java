package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.registry.ModFluids;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class SolidifyingBrewGameTests {
    private SolidifyingBrewGameTests() {
    }

    public static void solidifyingBrewsConvertSourceAndFlowingHollowTears(final GameTestHelper helper) {
        assertSolidifies(helper, new BlockPos(4, 2, 4), BrewKind.SOLIDIFY_STONE, Blocks.STONE);
        assertSolidifies(helper, new BlockPos(4, 2, 14), BrewKind.SOLIDIFY_DIRT, Blocks.DIRT);
        assertSolidifies(helper, new BlockPos(14, 2, 4), BrewKind.SOLIDIFY_SAND, Blocks.SAND);
        assertSolidifies(helper, new BlockPos(14, 2, 14), BrewKind.SOLIDIFY_SANDSTONE, Blocks.SANDSTONE);
        helper.succeed();
    }

    public static void erosionClearsTerrainBelowEveryHollowTearsState(final GameTestHelper helper) {
        final BlockPos source = helper.absolutePos(new BlockPos(1, 3, 1));
        final BlockPos flowing = source.east();
        final BrewRuntime.ImpactResult failure = impact(helper, BrewKind.SOLIDIFY_EROSION, source);
        helper.assertValueEqual(failure, BrewRuntime.ImpactResult.event(), "refund on missing Hollow Tears");

        placeHollowTears(helper, source, flowing);
        placeErosionColumn(helper, source);
        placeErosionColumn(helper, flowing);

        final BrewRuntime.ImpactResult result = impact(helper, BrewKind.SOLIDIFY_EROSION, source);
        helper.assertValueEqual(result.changedBlocks(), 4, "eroded terrain block count");
        assertBlock(helper, source.below(), Blocks.AIR);
        assertBlock(helper, source.below(2), Blocks.DEEPSLATE);
        assertBlock(helper, flowing.below(), Blocks.AIR);
        assertBlock(helper, flowing.below(2), Blocks.DEEPSLATE);
        assertBlock(helper, source, Blocks.AIR);
        assertBlock(helper, flowing, Blocks.AIR);
        assertBlock(helper, source.below(3), Blocks.BEDROCK);
        assertBlock(helper, flowing.below(3), Blocks.BEDROCK);
        helper.succeed();
    }

    private static void assertSolidifies(
        final GameTestHelper helper,
        final BlockPos origin,
        final BrewKind kind,
        final Block expected
    ) {
        final BlockPos source = helper.absolutePos(origin);
        final BlockPos flowing = source.east();
        final BrewRuntime.ImpactResult failure = impact(helper, kind, source);
        helper.assertValueEqual(failure, BrewRuntime.ImpactResult.event(), kind.id() + " refunds a miss");

        placeHollowTears(helper, source, flowing);
        final BrewRuntime.ImpactResult result = impact(helper, kind, source);
        helper.assertValueEqual(result.changedBlocks(), 2, kind.id() + " changed block count");
        assertBlock(helper, source, expected);
        assertBlock(helper, flowing, expected);
    }

    private static void assertBlock(
        final GameTestHelper helper,
        final BlockPos position,
        final Block expected
    ) {
        helper.assertValueEqual(
            helper.getLevel().getBlockState(position).getBlock(),
            expected,
            "expected " + expected + " at " + position
        );
    }

    private static BrewRuntime.ImpactResult impact(
        final GameTestHelper helper,
        final BrewKind kind,
        final BlockPos position
    ) {
        final ItemStack stack = new ItemStack(ModItems.ALL.get(BrewFactory.itemId(kind)).get());
        final BrewItem item = (BrewItem) stack.getItem();
        final BlockHitResult hit = new BlockHitResult(
            Vec3.atCenterOf(position), Direction.UP, position, false
        );
        return item.onImpact(helper.getLevel(), stack, hit, null, null);
    }

    private static void placeHollowTears(
        final GameTestHelper helper,
        final BlockPos source,
        final BlockPos flowing
    ) {
        helper.getLevel().setBlockAndUpdate(
            source,
            ModFluids.HOLLOW_TEARS_SOURCE.get().defaultFluidState().createLegacyBlock()
        );
        helper.getLevel().setBlockAndUpdate(
            flowing,
            ModFluids.FLOWING_HOLLOW_TEARS.get().getFlowing(4, false).createLegacyBlock()
        );
    }

    private static void placeErosionColumn(final GameTestHelper helper, final BlockPos tears) {
        helper.getLevel().setBlockAndUpdate(tears.below(), Blocks.STONE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(tears.below(2), Blocks.DEEPSLATE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(tears.below(3), Blocks.BEDROCK.defaultBlockState());
    }
}
