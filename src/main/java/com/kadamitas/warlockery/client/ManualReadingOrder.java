package com.kadamitas.warlockery.client;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The inventory already teaches ordinary crafting. Keep those pages as searchable references. */
final class ManualReadingOrder {
    private static final Map<String, Boolean> INVENTORY_RECIPES = new ConcurrentHashMap<>();
    private final List<String> unlocked;
    private final List<String> lessons;

    ManualReadingOrder(List<String> unlocked) {
        this.unlocked = List.copyOf(unlocked);
        this.lessons = unlocked.stream().filter(section -> !inventoryRecipe(section)).toList();
    }

    private static boolean inventoryRecipe(String section) {
        if (!section.startsWith("crafting_")) return false;
        // The same prefix also covers furnaces and custom recipes with special requirements.
        return INVENTORY_RECIPES.computeIfAbsent(section, key -> {
            var recipe = ManualArticleCatalog.craftingData(key.substring("crafting_".length()));
            return switch (recipe.get("type").getAsString()) {
                case "minecraft:crafting_shaped", "minecraft:crafting_shapeless" -> true;
                default -> false;
            };
        });
    }

    // A link, a search result or a saved page may open a recipe directly. Keep that one page
    // in its original position until the reader moves on, without exposing any locked entries.
    List<String> including(String current) {
        if (!inventoryRecipe(current)) return lessons;
        return unlocked.stream().filter(s -> s.equals(current) || !inventoryRecipe(s)).toList();
    }
}
