package com.kadamitas.warlockery.item.replication;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class ReplicationTemplateTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void largestTemplatePreservesSkippedCellsAndAirWithoutSendingAnIntPerCell() {
        final var stack = new ItemStack(Holder.direct(Items.STICK));
        final var palette = List.of(Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(),
            Blocks.OAK_STAIRS.defaultBlockState(), Blocks.GLASS.defaultBlockState());
        final int[] cells = new int[32 * 32 * 32];
        for (int i = 0; i < cells.length; i++) cells[i] = i % 5 - 1;
        assertTrue(new ReplicationTemplate(32, 32, 32, palette, cells).save(stack));
        final var data = template(stack);
        assertTrue(data.contains("PackedCells"));
        assertFalse(data.contains("Cells"));
        assertTrue(data.sizeInBytes() < 20_000);
        final var loaded = ReplicationTemplate.read(data).orElseThrow();
        assertArrayEquals(cells, loaded.cells());
        assertEquals(palette, loaded.palette());
        assertEquals(32_768, ReplicationSelection.checkedVolume(32, 32, 32));
        assertTrue(ReplicationSelection.checkedVolume(32, 32, 33) > ReplicationSelection.MAX_VOLUME);
    }

    @Test
    void existingSmallTemplatesAndCornerTagsStillLoad() {
        final var stack = new ItemStack(Holder.direct(Items.STICK));
        final int[] cells = {-1, 1, 0};
        assertTrue(new ReplicationTemplate(3, 1, 1,
            List.of(Blocks.STONE.defaultBlockState(), Blocks.AIR.defaultBlockState()), cells).save(stack));
        final var old = template(stack);
        assertArrayEquals(cells, old.getIntArray("Cells").orElseThrow());
        assertArrayEquals(cells, ReplicationTemplate.read(old).orElseThrow().cells());
        old.putIntArray("Cells", new int[]{-1, 2, 0});
        assertTrue(ReplicationTemplate.read(old).isEmpty());
        old.putIntArray("Cells", new int[]{-2, 1, 0});
        assertTrue(ReplicationTemplate.read(old).isEmpty());
        final var legacy = new ReplicationSelection(Identifier.parse("minecraft:overworld"), BlockPos.ZERO,
            Optional.of(new BlockPos(7, 7, 7)));
        legacy.write(stack);
        assertEquals(legacy, ReplicationSelection.read(stack).orElseThrow());
        assertEquals(512, legacy.volume());
    }

    @Test
    void propertyRichLegacyTemplatesHaveABoundedCompatibilityAllowance() {
        final var palette = List.of(Blocks.OAK_STAIRS, Blocks.SPRUCE_STAIRS, Blocks.BIRCH_STAIRS,
            Blocks.JUNGLE_STAIRS, Blocks.ACACIA_STAIRS, Blocks.DARK_OAK_STAIRS, Blocks.CHERRY_STAIRS)
            .stream().flatMap(block -> block.getStateDefinition().getPossibleStates().stream()).limit(512).toList();
        final var old = new CompoundTag();
        old.putInt("Width", 8);
        old.putInt("Height", 8);
        old.putInt("Depth", 8);
        old.store("Palette", BlockState.CODEC.listOf(), palette);
        old.putIntArray("Cells", IntStream.range(0, 512).toArray());
        assertTrue(old.sizeInBytes() > 192 * 1_024, "older builds could exceed the new template budget");
        assertEquals(palette, ReplicationTemplate.read(old).orElseThrow().palette());
        old.putByteArray("Padding", new byte[1_024 * 1_024]);
        assertTrue(ReplicationTemplate.read(old).isEmpty(), "the legacy reader still rejects oversized data");
    }

    @Test
    void corruptDataCannotOverflowVolumeOrDriveUnboundedAllocations() {
        final var stack = new ItemStack(Holder.direct(Items.STICK));
        final var states = List.of(Blocks.STONE.defaultBlockState(), Blocks.AIR.defaultBlockState());
        assertTrue(new ReplicationTemplate(9, 8, 8, states, new int[576]).save(stack));
        final var data = template(stack);
        final var words = data.getLongArray("PackedCells").orElseThrow();
        final var bad = data.copy();
        words[0] |= 3L;
        bad.putLongArray("PackedCells", words);
        assertTrue(ReplicationTemplate.read(bad).isEmpty(), "out-of-range palette index");
        bad.putLongArray("PackedCells", new long[1]);
        assertTrue(ReplicationTemplate.read(bad).isEmpty(), "truncated cells");
        bad.putInt("Width", 32_768);
        bad.putInt("Height", 32_768);
        bad.putInt("Depth", 4);
        assertTrue(ReplicationTemplate.read(bad).isEmpty(), "a 32-bit volume would wrap to zero");
        bad.putInt("Width", -1);
        assertTrue(ReplicationTemplate.read(bad).isEmpty());
        final var padded = template(stack);
        padded.putByteArray("Padding", new byte[200_000]);
        assertTrue(ReplicationTemplate.read(padded).isEmpty(), "oversized serialized data");
        final var invalid = new CompoundTag();
        invalid.putString("WarlockeryReplicationDimension", "Invalid dimension");
        invalid.putLong("WarlockeryReplicationFirst", 0);
        assertTrue(ReplicationSelection.read(invalid).isEmpty());
    }

    @Test
    void failedSaveKeepsTheExistingMarker() {
        final var stack = new ItemStack(Holder.direct(Items.STICK));
        final var selected = new ReplicationSelection(Identifier.parse("minecraft:overworld"), BlockPos.ZERO,
            Optional.empty());
        selected.write(stack);
        final var states = Collections.nCopies(1_025, Blocks.AIR.defaultBlockState());
        assertFalse(new ReplicationTemplate(1_025, 1, 1, states, new int[1_025]).save(stack));
        assertEquals(selected, ReplicationSelection.read(stack).orElseThrow());
        assertFalse(new ReplicationTemplate(1, 1, 1, List.of(Blocks.STONE.defaultBlockState()), new int[]{1}).save(stack));
        assertEquals(selected, ReplicationSelection.read(stack).orElseThrow());
    }

    private static CompoundTag template(final ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
            .getCompoundOrEmpty(ReplicationTemplate.KEY);
    }
}
