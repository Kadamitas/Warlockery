package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.item.divination.BeastSpeechRules.Currency;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** Rolls stock once per creature. Discounts are applied to a customer's copy only. */
final class BeastSpeechOffers {
    private BeastSpeechOffers() {}

    private static Item ingredient(final String id) {
        return ModItems.ALL.get("ingredient_" + id).get();
    }

    private static Item token(final Currency currency) {
        return switch (currency) {
            case BLAZE_ROD -> Items.BLAZE_ROD;
            case MAGMA_CREAM -> Items.MAGMA_CREAM;
            case DIAMOND -> Items.DIAMOND;
            case EMERALD -> Items.EMERALD;
            case GOLD -> Items.GOLD_INGOT;
        };
    }

    static void discount(final MerchantOffer offer) {
        final ItemStack cost = offer.getBaseCostA();
        for (Currency currency : Currency.values()) {
            if (cost.is(token(currency))) {
                offer.setSpecialPriceDiff(-currency.reduction(cost.getCount()));
                return;
            }
        }
    }

    private static void add(final MerchantOffers pool, final Item price, final int count, final ItemStack result,
                            final int uses) {
        pool.add(new MerchantOffer(new ItemCost(price, Math.min(price.getDefaultInstance().getMaxStackSize(), count)), result, uses, 0, 0.0F));
    }

    private static MerchantOffers choose(final MerchantOffers candidates, final int count, final RandomSource random) {
        final MerchantOffers chosen = new MerchantOffers();
        while (chosen.size() < count && !candidates.isEmpty()) {
            chosen.add(candidates.remove(random.nextInt(candidates.size())));
        }
        return chosen;
    }

    private static void priced(final MerchantOffers pool, final RandomSource random, final int base, final ItemStack result) {
        final Currency currency = Currency.roll(random.nextInt(100));
        add(pool, token(currency), currency.price(base), result, 2);
    }

    static MerchantOffers demon(final Mob target) {
        final RandomSource random = target.getRandom();
        final int size = random.nextIntBetweenInclusive(6, 9);
        final MerchantOffers pool = new MerchantOffers();
        final var registry = target.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (int i = 0; i < size; ++i) {
            registry.getRandom(random).ifPresent(enchantment -> {
                final int level = random.nextIntBetweenInclusive(enchantment.value().getMinLevel(), enchantment.value().getMaxLevel());
                final ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
                book.enchant(enchantment, level);
                priced(pool, random, 2 + random.nextInt(5 + level * 10) + 3 * level, book);
            });
        }
        if (random.nextInt(4) == 0) priced(pool, random, 8 + random.nextInt(3),
            new ItemStack(ingredient("spectral_dust"), 3 + random.nextInt(4)));
        if (random.nextInt(4) == 0) priced(pool, random, 8 + random.nextInt(3),
            new ItemStack(ingredient("dog_tongue"), 4 + random.nextInt(4)));
        if (random.nextInt(100) < 15) priced(pool, random, 20 + random.nextInt(10),
            new ItemStack(ingredient("redstone_soup")));
        if (random.nextInt(100) < 15) add(pool, Items.DIAMOND, 1, new ItemStack(Items.GHAST_TEAR, 2), 2);
        if (random.nextInt(100) < 15) add(pool, Items.DIAMOND, 1, new ItemStack(Items.ENDER_PEARL, 2), 2);
        final MerchantOffers offers = choose(pool, size - 1, random);
        final Currency heart = Currency.roll(random.nextInt(100));
        add(offers, token(heart), heart.heartPrice(), new ItemStack(ModItems.ALL.get("demonheart").get()), 2);
        Collections.swap(offers, offers.size() - 1, random.nextInt(Math.min(3, offers.size())));
        return offers;
    }

    private static ItemStack commonReward(final RandomSource random) {
        return switch (random.nextInt(18)) {
            case 0 -> new ItemStack(ingredient("mandrake_root"), 3);
            case 1 -> new ItemStack(ingredient("belladonna"), 3);
            case 2 -> new ItemStack(ingredient("artichoke"), 3);
            case 3 -> new ItemStack(Items.OAK_SAPLING, 4);
            case 4 -> new ItemStack(Items.SPRUCE_SAPLING, 4);
            case 5 -> new ItemStack(Items.BIRCH_SAPLING, 4);
            case 6 -> new ItemStack(Items.JUNGLE_SAPLING, 4);
            case 7 -> new ItemStack(Items.SUGAR_CANE, 2);
            case 8 -> new ItemStack(Items.CACTUS, 2);
            case 9 -> new ItemStack(Items.GOLD_NUGGET, 5);
            case 10 -> new ItemStack(Items.IRON_INGOT, 2);
            case 11 -> new ItemStack(Items.BONE, 4);
            case 12 -> new ItemStack(Items.FLINT, 5);
            case 13 -> new ItemStack(ingredient("dog_tongue"), 2);
            case 14 -> new ItemStack(Items.POTATO, 5);
            case 15 -> new ItemStack(Items.POISONOUS_POTATO, 2);
            case 16 -> new ItemStack(Items.CARROT, 5);
            default -> new ItemStack(Items.CLAY_BALL, 10);
        };
    }

    static MerchantOffers animal(final Mob mob) {
        final RandomSource random = mob.getRandom();
        final var goods = new ArrayList<ItemStack>();
        final Item rareSeed = ingredient("bramble_colossus_seed");
        goods.add(commonReward(random));
        if (random.nextInt(100) < 3) goods.add(new ItemStack(rareSeed));
        final var type = mob.getType();
        final boolean undead = mob.typeHolder().is(EntityTypeTags.UNDEAD);
        final List<Item> payment;
        if (type == EntityTypes.CREEPER) {
            payment = List.of(Items.GUNPOWDER, Items.COD);
            if (random.nextInt(100) < 5) goods.add(new ItemStack(ingredient("spectral_dust"), 2));
            if (random.nextInt(10) == 0) goods.add(new ItemStack(rareSeed));
            if (random.nextInt(100) < 2) goods.add(new ItemStack(ingredient("creeper_heart")));
        } else if (undead) {
            payment = List.of(Items.BONE);
            goods.add(new ItemStack(ingredient("spectral_dust")));
        } else {
            payment = switch (BeastSpeechTradeCatalog.partner(mob)) {
                case PIG -> {
                    goods.add(new ItemStack(Items.BROWN_MUSHROOM, 5));
                    goods.add(new ItemStack(Items.RED_MUSHROOM, 5));
                    yield List.of(Items.CARROT, Items.APPLE, Items.POTATO);
                }
                case HORSE -> {
                    if (random.nextInt(100) == 0) goods.add(new ItemStack(Items.SADDLE));
                    yield List.of(Items.CARROT, Items.APPLE, Items.WHEAT);
                }
                case WOLF -> {
                    goods.add(new ItemStack(Items.BONE, 5));
                    yield List.of(Items.BEEF, Items.PORKCHOP, Items.CHICKEN);
                }
                case CAT -> List.of(Items.MILK_BUCKET, Items.COD);
                case COW, SHEEP -> List.of(Items.WHEAT);
                case CHICKEN -> {
                    goods.add(new ItemStack(Items.FEATHER, 10));
                    goods.add(new ItemStack(Items.EGG, 5));
                    yield List.of(Items.WHEAT_SEEDS);
                }
                case BAT -> {
                    goods.add(new ItemStack(ingredient("bat_wool"), 5));
                    yield List.of(Items.WHEAT_SEEDS, Items.WHEAT, Items.BEEF, Items.PORKCHOP);
                }
                case SPIDER -> {
                    goods.add(new ItemStack(Items.STRING, 8));
                    goods.add(new ItemStack(ingredient("web"), 4));
                    yield List.of(Items.BEEF, Items.PORKCHOP, Items.CHICKEN, Items.COD);
                }
                case AQUATIC -> {
                    if (type == EntityTypes.SQUID || type == EntityTypes.GLOW_SQUID) goods.add(new ItemStack(Items.INK_SAC, 10));
                    yield List.of(Items.COD);
                }
                default -> List.of(Items.BEEF, Items.PORKCHOP, Items.CHICKEN, Items.COD, Items.WHEAT,
                    Items.WHEAT_SEEDS, Items.CARROT, Items.APPLE, Items.POTATO);
            };
            if (type == EntityTypes.WOLF || type == EntityTypes.PIG) {
                if (random.nextInt(100) < 2) goods.add(new ItemStack(Items.EMERALD));
                if (random.nextInt(100) == 0) goods.add(new ItemStack(Items.DIAMOND));
            }
        }
        final MerchantOffers pool = new MerchantOffers();
        for (ItemStack result : goods) {
            final int cap = result.getCount();
            result.setCount(Math.min(result.getMaxStackSize(), random.nextInt(cap) + (cap > 4 ? 3 : 1)));
            final boolean rare = undead || result.is(rareSeed) || result.is(Items.DIAMOND)
                || result.is(Items.EMERALD) || result.is(Items.SADDLE);
            final int rate = random.nextInt(2) + (result.getCount() > 4 ? 1 : 2);
            final int price = random.nextInt(2) + result.getCount() * rate * (rare ? 2 : 1);
            add(pool, payment.get(random.nextInt(payment.size())), price, result, 1 + random.nextInt(2));
        }
        return choose(pool, 1 + random.nextInt(2), random);
    }
}
