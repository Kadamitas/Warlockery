package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.world.SettlementFortificationRules.LayoutPlan;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

public final class SettlementFortificationGameTests {
    private static final BlockPos RELATIVE_CENTER = new BlockPos(1, 0, 1);

    private SettlementFortificationGameTests() {
    }

    public static void repeatedFortificationDoesNotStackOrDuplicateGuards(final GameTestHelper helper) {
        final LayoutPlan plan = SettlementFortificationRules.compactPlan(SettlementKind.HOBGOBLIN);
        final BlockPos center = helper.absolutePos(RELATIVE_CENTER);
        final var first = SettlementFortificationRuntime.fortify(helper.getLevel(), center, plan);
        final Set<BlockPos> occupiedAfterFirst = snapshotOccupied(helper, center);
        final var second = SettlementFortificationRuntime.fortify(helper.getLevel(), center, plan);
        final Set<BlockPos> occupiedAfterSecond = snapshotOccupied(helper, center);

        helper.assertValueEqual(first.guardsSpawned(), plan.guardSpawns().size(), "initial guard complement");
        helper.assertValueEqual(second.guardsSpawned(), 0, "duplicate guards spawned");
        helper.assertValueEqual(occupiedAfterSecond, occupiedAfterFirst, "repeated fortification changed its silhouette");
        helper.assertValueEqual(settlementGuards(helper, center, plan).size(), plan.guardSpawns().size(),
            "guard complement after repeated fortification");
        helper.succeed();
    }

    public static void protectedVillageBlocksSurviveFortification(final GameTestHelper helper) {
        final LayoutPlan plan = SettlementFortificationRules.compactPlan(SettlementKind.HUMAN);
        final BlockPos center = helper.absolutePos(RELATIVE_CENTER);
        final BlockPos bedFoot = helper.absolutePos(new BlockPos(0, 0, 0));
        final BlockPos bedHead = helper.absolutePos(new BlockPos(1, 0, 0));
        final BlockPos doorLower = helper.absolutePos(new BlockPos(2, 0, 0));
        final BlockPos doorUpper = helper.absolutePos(new BlockPos(2, 1, 0));
        final BlockPos workstation = helper.absolutePos(new BlockPos(2, 0, 2));

        final var redBed = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("red_bed"));
        helper.setBlock(new BlockPos(0, 0, 0), redBed.defaultBlockState()
            .setValue(BedBlock.FACING, Direction.EAST)
            .setValue(BedBlock.PART, BedPart.FOOT));
        helper.setBlock(new BlockPos(1, 0, 0), redBed.defaultBlockState()
            .setValue(BedBlock.FACING, Direction.EAST)
            .setValue(BedBlock.PART, BedPart.HEAD));
        helper.setBlock(new BlockPos(2, 0, 0), Blocks.OAK_DOOR.defaultBlockState()
            .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(new BlockPos(2, 1, 0), Blocks.OAK_DOOR.defaultBlockState()
            .setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        helper.setBlock(new BlockPos(2, 0, 2), Blocks.SMITHING_TABLE);

        final Map<BlockPos, BlockState> protectedStates = new LinkedHashMap<>();
        Set.of(bedFoot, bedHead, doorLower, doorUpper, workstation)
            .forEach(position -> protectedStates.put(position, helper.getLevel().getBlockState(position)));
        helper.assertTrue(Set.of(bedFoot, bedHead, doorLower, doorUpper, workstation).stream()
            .allMatch(position -> SettlementFortificationRuntime.isProtectedBlock(helper.getLevel(), position)),
            "beds, doors, and village workstations must be protected fortification terrain");

        SettlementFortificationRuntime.fortify(helper.getLevel(), center, plan);

        protectedStates.forEach((position, state) -> helper.assertValueEqual(
            helper.getLevel().getBlockState(position),
            state,
            "protected village block at " + position
        ));
        helper.succeed();
    }

    private static java.util.List<IronGolem> settlementGuards(
        final GameTestHelper helper,
        final BlockPos center,
        final LayoutPlan plan
    ) {
        return helper.getLevel().getEntitiesOfClass(
            IronGolem.class,
            new AABB(center).inflate(plan.radius() + 8.0D, 16.0D, plan.radius() + 8.0D),
            guard -> guard.entityTags().contains(SettlementFortificationRuntime.GUARD_TAG)
                && guard.entityTags().contains(SettlementFortificationRuntime.GUARD_CENTER_PREFIX + center.asLong())
        );
    }

    private static Set<BlockPos> snapshotOccupied(
        final GameTestHelper helper,
        final BlockPos center
    ) {
        return BlockPos.betweenClosedStream(
                center.offset(-1, 0, -1),
                center.offset(1, 2, 1)
            )
            .filter(position -> !helper.getLevel().getBlockState(position).isAir())
            .map(BlockPos::immutable)
            .collect(Collectors.toUnmodifiableSet());
    }
}
