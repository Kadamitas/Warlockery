package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.entity.CookingFuels;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A processor hauls one load at a time. Vanilla owns the furnace, its fuel and its cooking timer. */
final class HobgoblinProcessing {
    private static final int RANGE = 5;
    private static final String MACHINE = "WarlockeryProcessingFurnace";
    private static final String MACHINE_TYPE = "WarlockeryProcessingType";
    private static final String EXPIRES = "WarlockeryProcessingWaitUntil";
    private static final String CARRYING = "WarlockeryProcessingDelivery";
    private static final TagKey<Item> RAW = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "raw_materials"));
    private static final TagKey<Item> ORES = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "ores"));
    private enum Delivery { ORE, FUEL, PRODUCT }
    private enum Supply { ORE, FUEL, ORE_IGNORE_OUTPUT }
    private static final String COOKING = "WarlockeryProcessingBatch";

    private record Metal(Item raw, Item ore, Item deepOre, Item ingot, int oreYield) {}

    private static final List<Metal> METALS = List.of(
        new Metal(Items.RAW_IRON, Items.IRON_ORE, Items.DEEPSLATE_IRON_ORE, Items.IRON_INGOT, 2),
        new Metal(Items.RAW_GOLD, Items.GOLD_ORE, Items.DEEPSLATE_GOLD_ORE, Items.GOLD_INGOT, 2),
        new Metal(Items.RAW_COPPER, Items.COPPER_ORE, Items.DEEPSLATE_COPPER_ORE, Items.COPPER_INGOT, 5),
        customMetal("silver", "silver_ingot"),
        customMetal("delvealloy", "ingredient_delvealloyingot")
    );

    private static Metal customMetal(final String metal, final String ingot) {
        return new Metal(ModItems.ALL.get("raw_" + metal).get(), ModBlocks.ALL.get(metal + "_ore").get().asItem(),
            ModBlocks.ALL.get("deepslate_" + metal + "_ore").get().asItem(), ModItems.ALL.get(ingot).get(), 2);
    }

    private record Batch(ItemStack feed, ItemStack expected, int bonus) {
        ItemStack result() { return expected.copyWithCount(expected.getCount() + bonus); }
    }

    private record Pickup(BlockPos pos, GoblinInventory source, int slot, int count) {}

    private record Station(BlockPos pos, String type, @Nullable AbstractFurnaceBlockEntity furnace,
                           boolean vanilla, boolean marked,
                           GoblinInventory intake, GoblinInventory outlet, GoblinInventory output) {
        boolean hot() {
            return furnace == null || furnace.getBlockState().getOptionalValue(AbstractFurnaceBlock.LIT).orElse(false)
                || CookingFuels.isFuel(furnace.getItem(1));
        }

        boolean hasRoom(final Batch batch) {
            final ItemStack result = batch.result();
            if (!result.isEmpty()) return output.insert(result, true) == result.getCount();
            // A marked machine may have its own recipe type and no vanilla result to simulate.
            for (int i = 0; i < output.slots(); i++) if (output.peek(i).isEmpty()) return true;
            return false;
        }

        boolean holds(final ItemStack feed) {
            for (int i = 0; i < intake.slots(); i++) {
                if (ItemStack.isSameItemSameComponents(intake.peek(i), feed)) return true;
            }
            return false;
        }

        boolean empty() {
            if (furnace != null) return furnace.getItem(0).isEmpty() && furnace.getItem(2).isEmpty();
            for (int i = 0; i < outlet.slots(); i++) {
                if (!outlet.extract(i, 1, true).isEmpty()) return false;
            }
            return true;
        }
    }

    private HobgoblinProcessing() {}

    static void release(final AbstractGoblinMerchantEntity worker) {
        final var data = WarlockeryEntityData.get(worker);
        if (data.contains(CARRYING) && !worker.getOffhandItem().isEmpty() && worker.level() instanceof ServerLevel level) {
            final ItemStack cargo = worker.getOffhandItem();
            worker.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            worker.spawnAtLocation(level, cargo);
        }
        data.remove(CARRYING);
        data.remove(COOKING);
        data.remove(EXPIRES);
        data.remove(MACHINE);
        data.remove(MACHINE_TYPE);
    }

    static void tick(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final BlockPos heart) {
        if (worker.tickCount % GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS != 0
            || !worker.isAlive() || worker.isBaby() || worker.isTrading() || worker.getTarget() != null
            || worker.isOnFire() || worker.isInLava() || !level.getGameRules().get(GameRules.MOB_GRIEFING)) return;
        final BoundStatueData power = BoundStatueData.get(level);
        final var data = WarlockeryEntityData.get(worker);
        if (!power.isQuarryEnabled(heart)
            || !data.contains(COOKING) && !data.contains(CARRYING) && power.quarryMana(heart) < 1) return;
        final Station station = station(worker, level, heart, true);
        if (station == null) return;
        if (data.contains(CARRYING)) {
            deliver(worker, level, station, power, heart);
            return;
        }
        if (!worker.getOffhandItem().isEmpty()) return;
        if (data.contains(COOKING)) {
            finish(worker, level, station, cooking(worker, level, station));
            return;
        }
        if (!station.empty()) return;
        final Pickup ore = findSupply(worker, level, station, Supply.ORE);
        if (ore == null) return;
        if (station.hot()) fetch(worker, level, ore, Delivery.ORE);
        else fetch(worker, level, findSupply(worker, level, station, Supply.FUEL), Delivery.FUEL);
    }

    /** Inspection does not claim machines, move cargo, start navigation or spend worship. */
    static String issue(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final BlockPos heart) {
        final Station station = station(worker, level, heart, false);
        if (station == null) return "station";
        final var data = WarlockeryEntityData.get(worker);
        final ItemStack cargo = worker.getOffhandItem();
        final String kind = cargo.isEmpty() ? "" : data.getStringOr(CARRYING, "");
        if (kind.equals(Delivery.PRODUCT.name())) {
            return station.output().insert(cargo, true) == cargo.getCount() ? "ok" : "full";
        }
        if (data.contains(COOKING)) {
            final Batch active = cooking(worker, level, station);
            if (active == null) return "ore";
            if (station.furnace() == null || station.furnace().getItem(0).isEmpty()) {
                // Powered machines can make a different item or quantity from the vanilla recipe.
                boolean found = false;
                for (int slot = 0; slot < station.outlet().slots(); slot++) {
                    final ItemStack ready = station.outlet().extract(slot, 64, true);
                    if (ready.isEmpty() || ItemStack.isSameItemSameComponents(ready, active.feed())) continue;
                    found = true;
                    final ItemStack result = station.vanilla() ? active.result() : ready;
                    if (station.output().insert(result, true) != result.getCount()) return "full";
                }
                return !found && station.holds(active.feed()) && !station.hasRoom(active) ? "full" : "ok";
            }
            if (!station.hasRoom(active)) return "full";
        } else if (kind.equals(Delivery.FUEL.name())) {
            return "ok";
        } else if (kind.equals(Delivery.ORE.name())) {
            final Batch carried = batch(level, station, cargo);
            if (carried == null) return "ore";
            if (!station.hasRoom(carried)) return "full";
        } else if (findSupply(worker, level, station, Supply.ORE) == null) {
            return findSupply(worker, level, station, Supply.ORE_IGNORE_OUTPUT) == null ? "ore" : "full";
        }
        return station.hot() || kind.equals(Delivery.FUEL.name())
            || findSupply(worker, level, station, Supply.FUEL) != null ? "ok" : "fuel";
    }

    private static @Nullable Batch cooking(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final Station station) {
        final ItemStack order = WarlockeryEntityData.get(worker).read(COOKING, ItemStack.CODEC,
            level.registryAccess().createSerializationContext(NbtOps.INSTANCE)).orElse(ItemStack.EMPTY);
        return batch(level, station, order);
    }

    static boolean oreDrop(final ItemStack stack) {
        return stack.is(RAW) || stack.is(ORES) || METALS.stream().anyMatch(metal ->
            stack.is(metal.raw()) || stack.is(metal.ore()) || stack.is(metal.deepOre()));
    }

    static ItemStack smeltMinedOre(final ServerLevel level, final ItemStack stack) {
        final var input = new SingleRecipeInput(stack.copyWithCount(1));
        final var cooked = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level)
            .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
        if (cooked.isEmpty() || level.getRandom().nextDouble() >= 0.5) return stack;
        final int copies = level.getRandom().nextDouble() < 0.25 ? 3 : 2;
        return cooked.copyWithCount(cooked.getCount() * copies);
    }

    /** Modded machines receive the offered item unmodified and own their complete yield. */
    private static @Nullable Batch batch(final ServerLevel level, final Station station, final ItemStack stack) {
        if (stack.isEmpty()) return null;
        ItemStack feed = stack.copyWithCount(1);
        Metal metal = null;
        int bonus = 0;
        for (final Metal candidate : METALS) {
            if (stack.is(candidate.raw())) {
                metal = candidate;
                if (station.vanilla() && stack.getCount() >= 2) {
                    feed = stack.copyWithCount(2);
                    bonus = 1;
                }
                break;
            }
            if (stack.is(candidate.ore()) || stack.is(candidate.deepOre())) {
                metal = candidate;
                if (station.vanilla()) {
                    feed = new ItemStack(candidate.raw());
                    bonus = candidate.oreYield() - 1;
                }
                break;
            }
        }
        if (metal == null && !stack.is(RAW) && !stack.is(ORES)) return null;
        final SingleRecipeInput input = new SingleRecipeInput(feed.copyWithCount(1));
        final ItemStack cooked = station.furnace() instanceof BlastFurnaceBlockEntity
            ? level.recipeAccess().getRecipeFor(RecipeType.BLASTING, input, level)
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY)
            : level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level)
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
        if (cooked.isEmpty()) {
            return !station.vanilla() && station.marked() ? new Batch(feed, ItemStack.EMPTY, 0) : null;
        }
        if (metal == null || !ItemStack.matches(cooked, new ItemStack(metal.ingot()))) bonus = 0;
        return new Batch(feed, cooked.copyWithCount(cooked.getCount() * feed.getCount()), bonus);
    }

    /** Choose the post at collar fitting, before a machine has fuel or any output storage. */
    static Optional<BlockPos> nearbyFurnace(final GoblinEntity goblin, final ServerLevel level, final BlockPos heart) {
        for (final BlockPos pos : BlockPos.withinManhattan(goblin.blockPosition(), 4)) {
            if (pos.distSqr(heart) > RANGE * RANGE || !pos.closerToCenterThan(goblin.position(), 2.01)
                || !level.isLoaded(pos) || !level.getBlockState(pos).hasBlockEntity()) continue;
            final var state = level.getBlockState(pos);
            if (state.is(Blocks.SMOKER)) continue;
            if (state.is(Blocks.FURNACE) || state.is(Blocks.BLAST_FURNACE)
                || state.is(WarlockeryTags.Blocks.FURNACE_WORKSTATIONS) || marked(level, pos)) {
                return Optional.of(pos.immutable());
            }
        }
        return Optional.empty();
    }

    private static boolean marked(final ServerLevel level, final BlockPos pos) {
        return BoundedEntityQuery.any(level, ItemFrame.class, new AABB(pos).inflate(1),
            frame -> frame.getItem().is(Items.FURNACE) && attached(frame).equals(pos));
    }

    static void assign(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final BlockPos pos) {
        final var data = WarlockeryEntityData.get(worker);
        data.putLong(MACHINE, pos.asLong());
        data.putString(MACHINE_TYPE, BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString());
    }

    private static @Nullable Station station(final AbstractGoblinMerchantEntity worker, final ServerLevel level,
                                             final BlockPos heart, final boolean claim) {
        final var data = WarlockeryEntityData.get(worker);
        if (data.contains(MACHINE)) {
            final BlockPos pos = BlockPos.of(data.getLongOr(MACHINE, 0L));
            if (pos.distSqr(heart) <= RANGE * RANGE) {
                if (!level.isLoaded(pos)) return null;
                final Station current = at(worker, level, pos);
                if (current != null && current.type().equals(data.getStringOr(MACHINE_TYPE, ""))) return current;
            }
            // A removed or changed machine cannot finish an old order or claim its bonus.
            if (claim) release(worker);
            else if (data.contains(COOKING) || data.contains(CARRYING)) return null;
        }
        for (final BlockPos pos : BlockPos.withinManhattan(heart, 2 * RANGE)) {
            if (pos.distSqr(heart) > RANGE * RANGE || !level.isLoaded(pos) || !level.getBlockState(pos).hasBlockEntity()) continue;
            final Station found = at(worker, level, pos);
            if (found != null && found.empty()) {
                if (claim) {
                    data.putLong(MACHINE, pos.asLong());
                    data.putString(MACHINE_TYPE, found.type());
                }
                return found;
            }
        }
        return null;
    }

    private static boolean accessible(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final BlockPos pos) {
        final var owner = worker.colony().owner().map(level::getPlayerByUUID);
        return owner.isPresent() && MagicBlockProtection.accessible(level, pos, owner.get());
    }

    private static @Nullable Station at(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final BlockPos pos) {
        if (!accessible(worker, level, pos) || !accessible(worker, level, pos.below())) return null;
        final var entity = level.getBlockEntity(pos);
        if (entity == null || entity instanceof SmokerBlockEntity) return null;
        final var state = level.getBlockState(pos);
        final var furnace = entity instanceof AbstractFurnaceBlockEntity machine ? machine : null;
        final boolean vanilla = state.is(Blocks.FURNACE) || state.is(Blocks.BLAST_FURNACE);
        final boolean marked = !vanilla && marked(level, pos);
        if (furnace == null && !state.is(WarlockeryTags.Blocks.FURNACE_WORKSTATIONS) && !marked) return null;
        final var intake = GoblinInventory.at(level, pos, Direction.UP);
        final var outlet = GoblinInventory.at(level, pos, Direction.DOWN);
        final var output = GoblinInventory.at(level, pos.below(), Direction.UP);
        if (intake.isEmpty() || outlet.isEmpty() || output.isEmpty()) return null;
        return new Station(pos.immutable(), BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(),
            furnace, vanilla, marked, intake.get(), outlet.get(), output.get());
    }

    private static BlockPos attached(final ItemFrame frame) {
        return frame.getPos().relative(frame.getDirection().getOpposite());
    }

    /** Directly stacked supplies are dedicated. Elsewhere the frame opts in just the displayed item. */
    private static @Nullable Pickup findSupply(final AbstractGoblinMerchantEntity worker, final ServerLevel level,
                                              final Station station, final Supply supply) {
        if (supply == Supply.FUEL && (station.furnace() == null || !station.furnace().getItem(1).isEmpty())) return null;
        final Pickup stacked = source(worker, level, station, station.pos().above(), ItemStack.EMPTY, supply);
        if (stacked != null) return stacked;
        for (final ItemFrame frame : BoundedEntityQuery.collect(level, ItemFrame.class,
            new AABB(station.pos()).inflate(RANGE + 1), f -> !f.getItem().isEmpty(), GoblinEnclaveRules.MAX_ENTITY_VISITS)) {
            final BlockPos pos = attached(frame);
            if (pos.equals(station.pos()) || pos.equals(station.pos().below()) || pos.distSqr(station.pos()) > RANGE * RANGE) continue;
            final Pickup offered = source(worker, level, station, pos, frame.getItem(), supply);
            if (offered != null) return offered;
        }
        return null;
    }

    private static @Nullable Pickup source(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final Station station,
                                          final BlockPos pos, final ItemStack sample, final Supply supply) {
        if (!accessible(worker, level, pos)) return null;
        final var box = GoblinInventory.at(level, pos, Direction.DOWN).orElse(null);
        if (box == null) return null;
        for (int i = 0; i < box.slots(); i++) {
            final ItemStack stack = box.extract(i, 2, true);
            if (stack.isEmpty() || !sample.isEmpty() && !ItemStack.isSameItemSameComponents(sample, stack)) continue;
            if (supply == Supply.FUEL) {
                if ((stack.is(Items.COAL) || stack.is(Items.CHARCOAL))
                    && GoblinInventory.at(level, station.pos(), Direction.NORTH)
                        .filter(side -> side.insert(stack.copyWithCount(1), true) == 1).isPresent()) {
                    return new Pickup(pos, box, i, 1);
                }
                continue;
            }
            final Batch batch = batch(level, station, stack);
            if (batch != null && (supply == Supply.ORE_IGNORE_OUTPUT || station.hasRoom(batch))
                && station.intake().insert(batch.feed(), true) == batch.feed().getCount()) {
                return new Pickup(pos, box, i, batch.feed().getCount());
            }
        }
        return null;
    }

    private static void fetch(final AbstractGoblinMerchantEntity worker, final ServerLevel level,
                              final @Nullable Pickup pickup, final Delivery kind) {
        if (pickup == null || !worker.getOffhandItem().isEmpty() || !reach(worker, level, pickup.pos())) return;
        final ItemStack cargo = pickup.source().extract(pickup.slot(), pickup.count(), false);
        carry(worker, cargo, kind);
    }

    private static void carry(final AbstractGoblinMerchantEntity worker, final ItemStack cargo, final Delivery kind) {
        if (cargo.isEmpty()) return;
        worker.setItemSlot(EquipmentSlot.OFFHAND, cargo);
        worker.setGuaranteedDrop(EquipmentSlot.OFFHAND);
        WarlockeryEntityData.get(worker).putString(CARRYING, kind.name());
        worker.swing(InteractionHand.OFF_HAND, SwingAnimation.DEFAULT);
    }

    private static void deliver(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final Station station,
                                final BoundStatueData power, final BlockPos heart) {
        final var data = WarlockeryEntityData.get(worker);
        final ItemStack cargo = worker.getOffhandItem();
        if (cargo.isEmpty()) {
            data.remove(CARRYING);
            return;
        }
        if (!reach(worker, level, station.pos())) return;
        final String kind = data.getStringOr(CARRYING, "");
        if (kind.equals(Delivery.PRODUCT.name())) {
            cargo.shrink(station.output().insert(cargo, false));
        } else if (kind.equals(Delivery.FUEL.name())) {
            if (!cargo.is(Items.COAL) && !cargo.is(Items.CHARCOAL)) return;
            GoblinInventory.at(level, station.pos(), Direction.NORTH).ifPresent(side -> cargo.shrink(side.insert(cargo, false)));
        } else if (kind.equals(Delivery.ORE.name())) {
            final Batch batch = batch(level, station, cargo);
            if (batch == null || !station.empty() || !station.hasRoom(batch)
                || station.intake().insert(batch.feed(), true) != batch.feed().getCount()
                || !power.spendQuarryMana(heart, 0)) return;
            // Only real material enters the furnace. A hopper cannot extract and reprocess the bonus.
            final int loaded = station.intake().insert(batch.feed(), false);
            if (loaded < 1) return;
            power.spendQuarryMana(heart, 1);
            data.putLong(EXPIRES, level.getGameTime() + 600);
            data.store(COOKING, ItemStack.CODEC, level.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                cargo.copyWithCount(loaded));
            cargo.shrink(loaded);
        }
        if (cargo.isEmpty()) {
            data.remove(CARRYING);
            worker.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
        worker.swing(InteractionHand.OFF_HAND, SwingAnimation.DEFAULT);
    }

    private static void finish(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final Station station,
                               final @Nullable Batch batch) {
        final var furnace = station.furnace();
        final var data = WarlockeryEntityData.get(worker);
        if (batch == null || furnace != null && station.empty()) {
            data.remove(COOKING);
            return;
        }
        if (furnace != null && !furnace.getItem(0).isEmpty()) {
            if (!station.hot()) fetch(worker, level, findSupply(worker, level, station, Supply.FUEL), Delivery.FUEL);
            return;
        }
        for (int slot = 0; slot < station.outlet().slots(); slot++) {
            final ItemStack ready = station.outlet().extract(slot, 64, true);
            if (ready.isEmpty() || ItemStack.isSameItemSameComponents(ready, batch.feed())) continue;
            if (station.vanilla() && !ItemStack.matches(batch.expected(), ready)) {
                // A player or hopper intervened. Leave the remaining items in the machine.
                data.remove(COOKING);
                return;
            }
            // If a hopper empties a blocked output before our next visit, the order is complete.
            data.remove(EXPIRES);
            final ItemStack result = station.vanilla() ? batch.result() : ready;
            if (station.output().insert(result, true) != result.getCount() || !reach(worker, level, station.pos())) return;
            final ItemStack taken = station.outlet().extract(slot, ready.getCount(), false);
            if (taken.isEmpty()) return;
            if (station.vanilla() && ItemStack.matches(batch.expected(), taken)) taken.grow(batch.bonus());
            if (station.empty()) data.remove(COOKING);
            taken.shrink(station.output().insert(taken, false));
            // Even a handler that accepted less than simulated leaves a physical remainder.
            if (!taken.isEmpty()) carry(worker, taken, Delivery.PRODUCT);
            worker.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            return;
        }
        // Some powered machines hide their input immediately. Give them time to expose a result,
        // but do not wait forever if an external pipe collected everything between visits.
        if (station.holds(batch.feed())) data.putLong(EXPIRES, level.getGameTime() + 600);
        else if (level.getGameTime() >= data.getLongOr(EXPIRES, 0L)) data.remove(COOKING);
    }

    private static boolean visible(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final Vec3 eyes, final BlockPos pos) {
        return level.clip(new ClipContext(eyes, Vec3.atCenterOf(pos), ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, worker)).getBlockPos().equals(pos);
    }

    static boolean reach(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final BlockPos pos) {
        if (!level.hasChunksAt(worker.blockPosition(), pos)) return false;
        final Vec3 center = Vec3.atCenterOf(pos);
        if (worker.position().distanceToSqr(center) > 4.0D || !visible(worker, level, worker.getEyePosition(), pos)) {
            // Target the floor beside the inventory. Standing on the fuel barrel hides the furnace below it.
            final var sides = new LinkedHashSet<BlockPos>();
            Vec3 lastStep = null;
            double nearest = 2.25D;
            for (final BlockPos spot : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (spot.getX() == pos.getX() && spot.getZ() == pos.getZ()) continue;
                if (!level.isLoaded(spot) || !level.getWorldBorder().isWithinBounds(spot)
                    || !level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP)
                    || !level.isEmptyBlock(spot) || !level.isEmptyBlock(spot.above())) continue;
                final Vec3 feet = Vec3.atBottomCenterOf(spot);
                if (feet.distanceToSqr(center) > 4.0D || !visible(worker, level, feet.add(0, worker.getEyeHeight(), 0), pos)) continue;
                // Navigation can finish a node short, leaving the chest between the smith and furnace.
                // Walk the last clear step. Only the real eye position can authorize a transfer.
                final double distance = worker.position().distanceToSqr(feet);
                if (worker.onGround() && distance <= nearest && Math.abs(worker.getY() - feet.y) < 0.25D
                    && level.noCollision(worker, worker.getBoundingBox().expandTowards(feet.subtract(worker.position())))) {
                    nearest = distance;
                    lastStep = feet;
                }
                sides.add(spot.immutable());
            }
            if (lastStep != null) {
                worker.getNavigation().stop();
                worker.getMoveControl().setWantedPosition(lastStep.x, lastStep.y, lastStep.z, .6D);
            } else if (!sides.isEmpty()) {
                final var path = worker.getNavigation().createPath(sides, 0);
                if (path != null) worker.getNavigation().moveTo(path, .9D);
            }
            return false;
        }
        worker.getNavigation().stop();
        worker.getLookControl().setLookAt(center.x, center.y, center.z);
        return true;
    }
}
