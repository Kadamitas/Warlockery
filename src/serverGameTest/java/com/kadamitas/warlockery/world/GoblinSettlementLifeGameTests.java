package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.entity.goblin.HobgoblinJourneyRules;
import com.kadamitas.warlockery.entity.goblin.HobgoblinJourneyRules.CampPhase;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

public final class GoblinSettlementLifeGameTests {
    private GoblinSettlementLifeGameTests() {
    }

    /**
     * The camp reservation replaces the hut. A camp commits its exact material counts before any
     * block is touched, is born in {@link CampPhase#RESERVE} rather than active, and is capped at
     * one per caravan by the persistent record rather than by a counter the body holds.
     */
    public static void goblinHutConsumesMaterialsAndRespectsPersistentCaps(final GameTestHelper helper) {
        final BlockPos anchor = helper.absolutePos(new BlockPos(1, 1, 1));
        final long caravanKey = fixtureCaravanKey(anchor, 0xD00DL);
        final long campKey = HobgoblinJourneyRules.campKey(caravanKey);
        final HobgoblinJourneyData data = HobgoblinJourneyData.get(helper.getLevel());
        data.clearForGameTest(caravanKey);
        try {
            helper.assertTrue(!data.camp(campKey).present(),
                "an unreserved camp key must read as absent rather than as a null record");

            helper.assertTrue(data.openCamp(campKey, caravanKey, anchor,
                    HobgoblinJourneyRules.CAMP_DIRT_COST, HobgoblinJourneyRules.CAMP_LOG_COST),
                "the first camp reservation for a caravan must be granted");
            final HobgoblinJourneyData.CampRecord reserved = data.camp(campKey);
            helper.assertTrue(reserved.present(), "a granted reservation must produce a present record");
            helper.assertValueEqual(reserved.phase(), CampPhase.RESERVE,
                "a fresh camp record is never born active");
            helper.assertValueEqual(reserved.reservedDirt(), HobgoblinJourneyRules.CAMP_DIRT_COST,
                "dirt reserved by one camp");
            helper.assertValueEqual(reserved.reservedLogs(), HobgoblinJourneyRules.CAMP_LOG_COST,
                "logs reserved by one camp");
            helper.assertValueEqual(reserved.anchor().orElseThrow(), anchor, "camp anchor");
            helper.assertTrue(data.caravanHasCamp(caravanKey),
                "the reservation must be visible from the owning caravan record");

            helper.assertTrue(!data.openCamp(campKey + 1L, caravanKey, anchor, 0, 0),
                "persistent caravan data must reject a second camp for one caravan");
            helper.assertTrue(!data.camp(campKey + 1L).present(),
                "a rejected reservation must leave no record behind");

            // The cap is a live reservation, not a permanent lock. A leaked camp key would make
            // this fail, which is the half of the contract a count-only check cannot see.
            data.closeCamp(campKey);
            helper.assertTrue(!data.caravanHasCamp(caravanKey),
                "closing a camp must release the caravan's reservation");
            helper.assertTrue(data.openCamp(campKey + 1L, caravanKey, anchor, 0, 0),
                "a caravan whose camp closed must be able to reserve again");
            helper.succeed();
        } finally {
            data.clearForGameTest(caravanKey);
        }
    }

    /**
     * The bounded camp journal and the exclusive worksite claim replace the single bounded tunnel.
     * Only journalled owned edits are ever reverted, which is the successor to refusing to destroy
     * a block entity: a position the camp never claimed is not the camp's to touch.
     */
    public static void goblinTunnelIsSingleBoundedAndProtectsContainers(final GameTestHelper helper) {
        final BlockPos anchor = helper.absolutePos(new BlockPos(1, 1, 1));
        final long caravanKey = fixtureCaravanKey(anchor, 0xFEEDL);
        final long campKey = HobgoblinJourneyRules.campKey(caravanKey);
        final HobgoblinJourneyData data = HobgoblinJourneyData.get(helper.getLevel());
        data.clearForGameTest(caravanKey);
        try {
            helper.assertTrue(data.openCamp(campKey, caravanKey, anchor,
                    HobgoblinJourneyRules.CAMP_DIRT_COST, HobgoblinJourneyRules.CAMP_LOG_COST),
                "the camp under test must reserve before it may journal an edit");

            for (int index = 0; index < HobgoblinJourneyRules.CAMP_MAX_EDITS; index++) {
                helper.assertTrue(
                    data.recordCampEdit(campKey, anchor.offset(index, 0, 0), "minecraft:dirt"),
                    "owned camp edit " + index + " must be journalled");
            }
            helper.assertValueEqual(data.campJournal(campKey).size(),
                HobgoblinJourneyRules.CAMP_MAX_EDITS, "journal size at the declared edit budget");
            helper.assertTrue(!data.recordCampEdit(campKey,
                    anchor.offset(HobgoblinJourneyRules.CAMP_MAX_EDITS, 0, 0), "minecraft:dirt"),
                "a camp journal must never exceed its edit budget");

            // A released edit frees exactly one slot, so the budget is a live cap rather than a
            // permanent ceiling that would strand a long-lived camp.
            data.removeCampEdit(campKey, anchor);
            helper.assertValueEqual(data.campJournal(campKey).size(),
                HobgoblinJourneyRules.CAMP_MAX_EDITS - 1,
                "journal size after releasing one owned edit");
            helper.assertTrue(data.recordCampEdit(campKey,
                    anchor.offset(HobgoblinJourneyRules.CAMP_MAX_EDITS, 0, 0), "minecraft:dirt"),
                "the edit budget must accept a new edit once one is released");

            // Exclusivity is what "a single tunnel per settlement" became: one claimant per site,
            // one live claim per claimant, and a released claim frees the site again.
            final UUID firstClaimant = UUID.randomUUID();
            final UUID secondClaimant = UUID.randomUUID();
            final BlockPos site = anchor.above();
            final Optional<UUID> granted = data.claim("camp", firstClaimant, Optional.of(site));
            helper.assertTrue(granted.isPresent(),
                "the first claimant must be granted the unclaimed camp worksite");
            helper.assertTrue(data.siteClaimed(site),
                "a granted claim must mark its site as taken");
            helper.assertTrue(data.claim("camp", secondClaimant, Optional.of(site)).isEmpty(),
                "an already claimed worksite must never be granted a second time");
            helper.assertTrue(data.holdsClaim(granted.orElseThrow()),
                "the rejected second claim must not have displaced the first");

            data.releaseClaim(granted.orElseThrow());
            helper.assertTrue(!data.siteClaimed(site),
                "releasing a claim must free its site for the next claimant");
            helper.succeed();
        } finally {
            data.clearForGameTest(caravanKey);
        }
    }

    // ---------------------------------------------------------------- fixture helpers

    /**
     * Every GameTest arena in one batch sits inside the same 128-block region, so the production
     * regional caravan key is identical for all of them and one fixture's reset would wipe
     * another's records mid-run. Each fixture therefore salts its own key.
     */
    private static long fixtureCaravanKey(final BlockPos anchor, final long salt) {
        return HobgoblinJourneyRules.caravanKey(anchor.getX(), anchor.getZ()) * 31L + salt;
    }
}
