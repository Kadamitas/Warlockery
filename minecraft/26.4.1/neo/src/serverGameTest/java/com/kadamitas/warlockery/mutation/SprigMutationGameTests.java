package com.kadamitas.warlockery.mutation;

import com.kadamitas.warlockery.block.BrambleBlock;
import com.kadamitas.warlockery.block.GrassperBlock;
import com.kadamitas.warlockery.block.LeechChestMemory;
import com.kadamitas.warlockery.block.trap.CritterSnareBlock;
import com.kadamitas.warlockery.block.trap.CritterSnarePayload;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class SprigMutationGameTests {
    private static final BlockPos CENTER = new BlockPos(7, 3, 7);
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private SprigMutationGameTests() {}

    private static Item item(final String id) {
        return ModItems.ALL.get(id).get();
    }

    private static Block block(final String id) {
        return ModBlocks.ALL.get(id).get();
    }

    private static BlockHitResult hit(final BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }

    private static final class Garden {
        final GameTestHelper helper;
        final ServerLevel level;
        final ServerPlayer player;
        final BlockPos center;
        final ItemStack sprig = new ItemStack(item("mutator"));

        Garden(final GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            center = helper.absolutePos(CENTER);
            player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
            player.setPos(Vec3.atBottomCenterOf(center.south(3)));
            for (final BlockPos floor : BlockPos.betweenClosed(center.offset(-3, -1, -3), center.offset(3, -1, 3))) {
                plant(floor, Blocks.DIRT);
            }
        }

        void plant(final BlockPos pos, final Block block) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }

        void ring(final Block block) {
            for (final Direction side : Direction.Plane.HORIZONTAL) plant(center.relative(side), block);
        }

        void vines(final Block vine) {
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                final BlockPos pos = center.relative(side);
                plant(pos.below(), Blocks.WATER);
                plant(pos.relative(side), Blocks.STONE);
                level.setBlockAndUpdate(pos, vine.defaultBlockState().setValue(VineBlock.getPropertyForFace(side), true));
            }
        }

        void offer(final Item... ingredients) {
            int index = 0;
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                final BlockPos pos = center.relative(side).relative(side.getClockWise());
                plant(pos, block("grassper"));
                final var stack = new ItemStack(ingredients[index++]);
                player.setItemInHand(HAND, stack);
                level.getBlockState(pos).useItemOn(stack, level, player, HAND, hit(pos));
                helper.assertTrue(GrassperBlock.storedItem(level, pos).isPresent(), "Grassper receives its offering");
            }
        }

        void use(final int expectedDamage) {
            player.setItemInHand(HAND, sprig);
            player.gameMode.useItemOn(player, level, sprig, HAND, hit(center));
            helper.assertValueEqual(sprig.getDamageValue(), expectedDamage, "only a successful Sprig use costs durability");
        }

        void checkCorners(final boolean full) {
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                final BlockPos pos = center.relative(side).relative(side.getClockWise());
                helper.assertTrue(level.getBlockState(pos).is(block("grassper"))
                    && GrassperBlock.storedItem(level, pos).isPresent() == full, "the Grassper stays and its offering is accounted for");
            }
        }

        void checkRing(final Block expected) {
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                helper.assertTrue(level.getBlockState(center.relative(side)).is(expected), "all four side blocks changed to " + expected);
            }
        }

        int countMob(final String id) {
            return level.getEntitiesOfClass(Mob.class, new AABB(center).inflate(3.0),
                mob -> mob.isAlive() && mob.getType() == ModEntities.ALL.get(id).get()).size();
        }
    }

    public static void chestMutations(final GameTestHelper helper) {
        final var g = new Garden(helper);
        final BlockPos at = g.center;
        g.plant(at.below(), Blocks.WATER);
        g.ring(Blocks.SHORT_GRASS);
        g.plant(at, Blocks.CHEST);
        final var chest = (ChestBlockEntity) g.level.getBlockEntity(at);
        chest.setItem(0, new ItemStack(Items.DIAMOND));
        g.use(0);
        helper.assertTrue(g.level.getBlockEntity(at) == chest && chest.getItem(0).is(Items.DIAMOND), "a full chest is untouched");
        chest.clearContent();
        g.use(1);
        helper.assertTrue(g.level.isEmptyBlock(at), "empty chest spent before its GUI opens");
        g.checkRing(block("grassper"));

        g.ring(Blocks.AIR);
        g.plant(at, Blocks.TRAPPED_CHEST);
        g.vines(Blocks.VINE);
        g.use(2);
        helper.assertTrue(g.level.getBlockState(at).is(block("leechchest")), "four vines turn an empty trap chest into a Leech Chest");
        g.checkRing(Blocks.AIR);
        for (Direction side : Direction.Plane.HORIZONTAL) g.plant(at.relative(side).below(), Blocks.DIRT);
        g.ring(Blocks.POPPY);
        final var memory = LeechChestMemory.get(g.level);
        memory.remember(at, SympatheticBinding.from(g.player));
        g.use(2);
        helper.assertTrue(!memory.samples(at).isEmpty() && g.level.getBlockState(at).is(block("leechchest")),
            "a Leech Chest with stored samples is protected");
        memory.clear(at);
        g.use(3);
        helper.assertTrue(g.level.isEmptyBlock(at), "empty Leech Chest spent");
        g.checkRing(block("bloodrose"));
        helper.succeed();
    }

    public static void brambleColumns(final GameTestHelper helper) {
        final var g = new Garden(helper);
        g.plant(g.center.below(), Blocks.SAND);
        for (final boolean wild : List.of(false, true)) {
            g.vines(block("spanishmoss"));
            for (int i = 0; i < 5; i++) g.plant(g.center.above(i), wild ? Blocks.CACTUS : Blocks.SUGAR_CANE);
            if (wild) {
                g.offer(Items.BLAZE_POWDER, Items.BONE_MEAL, Items.BONE_MEAL, Items.BLAZE_POWDER);
            } else {
                g.offer(Items.ENDER_PEARL, Items.ENDER_PEARL, Items.ENDER_PEARL, Items.ENDER_PEARL);
            }
            g.use(wild ? 2 : 1);
            for (int i = 0; i < 5; i++) {
                final var state = g.level.getBlockState(g.center.above(i));
                helper.assertTrue(state.is(block("bramble")) && state.getValue(BrambleBlock.WILD) == wild,
                    "each section of the original stem becomes the right Bramble");
            }
            g.checkRing(Blocks.AIR);
            g.checkCorners(false);
            for (int i = 4; i >= 0; i--) g.plant(g.center.above(i), Blocks.AIR);
        }
        helper.succeed();
    }

    public static void critterSnares(final GameTestHelper helper) {
        final var g = new Garden(helper);
        g.plant(g.center.below(), Blocks.WATER);
        g.plant(g.center, Blocks.COBWEB);
        g.ring(block("alder_sapling"));
        g.use(0);
        g.checkRing(block("alder_sapling"));
        final var zombie = helper.spawn(EntityTypes.ZOMBIE, CENTER, EntitySpawnReason.EVENT);
        g.use(1);
        helper.assertTrue(zombie.isRemoved() && g.level.isEmptyBlock(g.center), "the zombie and web are spent");
        g.checkRing(block("crittersnare"));
        helper.succeed();
    }

    public static void stormSimian(final GameTestHelper helper) {
        final var g = new Garden(helper);
        g.plant(g.center.below(), Blocks.WATER);
        g.plant(g.center, Blocks.COBWEB);
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            final BlockPos pod = g.center.relative(side);
            g.plant(pod.relative(side), Blocks.JUNGLE_LOG);
            g.level.setBlockAndUpdate(pod, Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.FACING, side)
                .setValue(CocoaBlock.AGE, CocoaBlock.MAX_AGE));
        }
        final Item prime = item("ingredient_verdant_catalyst_prime");
        g.offer(Items.POPPY, prime, item("ingredient_attuned_stone_charged"), prime);
        final var owl = helper.spawn(ModEntities.ALL.get("owl").get(), CENTER, EntitySpawnReason.EVENT);
        g.use(0);
        g.checkCorners(true);
        helper.assertTrue(owl.isAlive() && g.countMob("storm_simian") == 0, "both hosts are needed");
        final var wolf = helper.spawn(EntityTypes.WOLF, CENTER, EntitySpawnReason.EVENT);
        g.use(1);
        helper.assertTrue(owl.isRemoved() && wolf.isRemoved() && g.countMob("storm_simian") == 1, "one Storm Simian replaces both hosts");
        g.checkCorners(false);
        g.checkRing(Blocks.AIR);
        helper.succeed();
    }

    public static void parasyticLouse(final GameTestHelper helper) {
        final var g = new Garden(helper);
        g.level.setBlockAndUpdate(g.center, block("crittersnare").defaultBlockState()
            .setValue(CritterSnareBlock.PAYLOAD, CritterSnarePayload.SILVERFISH));
        for (final BlockPos pad : List.of(g.center.east(), g.center.west())) {
            g.plant(pad.below(), Blocks.WATER);
            g.plant(pad, Blocks.LILY_PAD);
        }
        g.plant(g.center.north(), Blocks.STONE);
        final Item catalyst = item("ingredient_verdant_catalyst");
        g.offer(catalyst, item("ingredient_dog_tongue"), catalyst, item("ingredient_attuned_stone_charged"));
        g.use(1);
        helper.assertTrue(g.countMob("parasytic_louse") == 1 && g.level.isEmptyBlock(g.center), "loaded snare becomes a Louse without releasing a silverfish");
        helper.assertTrue(g.level.isEmptyBlock(g.center.east()) && g.level.isEmptyBlock(g.center.west())
            && g.level.getBlockState(g.center.north()).is(Blocks.STONE), "only lily pads are spent on the sides");
        g.checkCorners(false);
        helper.succeed();
    }

    public static void pairedSnares(final GameTestHelper helper) {
        final var g = new Garden(helper);
        g.plant(g.center.below(), Blocks.WATER);
        final Item prime = item("ingredient_verdant_catalyst_prime");
        for (final boolean bat : List.of(true, false)) {
            g.plant(g.center, Blocks.COBWEB);
            g.offer(prime, prime, item("ingredient_attuned_stone_charged"), prime);
            final var filled = block("crittersnare").defaultBlockState()
                .setValue(CritterSnareBlock.PAYLOAD, bat ? CritterSnarePayload.BAT : CritterSnarePayload.SLIME);
            g.level.setBlockAndUpdate(g.center.north(), filled);
            final var host = bat ? helper.spawn(EntityTypes.WOLF, CENTER, EntitySpawnReason.EVENT)
                : helper.spawn(EntityTypes.OCELOT, CENTER, EntitySpawnReason.EVENT);
            g.use(bat ? 0 : 1);
            helper.assertTrue(host.isAlive(), "one snare is insufficient");
            g.checkCorners(true);
            g.level.setBlockAndUpdate(g.center.south(), filled);
            g.use(bat ? 1 : 2);
            helper.assertTrue(host.isRemoved() && g.countMob(bat ? "owl" : "toad") == 2, "each of the two snares contributes one animal");
            g.checkCorners(false);
            for (final BlockPos pos : List.of(g.center.north(), g.center.south())) {
                helper.assertTrue(g.level.getBlockState(pos).getValue(CritterSnareBlock.PAYLOAD) == CritterSnarePayload.EMPTY,
                    "the emptied snare can be reused");
            }
        }
        helper.succeed();
    }

    public static void brambleHarvestVariants(final GameTestHelper helper) {
        final var g = new Garden(helper);
        final Item normal = item("bramble");
        final Item wild = item("wild_bramble");
        helper.assertTrue(block("bramble").asItem() == normal, "the default item remains Ender Bramble");
        for (int variant = 0; variant < 3; variant++) {
            final boolean isWild = variant != 0;
            g.player.setShiftKeyDown(variant == 2);
            g.player.setItemInHand(HAND, new ItemStack(variant == 1 ? wild : normal));
            g.player.getMainHandItem().getItem().useOn(new UseOnContext(g.player, HAND, hit(g.center.below())));
            g.player.setShiftKeyDown(false);
            final BlockState plant = g.level.getBlockState(g.center);
            helper.assertTrue(plant.is(block("bramble")) && plant.getValue(BrambleBlock.WILD) == isWild,
                "the distinct Wild item and the old crouch shortcut choose the same state");
            final Item expected = isWild ? wild : normal;
            helper.assertTrue(plant.getCloneItemStack(g.level, g.center, false).is(expected), "pick block preserves the variant");
            final List<ItemStack> drops = Block.getDrops(plant, g.level, g.center, null, null, ItemStack.EMPTY);
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(expected), "harvest preserves the variant");
            g.player.setItemInHand(HAND, new ItemStack(Items.GOLDEN_AXE));
            helper.assertTrue(g.player.gameMode.destroyBlock(g.center), "the axe harvested the plant");
            g.checkRing(Blocks.AIR);
        }
        helper.succeed();
    }
}
