package com.kadamitas.warlockery.entity.lycan;

import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

public final class LycanVillagerGameTests {
    private LycanVillagerGameTests() { }
    public static void signatureOffersSurviveProfessionAndReload(final GameTestHelper h) { withLycan(h, lycan -> {
        lycan.setWolfVariant(h.getLevel().registryAccess().getOrThrow(WolfVariants.CHESTNUT));
        lycan.setVillagerData(lycan.getVillagerData().withProfession(h.getLevel().registryAccess(), VillagerProfession.FARMER));
        final MerchantOffer ordinary = new MerchantOffer(new ItemCost(Items.WHEAT, 20), new ItemStack(Items.EMERALD), 4, 1, 0.05F);
        lycan.getOffers().add(0, ordinary);
        h.assertTrue(lycan.getOffers().contains(ordinary), "profession reconciliation preserves the ordinary offer object and its state");
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, h.getLevel().registryAccess());
        lycan.saveWithoutId(output);
        final LycanVillagerEntity loaded = (LycanVillagerEntity) ModEntities.ALL.get("lycan_villager").get()
            .create(h.getLevel(), EntitySpawnReason.LOAD);
        h.assertTrue(loaded != null, "registered Lycan must reload");
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, h.getLevel().registryAccess(), output.buildResult().copy()));
        h.assertTrue(loaded.wolfVariant().is(WolfVariants.CHESTNUT), "the coat survives a job change and reload");
        for (final var signature : LycanVillagerEntity.signatureOffers()) {
            h.assertValueEqual(loaded.getOffers().stream().filter(offer -> LycanVillagerEntity.sameOffer(offer, signature)).count(),
                1L, "profession and entity reload retain exactly one complete signature tuple");
        }
        h.assertTrue(loaded.getOffers().stream().anyMatch(offer -> LycanVillagerEntity.sameOffer(offer, ordinary)),
            "entity reload preserves the ordinary profession offer tuple");
        loaded.discard();
    }); }

    private static void withLycan(final GameTestHelper helper, final java.util.function.Consumer<LycanVillagerEntity> test) {
        withLycan(helper, test, lycan -> { });
    }

    private static void withLycan(final GameTestHelper helper, final java.util.function.Consumer<LycanVillagerEntity> test,
                                  final java.util.function.Consumer<LycanVillagerEntity> setup) {
        final LycanVillagerEntity lycan = (LycanVillagerEntity) helper.spawn(
            ModEntities.ALL.get("lycan_villager").get(), new BlockPos(1, 1, 1), EntitySpawnReason.EVENT);
        setup.accept(lycan);
        helper.runAfterDelay(2L, () -> {
            try { test.accept(lycan); helper.succeed(); } finally { lycan.discard(); }
        });
    }
}
