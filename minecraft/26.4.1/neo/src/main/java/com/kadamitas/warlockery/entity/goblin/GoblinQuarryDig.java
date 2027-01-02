package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One worker's transient scan. A reload restarts the current layer, never a pending block change. */
final class GoblinQuarryDig {
    private static final int SCAN_BUDGET = 24;
    private static final double REACH_SQUARED = 9;
    private int cursor;
    private int delay;
    private int walking;
    private boolean retry;
    private BlockState needsPick;
    private boolean repair;

    String issue(final GoblinEntity miner) {
        if (repair && GoblinQuarrySupplies.reserve(miner) == 0) return "stone";
        if (needsPick != null && !miner.getMainHandItem().isCorrectToolForDrops(needsPick)) return "pick";
        return "ok";
    }

    void reset() {
        cursor = delay = walking = 0;
        retry = false;
        repair = false;
        needsPick = null;
    }

    static boolean supportingWorker(final ServerLevel level, final BlockPos pos) {
        return BoundedEntityQuery.any(level, LivingEntity.class, new AABB(pos.above()),
            body -> body.isAlive() && !body.isSpectator());
    }

    /** Jagged bedrock can enclose an entire pocket of stone. No face is available to a pick. */
    private static boolean encased(final ServerLevel level, final BlockPos pos) {
        if (!level.getBlockState(pos.above()).is(Blocks.BEDROCK)) return false;
        for (final Direction direction : Direction.Plane.HORIZONTAL) {
            final BlockPos side = pos.relative(direction);
            if (!level.isLoaded(side) || !level.getBlockState(side).is(Blocks.BEDROCK)) return false;
        }
        return pos.getY() == level.getMinY() || level.getBlockState(pos.below()).is(Blocks.BEDROCK);
    }

    private static boolean ground(final BlockState state) {
        return !state.is(Blocks.COBBLESTONE) && !state.hasBlockEntity() && state.getFluidState().isEmpty()
            && (state.is(WarlockeryTags.Blocks.HOBGOBLIN_MINEABLES)
                || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY) || state.is(Blocks.END_STONE) || state.is(Blocks.DRIPSTONE_BLOCK));
    }

    /** Returns true only after a complete pass with no deferred work. */
    boolean tick(final GoblinEntity miner, final ServerLevel level, final Player owner, final BlockPos center,
                 final int width, final int y, final BlockPos heart) {
        if (delay > 0) {
            delay--;
            return false;
        }
        // Secure exposed pool edges before a path to the next cut or a delivery can cross them.
        if (miner.onGround() && miner.getBlockY() <= y + 3 && miner.tickCount % 5 == 0
            && sealLanding(miner, level, owner, center, width, heart)) return false;
        final BlockPos stair = GoblinQuarryPlan.step(center, width, y);
        final BlockState footing = level.getBlockState(stair);
        if (footing.isAir() || footing.is(Blocks.WATER) || footing.is(Blocks.LAVA)) {
            miner.interruptMining();
            repair = true;
            if (!inReach(miner, stair)) {
                approach(miner, level, owner, heart, center, width, stair);
            } else if (!buildStep(miner, level, owner, heart, center, width, stair)) delay = 10;
            return false;
        }
        for (int n = 0; n < SCAN_BUDGET; n++) {
            if (cursor >= width * width) {
                final boolean complete = !retry;
                cursor = walking = 0;
                retry = false;
                delay = 10;
                return complete;
            }
            final BlockPos pos = GoblinQuarryPlan.cell(center, width, y, cursor);
            final BlockState state = level.getBlockState(pos);
            if (pos.equals(stair) || state.isAir() || state.is(Blocks.BEDROCK) || encased(level, pos)
                || (y == center.getY() - 1 && level.getBlockState(pos.above()).is(BlockTags.FENCES))) {
                skip(miner, false);
                continue;
            }
            final boolean liquid = state.is(Blocks.WATER) || state.is(Blocks.LAVA);
            // A deep pool can leave solid plugs directly above the next two treads.
            final boolean headroom = state.is(Blocks.COBBLESTONE) && overStair(center, width, pos);
            if (!liquid && ((!ground(state) && !headroom) || !MagicBlockProtection.mutable(level, pos, state))) {
                skip(miner, false);
                continue;
            }
            if (!liquid && state.requiresCorrectToolForDrops() && !miner.getMainHandItem().isCorrectToolForDrops(state)) {
                needsPick = state;
                skip(miner, true);
                continue;
            }
            // A swing already in progress is a short claim. Revisit in case that worker is interrupted.
            if (!miner.windingPick() && (walking == 0 || inReach(miner, pos)) && BoundedEntityQuery.any(level, GoblinEntity.class,
                new AABB(pos).inflate(3), other -> other != miner && other.isAlive() && other.quarry().worksAt(center)
                    && other.windingPick() && pos.equals(other.miningTarget()))) {
                skip(miner, true);
                continue;
            }
            if (!inReach(miner, pos) || supportingWorker(level, pos)) {
                miner.interruptMining();
                if (miner.tickCount % GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS == 0 && inReach(miner, pos)) {
                    // A kneeling worshipper can be nudged over the lip and otherwise never walk away.
                    for (final var worker : BoundedEntityQuery.collect(level, AbstractGoblinMerchantEntity.class,
                        new AABB(pos.above()), w -> w.colony().prayingAt(heart) && w.isPrayingTo(heart)
                            && w.getTarget() == null && w.onGround(), 4)) {
                        if (worker.getBlockY() < center.getY()) worker.getJumpControl().jump();
                        worker.getMoveControl().setWantedPosition(heart.getX() + .5, heart.getY(), heart.getZ() + .5, .8);
                    }
                }
                if (++walking > 400 && miner.getNavigation().isDone()) skip(miner, true);
                else approach(miner, level, owner, heart, center, width, pos);
                return false;
            }
            final BlockPos leak = liquid ? pos : GoblinQuarrySupplies.adjacentFluid(level, pos).orElse(null);
            if (leak != null) {
                miner.interruptMining();
                if (!GoblinQuarryPlan.contains(center, width, leak)) {
                    // Never replace a source outside the marked site. Leave its retaining wall.
                    skip(miner, false);
                } else if (!inReach(miner, leak)) {
                    if (++walking > 400 && miner.getNavigation().isDone()) skip(miner, true);
                    else approach(miner, level, owner, heart, center, width, leak);
                } else if (canEdit(level, owner, heart, center, width, leak)
                    && GoblinQuarrySupplies.seal(miner, level, leak)) {
                    spent(level, heart);
                } else {
                    repair = true;
                    skip(miner, true);
                }
                return false;
            }

            miner.getNavigation().stop();
            final var step = miner.advancePick(level, pos, state);
            if (step == AbstractGoblinMerchantEntity.PickStep.WINDUP) return false;
            if (step == AbstractGoblinMerchantEntity.PickStep.CANCEL
                || !canEdit(level, owner, heart, center, width, pos)
                || level.getBlockState(pos) != state || supportingWorker(level, pos)) {
                skip(miner, true);
                return false;
            }
            final ItemStack tool = miner.getMainHandItem();
            final boolean enhanced = tool.is(WarlockeryTags.Items.ENHANCED_HOBGOBLIN_MINING_TOOLS);
            final var drops = new ArrayList<>(Block.getDrops(state, level, pos, null, miner, tool));
            // Keep the pick bonuses on their original block tag, never on dirt or a repaired stair.
            if (!headroom && state.is(WarlockeryTags.Blocks.HOBGOBLIN_MINEABLES) && !drops.isEmpty()) {
                applyPickBonuses(miner, level, state, enhanced, drops);
            }
            if (!fits(miner, drops)) {
                miner.interruptMining();
                delay = 30;
                return false;
            }
            if (!level.destroyBlock(pos, false, miner)) {
                skip(miner, true);
                return false;
            }
            miner.confirmPickHit();
            miner.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            state.spawnAfterBreak(level, pos, tool, false, miner);
            for (final ItemStack stack : drops) {
                final ItemStack rest = miner.getInventory().addItem(stack);
                if (!rest.isEmpty()) Block.popResource(level, pos, rest);
            }
            // Recheck the same cell after gravity or fluid ticks before moving on.
            spent(level, heart);
            if (!enhanced) delay += 10;
            return false;
        }
        return false;
    }

    private boolean sealLanding(final GoblinEntity miner, final ServerLevel level, final Player owner,
                                final BlockPos center, final int width, final BlockPos heart) {
        final BlockPos feet = miner.blockPosition();
        for (final BlockPos pos : BlockPos.betweenClosed(feet.offset(-1, -2, -1), feet.offset(1, -1, 1))) {
            if (!GoblinQuarryPlan.contains(center, width, pos) || !level.isInWorldBounds(pos)) continue;
            final BlockState state = level.getBlockState(pos);
            if ((!state.is(Blocks.WATER) && !state.is(Blocks.LAVA)) || !level.isEmptyBlock(pos.above())
                || !inReach(miner, pos) || !canEdit(level, owner, heart, center, width, pos)) continue;
            miner.getNavigation().stop();
            miner.interruptMining();
            if (GoblinQuarrySupplies.seal(miner, level, pos.immutable())) spent(level, heart);
            else {
                repair = true;
                delay = 9;
            }
            return true;
        }
        return false;
    }

    /** Roll once per strike so the capacity check and the actual deposit use the same items. */
    private static void applyPickBonuses(final GoblinEntity miner, final ServerLevel level, final BlockState state,
                                         final boolean enhanced, final List<ItemStack> drops) {
        boolean ore = false;
        for (int i = drops.size() - 1; i >= 0; i--) {
            final var drop = drops.get(i);
            if (!HobgoblinProcessing.oreDrop(drop)) continue;
            ore = true;
            // Silk Touch keeps the block. Only one raw unit feeds the bonus, preserving extra Fortune drops.
            if (!enhanced || drop.is(state.getBlock().asItem())) continue;
            final var result = HobgoblinProcessing.smeltMinedOre(level, drop);
            if (result == drop) continue;
            drops.set(i, result);
            if (drop.getCount() > 1) drops.add(drop.copyWithCount(drop.getCount() - 1));
        }
        if (miner.getRandom().nextDouble() < GoblinPickRules.dustChance(enhanced, ore)) {
            drops.add(new ItemStack(ModItems.ALL.get("ingredient_delvealloydust").get()));
        }
    }

    private static boolean fits(final GoblinEntity miner, final List<ItemStack> drops) {
        final var inventory = miner.getInventory();
        final SimpleContainer trial = new SimpleContainer(inventory.getContainerSize());
        for (int i = 0; i < inventory.getContainerSize(); i++) trial.setItem(i, inventory.getItem(i).copy());
        for (final ItemStack stack : drops) {
            if (!trial.addItem(stack.copy()).isEmpty()) return false;
        }
        return true;
    }

    private void skip(final GoblinEntity miner, final boolean revisit) {
        miner.interruptMining();
        retry |= revisit;
        cursor++;
        walking = 0;
    }

    private void spent(final ServerLevel level, final BlockPos heart) {
        BoundStatueData.get(level).spendQuarryMana(heart, 1);
        repair = false;
        needsPick = null;
        delay = 10;
        walking = 0;
    }

    private static boolean canEdit(final ServerLevel level, final Player owner, final BlockPos heart,
                                   final BlockPos center, final int width, final BlockPos pos) {
        return GoblinQuarryPlan.contains(center, width, pos)
            && GoblinQuarryPlan.valid(level, heart, center, width)
            && MagicBlockProtection.mayReplace(level, pos, owner);
    }

    boolean buildStep(final GoblinEntity worker, final ServerLevel level, final Player owner, final BlockPos heart,
                      final BlockPos center, final int width, final BlockPos stair) {
        repair = true;
        if (!canEdit(level, owner, heart, center, width, stair) || !GoblinQuarrySupplies.place(worker, level, stair)) return false;
        spent(level, heart);
        return true;
    }

    private static boolean inReach(final GoblinEntity worker, final BlockPos pos) {
        return pos.distToCenterSqr(worker.position()) <= REACH_SQUARED;
    }

    private void approach(final GoblinEntity miner, final ServerLevel level, final Player owner,
                          final BlockPos heart, final BlockPos center, final int width, final BlockPos target) {
        if (miner.tickCount % GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS != 0) return;
        miner.quarry().walking(miner);
        // Walk to a neighbouring ledge. Pathing onto the requested block would pin it under our feet.
        // Don't redirect a jump across an uneven floor back to the entrance.
        if (!miner.onGround() && !miner.getNavigation().isDone()) return;
        if (miner.getBlockY() < target.getY() && miner.quarry().climb(miner, level)) return;
        if (miner.getBlockY() > target.getY() + 4) {
            miner.quarry().descend(miner, level);
            return;
        }
        final var ledges = new HashSet<BlockPos>();
        for (final BlockPos column : BlockPos.betweenClosed(target.offset(-2, 0, -2), target.offset(2, 0, 2))) {
            if (column.equals(target)) continue;
            final BlockPos next = column.immutable();
            if (!level.isLoaded(next)) continue;
            for (int dy = 3; dy >= 0; dy--) {
                final BlockPos feet = next.above(dy);
                if (!level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                    || !level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()) continue;
                if (target.distToCenterSqr(Vec3.atBottomCenterOf(feet)) <= REACH_SQUARED) ledges.add(feet);
            }
        }
        final var navigation = miner.getNavigation();
        if (ledges.contains(miner.blockPosition()) && miner.onGround()) {
            // Vanilla can finish a path with one foot still over the block being mined.
            final Vec3 middle = Vec3.atBottomCenterOf(miner.blockPosition());
            navigation.stop();
            miner.getMoveControl().setWantedPosition(middle.x, middle.y, middle.z, 0.6);
            return;
        }
        if (walking >= 80 && miner.onGround() && !ledges.isEmpty()
            && miner.blockPosition().distManhattan(target) <= 12) {
            if (stepAround(miner, level, ledges)) return;
            // A path over a missing cave roof can look reachable despite having no safe landing.
            if (miner.getBlockY() == target.getY() + 1 && level.isEmptyBlock(miner.blockPosition().below(2))
                && bridge(miner, level, owner, heart, center, width, target.above(), false)) return;
            if (target.getY() < level.getMinY() + 5
                && raiseTread(miner, level, owner, heart, center, width, target)) return;
        }
        final var path = ledges.isEmpty() ? null : navigation.createPath(ledges, 0);
        if (path != null && path.canReach()) {
            navigation.moveTo(path, 0.85D);
        } else if (miner.getBlockY() > target.getY() + 1) {
            miner.quarry().descend(miner, level);
        } else if (miner.onGround() && bridge(miner, level, owner, heart, center, width, target, false)) {
            return;
        } else if (path != null && miner.blockPosition().distManhattan(target) > 8) navigation.moveTo(path, 0.85D);
    }

    /** A diagonal shortcut can repeatedly send the miner into a two-block wall on jagged bedrock.
     * Follow one cardinal step of a short local path instead. Keep normal movement and jumping. */
    private static boolean stepAround(final GoblinEntity miner, final ServerLevel level, final Set<BlockPos> ledges) {
        final BlockPos start = miner.blockPosition();
        final var queue = new ArrayDeque<BlockPos>();
        final var first = new HashMap<BlockPos, BlockPos>();
        queue.add(start);
        first.put(start, start);
        while (!queue.isEmpty() && first.size() < 128) {
            final BlockPos from = queue.remove();
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                final BlockPos next = from.relative(side);
                if (!level.isLoaded(next) || !level.getWorldBorder().isWithinBounds(next)) continue;
                final BlockPos feet = !level.isEmptyBlock(next) ? next.above()
                    : level.isEmptyBlock(next.below()) ? next.below() : next;
                if (first.containsKey(feet) || !level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above())
                    || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                    || feet.getY() > from.getY() && !level.isEmptyBlock(from.above(2))
                    || feet.getY() < from.getY() && !level.isEmptyBlock(feet.above(2))) continue;
                final BlockPos step = from.equals(start) ? feet : first.get(from);
                if (ledges.contains(feet)) {
                    miner.getNavigation().stop();
                    return miner.navigateToBlock(step, .8D);
                }
                first.put(feet, step);
                queue.add(feet);
            }
        }
        return false;
    }

    /** A ridge of indestructible blocks may have no walkable crossing. Fill the low side of a
     * two-block rise, keeping both the miner's feet and the permanent staircase clear. */
    private boolean raiseTread(final GoblinEntity miner, final ServerLevel level, final Player owner,
                               final BlockPos heart, final BlockPos center, final int width, final BlockPos target) {
        final BlockPos start = miner.blockPosition();
        BlockPos best = null;
        for (final BlockPos spot : BlockPos.betweenClosed(start.offset(-2, -1, -2), start.offset(2, 0, 2))) {
            if (!GoblinQuarryPlan.contains(center, width, spot) || !inReach(miner, spot)
                || spot.getY() < target.getY() || miner.getBoundingBox().intersects(new AABB(spot))
                || !level.isEmptyBlock(spot) || !level.isEmptyBlock(spot.above()) || !level.isEmptyBlock(spot.above(2))
                || !level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP)
                || overStair(center, width, spot)) continue;
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                final BlockPos high = spot.relative(side).above();
                if (level.isLoaded(high) && level.getBlockState(high).is(Blocks.BEDROCK)
                    && high.distSqr(target) < spot.distSqr(target)
                    && (best == null || spot.distSqr(target) < best.distSqr(target))) best = spot.immutable();
            }
        }
        if (best == null || GoblinQuarrySupplies.reserve(miner) == 0
            || !canEdit(level, owner, heart, center, width, best) || !GoblinQuarrySupplies.place(miner, level, best)) return false;
        spent(level, heart);
        miner.navigateToBlock(best.above(), .8D);
        return true;
    }

    private static boolean overStair(final BlockPos center, final int width, final BlockPos floor) {
        // Leave space for the upward jump as well as a standing worker under a cave bridge.
        return floor.equals(GoblinQuarryPlan.step(center, width, floor.getY() - 1).above())
            || floor.equals(GoblinQuarryPlan.step(center, width, floor.getY() - 2).above(2))
            || floor.equals(GoblinQuarryPlan.step(center, width, floor.getY() - 3).above(3));
    }

    /** A cave can leave the last patch of roof isolated. Extend a reachable ledge one block at a time. */
    boolean bridge(final GoblinEntity miner, final ServerLevel level, final Player owner,
                   final BlockPos heart, final BlockPos center, final int width, final BlockPos target,
                   final boolean returning) {
        final BlockPos here = miner.blockPosition();
        // Reuse an existing span before spending another block on the same crossing.
        BlockPos nearest = here.atY(target.getY());
        for (final BlockPos feet : BlockPos.betweenClosed(nearest.offset(-3, 0, -3), nearest.offset(3, 0, 3))) {
            if (feet.distSqr(target) < nearest.distSqr(target) && GoblinQuarryPlan.contains(center, width, feet)
                && level.isEmptyBlock(feet) && level.isEmptyBlock(feet.above())
                && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) {
                nearest = feet.immutable();
            }
        }
        if (!nearest.equals(here.atY(target.getY()))) {
            final var route = miner.getNavigation().createPath(nearest, 0);
            if (route != null && route.canReach() && miner.getNavigation().moveTo(route, 0.8D)) return true;
        }
        BlockPos best = null;
        double distance = Double.MAX_VALUE;
        final BlockPos base = here.atY(target.getY() - 1);
        for (final BlockPos spot : BlockPos.betweenClosed(base.offset(-2, 0, -2), base.offset(2, 0, 2))) {
            final BlockPos floor = spot.immutable();
            if (!returning && base.distManhattan(floor) != 1) continue;
            if (!GoblinQuarryPlan.contains(center, width, floor) || !level.isInWorldBounds(floor)
                || !inReach(miner, floor) || overStair(center, width, floor)
                || !level.isEmptyBlock(floor) || !level.isEmptyBlock(floor.above()) || !level.isEmptyBlock(floor.above(2))
                || returning && !besideFloor(level, floor)) continue;
            if (floor.distSqr(target) < distance) {
                best = floor;
                distance = floor.distSqr(target);
            }
        }
        if (best == null) return false;
        repair = true;
        if (GoblinQuarrySupplies.reserve(miner) == 0 || !canEdit(level, owner, heart, center, width, best)
            || !GoblinQuarrySupplies.place(miner, level, best)) return false;
        spent(level, heart);
        miner.navigateToBlock(best.above(), 0.75D);
        return true;
    }

    private static boolean besideFloor(final ServerLevel level, final BlockPos floor) {
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            final BlockPos next = floor.relative(side);
            if (level.isLoaded(next) && level.getBlockState(next).isFaceSturdy(level, next, Direction.UP)) return true;
        }
        return false;
    }
}
