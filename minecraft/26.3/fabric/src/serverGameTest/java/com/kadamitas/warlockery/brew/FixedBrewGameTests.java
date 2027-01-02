package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.FluidContents;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

public final class FixedBrewGameTests {
    private FixedBrewGameTests() {}

    public static void frogsTonguePull(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos origin = new BlockPos(5, 2, 5);
        final var owner = helper.spawn(EntityTypes.COW, origin.west(), EntitySpawnReason.EVENT);
        final var near = helper.spawn(EntityTypes.COW, origin.east(3), EntitySpawnReason.EVENT);
        final var edge = helper.spawn(EntityTypes.COW, origin.east(4), EntitySpawnReason.EVENT);
        final Vec3 center = Vec3.atBottomCenterOf(helper.absolutePos(origin));
        owner.snapTo(center.x - 1, center.y, center.z);
        near.snapTo(center.x + 3, center.y, center.z);
        edge.snapTo(center.x + 4, center.y, center.z);
        final var hit = new BlockHitResult(center, Direction.UP, BlockPos.containing(center).below(), false);
        final ItemStack tongue = item("brew_frogs_tongue");
        ((BrewItem) tongue.getItem()).onImpact(level, tongue, hit, null, owner);
        final var jump = near.getEffect(MobEffects.JUMP_BOOST);
        helper.assertTrue(jump != null && jump.getDuration() == 20 && jump.getAmplifier() == 1,
            "Frog's Tongue grants one second of Jump Boost II");
        helper.assertTrue(near.getDeltaMovement().distanceToSqr(new Vec3(-0.6, 0.4, 0)) < 1.0E-8,
            "the fixed bottle pulls a creature toward the thrower, with lift");
        helper.assertTrue(!owner.hasEffect(MobEffects.JUMP_BOOST) && !edge.hasEffect(MobEffects.JUMP_BOOST),
            "the thrower and a creature exactly four blocks away are excluded");

        final var close = drop(helper, center.add(0.5, 0, 0));
        final var corner = drop(helper, center.add(1.8, 0, 1.8));
        final BrewImpact splash = new BrewImpact(level, center, 2, 1, null, owner, null, hit, true, 0,
            1, false, false, 0, false, false, null, null);
        BrewContactActions.apply(BrewBehavior.PULL_TO_OWNER, splash);
        helper.assertTrue(close.getDeltaMovement().distanceToSqr(new Vec3(-0.075, 0.4, 0)) < 1.0E-8,
            "an unstrengthened custom splash pulls a nearby drop to the point of impact");
        helper.assertTrue(corner.getDeltaMovement().lengthSqr() == 0, "the custom pull is spherical");

        final var web = item("brew_webs");
        helper.setBlock(origin.below(), Blocks.STONE);
        ((BrewItem) web.getItem()).onImpact(level, web, hit, null, owner);
        helper.assertTrue(level.getBlockState(BlockPos.containing(center)).is(Blocks.COBWEB)
            && level.getBlockState(BlockPos.containing(center).above()).is(Blocks.COBWEB)
            && !level.getBlockState(BlockPos.containing(center).east().south()).is(Blocks.COBWEB),
            "the unenhanced web is centered above the struck face and omits the diagonals");
        helper.succeed();
    }

    private static ItemEntity drop(final GameTestHelper helper, final Vec3 pos) {
        final var entity = new ItemEntity(helper.getLevel(), pos.x, pos.y, pos.z, new ItemStack(Items.STICK));
        entity.setDeltaMovement(Vec3.ZERO);
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    public static void kettleInputs(final GameTestHelper helper) {
        final var manager = MachineRecipeManager.INSTANCE;
        final var kettle = MachineProfiles.forBlock("kettle");
        final var inventory = NonNullList.withSize(kettle.outputEnd(), ItemStack.EMPTY);
        inventory.set(0, item("ingredient_toe_of_frog"));
        inventory.set(1, new ItemStack(Items.WHEAT));
        inventory.set(2, item("ingredient_artichoke"));
        inventory.set(3, new ItemStack(Items.RED_MUSHROOM));
        inventory.set(4, new ItemStack(Items.SLIME_BALL));
        final var water = new FluidContents(FluidVariant.of(Fluids.WATER), 1000);
        helper.assertTrue(manager.find(kettle, inventory, water).isEmpty(), "Frog's Tongue requires a Brew of Webs");
        inventory.set(5, item("brew_webs"));
        helper.assertTrue(manager.find(kettle, inventory, new FluidContents(FluidVariant.of(Fluids.WATER), 999)).isEmpty(), "a partial bucket is insufficient");
        final var match = manager.find(kettle, inventory, water).orElseThrow();
        helper.assertValueEqual(match.id().getPath(), "kettle_brew_frogs_tongue", "unordered kettle selection");
        helper.assertTrue(!BodegaBrewingRules.allows(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)),
            match.id(), Optional.empty()), "automation without a toad must not brew Frog's Tongue");
        helper.assertValueEqual(BodegaBrewingRules.requiredFamiliar(match.id()).orElseThrow(), "toad", "required familiar");
        final var bottles = manager.createOutputs(match.recipe()).getFirst();
        helper.assertTrue(bottles.is(ModItems.ALL.get("brew_frogs_tongue").get()) && bottles.getCount() == 3,
            "the base yield is three bottles");
        manager.consumeInputs(match.recipe(), inventory, kettle.inputSlots());
        helper.assertTrue(inventory.stream().allMatch(ItemStack::isEmpty), "all six inputs were consumed");

        inventory.set(0, item("brew_sprouting"));
        helper.assertValueEqual(manager.find(kettle, inventory, water).orElseThrow().id().getPath(),
            "kettle_ingredient_brew_sprouting", "a bottle alone can convert to the older ingredient");
        inventory.set(1, new ItemStack(Items.BONE));
        helper.assertTrue(manager.find(kettle, inventory, water).isEmpty(),
            "a partial Cursed Leaping batch must not consume its Sprouting bottle");

        inventory.set(0, new ItemStack(Items.CARROT));
        inventory.set(1, new ItemStack(Items.SPIDER_EYE, 2));
        inventory.set(2, new ItemStack(Items.BROWN_MUSHROOM));
        inventory.set(3, item("ingredient_odour_of_purity"));
        inventory.set(4, PotionContents.createItemStack(Items.POTION, Potions.WATER));
        helper.assertTrue(manager.find(kettle, inventory, water).isEmpty(), "water bottles cannot substitute for Night Vision");
        inventory.set(4, PotionContents.createItemStack(Items.POTION, Potions.NIGHT_VISION));
        helper.assertValueEqual(manager.find(kettle, inventory, water).orElseThrow().id().getPath(),
            "kettle_brew_revealing", "the regular Night Vision potion enables Revealing");
        helper.succeed();
    }

    private static ItemStack item(final String path) {
        return new ItemStack(ModItems.ALL.get(path).get());
    }
}
