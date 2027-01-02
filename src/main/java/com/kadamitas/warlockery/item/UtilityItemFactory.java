package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.item.divination.BeastSpeechCharmItem;
import com.kadamitas.warlockery.item.divination.SeerStoneItem;
import com.kadamitas.warlockery.item.manual.ManualItem;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.item.replication.ReplicationChargeItem;
import com.kadamitas.warlockery.item.replication.ReplicationStaffItem;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModFluids;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SnowballItem;

public final class UtilityItemFactory {
    private static final Map<String, Function<Item.Properties, Item>> FACTORIES = createFactories();

    private UtilityItemFactory() {
    }

    public static boolean supports(final String id) {
        return FACTORIES.containsKey(id);
    }

    public static Item create(final String id, final Item.Properties properties) {
        return FACTORIES.getOrDefault(id, Item::new).apply(properties);
    }

    private static Map<String, Function<Item.Properties, Item>> createFactories() {
        final Map<String, Function<Item.Properties, Item>> factories = new LinkedHashMap<>();
        factories.put("divinerlava", properties -> new FluidDivinerItem(properties.durability(50), FluidTags.LAVA, "lava"));
        factories.put("divinerwater", properties -> new FluidDivinerItem(properties.durability(50), FluidTags.WATER, "water"));
        factories.put("handbow", HandbowItem::new);
        factories.put("ingredient_stake", WoodenStakeItem::new);
        factories.put("hellhound_head", SeawolfHeadItem::new);
        factories.put("deathscowl", DeathHoodItem::new);
        factories.put("coffin", p -> new PlacementAliasItem(ModBlocks.ALL.get("coffinblock").get(), p));
        factories.put("ingredient_door_rowan", p -> new PlacementAliasItem(ModBlocks.ALL.get("rowanwooddoor").get(), p));
        factories.put("ingredient_door_alder", p -> new PlacementAliasItem(ModBlocks.ALL.get("alderwooddoor").get(), p));
        factories.put("ingredient_door_ice", p -> new PlacementAliasItem(ModBlocks.ALL.get("icedoor").get(), p));
        factories.put("boline", BolineItem::new);
        factories.put("biomenote", BiomeNoteItem::new);
        factories.put("playercompass", PlayerCompassItem::new);
        factories.put("shelfcompass", ShelfCompassItem::new);
        factories.put("brewbag", BrewSatchelItem::new);
        factories.put("hornofthehunt", properties -> new SummoningFocusItem(
            properties,
            () -> ModEntities.ALL.get("thorned_pursuer").get(),
            false
        ));
        factories.put("archfiends_urn", ArchfiendsUrnItem::new);
        factories.put("ingredient_fool_skull", properties -> new SummoningFocusItem(
            properties.stacksTo(1),
            () -> ModEntities.ALL.get("pale_steed").get(),
            true
        ));
        factories.put("ingredient_soul_of_torment", properties -> new TormentSoulItem(properties.stacksTo(1).durability(64)));
        factories.put("ingredient_infernal_animus", InfernalAnimusItem::new);
        factories.put("ingredient_broom", properties -> new BroomItem(properties.durability(128)));
        factories.put("ingredient_broom_enchanted", properties -> new FlyingBroomItem(properties.durability(512)));
        factories.put("ruby_slippers", HomewardSlippersItem::new);
        factories.put("mysticbranch", properties -> new ArcaneFocusItem(properties.rarity(Rarity.RARE)));
        factories.put("sungrenade", SunGrenadeItem::new);
        factories.put("deathshand", HandOfDeathItem::new);
        factories.put("hedge_crones_hat", Item::new);
        factories.put("spectralstone", SpectralStoneItem::new);
        factories.put("ingredient_necro_stone", NecromanticFocusItem::new);
        factories.put("ingredient_waystone", properties -> new WaystoneItem(properties, WaystoneItem.Kind.BASE));
        factories.put("ingredient_waystone_bound", properties -> new WaystoneItem(properties, WaystoneItem.Kind.POSITION));
        factories.put("ingredient_waystone_creature_bound", properties -> new WaystoneItem(properties, WaystoneItem.Kind.CREATURE));
        factories.put("ingredient_seer_stone", SeerStoneItem::new);
        factories.put("ingredient_contract_torment", TormentContractItem::new);
        factories.put("bitingbelt", BitingBeltItem::new);
        factories.put("glassgoblet", BloodGobletItem::new);
        factories.put("beast_speech_charm", properties -> new BeastSpeechCharmItem(properties, false));
        factories.put("silver_tongue_charm", properties -> new BeastSpeechCharmItem(properties, true));
        factories.put("ingredient_door_key", properties -> new RowanKeyItem(properties, 1));
        factories.put("ingredient_door_keyring", properties -> new RowanKeyItem(properties, RowanKeyItem.UNLIMITED_CAPACITY));
        factories.put("mirror", MirrorItem::new);
        factories.put("replication_staff", ReplicationStaffItem::new);
        factories.put("replication_charge", ReplicationChargeItem::new);
        factories.put("universal_antidote", UniversalAntidoteItem::new);
        factories.put("ingredient_warm_blood", WarmBloodItem::new);
        factories.put("ingredient_matriarchs_blood", MatriarchsBloodItem::new);
        factories.put("ingredient_flying_ointment", p -> RitualDrink.create(p, MobEffects.POISON, 1200, 2));
        factories.put("ingredient_ghost_of_the_light", p -> RitualDrink.create(p, MobEffects.POISON, 1200, 1));
        factories.put("ingredient_soul_of_the_world", p -> RitualDrink.create(p, MobEffects.POISON, 1200, 1));
        factories.put("ingredient_spirit_of_the_veil", p -> RitualDrink.create(p, MobEffects.POISON, 1200, 1));
        factories.put("ingredient_mysticunguent", p -> RitualDrink.create(p.rarity(Rarity.RARE), MobEffects.WEAKNESS, 1200, 1));
        factories.put("ingredient_happenstance_oil", p -> RitualDrink.create(p, MobEffects.NIGHT_VISION, 1200, 0));
        factories.put("ingredient_infusion_base", p -> RitualDrink.create(p, MobEffects.WITHER, 200, 3));
        factories.put("wolftoken", ProgressionTokenItem::new);

        factories.put("ingredient_annointing_paste", AnointingPasteItem::new);
        factories.put("ingredient_chalice_full", p -> new FilledChaliceItem(ModBlocks.ALL.get("chalice").get(), p));
        factories.put("ingredient_pentacle", p -> new BlockItem(ModBlocks.ALL.get("pentacle").get(), p));
        factories.put("circletalisman", properties -> new CircleTalismanItem(properties.stacksTo(16)));
        factories.put("bucketbrew", BrewBucketItem::new);
        factories.put("bucketerosionbrew", properties -> new BucketItem(
            ModFluids.EROSION_SOURCE.get(),
            properties.stacksTo(1).craftRemainder(Items.BUCKET)
        ));
        factories.put("bucketspirit", properties -> new BucketItem(
            ModFluids.SPIRIT_SOURCE.get(),
            properties.stacksTo(1).craftRemainder(Items.BUCKET)
        ));
        factories.put("buckethollowtears", properties -> new BucketItem(
            ModFluids.HOLLOW_TEARS_SOURCE.get(),
            properties.stacksTo(1).craftRemainder(Items.BUCKET)
        ));
        factories.put("mutator", MutatingSprigItem::new);
        factories.put("seedsdreamroot", properties ->
            new MinedrakeBulbItem(ModBlocks.ALL.get("dreamroot").get(), properties));
        factories.put("ingredient_apple_wormy", properties ->
            new ResourceFoodItem(properties, ResourceFoodItem.Profile.WORMY_APPLE));
        factories.put("ingredient_artichoke", WaterArtichokeGlobeItem::new);
        factories.put("ingredient_attuned_stone", properties -> new AttunedStoneItem(properties, false));
        factories.put("ingredient_attuned_stone_charged", properties -> new AttunedStoneItem(properties, true));
        factories.put("ingredient_bat_ball", properties -> new BatBallItem(properties.stacksTo(1)));
        factories.put("ingredient_berries_rowan", properties ->
            new ResourceFoodItem(properties, ResourceFoodItem.Profile.ROWAN_BERRIES));
        factories.put("ingredient_bone_needle", BoneNeedleItem::new);
        factories.put("ingredient_creeper_heart", CreeperHeartItem::new);
        factories.put("ingredient_frozen_heart", properties ->
            new ResourceFoodItem(properties, ResourceFoodItem.Profile.FROZEN_HEART));
        factories.put("ingredient_graveyard_dust", GraveyardDustItem::new);
        factories.put("ingredient_icy_needle", IcyNeedleItem::new);
        factories.put("ingredient_purified_milk", PurifiedMilkItem::new);
        factories.put("ingredient_bramble_colossus_seed", TreefydSeedItem::new);
        factories.put("ingredient_rock", SnowballItem::new);
        factories.put("ingredient_quicklime", QuicklimeItem::new);
        factories.put("ingredient_redstone_soup", RedstoneSoupItem::new);
        factories.put("ingredient_sleeping_apple", NightmareAppleItem::new);
        factories.put("ingredient_subdued_spirit", properties -> new VillageSpiritItem(properties, true));
        factories.put("ingredient_subdued_spirit_village", properties ->
            new VillageSpiritItem(properties.stacksTo(1), false));
        factories.put("ingredient_wolfsbane", WolfsbaneItem::new);

        ManualProfile.ids().forEach(id -> factories.put(
            id,
            properties -> new ManualItem(properties, ManualProfile.find(id).orElseThrow())
        ));
        return factories;
    }
}
