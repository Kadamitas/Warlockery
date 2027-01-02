package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.wildlife.ParasyticLouseEntity;
import com.kadamitas.warlockery.entity.wildlife.ParasyticLouseRuntime;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ParasyticLouseGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final Component NAME = Component.literal("Gossamer");

    private ParasyticLouseGameTests() {}

    public static void loadedLouseRoundTrip(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        checkRecipes(helper);
        final var level = helper.getLevel();
        final ItemStack stack = louse();
        stack.set(DataComponents.CUSTOM_NAME, NAME);
        player.setItemInHand(HAND, stack);
        player.setItemInHand(InteractionHand.OFF_HAND, PotionContents.createItemStack(Items.POTION, Potions.LONG_SWIFTNESS));
        stack.getItem().use(level, player, HAND);
        final var dose = ParasyticLouseItem.storedEffect(stack).orElseThrow();
        helper.assertTrue(dose.durationTicks() == 9_600 && player.getInventory().countItem(Items.GLASS_BOTTLE) == 1,
            "hand loading keeps the entire eight-minute potion and returns one bottle");
        helper.assertTrue(stack.getTooltipLines(Item.TooltipContext.of(level), player, TooltipFlag.NORMAL).stream()
            .anyMatch(line -> line.getString().contains(MobEffects.SPEED.value().getDisplayName().getString())),
            "a loaded louse shows the effect in its tooltip");
        final BlockPos fence = helper.absolutePos(new BlockPos(4, 2, 4));
        player.setPos(Vec3.atBottomCenterOf(fence.south(2)));
        level.setBlockAndUpdate(fence, Blocks.OAK_FENCE.defaultBlockState());
        level.setBlockAndUpdate(fence.above(), Blocks.STONE.defaultBlockState());
        releaseOn(player, fence);
        helper.assertTrue(!stack.isEmpty() && ParasyticLouseItem.storedEffect(stack).isPresent(),
            "a blocked release preserves the named, loaded louse");
        level.setBlockAndUpdate(fence.above(), Blocks.AIR.defaultBlockState());
        releaseOn(player, fence);
        final var first = released(helper, fence.above());
        helper.assertTrue(stack.isEmpty() && first.isPersistenceRequired() && NAME.equals(first.getCustomName())
            && Math.abs(first.getY() - fence.getY() - 1.5) < 0.001, "release keeps the name above the fence");
        player.setItemInHand(HAND, ItemStack.EMPTY);
        final var caught = capture(helper, player, first);
        helper.assertTrue(NAME.equals(caught.getCustomName()) && ParasyticLouseItem.storedEffect(caught).filter(dose::equals).isPresent(),
            "capture preserves the name and exact dose");

        final BlockPos water = helper.absolutePos(new BlockPos(9, 2, 4));
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(water.above()));
        player.setXRot(90);
        caught.getItem().use(level, player, HAND);
        helper.assertTrue(caught.isEmpty(), "use on a water source releases one louse");
        final var wet = released(helper, water);
        helper.assertTrue(CreatureBehaviorState.storedEffect(wet).filter(dose::equals).isPresent(),
            "the water release keeps the full dose");
        player.setItemInHand(HAND, new ItemStack(Items.STICK));
        wet.interact(player, HAND, Vec3.ZERO);
        helper.assertTrue(wet.isAlive(), "ordinary tool interaction remains available");
        player.setShiftKeyDown(true);
        capture(helper, player, wet);
        player.setShiftKeyDown(false);

        final BlockPos floor = helper.absolutePos(new BlockPos(6, 1, 9));
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(floor.east(), Blocks.STONE.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(floor.above().west(3)));
        releaseOn(player, floor);
        final var feeding = released(helper, floor.above());
        final var host = helper.spawn(EntityTypes.COW, new BlockPos(7, 2, 9));
        host.setNoAi(true);
        // Step the actual scan, mark, and bite logic without waiting on the random scan offset.
        for (int tick = 0; tick < 100 && feeding.louseState().nourishment() == 0; tick++) {
            ParasyticLouseRuntime.tick(feeding, level);
        }
        helper.assertTrue(feeding.louseState().nourishment() == 1 && host.hasEffect(MobEffects.SPEED)
            && host.getEffect(MobEffects.SPEED).getDuration() == dose.durationTicks()
            && CreatureBehaviorState.storedEffect(feeding).isEmpty(),
            "the first successful bite delivers the whole dose and clears it");
        host.setHealth(5);
        host.damageCooldownTime = 0;
        player.setItemInHand(HAND, PotionContents.createItemStack(Items.POTION, Potions.STRONG_HEALING));
        feeding.interact(player, HAND, Vec3.ZERO);
        helper.assertTrue(CreatureBehaviorState.storedEffect(feeding).orElseThrow().durationTicks() == 1,
            "feeding an instant potion preserves a single application");
        for (int tick = 0; tick < 45 && feeding.louseState().nourishment() < 2; tick++) {
            ParasyticLouseRuntime.tick(feeding, level);
        }
        helper.assertTrue(host.getHealth() > 5 && !host.hasEffect(MobEffects.INSTANT_HEALTH)
            && CreatureBehaviorState.storedEffect(feeding).isEmpty(),
            "instant healing applies once without leaving a repeating effect");
        helper.succeed();
    }

    private static void checkRecipes(final GameTestHelper helper) {
        final var lice = new ParasyticLouseRecipe();
        final var belts = new LoadBitingBeltRecipe();
        final var blank = louse();
        final var belt = new ItemStack(ModItems.ALL.get("bitingbelt").get());
        for (final var type : List.of(
            Potions.WEAKNESS, Potions.LONG_WEAKNESS, Potions.SLOWNESS, Potions.LONG_SLOWNESS, Potions.STRONG_SLOWNESS,
            Potions.REGENERATION, Potions.STRONG_REGENERATION, Potions.LONG_REGENERATION,
            Potions.SWIFTNESS, Potions.STRONG_SWIFTNESS, Potions.LONG_SWIFTNESS,
            Potions.POISON, Potions.LONG_POISON, Potions.STRONG_POISON, Potions.FIRE_RESISTANCE,
            Potions.LONG_FIRE_RESISTANCE, Potions.HEALING, Potions.STRONG_HEALING,
            Potions.NIGHT_VISION, Potions.LONG_NIGHT_VISION, Potions.STRENGTH,
            Potions.STRONG_STRENGTH, Potions.LONG_STRENGTH, Potions.HARMING, Potions.STRONG_HARMING,
            Potions.INVISIBILITY, Potions.LONG_INVISIBILITY
        )) {
            final var bottle = PotionContents.createItemStack(Items.POTION, type);
            final var onLouse = CraftingInput.of(1, 2, List.of(bottle, blank));
            final var onBelt = CraftingInput.of(2, 1, List.of(belt, bottle));
            final var actual = ParasyticLouseItem.storedEffect(lice.assemble(onLouse)).orElseThrow();
            final var belted = BitingBeltState.read(belts.assemble(onBelt)).helpful().orElseThrow();
            final var expected = type.value().getEffects().getFirst();
            helper.assertTrue(actual.effectId().equals(belted.id()) && actual.durationTicks() == expected.getDuration()
                && actual.amplifier() == expected.getAmplifier() && belted.duration() == expected.getDuration()
                && belted.amplifier() == expected.getAmplifier(), "preserve the exact potion on both items " + type);
            helper.assertTrue(lice.assemble(onBelt).isEmpty() && belts.assemble(onLouse).isEmpty(),
                "only one recipe can load each item");
        }
        final var water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
        helper.assertTrue(lice.assemble(CraftingInput.of(2, 1, List.of(blank, water))).isEmpty()
            && ParasyticLouseItem.storedEffect(blank).isEmpty() && BitingBeltState.read(belt).equals(BitingBeltState.EMPTY),
            "water cannot charge a louse and previews do not mutate inputs");
    }

    private static ItemStack louse() {
        return new ItemStack(ModItems.ALL.get("louse").get());
    }

    private static void releaseOn(final ServerPlayer player, final BlockPos support) {
        final var hit = new BlockHitResult(Vec3.atBottomCenterOf(support.above()), Direction.UP, support, false);
        player.getMainHandItem().getItem().useOn(new UseOnContext(player, HAND, hit));
    }

    private static ParasyticLouseEntity released(final GameTestHelper helper, final BlockPos pos) {
        final var live = helper.getLevel().getEntitiesOfClass(ParasyticLouseEntity.class, new AABB(pos));
        helper.assertTrue(live.size() == 1, "one living louse was released at " + pos);
        return live.getFirst();
    }

    private static ItemStack capture(final GameTestHelper helper, final ServerPlayer player, final ParasyticLouseEntity mob) {
        final boolean usingTool = !player.getMainHandItem().isEmpty();
        mob.interact(player, HAND, Vec3.ZERO);
        if (usingTool) {
            helper.assertTrue(player.getMainHandItem().is(Items.STICK), "sneak pickup leaves the held tool intact");
        }
        final var inventory = player.getInventory();
        helper.assertTrue(mob.isRemoved() && inventory.countItem(louse().getItem()) == 1, "capture returns one item");
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).getItem() instanceof ParasyticLouseItem) {
                final var captured = inventory.removeItemNoUpdate(slot);
                player.setItemInHand(HAND, captured);
                return captured;
            }
        }
        throw new AssertionError("missing captured louse");
    }
}
