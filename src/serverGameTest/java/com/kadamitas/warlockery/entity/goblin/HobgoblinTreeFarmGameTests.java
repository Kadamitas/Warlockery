package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class HobgoblinTreeFarmGameTests {
    private HobgoblinTreeFarmGameTests() {}

    private record Crop(ResourceKey<Feature> feature, Block sprout, Block timber, int width) {
        Crop(final ResourceKey<Feature> feature, final Block sprout, final Block timber) {
            this(feature, sprout, timber, 1);
        }

        Block soil() {
            if (sprout == Blocks.CRIMSON_FUNGUS) return Blocks.CRIMSON_NYLIUM;
            if (sprout == Blocks.WARPED_FUNGUS) return Blocks.WARPED_NYLIUM;
            return Blocks.DIRT;
        }
    }

    private static Crop magic(final String name) {
        return new Crop(ResourceKey.create(Registries.FEATURE, Identifier.fromNamespaceAndPath("warlockery", name + "_tree")),
            ModBlocks.ALL.get(name + "_sapling").get(), ModBlocks.ALL.get(name + "_log").get());
    }

    /** The same grove and supplies for each configured feature. Navigation is covered by harvestAndReplant. */
    public static void harvestTreeFamilies(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos origin = new BlockPos(15, 3, 15);
        final BlockPos root = helper.absolutePos(origin);
        final BlockPos heart = root.south(5);
        final BlockPos store = heart.west();
        level.setBlockAndUpdate(heart.below(), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(heart, ModBlocks.ALL.get("statueofworship").get().defaultBlockState());
        level.setBlockAndUpdate(store, Blocks.BARREL.defaultBlockState());
        final Container barrel = (Container) level.getBlockEntity(store);
        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(heart.south(2)));
        final var power = BoundStatueData.get(level);
        power.bind(heart, SympatheticBinding.from(owner));
        GameTestCleanup.add(helper, passed -> power.remove(heart));
        final var worker = helper.spawn(ModEntities.HOBGOBLIN.get(), origin, EntitySpawnReason.EVENT);
        worker.setAge(0);
        worker.setNoAi(true);
        helper.assertTrue(worker.colony().bind(worker, level, heart, owner.getUUID(), GoblinColony.Role.LOG),
            "an adult Hob takes the grove");
        worker.equipToolSlot(new ItemStack(Items.DIAMOND_AXE));

        for (final Crop crop : List.of(
            new Crop(TreeFeatures.OAK, Blocks.OAK_SAPLING, Blocks.OAK_LOG),
            new Crop(TreeFeatures.FANCY_OAK, Blocks.OAK_SAPLING, Blocks.OAK_LOG),
            new Crop(TreeFeatures.BIRCH, Blocks.BIRCH_SAPLING, Blocks.BIRCH_LOG),
            new Crop(TreeFeatures.SPRUCE, Blocks.SPRUCE_SAPLING, Blocks.SPRUCE_LOG),
            new Crop(TreeFeatures.JUNGLE_TREE_NO_VINE, Blocks.JUNGLE_SAPLING, Blocks.JUNGLE_LOG),
            new Crop(TreeFeatures.ACACIA, Blocks.ACACIA_SAPLING, Blocks.ACACIA_LOG),
            new Crop(TreeFeatures.CHERRY, Blocks.CHERRY_SAPLING, Blocks.CHERRY_LOG),
            new Crop(TreeFeatures.RED_POPLAR, Blocks.POPLAR_SAPLING, Blocks.POPLAR_LOG),
            new Crop(TreeFeatures.ORANGE_POPLAR, Blocks.POPLAR_SAPLING, Blocks.POPLAR_LOG),
            new Crop(TreeFeatures.YELLOW_POPLAR, Blocks.POPLAR_SAPLING, Blocks.POPLAR_LOG),
            new Crop(TreeFeatures.DARK_OAK, Blocks.DARK_OAK_SAPLING, Blocks.DARK_OAK_LOG, 2),
            new Crop(TreeFeatures.PALE_OAK_BONEMEAL, Blocks.PALE_OAK_SAPLING, Blocks.PALE_OAK_LOG, 2),
            new Crop(TreeFeatures.MEGA_JUNGLE_TREE, Blocks.JUNGLE_SAPLING, Blocks.JUNGLE_LOG, 2),
            new Crop(TreeFeatures.MEGA_SPRUCE, Blocks.SPRUCE_SAPLING, Blocks.SPRUCE_LOG, 2),
            new Crop(TreeFeatures.MEGA_PINE, Blocks.SPRUCE_SAPLING, Blocks.SPRUCE_LOG, 2),
            new Crop(TreeFeatures.AZALEA_TREE, Blocks.AZALEA, Blocks.OAK_LOG),
            new Crop(TreeFeatures.AZALEA_TREE, Blocks.FLOWERING_AZALEA, Blocks.OAK_LOG),
            new Crop(TreeFeatures.MANGROVE, Blocks.MANGROVE_PROPAGULE, Blocks.MANGROVE_LOG),
            new Crop(TreeFeatures.TALL_MANGROVE, Blocks.MANGROVE_PROPAGULE, Blocks.MANGROVE_LOG),
            new Crop(TreeFeatures.CRIMSON_FUNGUS_PLANTED, Blocks.CRIMSON_FUNGUS, Blocks.CRIMSON_STEM),
            new Crop(TreeFeatures.WARPED_FUNGUS_PLANTED, Blocks.WARPED_FUNGUS, Blocks.WARPED_STEM),
            magic("alder"), magic("hawthorn"), magic("rowan"), magic("hex")
        )) {
            HobgoblinForestry.release(worker);
            HobgoblinTimber.release(worker);
            barrel.clearContent();
            resetGrove(level, root, heart, store);
            for (int i = 0; i < 10; i++) power.routeQuarryPrayer(heart, owner.getUUID(), 5);
            harvest(helper, worker, heart, root, barrel, crop);
        }
        HobgoblinForestry.release(worker);
        HobgoblinTimber.release(worker);
        barrel.clearContent();
        resetGrove(level, root, heart, store);
        power.routeQuarryPrayer(heart, owner.getUUID(), 5);
        final var edge = root.east(3);
        final var neighbor = root.east(8);
        for (final var trunk : List.of(edge, neighbor)) {
            for (int y = 0; y <= 3; y++) level.setBlockAndUpdate(trunk.above(y), Blocks.OAK_LOG.defaultBlockState());
            level.setBlockAndUpdate(trunk.above(4), Blocks.OAK_LEAVES.defaultBlockState());
        }
        for (int i = 1; i <= 4; i++) level.setBlockAndUpdate(edge.above(3).east(i), Blocks.OAK_LOG.defaultBlockState());
        worker.snapTo(Vec3.atBottomCenterOf(edge.east()));
        worker.colony().tick(worker, level);
        helper.assertTrue(level.isEmptyBlock(edge) && level.isEmptyBlock(edge.above(3).east(2))
            && HobgoblinTimber.count(worker, Items.OAK_LOG) == 6, "finish the overhanging branch from outside the plot");
        helper.assertTrue(level.getBlockState(neighbor).is(Blocks.OAK_LOG)
            && level.getBlockState(neighbor.above(3).west(2)).is(Blocks.OAK_LOG), "spare the touching outside tree");
        worker.snapTo(Vec3.atBottomCenterOf(store.south()));
        worker.colony().tick(worker, level);
        final var beyond = edge.east(3);
        final var drop = new ItemEntity(level, beyond.getX() + .5, beyond.getY(), beyond.getZ() + .5,
            new ItemStack(Items.OAK_SAPLING));
        level.addFreshEntity(drop);
        worker.snapTo(Vec3.atBottomCenterOf(beyond.south()));
        worker.colony().tick(worker, level);
        helper.assertTrue(!drop.isAlive() && HobgoblinTimber.count(worker, Items.OAK_SAPLING) == 1,
            "recover a fallen sapling past the edge");
        helper.succeed();
    }

    private static void harvest(final GameTestHelper helper, final HobgoblinEntity worker, final BlockPos heart,
                                final BlockPos root, final Container barrel, final Crop crop) {
        final var level = helper.getLevel();
        final String label = crop.feature().identifier() + " from " + crop.sprout() + " ";
        final var sites = BlockPos.betweenClosedStream(root, root.offset(crop.width() - 1, 0, crop.width() - 1))
            .map(BlockPos::immutable).toList();
        barrel.setItem(0, new ItemStack(crop.sprout(), sites.size()));
        worker.snapTo(Vec3.atBottomCenterOf(heart.south()));
        for (final var site : sites) {
            level.setBlockAndUpdate(site.below(), crop.soil().defaultBlockState());
            final var plant = crop.sprout().defaultBlockState();
            level.setBlockAndUpdate(site, plant.is(Blocks.MANGROVE_PROPAGULE)
                ? plant.setValue(MangrovePropaguleBlock.AGE, 4) : plant);
        }
        // Recognize an existing oak and tall mangrove. Remember which shrub grew into each azalea.
        if (crop.feature() != TreeFeatures.OAK && crop.feature() != TreeFeatures.TALL_MANGROVE) {
            worker.colony().tick(worker, level);
        }
        for (final var site : sites) level.setBlockAndUpdate(site, Blocks.AIR.defaultBlockState());
        final Feature feature = level.registryAccess().lookupOrThrow(Registries.FEATURE).getOrThrow(crop.feature()).value();
        helper.assertTrue(feature.place(level, level.getChunkSource().getGenerator(), RandomSource.create(3L), root),
            label + "native growth failed");
        final var logs = new ArrayList<BlockPos>();
        for (final var pos : BlockPos.betweenClosed(root.offset(-11, 0, -11), root.offset(11, 27, 11))) {
            if (level.getBlockState(pos).is(crop.timber())) logs.add(pos.immutable());
        }
        helper.assertTrue(!logs.isEmpty(), label + "no timber generated");

        workAtTree(worker, level, sites, crop, false);
        helper.assertValueEqual(HobgoblinTimber.count(worker, crop.timber().asItem()), logs.size(),
            label + "collect the whole trunk and branches, status " + HobgoblinForestry.issue(worker, level, heart));
        for (final var pos : logs) {
            helper.assertTrue(!level.getBlockState(pos).is(crop.timber()), label + "left timber at " + pos);
        }
        worker.snapTo(Vec3.atBottomCenterOf(heart.west().south()));
        worker.colony().tick(worker, level);
        helper.assertValueEqual(barrel.countItem(crop.timber().asItem()), logs.size(), label + "deliver all timber");
        helper.assertValueEqual(HobgoblinTimber.count(worker, crop.timber().asItem()), 0, label + "empty the load");
        if (crop.sprout() == Blocks.DARK_OAK_SAPLING) {
            barrel.setItem(0, new ItemStack(crop.sprout(), 3));
            worker.snapTo(Vec3.atBottomCenterOf(root.west()));
            worker.colony().tick(worker, level);
            helper.assertTrue(barrel.countItem(crop.sprout().asItem()) == 3
                && sites.stream().allMatch(level::isEmptyBlock), "wait for all four saplings before replanting");
            barrel.setItem(0, new ItemStack(crop.sprout(), 4));
        }
        final int stock = barrel.countItem(crop.sprout().asItem());
        workAtTree(worker, level, sites, crop, true);
        for (final var site : sites) {
            helper.assertTrue(level.getBlockState(site).is(crop.sprout()), label + "replant at " + site);
        }
        helper.assertValueEqual(barrel.countItem(crop.sprout().asItem()), stock - sites.size(), label + "use matching planting stock");
    }

    private static void workAtTree(final HobgoblinEntity worker, final ServerLevel level, final List<BlockPos> sites,
                                   final Crop crop, final boolean planting) {
        // Real roots, vines and low leaves can occupy some sides. Try only collision-free work positions.
        if (crop.sprout() == Blocks.MANGROVE_PROPAGULE) {
            worker.snapTo(Vec3.atBottomCenterOf(sites.getFirst()));
            if (level.noCollision(worker, worker.getBoundingBox())) {
                worker.colony().tick(worker, level);
                if (planting ? level.getBlockState(sites.getFirst()).is(crop.sprout())
                    : HobgoblinTimber.count(worker, crop.timber().asItem()) > 0) return;
            }
        }
        for (int step = 1; step <= 4; step++) {
            for (final var site : sites) {
                for (final var side : Direction.Plane.HORIZONTAL) {
                    worker.snapTo(Vec3.atBottomCenterOf(site.relative(side, step)));
                    if (!level.noCollision(worker, worker.getBoundingBox())) continue;
                    worker.colony().tick(worker, level);
                    if (planting ? level.getBlockState(site).is(crop.sprout())
                        : HobgoblinTimber.count(worker, crop.timber().asItem()) > 0) return;
                }
            }
        }
    }

    private static void resetGrove(final ServerLevel level, final BlockPos root, final BlockPos heart, final BlockPos store) {
        for (final var cell : BlockPos.betweenClosed(root.offset(-12, -1, -12), root.offset(12, 27, 12))) {
            if (cell.equals(heart) || cell.equals(store)) continue;
            final Block block = cell.getY() < root.getY() ? Blocks.DIRT : Blocks.AIR;
            if (!level.getBlockState(cell).is(block)) {
                level.setBlock(cell, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        level.getEntitiesOfClass(ItemEntity.class, new AABB(root).inflate(12, 0, 12).expandTowards(0, 27, 0))
            .forEach(ItemEntity::discard);
    }
}
