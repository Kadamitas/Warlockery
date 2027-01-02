package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.compat.viewer.RecipeViewerIngredients;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestAltars;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import com.kadamitas.warlockery.util.FluidContents;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

public final class InfusionKettleGameTests {
    private static final BlockPos ALTAR = new BlockPos(2, 3, 4);
    private static final BlockPos KETTLE = new BlockPos(7, 3, 6);

    private InfusionKettleGameTests() {}

    private record Batch(String name, String result, int count, int power, int water, ItemStack... inputs) {
        NonNullList<ItemStack> inventory() {
            final var profile = MachineProfiles.forBlock("kettle");
            final var slots = NonNullList.withSize(profile.outputEnd(), ItemStack.EMPTY);
            for (int i = 0; i < inputs.length; i++) slots.set(profile.inputSlots() - 1 - i, inputs[i].copy());
            return slots;
        }
    }

    public static void recipes(final GameTestHelper helper) {
        final var batches = List.of(
            new Batch("ghost_of_the_light", "ghost_of_the_light", 2, 4_000, 1_000,
                ingredient("redstone_soup"), potion(Potions.LONG_INVISIBILITY), potion(Potions.LONG_FIRE_RESISTANCE),
                item("fire_guard_doll"), new ItemStack(Items.TORCH), ingredient("dog_tongue")),
            new Batch("congealed_spirit", "brew_congealed_spirit", 1, 2_000, 1_000,
                item("brew_hollow_tears"), ingredient("subdued_spirit").copyWithCount(5)),
            new Batch("flying_ointment", "flying_ointment", 1, 3_000, 1_000,
                ingredient("redstone_soup"), potion(Potions.LONG_SWIFTNESS), new ItemStack(Items.DIAMOND),
                new ItemStack(Items.FEATHER), ingredient("bat_wool"), ingredient("belladonna")),
            new Batch("happenstance_oil", "happenstance_oil", 1, 2_000, 1_000,
                ingredient("redstone_soup"), potion(Potions.LONG_NIGHT_VISION), new ItemStack(Items.ENDER_EYE),
                new ItemStack(Items.GOLDEN_CARROT), new ItemStack(Items.SPIDER_EYE), ingredient("mandrake_root")),
            new Batch("soul_of_the_world", "soul_of_the_world", 2, 4_000, 1_000,
                ingredient("redstone_soup"), potion(Potions.LONG_REGENERATION), new ItemStack(Items.ENCHANTED_GOLDEN_APPLE),
                ingredient("attuned_stone"), ingredient("mandrake_root"), new ItemStack(ModBlocks.ALL.get("rowan_sapling").get())),
            new Batch("spirit_of_the_veil", "spirit_of_the_veil", 2, 4_000, 1_000,
                ingredient("redstone_soup"), potion(Potions.LONG_SWIFTNESS), new ItemStack(Items.ENDER_EYE, 2),
                ingredient("drop_of_luck"), ingredient("bat_wool")),
            new Batch("infusion_base_from_flowing_spirit", "infusion_base", 1, 3_000, 1_000,
                ingredient("redstone_soup"), item("brew_flowing_spirit"), ingredient("creeper_heart"),
                ingredient("toe_of_frog"), ingredient("owlets_wing"), ingredient("dog_tongue")),
            new Batch("double_infusion_base", "infusion_base", 2, 3_000, 1_000,
                ingredient("infusion_base"), item("brew_flowing_spirit"), ingredient("hint_of_rebirth"),
                ingredient("mandrake_root"), ingredient("bat_wool"), item("wild_bramble"))
        );
        for (final Batch batch : batches) checkRecipe(helper, batch);
        checkRecipe(helper, new Batch("redstone_soup", "redstone_soup", 1, 1_000, 250,
            new ItemStack(Items.REDSTONE), ingredient("drop_of_luck"), ingredient("bat_wool"),
            ingredient("dog_tongue"), ingredient("belladonna"), ingredient("mandrake_root")));
        checkRecipe(helper, new Batch("infusion_base", "infusion_base", 1, 3_000, 250,
            ingredient("redstone_soup"), ingredient("brew_congealed_spirit"), ingredient("creeper_heart"),
            ingredient("toe_of_frog"), ingredient("owlets_wing"), ingredient("dog_tongue")));

        GameTestAltars.place(helper, ALTAR);
        helper.setBlock(ALTAR.above(), ModBlocks.ALL.get("paradox_egg").get());
        helper.setBlock(KETTLE.below(), Blocks.MAGMA_BLOCK);
        helper.setBlock(KETTLE, ModBlocks.ALL.get("kettle").get());
        helper.runAfterDelay(165, () -> {
            final ServerPlayer brewer = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
            final BlockPos pos = helper.absolutePos(KETTLE);
            brewer.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
            brewer.setNoGravity(true);
            start(helper, brewer, batches, 0);
        });
    }

    private static void checkRecipe(final GameTestHelper helper, final Batch batch) {
        final var profile = MachineProfiles.forBlock("kettle");
        final var manager = MachineRecipeManager.INSTANCE;
        final var slots = batch.inventory();
        final var water = water(batch.water());
        final var match = manager.find(profile, slots, water, batch.power());
        helper.assertTrue(match.isPresent(), batch.name() + " accepts the exact ingredients in reverse order");
        final var resolved = match.orElseThrow();
        helper.assertValueEqual(resolved.id().getPath(), "kettle_" + batch.name(), "recipe identity");
        helper.assertValueEqual(resolved.recipe().altarPower(), batch.power(), batch.name() + " altar cost");
        helper.assertTrue(manager.find(profile, slots, water, batch.power() - 1).isEmpty(),
            batch.name() + " requires the full altar charge");
        helper.assertTrue(manager.find(profile, slots, water(batch.water() - 1), batch.power()).isEmpty(),
            batch.name() + " requires the full water measure");
        final var product = manager.createOutputs(resolved.recipe()).getFirst();
        helper.assertTrue(product.is(ingredient(batch.result()).getItem()) && product.getCount() == batch.count(),
            batch.name() + " guaranteed yield");

        for (int i = 0; i < batch.inputs().length; i++) {
            final ItemStack original = batch.inputs()[i];
            final int slot = profile.inputSlots() - 1 - i;
            if (original.is(Items.POTION)) {
                final var contents = original.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
                final var expected = resolved.recipe().inputs().get(i).requiredPotion(resolved.id()).orElseThrow();
                final var shown = RecipeViewerIngredients.machineInputs(resolved, i).getFirst();
                helper.assertTrue(contents.is(expected) && shown.is(Items.POTION)
                    && shown.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(expected),
                    batch.name() + " viewer shows potion " + i);
                final var alternatives = List.of(potion(Potions.WATER), potion(shortVersion(contents)),
                    PotionContents.createItemStack(Items.SPLASH_POTION, expected));
                for (ItemStack wrong : alternatives) {
                    slots.set(slot, wrong);
                    helper.assertTrue(manager.find(profile, slots, water).isEmpty(),
                        batch.name() + " rejects wrong potion duration, type or bottle at " + i);
                }
                if (batch.name().equals("ghost_of_the_light")) {
                    slots.set(slot, potion(contents.is(Potions.LONG_INVISIBILITY)
                        ? Potions.LONG_FIRE_RESISTANCE : Potions.LONG_INVISIBILITY));
                    helper.assertTrue(manager.find(profile, slots, water).isEmpty(),
                        "two copies of the same potion cannot satisfy two different requirements");
                }
            } else if (original.getCount() > 1) {
                slots.set(slot, original.copyWithCount(original.getCount() - 1));
                helper.assertTrue(manager.find(profile, slots, water).isEmpty(),
                    batch.name() + " needs every repeated reagent");
            } else if (original.is(item("wild_bramble").getItem())) {
                slots.set(slot, new ItemStack(ModBlocks.ALL.get("bramble").get()));
                helper.assertTrue(manager.find(profile, slots, water).isEmpty(), "Ender Bramble cannot double an infusion");
            } else if (original.is(ingredient("attuned_stone").getItem())) {
                slots.set(slot, ingredient("attuned_stone_charged"));
                helper.assertTrue(manager.find(profile, slots, water).isEmpty(), "the Soul uses an uncharged stone");
            }
            slots.set(slot, original.copy());
        }
        if (batch.name().equals("ghost_of_the_light")) {
            java.util.Collections.swap(slots, 3, 4);
            helper.assertTrue(manager.find(profile, slots, water).isPresent(),
                "the two different Ghost potions are accepted in either order");
        }
        manager.consumeInputs(resolved.recipe(), slots, profile.inputSlots());
        helper.assertTrue(slots.stream().allMatch(ItemStack::isEmpty), batch.name() + " pays all six ingredients");
    }

    private static void start(final GameTestHelper helper, final ServerPlayer brewer, final List<Batch> batches, final int index) {
        final var batch = batches.get(index);
        final var altar = helper.getBlockEntity(ALTAR, AltarBlockEntity.class);
        final var kettle = helper.getBlockEntity(KETTLE, MagicMachineBlockEntity.class);
        final var profile = kettle.machineProfile();
        final boolean starter = batch.name().equals("infusion_base_from_flowing_spirit");
        brewer.setItemSlot(EquipmentSlot.HEAD, starter ? item("warlockhat") : ItemStack.EMPTY);
        altar.consumePower(altar.availablePower());
        helper.assertValueEqual(altar.receivePower(batch.power()), batch.power(), batch.name() + " altar charge");
        helper.assertTrue(kettle.fillFromEndlessWater() && kettle.getFluidAmount() == 1_000,
            batch.name() + " one bucket");
        final var slots = batch.inventory();
        for (int i = 0; i < profile.inputSlots(); i++) kettle.setItem(i, slots.get(i));
        kettle.claimKettleBrewer(brewer);
        helper.runAfterDelay(5, () -> helper.assertTrue(kettle.getProgress() > 0
            && kettle.getTotalAltarPower() == batch.power(), batch.name() + " starts in a heated kettle"));
        helper.runAfterDelay(23, () -> {
            helper.assertTrue(altar.availablePower() < 1_000 && kettle.getFluidAmount() == 0,
                batch.name() + " spends the altar charge and water");
            for (int i = 0; i < profile.inputSlots(); i++) {
                helper.assertTrue(kettle.getItem(i).isEmpty(), batch.name() + " empties input " + i);
            }
            int bottles = batch.count();
            if (starter) {
                final var rolls = kettle.saveWithoutMetadata(helper.getLevel().registryAccess())
                    .getIntArray("KettleBottleRolls").orElseThrow();
                helper.assertValueEqual(rolls.length, 2, "one hat roll per paid bottle");
                if (rolls[1] % 100 < 35) bottles++;
            }
            helper.assertValueEqual(kettle.getItem(profile.outputStart()).getCount(), bottles,
                batch.name() + " yields the paid doses plus any earned bonus");
            for (int i = 0; i < bottles; i++) {
                final var drawn = KettleBrewing.draw(helper.getLevel(), kettle, brewer);
                helper.assertTrue(drawn.is(ingredient(batch.result()).getItem()) && drawn.getCount() == 1,
                    batch.name() + " draws one bottle at a time");
            }
            helper.assertTrue(KettleBrewing.draw(helper.getLevel(), kettle, brewer).isEmpty(),
                batch.name() + " has no free extra bottle");
            if (starter) {
                drawInfusion(helper, brewer, kettle, 34, 2);
                drawInfusion(helper, brewer, kettle, 35, 1);
            }
            if (index + 1 < batches.size()) start(helper, brewer, batches, index + 1);
            else helper.succeed();
        });
    }

    // Replay a paid dose brewed without equipment. Only the collector wears a hat.
    private static void drawInfusion(final GameTestHelper helper, final ServerPlayer brewer,
                                      final MagicMachineBlockEntity kettle, final int roll, final int count) {
        final var level = helper.getLevel();
        final var saved = new CompoundTag();
        saved.putIntArray("KettleBottleRolls", new int[]{1, roll});
        kettle.setItem(kettle.machineProfile().outputStart(), ingredient("infusion_base"));
        kettle.kettleBrewing().load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        for (int dose = 0; dose < count; dose++) {
            helper.assertTrue(KettleBrewing.draw(level, kettle, brewer).is(ingredient("infusion_base").getItem()),
                "a hat awards the extra dose only below 35 percent");
        }
        helper.assertTrue(KettleBrewing.draw(level, kettle, brewer).isEmpty(), "a draw cannot reroll a saved bonus");
    }

    private static Holder<Potion> shortVersion(final PotionContents contents) {
        if (contents.is(Potions.LONG_INVISIBILITY)) return Potions.INVISIBILITY;
        if (contents.is(Potions.LONG_FIRE_RESISTANCE)) return Potions.FIRE_RESISTANCE;
        if (contents.is(Potions.LONG_NIGHT_VISION)) return Potions.NIGHT_VISION;
        if (contents.is(Potions.LONG_REGENERATION)) return Potions.REGENERATION;
        return Potions.SWIFTNESS;
    }

    private static ItemStack potion(final Holder<Potion> potion) {
        return PotionContents.createItemStack(Items.POTION, potion);
    }

    private static FluidContents water(final int amount) {
        return new FluidContents(FluidVariant.of(Fluids.WATER), amount);
    }

    private static ItemStack ingredient(final String name) {
        return item("ingredient_" + name);
    }

    private static ItemStack item(final String name) {
        return new ItemStack(ModItems.ALL.get(name).get());
    }
}
