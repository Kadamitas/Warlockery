package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.StatueBlock;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Choose trunks in the statue plot, then tend the whole tree and replant its original footprint. */
final class HobgoblinForestry {
    private static final String PLOT = "WarlockeryForestryPlot";
    private static final String SITES = "WarlockeryForestrySites";
    private static final int WIDTH = GoblinQuarryPlan.MIN_WIDTH;
    private static final int RADIUS = WIDTH / 2;
    // Positive IDs remember saplings. A negative ID schedules replanting after a successful cut.
    // For a giant the northwest corner alone records a pending group of four.
    private static final int GIANT = 100;

    private record Job(int index, BlockPos root, BlockPos stem, HobgoblinTree tree, List<BlockPos> feet) {}

    private HobgoblinForestry() {}

    static void release(final HobgoblinEntity worker) {
        WarlockeryEntityData.get(worker).remove(PLOT);
        WarlockeryEntityData.get(worker).remove(SITES);
    }

    static String issue(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart) {
        if (!worker.getMainHandItem().is(ItemTags.AXES)) return "axe";
        final var owner = worker.colony().owner().map(level::getPlayerByUUID);
        return owner.isPresent() ? visit(worker, level, heart, owner.get(), false) : "path";
    }

    static void tick(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart) {
        if (worker.tickCount % GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS != 0
            || !worker.isAlive() || worker.isBaby() || worker.isTrading() || worker.getTarget() != null
            || worker.isOnFire() || worker.isInLava() || !level.getGameRules().get(GameRules.MOB_GRIEFING)
            || !worker.getMainHandItem().is(ItemTags.AXES)) return;
        worker.colony().owner().map(level::getPlayerByUUID)
            .ifPresent(owner -> visit(worker, level, heart, owner, true));
    }

    /** Inspection runs the same survey on a copy, without learning sites, moving or taking supplies. */
    private static String visit(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart,
                                final Player owner, final boolean work) {
        if (!MagicBlockProtection.accessible(level, heart, owner)
            || !(level.getBlockState(heart).getBlock() instanceof StatueBlock)) return "path";
        final BlockPos center = GoblinQuarryPlan.starter(level, heart);
        if (!GoblinQuarryPlan.available(level, center, WIDTH)) return "path";
        final var data = WarlockeryEntityData.get(worker);
        final int[] sites = data.getLongOr(PLOT, Long.MIN_VALUE) == center.asLong()
            ? data.getIntArray(SITES).filter(a -> a.length == WIDTH * WIDTH).map(int[]::clone)
                .orElseGet(() -> new int[WIDTH * WIDTH])
            : new int[WIDTH * WIDTH];
        final var jobs = new ArrayList<Job>();
        final var plants = new ArrayList<Job>();
        boolean growing = false;
        for (int i = 0; i < sites.length; i++) {
            final BlockPos root = center.offset(i % WIDTH - RADIUS, 0, i / WIDTH - RADIUS);
            final BlockState state = level.getBlockState(root);
            final int previous = sites[i];
            final HobgoblinTree planted = HobgoblinTree.fromSapling(state);
            if (planted != null) {
                sites[i] = planted.id();
                growing = true;
                continue;
            }

            sites[i] = 0;
            final var known = remembered(previous);
            if (previous < 0 && known != null && open(state, known)) {
                final boolean square = previous < -GIANT && known.mega() && fits(i);
                final var feet = square ? square(root) : List.of(root);
                sites[i] = previous;
                if (feet.stream().allMatch(p -> canPlant(level, p, known))
                    && HobgoblinTimber.hasSaplings(worker, level, heart, known.sapling().asItem(), feet.size())) {
                    plants.add(new Job(i, root, root, known, feet));
                }
                continue;
            }

            // A grown tree does not need a planting record. Mangrove stems can start above the water.
            final BlockPos stem = stem(level, root, state);
            final var family = HobgoblinTree.fromLog(level.getBlockState(stem));
            if (family == null) continue;
            final var tree = known != null && known.log() == family.log() ? known : family;
            if (!tree.planting(level, root).canSurvive(level, root)) continue;
            final var feet = footprint(level, root, tree);
            if (feet.isEmpty() || !feet.getFirst().equals(root) || feet.size() == 4 && !fits(i)) continue;
            sites[i] = tree.id();
            jobs.add(new Job(i, root, stem, tree, feet));
        }
        if (work) {
            data.putLong(PLOT, center.asLong());
            data.putIntArray(SITES, sites);
            if (gather(worker, level, heart, center, sites, owner, jobs.isEmpty() && plants.isEmpty())) return "ok";
        }
        if (jobs.isEmpty() && plants.isEmpty()) return growing ? "ok" : "saplings";
        // Prefer replenishing the grove. Rotate to give the next tree a turn if a path is blocked.
        final boolean planting = !plants.isEmpty();
        final var ready = planting ? plants : jobs;
        final Job job = ready.get(Math.floorMod(worker.tickCount / 300, ready.size()));
        final var canopy = planting ? null : HobgoblinCanopy.find(level, job.tree(), job.root(), job.stem(), job.feet());
        if (!planting && canopy == null) return "path";
        final int cost = canopy == null ? job.feet().size() : canopy.logs().size();
        if (BoundStatueData.get(level).quarryMana(heart) < cost) return "power";
        if (!work || !reachTree(worker, level, owner, job)) return "ok";
        if (canopy == null) {
            if (!plant(worker, level, heart, owner, job)) return "saplings";
            sites[job.index()] = job.tree().id();
        } else {
            if (!fell(worker, level, heart, owner, canopy)) return "path";
            sites[job.index()] = -canopy.tree().id() - (job.feet().size() == 4 ? GIANT : 0);
        }
        data.putIntArray(SITES, sites);
        worker.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        return "ok";
    }

    private static @Nullable HobgoblinTree remembered(final int site) {
        return HobgoblinTree.byId(site < -GIANT ? -site - GIANT : Math.abs(site));
    }

    private static boolean fits(final int index) {
        return index % WIDTH < WIDTH - 1 && index / WIDTH < WIDTH - 1;
    }

    private static List<BlockPos> square(final BlockPos nw) {
        return List.of(nw, nw.east(), nw.south(), nw.south().east());
    }

    private static List<BlockPos> footprint(final ServerLevel level, final BlockPos root, final HobgoblinTree tree) {
        if (!tree.mega()) return List.of(root);
        if (!level.hasChunksAt(root.north().west(), root.south().east())) return List.of();
        for (final var corner : square(root.north().west())) {
            final var feet = square(corner);
            if (feet.stream().allMatch(p -> level.getBlockState(p).is(tree.log()))) return feet;
        }
        return tree == HobgoblinTree.DARK_OAK || tree == HobgoblinTree.PALE_OAK ? List.of() : List.of(root);
    }

    private static BlockPos stem(final ServerLevel level, final BlockPos root, final BlockState state) {
        if (!state.isAir() && !state.is(Blocks.WATER) && !state.is(Blocks.MANGROVE_ROOTS)) return root;
        for (int y = 1; y <= 8; y++) {
            final var pos = root.above(y);
            final var block = level.getBlockState(pos);
            if (block.is(Blocks.MANGROVE_LOG) && level.getBlockState(pos.below()).is(Blocks.MANGROVE_ROOTS)) {
                // A low fork can sit on a side root. Only the lowest log in the cluster is the stem.
                final var below = pos.below();
                if (!level.hasChunksAt(below.north().west(), below.south().east())) return root;
                for (final var adjacent : BlockPos.betweenClosed(below.north().west(), below.south().east())) {
                    if (level.getBlockState(adjacent).is(Blocks.MANGROVE_LOG)) return root;
                }
                return pos;
            }
            if (!block.isAir() && !block.is(Blocks.WATER) && !block.is(Blocks.MANGROVE_ROOTS)) break;
        }
        return root;
    }

    private static boolean open(final BlockState state, final HobgoblinTree tree) {
        return state.isAir() || tree == HobgoblinTree.MANGROVE && state.is(Blocks.WATER);
    }

    private static boolean canPlant(final ServerLevel level, final BlockPos pos, final HobgoblinTree tree) {
        return open(level.getBlockState(pos), tree) && tree.planting(level, pos).canSurvive(level, pos);
    }

    /** A worker may stand beyond the plot, including at the edge of a low canopy. */
    private static boolean reachTree(final HobgoblinEntity worker, final ServerLevel level,
                                     final Player owner, final Job job) {
        final var stands = new LinkedHashSet<BlockPos>();
        for (final BlockPos root : job.feet()) {
            if (!MagicBlockProtection.accessible(level, root, owner)
                || !level.hasChunksAt(worker.blockPosition(), root)) continue;
            if (HobgoblinProcessing.reach(worker, level, root)) return true;
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                for (int distance = 1; distance <= 6; distance++) {
                    final BlockPos feet = root.relative(side, distance);
                    if (!MagicBlockProtection.accessible(level, feet, owner)
                        || !MagicBlockProtection.accessible(level, feet.above(), owner)) break;
                    final var floor = level.getBlockState(feet);
                    final var overhead = level.getBlockState(feet.above());
                    if (job.tree() == HobgoblinTree.MANGROVE && floor.is(Blocks.MANGROVE_ROOTS)) continue;
                    if (!floor.getCollisionShape(level, feet).isEmpty()) break;
                    if (job.tree().foliage(overhead) || overhead.is(Blocks.MANGROVE_ROOTS)) continue;
                    if (distance == 1 || !overhead.getCollisionShape(level, feet.above()).isEmpty()
                        || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) break;
                    if (worker.blockPosition().equals(feet) && Math.abs(worker.getY() - feet.getY()) < 0.25D) {
                        worker.getNavigation().stop();
                        worker.getLookControl().setLookAt(root.getX() + .5, root.getY() + .5, root.getZ() + .5);
                        return true;
                    }
                    stands.add(feet);
                    break;
                }
            }
        }
        if (!stands.isEmpty()) {
            final var path = worker.getNavigation().createPath(stands, 0);
            if (path != null) worker.getNavigation().moveTo(path, .9D);
        }
        return false;
    }

    private static boolean fell(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart,
                                final Player owner, final HobgoblinCanopy canopy) {
        // Preflight the whole tree, including the part outside the plot, before making the first cut.
        final var blocks = new ArrayList<>(canopy.extras());
        blocks.addAll(canopy.logs());
        final var states = blocks.stream().map(level::getBlockState).toList();
        for (final var pos : blocks) {
            if (!MagicBlockProtection.mayReplace(level, pos, owner)) return false;
        }
        final var power = BoundStatueData.get(level);
        if (power.quarryMana(heart) < canopy.logs().size()) return false;
        final ItemStack axe = worker.getMainHandItem();
        for (int i = 0; i < blocks.size(); i++) {
            final var pos = blocks.get(i);
            final BlockState state = level.getBlockState(pos);
            if (state != states.get(i)) return false;
            final var drops = Block.getDrops(state, level, pos, null, worker, axe);
            if (!level.destroyBlock(pos, false, worker)) return false;
            if (state.is(canopy.tree().log())) power.spendQuarryMana(heart, 1);
            state.spawnAfterBreak(level, pos, axe, false, worker);
            for (final ItemStack drop : drops) storeOrDrop(worker, level, heart, pos, drop);
        }
        return true;
    }

    private static boolean plant(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart,
                                 final Player owner, final Job job) {
        for (final var pos : job.feet()) {
            if (!canPlant(level, pos, job.tree()) || !MagicBlockProtection.mayReplace(level, pos, owner)) return false;
        }
        final var power = BoundStatueData.get(level);
        for (final var pos : job.feet()) {
            if (!canPlant(level, pos, job.tree()) || power.quarryMana(heart) == 0
                || !HobgoblinTimber.takeSapling(worker, level, heart, job.tree().sapling().asItem())) return false;
            if (!level.setBlockAndUpdate(pos, job.tree().planting(level, pos))) {
                storeOrDrop(worker, level, heart, pos, new ItemStack(job.tree().sapling()));
                return false;
            }
            power.spendQuarryMana(heart, 1);
        }
        return true;
    }

    private static void storeOrDrop(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart,
                                    final BlockPos pos, final ItemStack stack) {
        stack.shrink(HobgoblinTimber.store(worker, level, heart, stack));
        if (!stack.isEmpty()) Block.popResource(level, pos, stack);
    }

    /** Let the canopy decay. Gather real drops on the ground near observed trees, leaving owned items alone. */
    private static boolean gather(final HobgoblinEntity worker, final ServerLevel level, final BlockPos heart,
                                  final BlockPos center, final int[] sites, final Player owner, final boolean idle) {
        if (Arrays.stream(sites).allMatch(site -> site == 0)) return false;
        final AABB area = new AABB(center).inflate(RADIUS + HobgoblinCanopy.REACH, 2, RADIUS + HobgoblinCanopy.REACH);
        final var nearest = BoundedEntityQuery.collect(level, ItemEntity.class, area,
            item -> item.isAlive() && !item.hasPickUpDelay() && item.getOwner() == null
                && (idle || worker.distanceToSqr(item) <= 4.0)
                && nearSite(center, sites, item) && MagicBlockProtection.accessible(level, item.blockPosition(), owner), 8)
            .stream().min(Comparator.comparingDouble(item -> worker.distanceToSqr(item)));
        if (nearest.isEmpty()) return false;
        final ItemEntity drop = nearest.get();
        if (!HobgoblinProcessing.reach(worker, level, drop.blockPosition())) return false;
        final ItemStack stack = drop.getItem().copy();
        final int amount = HobgoblinTimber.store(worker, level, heart, stack);
        if (amount <= 0) return false;
        stack.shrink(amount);
        if (stack.isEmpty()) drop.discard();
        else drop.setItem(stack);
        return true;
    }

    private static boolean nearSite(final BlockPos center, final int[] sites, final ItemEntity item) {
        final ItemStack stack = item.getItem();
        for (int i = 0; i < sites.length; i++) {
            if (sites[i] == 0 || Math.abs(center.getX() + i % WIDTH - RADIUS - item.getBlockX()) > HobgoblinCanopy.REACH
                || Math.abs(center.getZ() + i / WIDTH - RADIUS - item.getBlockZ()) > HobgoblinCanopy.REACH) continue;
            final var tree = remembered(sites[i]);
            if (tree != null && tree.acceptsDrop(stack)) return true;
        }
        return false;
    }
}
