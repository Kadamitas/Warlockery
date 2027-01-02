package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.WeightedPool;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;

public final class GoblinTradeCatalog {
    private static final long TREASURE_SALT = 0x6a09e667f3bcc909L;
    private static final long LEVEL_SALT = 0xbb67ae8584caa73bL;
    // The caravan's saved "miner" job now runs a nursery. Each level keeps the earlier plants.
    private static final List<List<OfferSpec>> WOODCUTTER = List.of(
        List.of(
            offer(vanillaId(Items.OAK_LOG), 12, vanillaId(Items.EMERALD), 1, 16, 2, 0.05F),
            offer(vanillaId(Items.EMERALD), 1, vanillaId(Items.OAK_SAPLING), 4, 8, 8, 0.12F),
            offer(vanillaId(Items.EMERALD), 1, vanillaId(Items.BONE_MEAL), 8, 8, 4, 0.12F)
        ),
        List.of(
            vanillaOffer(Items.EMERALD, 1, Items.BIRCH_SAPLING, 4),
            vanillaOffer(Items.EMERALD, 1, Items.SPRUCE_SAPLING, 4),
            vanillaOffer(Items.EMERALD, 1, Items.POPLAR_SAPLING, 4)
        ),
        List.of(
            vanillaOffer(Items.EMERALD, 2, Items.JUNGLE_SAPLING, 4),
            vanillaOffer(Items.EMERALD, 2, Items.ACACIA_SAPLING, 4),
            vanillaOffer(Items.EMERALD, 2, Items.DARK_OAK_SAPLING, 4),
            vanillaOffer(Items.EMERALD, 2, Items.PALE_OAK_SAPLING, 4),
            vanillaOffer(Items.EMERALD, 2, Items.CHERRY_SAPLING, 4),
            vanillaOffer(Items.EMERALD, 2, Items.MANGROVE_PROPAGULE, 4),
            vanillaOffer(Items.EMERALD, 2, Items.AZALEA, 4),
            vanillaOffer(Items.EMERALD, 2, Items.FLOWERING_AZALEA, 4)
        ),
        List.of(
            offer(vanillaId(Items.EMERALD), 3, mod("alder_sapling"), 2, 4, 18, 0.2F),
            offer(vanillaId(Items.EMERALD), 3, mod("hawthorn_sapling"), 2, 4, 18, 0.2F),
            offer(vanillaId(Items.EMERALD), 3, mod("rowan_sapling"), 2, 4, 18, 0.2F)
        ),
        List.of(
            vanillaOffer(Items.EMERALD, 3, Items.CRIMSON_FUNGUS, 2),
            vanillaOffer(Items.EMERALD, 3, Items.WARPED_FUNGUS, 2),
            offer(vanillaId(Items.EMERALD), 6, mod("hex_sapling"), 2, 2, 30, 0.2F)
        )
    );
    private static final Map<GoblinProfession, List<OfferSpec>> CORE = Map.of(
        GoblinProfession.MINER, List.of(
            offer(vanilla("coal", Items.COAL), 12, vanilla("emerald", Items.EMERALD), 1, 16, 2, 0.05F),
            offer(vanilla("emerald", Items.EMERALD), 8, mod("raw_delvealloy"), 1, 8, 8, 0.12F)
        ),
        GoblinProfession.SMITH, List.of(
            offer(mod("raw_delvealloy"), 4, vanilla("emerald", Items.EMERALD), 1, 12, 5, 0.08F),
            offer(vanilla("emerald", Items.EMERALD), 32, mod("delvealloypickaxe"), 1, 2, 20, 0.2F)
        ),
        GoblinProfession.SHAMAN, List.of(
            offer(vanilla("redstone", Items.REDSTONE), 8, mod("ingredient_whiff_of_magic"), 1, 12, 8, 0.08F),
            offer(vanilla("emerald", Items.EMERALD), 6, mod("ingredient_attuned_stone"), 1, 8, 12, 0.12F)
        ),
        GoblinProfession.PROSPECTOR, List.of(
            offer(mod("raw_silver"), 5, vanilla("emerald", Items.EMERALD), 1, 12, 5, 0.08F)
        )
    );
    private static final Map<CreatureKind, WeightedPool<OfferSpec>> SPECIALTIES = Map.of(
        CreatureKind.HOBGOBLIN, WeightedPool.of(
            weighted(vanillaOffer(Items.EMERALD, 10, Items.AMETHYST_SHARD, 4), 14),
            weighted(vanillaOffer(Items.EMERALD, 14, Items.BREEZE_ROD, 2), 10),
            weighted(vanillaOffer(Items.EMERALD, 16, Items.ECHO_SHARD, 2), 8),
            weighted(vanillaOffer(Items.EMERALD, 18, Items.NAUTILUS_SHELL, 2), 6),
            weighted(vanillaOffer(Items.EMERALD, 24, Items.HEART_OF_THE_SEA, 1), 3)
        ),
        CreatureKind.GOBLIN, WeightedPool.of(
            weighted(vanillaOffer(Items.EMERALD, 8, Items.WIND_CHARGE, 4), 14),
            weighted(vanillaOffer(Items.EMERALD, 12, Items.TNT, 3), 12),
            weighted(vanillaOffer(Items.EMERALD, 15, Items.OMINOUS_BOTTLE, 1), 7),
            weighted(vanillaOffer(Items.EMERALD, 18, Items.TRIAL_KEY, 1), 5),
            weighted(vanillaOffer(Items.EMERALD, 28, Items.OMINOUS_TRIAL_KEY, 1), 2)
        )
    );
    /**
     * The two patron level-1 catalogs. Patrons hold a fixed vocation rather than a rolled Goblin
     * profession, so their core offers are keyed on the exact kind. Stonebroker brokers worked
     * mineral wealth; Forgewarden deals in finished craft. Existing public items only.
     */
    private static final Map<CreatureKind, List<OfferSpec>> PATRON_CORE = Map.of(
        CreatureKind.STONEBROKER, List.of(
            offer(mod("raw_delvealloy"), 6, vanilla("emerald", Items.EMERALD), 2, 12, 10, 0.08F),
            offer(vanilla("emerald", Items.EMERALD), 10, mod("ingredient_delvealloynugget"), 4, 12, 12, 0.10F),
            offer(mod("ingredient_delvealloydust"), 12, vanilla("emerald", Items.EMERALD), 1, 12, 10, 0.08F)
        ),
        CreatureKind.FORGEWARDEN, List.of(
            offer(vanilla("emerald", Items.EMERALD), 14, mod("delvealloypickaxe"), 1, 4, 20, 0.15F),
            offer(mod("ingredient_delvealloyingot"), 3, vanilla("emerald", Items.EMERALD), 4, 8, 15, 0.10F),
            offer(vanilla("emerald", Items.EMERALD), 8, vanilla("blaze_powder", Items.BLAZE_POWDER), 4, 8, 12, 0.10F)
        )
    );
    /**
     * The two patron specialty pools. They are deliberately disjoint in reward: a Stonebroker
     * offers appraisal and mineral outcomes, a Forgewarden offers tools, armour, and forge stock.
     */
    private static final Map<CreatureKind, WeightedPool<OfferSpec>> PATRON_SPECIALTIES = Map.of(
        CreatureKind.STONEBROKER, WeightedPool.of(
            weighted(vanillaOffer(Items.EMERALD, 10, Items.AMETHYST_SHARD, 6), 14),
            weighted(vanillaOffer(Items.EMERALD, 14, Items.RAW_GOLD, 6), 12),
            weighted(vanillaOffer(Items.EMERALD, 16, Items.LAPIS_LAZULI, 12), 9),
            weighted(vanillaOffer(Items.EMERALD, 20, Items.DIAMOND, 1), 5),
            weighted(vanillaOffer(Items.EMERALD, 24, Items.ECHO_SHARD, 2), 3)
        ),
        CreatureKind.FORGEWARDEN, WeightedPool.of(
            weighted(vanillaOffer(Items.EMERALD, 12, Items.IRON_INGOT, 8), 14),
            weighted(vanillaOffer(Items.EMERALD, 16, Items.IRON_CHESTPLATE, 1), 11),
            weighted(vanillaOffer(Items.EMERALD, 18, Items.ANVIL, 1), 8),
            weighted(vanillaOffer(Items.EMERALD, 22, Items.DIAMOND_AXE, 1), 5),
            weighted(vanillaOffer(Items.EMERALD, 26, Items.NETHERITE_SCRAP, 1), 2)
        )
    );
    private static final WeightedPool<OfferSpec> TREASURES = WeightedPool.of(
        weighted(gobliniteOffer(1, Items.NAUTILUS_SHELL, 4), 18),
        weighted(gobliniteOffer(2, Items.HEART_OF_THE_SEA, 1), 12),
        weighted(gobliniteOffer(2, Items.ECHO_SHARD, 4), 12),
        weighted(gobliniteOffer(2, Items.OMINOUS_BOTTLE, 1), 9),
        weighted(gobliniteOffer(3, Items.TRIAL_KEY, 1), 7),
        weighted(gobliniteOffer(4, Items.OMINOUS_TRIAL_KEY, 1), 4),
        weighted(gobliniteOffer(5, Items.HEAVY_CORE, 1), 2),
        weighted(gobliniteOffer(5, Items.ELYTRA, 1), 1)
    );

    /** Shared trading progress for goblins and caravan merchants. */
    public record Merchant(int level, int xp, int restocksToday, int restockSpacingTicks) {
        static final int MIN_MERCHANT_LEVEL = 1;
        static final int MAX_RESTOCKS_PER_DAY = 2;
        static final int RESTOCK_SPACING_TICKS = 2_400;
        private static final int[] LEVEL_XP_THRESHOLDS = {0, 10, 70, 150, 250};

        public Merchant {
            level = clampMerchantLevel(level);
            xp = Math.max(0, xp);
            restocksToday = Math.clamp(restocksToday, 0, MAX_RESTOCKS_PER_DAY);
            restockSpacingTicks = Math.clamp(restockSpacingTicks, 0, RESTOCK_SPACING_TICKS);
        }

        static int clampMerchantLevel(final int level) {
            return Math.clamp(level, MIN_MERCHANT_LEVEL, LEVEL_XP_THRESHOLDS.length);
        }

        static int levelForXp(final int xp) {
            int level = MIN_MERCHANT_LEVEL;
            while (level < LEVEL_XP_THRESHOLDS.length && xp >= LEVEL_XP_THRESHOLDS[level]) {
                level++;
            }
            return level;
        }

        static Merchant initial() {
            return new Merchant(MIN_MERCHANT_LEVEL, 0, 0, 0);
        }

        Merchant withXp(final int updated) {
            return new Merchant(levelForXp(updated), updated, restocksToday, restockSpacingTicks);
        }

        Merchant tickSpacing() {
            return restockSpacingTicks == 0 ? this : new Merchant(level, xp, restocksToday, restockSpacingTicks - 1);
        }

        Merchant afterRestock() {
            return new Merchant(level, xp, restocksToday + 1, RESTOCK_SPACING_TICKS);
        }

        Merchant onNewDay() {
            return new Merchant(level, xp, 0, 0);
        }

        void write(final CompoundTag tag) {
            tag.putInt("Level", level);
            tag.putInt("Xp", xp);
            tag.putInt("Restocks", restocksToday);
            tag.putInt("RestockGap", restockSpacingTicks);
        }

        static Merchant read(final CompoundTag tag) {
            return new Merchant(tag.getIntOr("Level", MIN_MERCHANT_LEVEL), tag.getIntOr("Xp", 0),
                tag.getIntOr("Restocks", 0), tag.getIntOr("RestockGap", 0));
        }
    }

    private GoblinTradeCatalog() {
    }

    public static List<MerchantOffer> createOffers(
        final CreatureKind kind,
        final GoblinProfession profession,
        final long seed,
        final int level
    ) {
        return offersForLevel(kind, profession, seed, level).stream()
            .map(OfferSpec::toMerchantOffer)
            .toList();
    }

    public static List<OfferSpec> offersForLevel(
        final CreatureKind kind,
        final GoblinProfession profession,
        final long seed,
        final int level
    ) {
        if (isWoodcutter(kind, profession)) return woodcutterOffers(level);
        return switch (Math.clamp(level, 1, 5)) {
            case 1 -> coreOffers(profession);
            case 2, 3, 4 -> List.of(specialty(kind, seed ^ LEVEL_SALT * level));
            case 5 -> List.of(treasure(seed));
            default -> throw new IllegalStateException("Clamped goblin trade level is outside its range");
        };
    }

    static boolean isWoodcutter(final CreatureKind kind, final GoblinProfession profession) {
        return kind == CreatureKind.HOBGOBLIN && profession == GoblinProfession.MINER;
    }

    private static List<OfferSpec> woodcutterOffers(final int level) {
        return WOODCUTTER.stream().limit(Merchant.clampMerchantLevel(level)).flatMap(List::stream).toList();
    }

    /** Retire the previous miner and caravan rolls. Keep custom trades and saved uses on matching stock. */
    static void restoreWoodcutterOffers(final MerchantOffers stock, final int level) {
        stock.removeIf(offer -> GoblinExchange.fixedPrice(offer) || GoblinExchange.obsolete(offer)
            || coreOffers(GoblinProfession.MINER).stream().anyMatch(spec -> spec.matches(offer))
            || SPECIALTIES.get(CreatureKind.HOBGOBLIN).entries().stream().anyMatch(entry -> entry.value().matches(offer))
            || TREASURES.entries().stream().anyMatch(entry -> entry.value().matches(offer)));
        for (final OfferSpec spec : woodcutterOffers(level)) {
            if (stock.stream().noneMatch(spec::matches)) stock.add(spec.toMerchantOffer());
        }
    }

    public static List<OfferSpec> coreOffers(final GoblinProfession profession) {
        return CORE.getOrDefault(profession, List.of());
    }

    /**
     * The exact F12 patron offer list. Level 1 supplies the kind's three core offers, levels 2 to 4
     * each add one kind-specific specialty, and level 5 adds one shared treasure. Selection is
     * deterministic from the supplied seed, which the patron derives from its identity, its exact
     * kind, its merchant level, and its restock epoch.
     */
    public static List<MerchantOffer> createPatronOffers(
        final CreatureKind kind,
        final long seed,
        final int level
    ) {
        return patronOffersForLevel(kind, seed, level).stream()
            .map(OfferSpec::toMerchantOffer)
            .toList();
    }

    public static List<OfferSpec> patronOffersForLevel(
        final CreatureKind kind,
        final long seed,
        final int level
    ) {
        return switch (Math.clamp(level, 1, 5)) {
            case 1 -> patronCoreOffers(kind);
            case 2, 3, 4 -> List.of(patronSpecialty(kind, seed ^ LEVEL_SALT * level));
            case 5 -> List.of(treasure(seed));
            default -> throw new IllegalStateException("Clamped patron trade level is outside its range");
        };
    }

    public static List<OfferSpec> patronCoreOffers(final CreatureKind kind) {
        return PATRON_CORE.getOrDefault(kind, List.of());
    }

    public static OfferSpec patronSpecialty(final CreatureKind kind, final long seed) {
        final WeightedPool<OfferSpec> pool = PATRON_SPECIALTIES.get(kind);
        if (pool == null) {
            throw new IllegalArgumentException("Only Stonebroker and Forgewarden have patron pools");
        }
        return pool.select(seed);
    }

    public static List<OfferSpec> patronSpecialtyOffers(final CreatureKind kind) {
        final WeightedPool<OfferSpec> pool = PATRON_SPECIALTIES.get(kind);
        return pool == null
            ? List.of()
            : pool.entries().stream().map(WeightedPool.Entry::value).toList();
    }

    public static OfferSpec specialty(final CreatureKind kind, final long seed) {
        return SPECIALTIES.getOrDefault(kind, SPECIALTIES.get(CreatureKind.HOBGOBLIN)).select(seed);
    }

    public static OfferSpec treasure(final long seed) {
        return TREASURES.select(seed ^ TREASURE_SALT);
    }

    public static List<OfferSpec> treasureOffers() {
        return TREASURES.entries().stream().map(WeightedPool.Entry::value).toList();
    }

    public static Optional<OfferSpec> elytraOffer() {
        return treasureOffers().stream().filter(offer -> offer.reward().id().equals("minecraft:elytra")).findFirst();
    }

    private static WeightedPool.Entry<OfferSpec> weighted(final OfferSpec offer, final int weight) {
        return WeightedPool.entry(offer, weight);
    }

    private static OfferSpec vanillaOffer(
        final Item cost,
        final int costCount,
        final Item reward,
        final int rewardCount
    ) {
        return offer(vanillaId(cost), costCount, vanillaId(reward), rewardCount, 4, 18, 0.2F);
    }

    private static OfferSpec gobliniteOffer(final int ingots, final Item reward, final int rewardCount) {
        return offer(mod("ingredient_delvealloyingot"), ingots, vanillaId(reward), rewardCount, 1, 30, 0.3F);
    }

    private static OfferSpec offer(
        final ItemRef cost,
        final int costCount,
        final ItemRef reward,
        final int rewardCount,
        final int maxUses,
        final int xp,
        final float priceMultiplier
    ) {
        return new OfferSpec(cost, costCount, reward, rewardCount, maxUses, xp, priceMultiplier);
    }

    private static ItemRef vanillaId(final Item item) {
        return vanilla(BuiltInRegistries.ITEM.getKey(item).getPath(), item);
    }

    private static ItemRef vanilla(final String id, final Item item) {
        return new ItemRef("minecraft:" + id, () -> item);
    }

    private static ItemRef mod(final String id) {
        return new ItemRef("warlockery:" + id, () -> ModItems.ALL.get(id).get());
    }

    public record ItemRef(String id, Supplier<? extends ItemLike> item) {
        public ItemRef {
            if (id.isBlank() || item == null) {
                throw new IllegalArgumentException("Trade item references need an id and item supplier");
            }
        }
    }

    public record OfferSpec(
        ItemRef cost,
        int costCount,
        ItemRef reward,
        int rewardCount,
        int maxUses,
        int xp,
        float priceMultiplier
    ) {
        public OfferSpec {
            if (costCount < 1 || rewardCount < 1 || maxUses < 1 || xp < 0 || priceMultiplier < 0.0F) {
                throw new IllegalArgumentException("Trade quantities, uses, experience, and pricing must be valid");
            }
        }

        private boolean matches(final MerchantOffer offer) {
            final ItemStack base = offer.getBaseCostA();
            final ItemStack result = offer.getResult();
            return offer.getCostB().isEmpty() && base.is(cost.item().get().asItem()) && base.getCount() == costCount
                && result.is(reward.item().get().asItem()) && result.getCount() == rewardCount;
        }

        public MerchantOffer toMerchantOffer() {
            return new MerchantOffer(
                new ItemCost(cost.item().get(), costCount),
                new ItemStack(reward.item().get(), rewardCount),
                maxUses,
                xp,
                priceMultiplier
            );
        }
    }
}
