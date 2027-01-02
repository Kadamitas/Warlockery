package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The merchant inventory is the load. Unloading the chunk or interrupting a trip cannot duplicate it. */
final class GoblinQuarryHauling {
    private static final int REACH_SQUARED = 9;

    private GoblinQuarryHauling() {}

    static void tick(final GoblinEntity hauler, final ServerLevel level, final BlockPos center, final int width) {
        if (hauler.tickCount % GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS != 0) return;
        final BlockPos corner = center.offset(-width / 2, 0, -width / 2);
        if (hasCargo(hauler)) {
            deliver(hauler, level, center, width, corner.north());
            return;
        }

        hauler.setReturningLoad(false);
        // Only the loaded crew of this Crown can surrender items. Never pull from storage.
        final var crew = BoundedEntityQuery.collect(level, GoblinEntity.class,
            new AABB(corner.getX(), level.getMinY(), corner.getZ(),
                corner.getX() + width, center.getY() + 2, corner.getZ() + width),
            other -> other != hauler && other.isAlive() && !other.isBaby() && !other.isTrading()
                && other.getTarget() == null && other.quarry().worksAt(center) && other.quarry().isMiner()
                && other.colony().owner().equals(hauler.colony().owner()),
            GoblinEnclaveRules.MAX_ENTITY_VISITS);
        hauler.goblinCounters().entityVisits += crew.size();
        hauler.quarry().supportingMiner(!crew.isEmpty());
        final boolean supplied = GoblinQuarrySupplies.reserve(hauler) > 0;
        final GoblinEntity miner = crew.stream()
            .filter(other -> hasCargo(other) || supplied && GoblinQuarrySupplies.reserve(other) == 0)
            .min(Comparator.comparingDouble(hauler::distanceToSqr)).orElse(null);
        if (miner == null) {
            if (crew.stream().noneMatch(other -> other.quarry().workY() >= level.getMinY())) {
                returnToRim(hauler, level, center, width);
            } else {
                // Waiting on a block in the current cut can pin the entire layer beneath the hauler.
                final BlockPos floor = hauler.blockPosition().below();
                if (GoblinQuarryPlan.contains(center, width, floor)
                    && crew.stream().anyMatch(other -> other.quarry().workY() == floor.getY())) {
                    final BlockPos stair = GoblinQuarryPlan.step(center, width, floor.getY());
                    if (!level.getBlockState(stair).isFaceSturdy(level, stair, Direction.UP)) return;
                    final Vec3 middle = Vec3.atBottomCenterOf(stair.above());
                    if (floor.distManhattan(stair) <= 1 && hauler.onGround()) {
                        // Navigation can finish with a foot on the last block the miners still need.
                        hauler.getNavigation().stop();
                        if (hauler.position().distanceToSqr(middle) > .01D) {
                            hauler.getMoveControl().setWantedPosition(middle.x, middle.y, middle.z, .6D);
                        }
                    } else hauler.navigateToBlock(stair.above(), .8D);
                }
            }
            return;
        }
        if (hauler.distanceToSqr(miner) > REACH_SQUARED || !hauler.getSensing().hasLineOfSight(miner)) {
            approach(hauler, level, center, width, miner.blockPosition());
            return;
        }
        hauler.getNavigation().stop();
        transfer(miner, hauler.getInventory());
        if (GoblinQuarrySupplies.reserve(miner) == 0) GoblinQuarrySupplies.supply(hauler, miner);
    }

    /** A lone miner can take its own load back to the rim. With no outlet the cargo stays on the miner. */
    static boolean unload(final GoblinEntity miner, final ServerLevel level, final BlockPos center,
                          final int width, final boolean returning) {
        if (!hasCargo(miner)) {
            miner.setReturningLoad(false);
            return false;
        }
        // Give haulers time to collect. Leave room for multi-stack drops and flush small loads periodically.
        if (!returning) {
            int empty = 0;
            for (int i = 0; i < miner.getInventory().getContainerSize(); i++) {
                if (miner.getInventory().getItem(i).isEmpty() && ++empty > 1) return false;
            }
        }
        final BlockPos outlet = center.offset(-width / 2, 0, -width / 2 - 1);
        deliver(miner, level, center, width, outlet);
        return hasCargo(miner);
    }

    private static Optional<GoblinInventory> output(final GoblinEntity worker, final ServerLevel level, final BlockPos pos) {
        if (!MagicBlockProtection.accessible(level, pos, worker) || worker.colony().assigned()
            && worker.colony().owner().map(level::getPlayerByUUID)
                .filter(player -> MagicBlockProtection.accessible(level, pos, player)).isEmpty()) return Optional.empty();
        return GoblinInventory.at(level, pos, Direction.UP);
    }

    static String issue(final GoblinEntity worker, final ServerLevel level, final BlockPos center, final int width) {
        final BlockPos outlet = center.offset(-width / 2, 0, -width / 2 - 1);
        final var storage = output(worker, level, outlet);
        if (storage.isEmpty()) return "outlet";
        final var inventory = worker.getInventory();
        boolean loaded = false;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final int count = GoblinQuarrySupplies.transferable(worker, slot);
            if (count == 0) continue;
            loaded = true;
            if (storage.get().insert(inventory.getItem(slot).copyWithCount(count), true) > 0) return "ok";
        }
        return !loaded && storage.get().hasRoom() ? "ok" : "quarry_full";
    }

    static boolean hasCargo(final GoblinEntity carrier) {
        for (int i = 0; i < carrier.getInventory().getContainerSize(); i++) {
            if (GoblinQuarrySupplies.transferable(carrier, i) > 0) return true;
        }
        return false;
    }

    private static void deliver(final GoblinEntity hauler, final ServerLevel level,
                                final BlockPos center, final int width, final BlockPos outlet) {
        final var owner = hauler.colony().owner().map(level::getPlayerByUUID);
        final var storage = output(hauler, level, outlet);
        if (storage.isEmpty()) {
            hauler.setReturningLoad(false);
            return;
        }
        if (outlet.distToCenterSqr(hauler.position()) > REACH_SQUARED
            || !level.hasChunksAt(hauler.blockPosition(), outlet)
            || !level.clip(new ClipContext(hauler.getEyePosition(), Vec3.atCenterOf(outlet),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, hauler)).getBlockPos().equals(outlet)) {
            // The northwest corner itself is a fence, so approach from the side at the stair head.
            final boolean moving = approach(hauler, level, center, width, outlet.east());
            if (moving && !hauler.returningLoad()) {
                owner.ifPresent(player -> player.sendOverlayMessage(Component.translatable("message.warlockery.colony.bringing")));
            }
            hauler.setReturningLoad(moving);
            return;
        }
        hauler.setReturningLoad(false);
        hauler.getNavigation().stop();
        final var inventory = hauler.getInventory();
        ItemStack first = ItemStack.EMPTY;
        int matching = 0;
        int other = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final int count = GoblinQuarrySupplies.transferable(hauler, slot);
            if (count == 0) continue;
            final ItemStack offered = inventory.getItem(slot).copyWithCount(count);
            final int accepted = storage.get().insert(offered, false);
            if (accepted > 0) {
                if (first.isEmpty()) first = offered;
                if (ItemStack.isSameItemSameComponents(first, offered)) matching += accepted;
                else other += accepted;
                inventory.removeItem(slot, accepted);
                hauler.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            }
        }
        // Report one receipt for the whole transfer. Rejected items stay in the worker's inventory.
        if (matching > 0 && owner.isPresent()) {
            final var receipt = Component.translatable("message.warlockery.colony.delivered", matching, first.getHoverName());
            if (other > 0) receipt.append(Component.translatable("message.warlockery.colony.more", other));
            owner.get().sendOverlayMessage(receipt);
        }
    }

    /** Credit only what the target actually accepted. A full chest leaves the load on the carrier. */
    private static void transfer(final GoblinEntity carrier, final Container target) {
        final var inventory = carrier.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final int offered = GoblinQuarrySupplies.transferable(carrier, slot);
            if (offered == 0) continue;
            final ItemStack stack = inventory.getItem(slot);
            final ItemStack excess = HopperBlockEntity.addItem(inventory, target, stack.copyWithCount(offered), null);
            if (excess.getCount() < offered) {
                inventory.removeItem(slot, offered - excess.getCount());
                carrier.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            }
        }
    }

    static void returnToRim(final GoblinEntity worker, final ServerLevel level, final BlockPos center, final int width) {
        if (worker.tickCount % GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS != 0) return;
        if (worker.getBlockY() >= center.getY() && !GoblinQuarryPlan.contains(center, width,
            worker.blockPosition().atY(center.getY() - 1))) return;
        approach(worker, level, center, width, center.offset(1 - width / 2, 0, -width / 2 - 1));
    }

    /** Use short waypoints on the permanent staircase even when the pit exceeds follow range. */
    private static boolean approach(final GoblinEntity hauler, final ServerLevel level,
                                 final BlockPos center, final int width, final BlockPos goal) {
        hauler.quarry().walking(hauler);
        final int y = hauler.blockPosition().getY();
        final int dy = goal.getY() - y;
        final BlockPos next = Math.abs(dy) < 2 ? goal
            : GoblinQuarryPlan.step(center, width, y + Math.clamp(dy, -5, 5) - 1).above();
        if (!level.getWorldBorder().isWithinBounds(next) || !level.hasChunksAt(hauler.blockPosition(), next)) return false;
        hauler.goblinCounters().navigationRequests++;
        if (dy > 0 && hauler.quarry().climb(hauler, level)) return true;
        if (dy != 0 && hauler.quarry().reconnect(hauler, level)) return true;
        return hauler.navigateToBlock(next, 0.80D);
    }
}
