package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.brew.BrewRitual;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import com.kadamitas.warlockery.util.FluidContents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

public final class DirectBrewIngredientGameTests {
    private DirectBrewIngredientGameTests() {}

    private record Reagent(String item, String effect, int power, int cost) {}

    private static final List<Reagent> REAGENTS = List.of(
        new Reagent("minecraft:snowball", "snow_burst", 0, 1),
        new Reagent("minecraft:cod", "swim_speed", 0, 1),
        new Reagent("warlockery:ingredient_ender_dew", "ender_inhibition", 200, 1),
        new Reagent("minecraft:wheat", "moonshine", 0, 1),
        new Reagent("minecraft:coal", "extinguish_fires", 0, 1),
        new Reagent("minecraft:stone", "dissipate_gas", 0, 1),
        new Reagent("minecraft:dandelion", "grow_flowers", 200, 1),
        new Reagent("minecraft:bone_meal", "fertilize", 250, 1),
        new Reagent("minecraft:apple", "harvest", 0, 1),
        new Reagent("minecraft:dirt", "till_land", 0, 1),
        new Reagent("minecraft:wheat_seeds", "planting", 0, 1),
        new Reagent("minecraft:brown_mushroom", "prune_leaves", 0, 1),
        new Reagent("minecraft:flint", "pulverize_rock", 250, 1),
        new Reagent("minecraft:sand", "part_water", 0, 1),
        new Reagent("minecraft:lily_pad", "grow_lily", 200, 1),
        new Reagent("warlockery:ingredient_wolfsbane", "werewolf_lock", 0, 1),
        new Reagent("warlockery:ingredient_purified_milk", "remove_debuffs", 200, 2),
        new Reagent("warlockery:ingredient_reek_of_misfortune", "remove_buffs", 250, 2),
        new Reagent("minecraft:cobblestone", "part_lava", 100, 2),
        new Reagent("warlockery:bramble", "repel_attacker", 250, 2),
        new Reagent("minecraft:gravel", "gas_immunity", 100, 2),
        new Reagent("minecraft:spider_eye", "poison", 0, 2),
        new Reagent("minecraft:sugar", "fast_movement", 100, 2),
        new Reagent("minecraft:pufferfish", "water_breathing", 100, 2),
        new Reagent("minecraft:magma_cream", "fire_resistance", 100, 2),
        new Reagent("minecraft:golden_carrot", "night_vision", 200, 2),
        new Reagent("minecraft:ghast_tear", "regeneration", 200, 2),
        new Reagent("minecraft:blaze_powder", "damage_boost", 200, 2),
        new Reagent("minecraft:glistering_melon_slice", "heal", 200, 2),
        new Reagent("minecraft:sugar_cane", "floating", 250, 2),
        new Reagent("minecraft:leather", "jump", 200, 2),
        new Reagent("minecraft:feather", "slow_fall", 100, 2),
        new Reagent("minecraft:red_mushroom", "poison_weapon", 200, 2),
        new Reagent("minecraft:cobweb", "reflect_arrows", 250, 2),
        new Reagent("warlockery:ingredient_bat_ball", "bat_burst", 1000, 2),
        new Reagent("warlockery:ingredient_owlets_wing", "bodega", 1000, 2),
        new Reagent("warlockery:ingredient_breath_of_the_goddess", "air_hike", 750, 2),
        new Reagent("minecraft:pumpkin", "undead_bane", 200, 2),
        new Reagent("minecraft:blue_orchid", "insect_bane", 200, 2),
        new Reagent("warlockery:ingredient_oil_of_vitriol", "erosion", 200, 2),
        new Reagent("minecraft:netherrack", "level_land", 200, 2),
        new Reagent("warlockery:ingredient_web", "webs", 200, 2),
        new Reagent("minecraft:vine", "vines_flammable", 150, 2),
        new Reagent("minecraft:cactus", "cactus_thorned", 150, 2),
        new Reagent("warlockery:ingredient_heartwood_splinter", "sprouting", 350, 2),
        new Reagent("warlockery:ingredient_icy_needle", "freeze", 200, 2),
        new Reagent("minecraft:stick", "push", 200, 2),
        new Reagent("warlockery:ingredient_heartofgold", "animal_attraction", 500, 4),
        new Reagent("warlockery:garlic", "weaken_vampires", 500, 4),
        new Reagent("minecraft:wither_skeleton_skull", "wither", 200, 4),
        new Reagent("warlockery:glintweed", "flames", 750, 3),
        new Reagent("warlockery:ingredient_infernal_blood", "fear", 500, 2),
        new Reagent("minecraft:ink_sac", "blindness", 1000, 4),
        new Reagent("minecraft:poppy", "love", 500, 4),
        new Reagent("warlockery:demonheart", "paralysis", 750, 4),
        new Reagent("warlockery:ingredient_drop_of_luck", "bottling", 5000, 4),
        new Reagent("minecraft:rotten_flesh", "disease", 2000, 4),
        new Reagent("warlockery:ingredient_disturbed_cotton", "sinking", 3000, 4),
        new Reagent("warlockery:embermoss", "overheating", 3000, 4),
        new Reagent("warlockery:ingredient_mellifluous_hunger", "nightmare", 10000, 4),
        new Reagent("warlockery:ingredient_toe_of_frog", "frogs_leg", 500, 4),
        new Reagent("minecraft:golden_apple", "absorption", 1000, 4),
        new Reagent("minecraft:enchanted_golden_apple", "health_boost", 1000, 4),
        new Reagent("warlockery:ingredient_subdued_spirit", "wasting", 500, 4),
        new Reagent("warlockery:ingredient_odour_of_purity", "revealing", 100, 4),
        new Reagent("warlockery:ingredient_foul_fume", "stout_belly", 1000, 4),
        new Reagent("minecraft:poisonous_potato", "blight", 2000, 4),
        new Reagent("minecraft:ender_pearl", "transpose", 1000, 4),
        new Reagent("minecraft:iron_ingot", "transpose_ore", 2000, 4),
        new Reagent("minecraft:dead_bush", "volatility", 1000, 4),
        new Reagent("minecraft:soul_sand", "grues_prey", 4000, 4),
        new Reagent("warlockery:ingredient_whiff_of_magic", "absorb_magic", 2000, 4),
        new Reagent("minecraft:quartz", "raise_land", 2000, 4),
        new Reagent("minecraft:ice", "demonbane", 500, 5),
        new Reagent("warlockery:ingredient_frozen_heart", "ice_shell", 500, 5),
        new Reagent("warlockery:ingredient_spectral_dust", "reflect_damage", 2000, 5),
        new Reagent("warlockery:ingredient_refined_evil", "inferno", 3000, 5),
        new Reagent("minecraft:gold_ingot", "blast", 500, 5),
        new Reagent("minecraft:sunflower", "poison_toad", 500, 5),
        new Reagent("minecraft:ender_eye", "ice_world", 2000, 5),
        new Reagent("warlockery:ingredient_condensed_fear", "drain_magic", 1000, 6),
        new Reagent("minecraft:clay_ball", "fortune", 1000, 6),
        new Reagent("minecraft:salmon", "undeads_curse", 1000, 6),
        new Reagent("warlockery:ingredient_hint_of_rebirth", "reincarnate", 2500, 6),
        new Reagent("warlockery:ingredient_creeper_heart", "duration_boost", 5000, 6),
        new Reagent("minecraft:emerald", "resizing", 2500, 6),
        new Reagent("minecraft:skeleton_skull", "steal_buffs", 100, 6),
        new Reagent("warlockery:ingredient_focused_will", "keep_inventory", 10000, 8),
        new Reagent("warlockery:ingredient_redstone_soup", "keep_effects", 10000, 8),
        new Reagent("minecraft:creeper_head", "spread_debuffs", 2000, 8),
        new Reagent("warlockery:wild_bramble", "ill_fitting", 8000, 6)
    );

    public static void recipes(final GameTestHelper helper) {
        final var manager = CustomBrewDefinitionManager.INSTANCE;
        final Item pentacle = item("ingredient_pentacle");
        for (Reagent input : REAGENTS) {
            final Item raw = BuiltInRegistries.ITEM.getValue(Identifier.parse(input.item()));
            helper.assertTrue(raw != null && raw != Items.AIR, input.item() + " registered");
            final Item brew = item("brew_" + input.effect());
            final String expected = "warlockery:effect/" + input.effect();
            final var original = inspect(Items.NETHER_STAR, pentacle, Items.GUNPOWDER, raw);
            helper.assertTrue(original.ready(), input.item() + " prepares " + expected + " (" + original.failure() + ")");
            helper.assertValueEqual(original.selectedEffects(), List.of(expected), input.item() + " effect");
            helper.assertValueEqual(original.capacityCost(), input.cost(), input.item() + " capacity");
            helper.assertValueEqual(original.requiredPower(), input.power() + 1_150, input.item() + " altar power");
            final var bottled = inspect(Items.NETHER_STAR, pentacle, Items.GUNPOWDER, brew);
            helper.assertTrue(bottled.ready() && original.formula().equals(bottled.formula()),
                "prepared and raw ingredients must agree for " + expected);
            final var ritual = manager.composeRitual(List.of(new ItemStack(Items.NETHER_STAR), new ItemStack(pentacle),
                new ItemStack(Items.GUNPOWDER), new ItemStack(raw)), CustomBrewComposer.Conditions.ready(50_000));
            helper.assertTrue(ritual.ready() && ritual.selectedEffects().equals(List.of(expected)),
                input.item() + " also works in a ritual");
        }
        final var reversed = inspect(Items.NETHER_WART, Items.FERMENTED_SPIDER_EYE, Items.SUGAR);
        helper.assertTrue(reversed.ready() && reversed.formula().orElseThrow().effects().stream()
            .anyMatch(effect -> effect.effect().equals("minecraft:slowness")), "invert a raw sugar effect");
        helper.assertValueEqual(inspect(Items.NETHER_STAR, Items.SUGAR, item("brew_fast_movement")).failure(),
            CustomBrewFailure.WRONG_ORDER, "raw and prepared aliases share a duplicate check");
        helper.assertValueEqual(inspect(Items.NETHER_WART, Items.GOLDEN_APPLE).failure(),
            CustomBrewFailure.OVER_CAPACITY, "raw effects must fit the available capacity");
        dualUse(helper);
        menuAndLooseItems(helper);
        helper.succeed();
    }

    private static void dualUse(final GameTestHelper helper) {
        final Item cotton = item("ingredient_disturbed_cotton");
        final var both = inspect(item("ingredient_pentacle"), Items.PUFFERFISH, cotton);
        helper.assertValueEqual(both.selectedEffects(),
            List.of("warlockery:effect/water_breathing", "warlockery:effect/sinking"),
            "two raw ingredients can coexist");
        for (Item fish : List.of(Items.PUFFERFISH, Items.TROPICAL_FISH)) {
            for (Item heal : List.of(item("brew_heal"), Items.GLISTERING_MELON_SLICE)) {
                final var boosted = inspect(Items.NETHER_WART, fish, Items.GLOWSTONE_DUST, Items.BLAZE_ROD, heal);
                helper.assertTrue(boosted.ready() && boosted.selectedEffects().equals(List.of("warlockery:effect/heal")),
                    "uncapped damage does not add an extra water breathing effect");
                final var formula = boosted.formula().orElseThrow();
                helper.assertTrue(formula.uncappedDamage() && formula.effects().getFirst().amplifier() == 2,
                    "instant health can exceed level II");
                helper.assertValueEqual(CustomBrewRuntime.read(CustomBrewRuntime.createOutput(formula)).orElseThrow(),
                    formula, "bottling preserves the modifier");
            }
        }
        final var expanded = inspect(Items.NETHER_WART, item("ingredient_ash_wood"), Items.COCOA_BEANS, cotton, Items.SUGAR);
        helper.assertTrue(expanded.ready() && expanded.formula().orElseThrow().extent() == 4
            && expanded.selectedEffects().equals(List.of("warlockery:effect/fast_movement")),
            "the last extent tier stays a modifier with raw sugar");
        final var batch = new CauldronBatch();
        for (Item item : List.of(Items.NETHER_WART, cotton, item("brew_fast_movement"))) {
            helper.assertTrue(batch.dissolve(new ItemStack(item), BrewRitual.WATER),
                "a modifier may be dropped before the prepared effect that identifies it");
        }
        final var bucket = batch.bucket(helper.getLevel());
        final var restored = new CauldronBatch();
        restored.restoreContents(restored.compatibleContents(helper.getLevel(), bucket).orElseThrow());
        final var legacy = CustomBrewDefinitionManager.INSTANCE.composeRitual(restored.inputs(List.of()),
            CustomBrewComposer.Conditions.ready(50_000));
        helper.assertTrue(legacy.ready() && legacy.formula().orElseThrow().extent() == 2
            && legacy.selectedEffects().equals(List.of("warlockery:effect/fast_movement")),
            "a stored prepared brew retains its original cotton modifier");
    }

    private static void menuAndLooseItems(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var relative = new BlockPos(6, 4, 6);
        final var pos = helper.absolutePos(relative);
        helper.setBlock(relative.below(2), Blocks.NETHERRACK);
        helper.setBlock(relative.below(), Blocks.FIRE);
        helper.setBlock(relative, ModBlocks.ALL.get("cauldron").get());
        final var pot = helper.getBlockEntity(relative, MagicMachineBlockEntity.class);
        final int output = MachineProfiles.forRecipeType("cauldron").orElseThrow().outputStart();
        helper.assertTrue(pot.fillFromEndlessWater(), "fill the cauldron");
        final Runnable tick = () -> MagicMachineBlockEntity.serverTick(level, pos, level.getBlockState(pos), pot);
        for (int i = 0; i < 100; i++) tick.run();
        pot.setItem(0, new ItemStack(item("ingredient_whiff_of_magic")));
        tick.run();
        helper.assertFalse(pot.getItem(0).isEmpty(), "an incomplete menu recipe never spends an ingredient");
        pot.setItem(1, new ItemStack(item("ingredient_verdant_catalyst"), 2));
        pot.setItem(2, new ItemStack(Items.NETHER_WART));
        pot.setItem(3, new ItemStack(Items.GHAST_TEAR));
        for (int i = 0; i < 365; i++) tick.run();
        helper.assertTrue(pot.getItem(output).is(item("ingredient_verdant_catalyst_prime")),
            "a complete fixed menu recipe takes priority over its raw effects");
        pot.setItem(output, ItemStack.EMPTY);
        helper.assertTrue(pot.fillFromEndlessWater(), "refill for a custom batch");
        for (int i = 0; i < 100; i++) tick.run();
        for (Item ingredient : List.of(item("ingredient_mandrake_root"), Items.DIRT)) {
            final var drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                new ItemStack(ingredient));
            level.addFreshEntity(drop);
            tick.run();
            helper.assertTrue(drop.isRemoved(), "dissolve a shared offering ingredient");
        }
        pot.setItem(0, new ItemStack(Items.GUNPOWDER));
        pot.setItem(1, new ItemStack(Items.GLASS_BOTTLE));
        tick.run();
        final var brewed = CustomBrewRuntime.read(pot.getItem(output));
        helper.assertTrue(brewed.isPresent() && brewed.get().selectedEffects().equals(List.of("warlockery:effect/till_land")),
            "a partial pit dirt offering can still become a raw tilling brew");
    }

    private static CustomBrewCauldronState inspect(final Item... additions) {
        final NonNullList<ItemStack> slots = NonNullList.create();
        for (Item item : additions) slots.add(new ItemStack(item));
        slots.add(new ItemStack(Items.GLASS_BOTTLE));
        final var water = new FluidContents(FluidVariant.of(Fluids.WATER), BrewRitual.WATER);
        return CustomBrewDefinitionManager.INSTANCE.inspect(slots, slots.size(), water, 50_000, true, true, false).state();
    }

    private static Item item(final String name) {
        return ModItems.ALL.get(name).get();
    }
}
