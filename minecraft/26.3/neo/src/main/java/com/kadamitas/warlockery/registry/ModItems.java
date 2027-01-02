package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverBlock;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverMode;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.entity.lycan.HunterBoltItem;
import com.kadamitas.warlockery.item.ArcaneFocusItem;
import com.kadamitas.warlockery.item.CaneSwordItem;
import com.kadamitas.warlockery.item.ChalkItem;
import com.kadamitas.warlockery.item.DollItem;
import com.kadamitas.warlockery.item.DollKind;
import com.kadamitas.warlockery.item.EquipmentFactory;
import com.kadamitas.warlockery.item.InfusedBrewItem;
import com.kadamitas.warlockery.item.MoonCharmItem;
import com.kadamitas.warlockery.item.ParasyticLouseItem;
import com.kadamitas.warlockery.item.SplittingBoltItem;
import com.kadamitas.warlockery.item.SympatheticVialItem;
import com.kadamitas.warlockery.item.ThornSpearItem;
import com.kadamitas.warlockery.item.UtilityItemFactory;
import com.kadamitas.warlockery.item.VerdantCatalystItem;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister<Item> REGISTRY = DeferredRegister.create(Registries.ITEM, Warlockery.MOD_ID);
    private static final Map<String, DeferredHolder<Item, ? extends Item>> MUTABLE_ITEMS = new LinkedHashMap<>();
    private static final Set<String> SINGLE_STACK_ITEMS = Set.of(
        "ritual_knife", "boline", "canesword", "coffin", "deathscowl", "deathshand", "divinerlava", "divinerwater",
        "replication_staff", "hornofthehunt", "thorn_spear", "delvealloypickaxe", "mirror", "mysticbranch",
        "playercompass", "stonebrokers_quiver", "shelfcompass", "silversword", "sympathetic_vial", "arcane_focus",
        "louse", "servitude_collar"
    );
    private static final Map<String, String> SEED_TO_CROP = Map.of(
        "garlic", "garlicplant",
        "seedsartichoke", "artichoke",
        "seedsbelladonna", "belladonna",
        "seedsmandrake", "mandrake",
        "seedsdreamroot", "dreamroot",
        "seedssnowbell", "snowbell",
        "seedswolfsbane", "wolfsbane",
        "seedswormwood", "wormwood"
    );
    private static final Map<String, DreamWeaverMode> DREAM_WEAVER_MODES = DreamWeaverMode.VALUES.stream()
        .collect(java.util.stream.Collectors.toUnmodifiableMap(DreamWeaverMode::itemId, mode -> mode));
    private static final Map<String, String> CHALK_GLYPHS = Map.of(
        "chalkinfernal", "circleglyphinfernal",
        "chalk_veil", "circleglyph_veil",
        "chalkritual", "circleglyphritual"
    );
    private static final Set<String> ARROW_IDS = Set.of(
        "ingredient_bolt_anti_magic",
        "ingredient_bolt_holy",
        "ingredient_bolt_silver",
        "ingredient_bolt_stake"
    );
    public static final Map<String, DeferredHolder<Item, ? extends Item>> ALL;

    static {
        ModBlocks.ALL.forEach((id, block) -> {
            if (!ContentCatalog.CROPS.contains(id)
                && !ConnectedGlyphBlock.supports(id)
                && !"pentacle".equals(id)) {
                register(id, () -> "leapinglily".equals(id)
                    ? new PlaceOnWaterBlockItem(block.get(), properties(id))
                    : "demonheart".equals(id) ? new com.kadamitas.warlockery.item.DemonHeartItem(block.get(), properties(id))
                    : new BlockItem(block.get(), properties(id)));
            }
        });

        ContentCatalog.ITEMS.stream()
            .map(ContentCatalog::modernize)
            .filter(id -> !MUTABLE_ITEMS.containsKey(id))
            .forEach(id -> register(id, () -> createCatalogItem(id)));

        ContentCatalog.INGREDIENTS.forEach(catalogName -> {
            final String id = ContentCatalog.ingredientId(catalogName);
            register(id, () -> createIngredient(id));
        });
        ContentCatalog.BREWS.forEach(id -> register(id, () -> BrewFactory.create(properties(id), id)));
        ALL = Collections.unmodifiableMap(MUTABLE_ITEMS);
        REGISTRY.addAlias(Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "witchhat"),
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "warlockhat"));
        REGISTRY.addAlias(Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "witchrobe"),
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "warlockrobe"));
    }

    private ModItems() {
    }

    private static Item createCatalogItem(final String id) {
        final Item.Properties properties = properties(id);
        if (BrewFactory.supportsLegacy(id)) {
            return BrewFactory.createLegacy(properties, id);
        }
        if (EquipmentFactory.supports(id)) {
            return EquipmentFactory.create(id, properties);
        }
        if (SEED_TO_CROP.containsKey(id) && !"seedsdreamroot".equals(id)) {
            final var crop = ModBlocks.ALL.get(SEED_TO_CROP.get(id)).get();
            return "seedsartichoke".equals(id)
                ? new PlaceOnWaterBlockItem(crop, properties) : new BlockItem(crop, properties);
        }
        if (DREAM_WEAVER_MODES.containsKey(id)) {
            return createDreamWeaver(id, properties);
        }
        if (DollItem.supports(id)) {
            return DollItem.create(properties, id);
        }
        if (id.startsWith("chalk")) {
            return createChalk(id, properties);
        }
        return switch (id) {
            case "canesword" -> new CaneSwordItem(properties);
            case "thorn_spear" -> new ThornSpearItem(properties);
            case "sympathetic_vial" -> new SympatheticVialItem(properties);
            case "arcane_focus" -> new ArcaneFocusItem(properties);
            case "louse" -> new ParasyticLouseItem(properties);
            case "wild_bramble" -> new com.kadamitas.warlockery.item.WildBrambleItem(properties);
            case "wedding_ring" -> new Item(properties.stacksTo(2));
            case "mooncharm" -> new MoonCharmItem(properties);
            default -> UtilityItemFactory.create(id, properties);
        };
    }

    private static Item createIngredient(final String id) {
        final Item.Properties properties = properties(id);
        if (ARROW_IDS.contains(id)) {
            return new HunterBoltItem(properties);
        }
        if (InfusedBrewItem.handles(id)) {
            return new InfusedBrewItem(properties, id);
        }
        if (BrewFactory.supportsLegacy(id)) {
            return BrewFactory.createLegacy(properties, id);
        }
        return switch (id) {
            case "ingredient_verdant_catalyst", "ingredient_verdant_catalyst_prime" ->
                new VerdantCatalystItem(properties, id.endsWith("_prime"));
            case "ingredient_bolt_splitting" -> new SplittingBoltItem(properties);
            default -> UtilityItemFactory.create(id, properties);
        };
    }

    private static Item createDreamWeaver(final String id, final Item.Properties properties) {
        return new BlockItem(
            ModBlocks.ALL.get("dreamcatcher").get(),
            properties.component(
                DataComponents.BLOCK_STATE,
                BlockItemStateProperties.EMPTY.with(DreamWeaverBlock.MODE, DREAM_WEAVER_MODES.get(id))
            )
        );
    }

    private static Item createChalk(final String id, final Item.Properties properties) {
        if ("chalkheart".equals(id)) {
            return new ChalkItem(properties, context -> ModBlocks.ALL.get(
                context.isSecondaryUseActive() && context.getPlayer() != null
                    && context.getPlayer().getOffhandItem().is(ALL.get("chalkheart").get())
                    && context.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                    ? "circleglyphgolden" : "circle").get());
        }
        final String glyphId = Optional.ofNullable(CHALK_GLYPHS.get(id))
            .orElseThrow(() -> new IllegalArgumentException("Unknown chalk item: " + id));
        return new ChalkItem(properties, ModBlocks.ALL.get(glyphId));
    }

    private static void register(final String id, final java.util.function.Supplier<? extends Item> factory) {
        MUTABLE_ITEMS.put(id, REGISTRY.register(id, factory));
    }

    public static void registerSpawnEggs(final Map<String, DeferredHolder<net.minecraft.world.entity.EntityType<?>, ? extends net.minecraft.world.entity.EntityType<?>>> entityTypes) {
        entityTypes.forEach((id, type) -> register(id + "_spawn_egg",
            () -> new SpawnEggItem(new Item.Properties().setId(key(id + "_spawn_egg")).spawnEgg(type.get()))));
    }

    private static Item.Properties properties(final String id) {
        Item.Properties properties = new Item.Properties().setId(key(id));
        if ("sympathetic_vial".equals(id)) {
            properties = properties.component(DataComponents.LORE, new ItemLore(List.of(
                net.minecraft.network.chat.Component.translatable("tooltip.warlockery.sympathetic_vial.empty")
            )));
        } else {
            final Optional<DollKind> dollKind = DollKind.find(id);
            if (dollKind.isPresent()) {
                properties = properties.component(DataComponents.LORE, new ItemLore(List.of(
                    net.minecraft.network.chat.Component.translatable("tooltip.warlockery.doll.empty"),
                    net.minecraft.network.chat.Component.translatable(dollKind.orElseThrow().descriptionKey())
                )));
            }
        }
        properties = applyEquipmentProperties(id, properties);
        properties = applyFoodProperties(id, properties);
        properties = applyBrewProperties(id, properties);
        return SINGLE_STACK_ITEMS.contains(id) ? properties.stacksTo(1) : properties;
    }

    private static Item.Properties applyEquipmentProperties(final String id, final Item.Properties properties) {
        if (EquipmentFactory.supports(id)) {
            return properties;
        }
        final Item.Properties toolProperties = switch (id) {
            case "ritual_knife" -> properties.sword(ToolMaterial.GOLD, 3.0F, -2.4F).durability(ToolMaterial.IRON.durability());
            case "boline" -> properties.sword(ToolMaterial.IRON, 3.0F, -2.4F).rarity(Rarity.UNCOMMON);
            case "canesword" -> CaneSwordItem.applyProperties(properties);
            case "deathshand" -> properties.sword(ToolMaterial.DIAMOND, 4.0F, -2.2F);
            default -> properties;
        };

        final Item.Properties equipmentProperties = armorType(id)
            .map(type -> toolProperties.humanoidArmor(EquipmentFactory.withOutfit(id, armorMaterial(id)), type))
            .orElse(toolProperties);
        if (id.startsWith("werewolf_hunter_")) return equipmentProperties.rarity(Rarity.UNCOMMON);
        return switch (id) {
            // Keep the helmet attributes and sound, but render the wolf bust through the head item layer.
            case "wolfhead", "hellhound_head" -> equipmentProperties.component(DataComponents.EQUIPPABLE,
                Equippable.builder(ArmorType.HELMET.getSlot()).setEquipSound(armorMaterial(id).equipSound()).build());
            case "iceslippers" -> enchanted(equipmentProperties, Enchantments.FROST_WALKER, 2);
            case "emberstep_slippers" -> enchanted(equipmentProperties, Enchantments.FIRE_PROTECTION, 4);
            case "seepingshoes" -> enchanted(equipmentProperties, Enchantments.DEPTH_STRIDER, 3);
            case "stonebrokers_quiver" -> equipmentProperties.rarity(Rarity.EPIC)
                .component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            case "deathscowl", "deathsrobe", "deathshand" -> equipmentProperties.rarity(Rarity.EPIC);
            case "deathsfeet" -> enchanted(equipmentProperties.rarity(Rarity.EPIC), Map.of(
                Enchantments.FROST_WALKER, 2,
                Enchantments.FIRE_PROTECTION, 4
            ));
            default -> equipmentProperties;
        };
    }

    private static ResourceKey<Item> key(final String id) {
        return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, id));
    }

    private static Item.Properties enchanted(
        final Item.Properties properties,
        final ResourceKey<Enchantment> enchantment,
        final int level
    ) {
        return enchanted(properties, Map.of(enchantment, level));
    }

    private static Item.Properties enchanted(
        final Item.Properties properties,
        final Map<ResourceKey<Enchantment>, Integer> enchantmentsToApply
    ) {
        return properties.delayedComponent(DataComponents.ENCHANTMENTS, registries -> {
            final ItemEnchantments.Mutable enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
            enchantmentsToApply.forEach((enchantment, level) -> enchantments.set(
                registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment),
                level
            ));
            return enchantments.toImmutable();
        });
    }

    private static Optional<ArmorType> armorType(final String id) {
        if (id.contains("hat") || id.endsWith("helm") || id.endsWith("helmet")
            || Set.of("deathscowl", "earmuffs", "hellhound_head", "twisting_band", "wolfhead").contains(id)) {
            return Optional.of(ArmorType.HELMET);
        }
        if (id.contains("coat") || id.endsWith("robe") || id.equals("stonebrokers_quiver")) {
            return Optional.of(ArmorType.CHESTPLATE);
        }
        if (id.contains("legs") || id.contains("leggings") || Set.of(
            "barkbelt", "bitingbelt", "forgewardens_girdle"
        ).contains(id)) {
            return Optional.of(ArmorType.LEGGINGS);
        }
        if (id.contains("boots") || Set.of(
            "deathsfeet", "iceslippers", "emberstep_slippers", "seepingshoes", "ruby_slippers"
        ).contains(id)) {
            return Optional.of(ArmorType.BOOTS);
        }
        return Optional.empty();
    }

    private static ArmorMaterial armorMaterial(final String id) {
        if (id.startsWith("werewolf_hunter_")) {
            return EquipmentFactory.hunterArmor(id);
        }
        if (id.contains("_dawn")) {
            return ArmorMaterials.DIAMOND;
        }
        if (id.contains("silvered") || id.contains("chain")) {
            return ArmorMaterials.IRON;
        }
        if (id.startsWith("death")) {
            return ArmorMaterials.DIAMOND;
        }
        return ArmorMaterials.LEATHER;
    }

    private static Item.Properties applyFoodProperties(final String id, final Item.Properties properties) {
        return switch (id) {
            case "stew" -> properties.stacksTo(1).food(food(12, 1.0F)).usingConvertsTo(Items.BOWL);
            case "stewraw" -> properties.stacksTo(1).food(food(1, 0.1F)).usingConvertsTo(Items.BOWL);
            case "ingredient_odd_porkchop_raw" -> properties.food(food(3, 0.3F));
            case "ingredient_odd_porkchop_cooked" -> properties.food(food(8, 0.8F));
            case "ingredient_sleeping_apple" -> properties.food(new FoodProperties.Builder()
                .nutrition(3).saturationModifier(3.0F).alwaysEdible().build()).component(
                DataComponents.CONSUMABLE,
                Consumable.builder()
                    .consumeSeconds(1.6F)
                    .animation(ItemUseAnimation.EAT)
                    .sound(SoundEvents.GENERIC_EAT)
                    .hasConsumeParticles(true)
                    .onConsume(new ApplyStatusEffectsConsumeEffect(new MobEffectInstance(MobEffects.SLOWNESS, 300, 1)))
                    .build()
            );
            default -> properties;
        };
    }

    private static FoodProperties food(final int nutrition, final float saturation) {
        return new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build();
    }

    private static Item.Properties applyBrewProperties(final String id, final Item.Properties properties) {
        if (!"ingredient_brew_murder_of_crows".equals(id)) {
            return properties;
        }
        return properties.stacksTo(16).usingConvertsTo(Items.GLASS_BOTTLE)
            .component(DataComponents.CONSUMABLE, Consumable.builder()
                .consumeSeconds(1.6F).animation(ItemUseAnimation.DRINK).sound(SoundEvents.GENERIC_DRINK)
                .hasConsumeParticles(false)
                .onConsume(new ApplyStatusEffectsConsumeEffect(new MobEffectInstance(MobEffects.BLINDNESS, 1_800)))
                .build());
    }

    public static Optional<ItemLike> seedFor(final Block crop) {
        return SEED_TO_CROP.entrySet().stream()
            .filter(entry -> ModBlocks.ALL.get(entry.getValue()).get() == crop)
            .map(entry -> (ItemLike) MUTABLE_ITEMS.get(entry.getKey()).get())
            .findFirst();
    }
}
