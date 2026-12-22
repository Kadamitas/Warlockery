package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.registry.ModItems;
import java.util.Optional;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** The unlocked lines are the progress record. Vanilla saves them, including their remaining uses. */
final class GoblinExchange {
    static final int RECOVERY_TICKS = 40;

    private GoblinExchange() {}

    private static Item dust() {
        return ModItems.ALL.get("ingredient_delvealloydust").get();
    }

    private static Item nugget() {
        return ModItems.ALL.get("ingredient_delvealloynugget").get();
    }

    private static Item ingot() {
        return ModItems.ALL.get("ingredient_delvealloyingot").get();
    }

    private static MerchantOffer barter(final Item first, final int quantity, final Item second,
                                         final int extra, final Item result, final int output) {
        return new MerchantOffer(new ItemCost(first, quantity), Optional.of(new ItemCost(second, extra)),
            new ItemStack(result, output), 7, 10, 0.0F);
    }

    private static boolean matches(final ItemStack stack, final Item item, final int count) {
        return stack.is(item) && stack.getCount() == count;
    }

    private static int stage(final MerchantOffer offer) {
        final ItemStack first = offer.getBaseCostA();
        final ItemStack second = offer.getCostB();
        final ItemStack result = offer.getResult();
        if (second.isEmpty()) return 0;
        if (matches(first, dust(), 9) && matches(second, Items.GOLD_NUGGET, 5) && matches(result, nugget(), 1)) return 1;
        if (matches(first, dust(), 16) && matches(second, Items.GOLD_INGOT, 1) && matches(result, nugget(), 2)) return 2;
        if (matches(first, nugget(), 9) && matches(second, Items.EMERALD, 1) && matches(result, ingot(), 1)) return 3;
        return 0;
    }

    static boolean fixedPrice(final MerchantOffer offer) {
        return stage(offer) != 0;
    }

    private static boolean obsolete(final MerchantOffer offer) {
        if (!offer.getCostB().isEmpty()) return false;
        final ItemStack first = offer.getBaseCostA();
        final ItemStack result = offer.getResult();
        return matches(first, dust(), 8) && matches(result, Items.EMERALD, 1)
            || (matches(first, dust(), 18) || matches(first, Items.EMERALD, 12)) && matches(result, nugget(), 1);
    }

    /** Preserve the rest of an existing shop, including special offers, XP and prior stock. */
    static void initialize(final GoblinProfession profession, final MerchantOffers offers) {
        if (profession != GoblinProfession.MINER && profession != GoblinProfession.PROSPECTOR) return;
        offers.removeIf(GoblinExchange::obsolete);
        if (offers.stream().noneMatch(GoblinExchange::fixedPrice)) {
            offers.add(barter(dust(), 9, Items.GOLD_NUGGET, 5, nugget(), 1));
        }
    }

    static void recover(final MerchantOffers offers, final RandomSource random) {
        if (offers.isEmpty()) return;
        final int highest = stage(offers.getLast());
        // A completed final trade replenishes only exhausted lines. Modern daily restocks
        // continue to govern the merchant's unrelated stock and specialty offers.
        for (int index = 0; index < offers.size(); index++) {
            final MerchantOffer line = offers.get(index);
            if (!line.isOutOfStock() || !fixedPrice(line)) continue;
            final int additional = 2 + random.nextInt(6) + random.nextInt(6);
            offers.set(index, new MerchantOffer(line.getItemCostA(), line.getItemCostB(), line.getResult().copy(),
                line.getUses(), line.getMaxUses() + additional, line.getXp(), line.getPriceMultiplier()));
        }
        if (highest == 1) offers.add(barter(dust(), 16, Items.GOLD_INGOT, 1, nugget(), 2));
        if (highest == 2) offers.add(barter(nugget(), 9, Items.EMERALD, 1, ingot(), 1));
    }
}
