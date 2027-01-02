package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.Warlockery;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

public final class EquipmentFactory {
    private static final TagKey<Item> GOBLINITE = repairTag("ingots/goblinite");
    private static final TagKey<Item> SILVER = repairTag("ingots/silver");
    private static final ToolMaterial GOBLINITE_TOOL = new ToolMaterial(
        BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 2031, 9.0F, 4.0F, 15, GOBLINITE
    );
    private static final ToolMaterial SILVER_TOOL = new ToolMaterial(
        BlockTags.INCORRECT_FOR_GOLD_TOOL, 384, 7.0F, 2.0F, 18, SILVER
    );
    private static final ArmorMaterial GOBLINITE_ARMOR = new ArmorMaterial(
        37, defense(3, 8, 6, 3, 19), 15, SoundEvents.ARMOR_EQUIP_NETHERITE,
        3.0F, 0.1F, GOBLINITE, asset("delvealloy")
    );
    private static final ArmorMaterial SILVER_ARMOR = new ArmorMaterial(
        18, defense(2, 6, 5, 2, 15), 18, SoundEvents.ARMOR_EQUIP_CHAIN,
        0.5F, 0.0F, SILVER, asset("silver")
    );
    private static final ArmorMaterial HUNTER = new ArmorMaterial(
        15, defense(1, 3, 2, 1, 3), 15, SoundEvents.ARMOR_EQUIP_LEATHER,
        0.0F, 0.0F, repairTag("leathers"), asset("werewolf_hunter")
    );
    private static final ArmorMaterial SILVERED = new ArmorMaterial(
        15, defense(1, 3, 2, 1, 3), 15, SoundEvents.ARMOR_EQUIP_CHAIN,
        0.0F, 0.0F, SILVER, asset("werewolf_hunter_silvered")
    );
    private static final ArmorMaterial DAWN = new ArmorMaterial(
        15, defense(1, 3, 2, 1, 3), 15, SoundEvents.ARMOR_EQUIP_DIAMOND,
        0.0F, 0.0F, repairTag("ingots/gold"), asset("werewolf_hunter_dawn")
    );
    private static final Map<String, Function<Item.Properties, Item>> FACTORIES = Map.ofEntries(
        Map.entry("delvealloysword", p -> new Item(p.fireResistant().sword(GOBLINITE_TOOL, 3.0F, -2.4F))),
        Map.entry("delvealloyaxe", p -> new Item(p.fireResistant().axe(GOBLINITE_TOOL, 5.0F, -3.0F))),
        Map.entry("delvealloypickaxe", p -> new Item(p.fireResistant()
            .component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("tooltip.warlockery.goblinite_pickaxe.hobgoblin"),
                Component.translatable("tooltip.warlockery.goblinite_pickaxe.ores")
            )))
            .pickaxe(ToolMaterial.DIAMOND, 1.0F, -2.8F).repairable(GOBLINITE))),
        Map.entry("delvealloyshovel", p -> new Item(p.fireResistant().shovel(GOBLINITE_TOOL, 1.5F, -3.0F))),
        Map.entry("delvealloyhoe", p -> new Item(p.fireResistant().hoe(GOBLINITE_TOOL, -4.0F, 0.0F))),
        Map.entry("delvealloyhelm", p -> new Item(p.fireResistant().humanoidArmor(GOBLINITE_ARMOR, ArmorType.HELMET))),
        Map.entry("delvealloychestplate", p -> new Item(p.fireResistant().humanoidArmor(GOBLINITE_ARMOR, ArmorType.CHESTPLATE))),
        Map.entry("delvealloyleggings", p -> new Item(p.fireResistant().humanoidArmor(GOBLINITE_ARMOR, ArmorType.LEGGINGS))),
        Map.entry("delvealloyboots", p -> new Item(p.fireResistant().humanoidArmor(GOBLINITE_ARMOR, ArmorType.BOOTS))),
        Map.entry("silversword", p -> new Item(p.sword(ToolMaterial.GOLD, 3.0F, -2.4F).enchantable(14).repairable(SILVER))),
        Map.entry("silveraxe", p -> new Item(p.axe(SILVER_TOOL, 5.0F, -3.1F))),
        Map.entry("silverpickaxe", p -> new Item(p.pickaxe(SILVER_TOOL, 1.0F, -2.8F))),
        Map.entry("silvershovel", p -> new Item(p.shovel(SILVER_TOOL, 1.5F, -3.0F))),
        Map.entry("silverhoe", p -> new Item(p.hoe(SILVER_TOOL, -2.0F, -1.0F))),
        Map.entry("silverhelm", p -> new Item(p.humanoidArmor(SILVER_ARMOR, ArmorType.HELMET))),
        Map.entry("silverchestplate", p -> new Item(p.humanoidArmor(SILVER_ARMOR, ArmorType.CHESTPLATE))),
        Map.entry("silverleggings", p -> new Item(p.humanoidArmor(SILVER_ARMOR, ArmorType.LEGGINGS))),
        Map.entry("silverboots", p -> new Item(p.humanoidArmor(SILVER_ARMOR, ArmorType.BOOTS)))
    );

    private EquipmentFactory() {
    }

    public static boolean supports(final String id) {
        return FACTORIES.containsKey(id);
    }

    public static Item create(final String id, final Item.Properties properties) {
        return FACTORIES.get(id).apply(properties);
    }

    public static ArmorMaterial hunterArmor(final String id) {
        if (id.endsWith("_dawn")) {
            return DAWN;
        }
        return id.endsWith("_silvered") ? SILVERED : HUNTER;
    }

    private static Map<ArmorType, Integer> defense(
        final int helmet, final int chestplate, final int leggings, final int boots, final int body
    ) {
        return Map.of(
            ArmorType.HELMET, helmet, ArmorType.CHESTPLATE, chestplate, ArmorType.LEGGINGS, leggings,
            ArmorType.BOOTS, boots, ArmorType.BODY, body
        );
    }

    public static ArmorMaterial withOutfit(final String id, final ArmorMaterial base) {
        final String outfit = switch (id) {
            case "warlockhat", "warlockrobe" -> "circle_mage";
            case "necromancerrobe" -> "necromancer_robes";
            case "vampirehat", "vampirecoat", "vampirelegs", "vampireboots" -> "vampire_court";
            case "vampirecoat_female", "vampirelegs_kilt" -> "vampire_court_feminine";
            case "vampirehelmet", "vampirechaincoat" -> "vampire_chain";
            case "vampirechaincoat_female" -> "vampire_chain_feminine";
            case "deathscowl", "deathsrobe", "deathsfeet" -> "death";
            case "hedge_crones_hat" -> "koshays_hat";
            case "iceslippers", "seepingshoes", "ruby_slippers", "bitingbelt", "barkbelt" -> id;
            case "stonebrokers_quiver", "forgewardens_girdle" -> id;
            default -> null;
        };
        if (outfit == null && !"twisting_band".equals(id)) return base;
        // The cloth outfits retained their light protection but wore as slowly as iron.
        final boolean vampire = id.startsWith("vampire");
        final boolean band = "twisting_band".equals(id);
        final ArmorMaterial protection = band || id.startsWith("death") || "vampirehelmet".equals(id) ? ArmorMaterials.IRON : base;
        final int durability = switch (id) {
            case "twisting_band" -> ArmorMaterials.DIAMOND.durability();
            case "forgewardens_girdle", "stonebrokers_quiver" -> ArmorMaterials.IRON.durability();
            default -> vampire ? ArmorMaterials.IRON.durability() : base.durability();
        };
        return new ArmorMaterial(
            durability, protection.defense(), vampire ? ArmorMaterials.GOLD.enchantmentValue() : protection.enchantmentValue(),
            protection.equipSound(), protection.toughness(), protection.knockbackResistance(), protection.repairIngredient(),
            outfit == null ? base.assetId() : asset(outfit)
        );
    }

    private static ResourceKey<EquipmentAsset> asset(final String path) {
        return ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, path));
    }

    private static TagKey<Item> repairTag(final String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", path));
    }
}
