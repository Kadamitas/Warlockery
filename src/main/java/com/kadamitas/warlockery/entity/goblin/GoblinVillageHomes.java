package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkGesture;
import com.kadamitas.warlockery.world.GoblinEnclaveData;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;

/** Victorious raiders move into the existing houses without changing blocks or claiming vanilla POI tickets. */
public final class GoblinVillageHomes {
    private GoblinVillageHomes() {}

    public static void settle(final ServerLevel level, final BlockPos center, final BlockPos lastResident,
                              final List<GoblinEntity> survivors) {
        final var data = GoblinEnclaveData.get(level);
        final long key = GoblinEnclaveRules.enclaveKey(center.getX(), center.getZ(), CreatureKind.GOBLIN);
        // Keep the same neighborhood as other household activities. A raid can reach
        // farther than this and must not assign beds in a neighboring settlement or cave.
        final List<BlockPos> beds = level.getPoiManager().getInRange(
                type -> type.is(PoiTypes.HOME), center, GoblinEnclaveRules.MEMBER_RADIUS, PoiManager.Occupancy.ANY)
            .map(record -> record.getPos())
            .filter(head -> Math.abs(head.getY() - center.getY()) <= 12 && freeBed(level, head))
            .sorted(Comparator.comparingDouble(lastResident::distSqr))
            .limit(GoblinEnclaveRules.MAX_MEMBERS).toList();
        int housed = 0;
        for (final GoblinEntity goblin : survivors) {
            if (!data.joinEnclave(key, goblin.getUUID())) continue;
            final var state = goblin.goblinEnclaveState();
            state.anchor().enclaveKey().filter(old -> old != key)
                .ifPresent(old -> data.leaveEnclave(old, goblin.getUUID()));
            // Keep pairs in the same house. A bedless village still has a rally point.
            final BlockPos home = beds.isEmpty() ? lastResident : beds.get((housed / 2) % beds.size());
            housed++;
            goblin.setGoblinEnclaveState(state.withAnchor(GoblinEnclaveState.Anchor.village(
                key, home, GoblinEnclaveRuntime.dimensionOf(level))));
            goblin.getNavigation().stop();
            goblin.goblinTransient().resetForLoad();
            goblin.showWork(WorkGesture.GREET, home);
        }
    }

    /** Approach the near side of a shared bed so both residents can stand on the floor. */
    static BlockPos besideBed(final GoblinEntity goblin, final ServerLevel level, final BlockPos head) {
        if (!level.isLoaded(head)) return head;
        final var bed = level.getBlockState(head);
        goblin.goblinCounters().chargedBlockReads++;
        if (!(bed.getBlock() instanceof BedBlock)) return head;
        final Direction end = bed.getValue(BedBlock.FACING).getOpposite();
        final BlockPos foot = head.relative(end);
        final BlockPos left = foot.relative(end.getClockWise());
        final BlockPos right = foot.relative(end.getCounterClockWise());
        final boolean preferLeft = left.distToCenterSqr(goblin.position()) < right.distToCenterSqr(goblin.position());
        for (final BlockPos spot : List.of(preferLeft ? left : right, preferLeft ? right : left, foot.relative(end))) {
            if (!level.isLoaded(spot) || !level.getWorldBorder().isWithinBounds(spot)) continue;
            goblin.goblinCounters().chargedBlockReads += 3;
            if (level.isEmptyBlock(spot) && level.isEmptyBlock(spot.above())
                && level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP)) return spot;
        }
        return head;
    }

    static boolean freeBed(final ServerLevel level, final BlockPos head) {
        if (!level.isLoaded(head) || !level.getWorldBorder().isWithinBounds(head)) return false;
        final var state = level.getBlockState(head);
        if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD
            || state.getValue(BedBlock.OCCUPIED)) return false;
        final BlockPos foot = head.relative(state.getValue(BedBlock.FACING).getOpposite());
        return level.isLoaded(foot) && level.getBlockState(foot) == state.setValue(BedBlock.PART, BedPart.FOOT)
            && level.getBlockState(head.above()).getCollisionShape(level, head.above()).isEmpty();
    }
}
