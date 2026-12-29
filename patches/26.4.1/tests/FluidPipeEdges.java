package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.Objects;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;

/** Runs against the real sided FluidStorage lookup in Fabric and Quilt server tests. */
public final class FluidPipeEdges {
    private static final FluidVariant WATER = FluidVariant.of(Fluids.WATER);

    private static Storage<FluidVariant> port(GameTestHelper helper, BlockPos pos) {
        return Objects.requireNonNull(FluidStorage.SIDED.find(helper.getLevel(), pos, Direction.NORTH));
    }

    private static void change(GameTestHelper helper, Storage<FluidVariant> tank, long amount) {
        try (Transaction t = Transaction.openOuter()) {
            long moved = amount > 0 ? tank.insert(WATER, amount, t) : tank.extract(WATER, -amount, t);
            helper.assertValueEqual(moved, Math.abs(amount), "exact droplet transfer");
            t.commit();
        }
    }

    private static void tick(GameTestHelper helper, BlockPos pos, long expected) {
        final var level = helper.getLevel();
        final var machine = (MagicMachineBlockEntity) level.getBlockEntity(pos);
        MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), machine);
        final var view = port(helper, pos).iterator().next();
        helper.assertValueEqual(view.getResource(), WATER, "a partial mB still contains water");
        helper.assertValueEqual(view.getAmount(), expected, "no rounding when transferring or ticking");
        helper.assertValueEqual(machine.getFluidAmount(), (int)(expected / 81), "whole mB recipe amount");
        helper.assertValueEqual(machine.getVisibleContents().amount(), (int)(expected / 81), "whole mB display");
    }

    private static void reload(GameTestHelper helper, BlockPos pos, long expected) {
        var level = helper.getLevel();
        var saved = level.getBlockEntity(pos).saveCustomOnly(level.registryAccess());
        var chunk = level.getChunkAt(pos);
        chunk.removeBlockEntity(pos);
        var next = new MagicMachineBlockEntity(pos, level.getBlockState(pos));
        next.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        chunk.setBlockEntity(next);
        tick(helper, pos, expected);
    }

    public static void droplets(GameTestHelper helper) {
        BlockPos relative = new BlockPos(1, 1, 1);
        BlockPos pos = helper.absolutePos(relative);
        for (String id : new String[] {"kettle", "cauldron"}) {
            helper.setBlock(relative, ModBlocks.ALL.get(id).get());
            try {
                change(helper, port(helper, pos), 1);
                tick(helper, pos, 1);
                change(helper, port(helper, pos), 79);
                tick(helper, pos, 80);
                change(helper, port(helper, pos), 1);
                reload(helper, pos, 81);
                change(helper, port(helper, pos), 1);
                tick(helper, pos, 82);
                change(helper, port(helper, pos), -81);
                reload(helper, pos, 1);
                change(helper, port(helper, pos), 80);
                reload(helper, pos, 81);
            } finally {
                helper.setBlock(relative, Blocks.AIR);
            }
        }
        helper.succeed();
    }

    public static void replacement(GameTestHelper helper) {
        BlockPos relative = new BlockPos(1, 1, 1);
        BlockPos pos = helper.absolutePos(relative);
        for (String id : new String[] {"kettle", "cauldron"}) {
            var block = ModBlocks.ALL.get(id).get();
            helper.setBlock(relative, block);
            var old = port(helper, pos);
            change(helper, old, 162);
            var held = old.iterator().next();
            var underlying = held.getUnderlyingView();
            helper.setBlock(relative, Blocks.AIR);
            helper.setBlock(relative, block);
            var fresh = port(helper, pos);
            change(helper, fresh, 81);
            try (var t = Transaction.openOuter()) {
                helper.assertValueEqual(old.insert(WATER, 81, t), 0L, "removed pipe accepted fluid");
                helper.assertValueEqual(old.extract(WATER, 81, t), 0L, "removed pipe gave fluid");
                for (var view : java.util.List.of(held, underlying)) {
                    helper.assertTrue(view.isResourceBlank() && view.getResource().isBlank(), "stale fluid variant");
                    helper.assertValueEqual(view.getAmount(), 0L, "removed tank amount");
                    helper.assertValueEqual(view.getCapacity(), 0L, "removed tank capacity");
                    helper.assertValueEqual(view.extract(WATER, 81, t), 0L, "cached view extracted fluid");
                }
                helper.assertTrue(!old.nonEmptyIterator().hasNext(), "cached storage has visible contents");
                t.commit();
            }
            tick(helper, pos, 81);
            helper.setBlock(relative, Blocks.AIR);
        }
        helper.succeed();
    }
}
