package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkGesture;
import com.kadamitas.warlockery.entity.goblin.HobgoblinJourneyRules.CampPhase;
import com.kadamitas.warlockery.entity.goblin.HobgoblinJourneyRules.Period;
import com.kadamitas.warlockery.world.HobgoblinJourneyData;
import com.kadamitas.warlockery.world.HobgoblinJourneyData.CampEdit;
import com.kadamitas.warlockery.world.HobgoblinJourneyData.CampRecord;
import com.kadamitas.warlockery.world.HobgoblinJourneyData.CampStock;
import com.kadamitas.warlockery.world.VillageAssaultRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class HobgoblinCamp {
    private static final int EARTH = HobgoblinJourneyRules.CAMP_DIRT_COST;
    private static final int LOGS = HobgoblinJourneyRules.CAMP_LOG_COST;
    private static final int BOARDS = HobgoblinJourneyRules.CAMP_PLANK_COST;
    private static final int RADIUS = HobgoblinJourneyRules.CAMP_FOOTPRINT_HORIZONTAL;
    private static final List<BlockPos> PLAN = shelter();

    private HobgoblinCamp() {
    }

    /** Rear windbreak, two side benches, two doorposts, then a continuous roof from the back out. */
    private static List<BlockPos> shelter() {
        final List<BlockPos> plan = new ArrayList<>();
        for (int y = 0; y < 2; y++) {
            for (int x = -2; x <= 2; x++) {
                plan.add(new BlockPos(y == 0 ? x : -x, y, -2));
            }
        }
        for (int x : new int[] {-2, 2}) {
            plan.add(new BlockPos(x, 0, -1));
            plan.add(new BlockPos(x, 0, 0));
        }
        for (int x : new int[] {1, -1}) {
            plan.add(new BlockPos(x, 0, 1));
            plan.add(new BlockPos(x, 1, 1));
        }
        for (int z = -2; z <= 1; z++) {
            for (int x = -1; x <= 1; x++) {
                plan.add(new BlockPos(z % 2 == 0 ? x : -x, 2, z));
            }
        }
        return List.copyOf(plan);
    }

    static void provision(final HobgoblinEntity traveler) {
        final int dirt = EARTH - traveler.countInventory(stack -> stack.is(Items.DIRT));
        if (dirt > 0) {
            traveler.getInventory().addItem(new ItemStack(Items.DIRT, dirt));
        }
        if (traveler.level() instanceof ServerLevel level && timber(traveler, level).isEmpty()) {
            final int logs = LOGS - traveler.countInventory(stack -> stack.is(Items.OAK_LOG));
            if (logs > 0) {
                traveler.getInventory().addItem(new ItemStack(Items.OAK_LOG, logs));
            }
        }
    }

    private record Timber(Item source, int cost, Block boards) {
    }

    /** Reuse recovered boards, or mill a matched stack of logs through the server's plank recipe. */
    private static Optional<Timber> timber(final HobgoblinEntity traveler, final ServerLevel level) {
        for (final ItemStack stack : traveler.inventoryStacks().toList()) {
            if (stack.is(ItemTags.PLANKS) && stack.getItem() instanceof BlockItem item
                && traveler.countInventory(other -> other.is(item)) >= BOARDS) {
                return Optional.of(new Timber(item, BOARDS, item.getBlock()));
            }
            if (stack.is(ItemTags.LOGS) && traveler.countInventory(other -> other.is(stack.getItem())) >= LOGS) {
                final Optional<ItemStack> result = GoblinConstruction.plankRecipe(level, stack);
                if (result.isPresent() && result.get().getCount() * LOGS == BOARDS
                    && result.get().getItem() instanceof BlockItem item) {
                    return Optional.of(new Timber(stack.getItem(), LOGS, item.getBlock()));
                }
            }
        }
        return Optional.empty();
    }

    static boolean hasMaterials(final HobgoblinEntity traveler, final ServerLevel level) {
        return traveler.countInventory(stack -> stack.is(Items.DIRT)) >= EARTH && timber(traveler, level).isPresent();
    }

    /** Each resident follows the caravan's actual camp, including after reload or a change of builder. */
    static void reconcile(final HobgoblinEntity traveler, final ServerLevel level) {
        final HobgoblinJourneyState state = traveler.journeyState();
        final HobgoblinJourneyData data = HobgoblinJourneyData.get(level);
        final Optional<Long> key = state.caravan().key().map(data::caravan)
            .filter(group -> group.hasMember(traveler.getUUID())).flatMap(HobgoblinJourneyData.CaravanRecord::campKey);
        final Optional<CampRecord> active = key.map(data::camp).filter(CampRecord::present);
        if (active.isEmpty()) {
            traveler.journeyTransient().eventResident = false;
            if (state.camp().key().isPresent()) {
                traveler.setJourneyState(state.withCamp(HobgoblinJourneyState.Camp.none()));
            }
            return;
        }
        final CampRecord record = active.get();
        final long camp = record.key();
        final boolean event = BoundedEntityQuery.any(level, LivingEntity.class,
            new AABB(record.anchor().orElseThrow()).inflate(32.0D, 16.0D, 32.0D), VillageAssaultRuntime::isAssaultRaider);
        if (event) {
            data.holdCampForEvent(camp);
        }
        traveler.journeyTransient().eventResident = event || record.eventHeld();
        final boolean dawn = record.phase() == CampPhase.ACTIVE
            && HobgoblinJourneyRules.period(level.getOverworldClockTime(), 0) == Period.DAWN;
        final boolean expired = HobgoblinJourneyRules.campExpired(dawn ? 0 : record.expiryRemainingTicks(),
            data.population(record.caravanKey()) > 0, event, record.eventHoldRemainingTicks());
        final CampPhase next = HobgoblinJourneyRules.nextCampPhase(
            record.phase(), !expired, record.journal().size() == PLAN.size() || record.stock().isEmpty(),
            traveler.journeyTransient().eventResident, expired, record.journal().isEmpty()
        );
        if (next == CampPhase.RELEASE || record.phase() == CampPhase.RELEASE) {
            // A single server tick closes the shared record before refunding, so no second resident
            // can reclaim the same stock. Empty journals are also safe for legacy data-only camps.
            if (record.journal().isEmpty() && !traveler.isBaby()
                && record.anchor().orElseThrow().distToCenterSqr(traveler.position()) <= 9.0D) {
                data.closeCamp(camp);
                record.stock().ifPresent(stock -> refund(traveler, level, stock));
                traveler.setJourneyState(state.withCamp(HobgoblinJourneyState.Camp.none()));
            }
            return;
        }
        if (next != record.phase()) {
            data.setCampPhase(camp, next);
        }
        traveler.setJourneyState(state.withCamp(HobgoblinJourneyState.Camp.at(camp, next)));
    }

    private static void refund(final HobgoblinEntity traveler, final ServerLevel level, final CampStock stock) {
        giveBack(traveler, level, new ItemStack(Items.DIRT, stock.earth()));
        final Block boards = BuiltInRegistries.BLOCK.getValue(stock.planks());
        if (boards != null && boards != Blocks.AIR) {
            giveBack(traveler, level, new ItemStack(boards.asItem(), stock.timber()));
        }
    }

    private static void giveBack(final HobgoblinEntity traveler, final ServerLevel level, final ItemStack stack) {
        if (!stack.isEmpty()) {
            final ItemStack remainder = traveler.getInventory().addItem(stack);
            if (!remainder.isEmpty()) {
                traveler.spawnAtLocation(level, remainder);
            }
        }
    }

    static boolean propose(
        final HobgoblinEntity traveler,
        final ServerLevel level,
        final long key,
        final BlockPos site
    ) {
        final HobgoblinJourneyData data = HobgoblinJourneyData.get(level);
        if (!data.caravan(key).hasMember(traveler.getUUID())
            || !traveler.journeyState().caravan().key().equals(Optional.of(key))
            || data.siteClaimed(site) || data.overlapsCamp(site) || !loaded(level, site)
            || level.isVillage(site) || site.distToCenterSqr(traveler.position()) > 9.0D) {
            return false;
        }
        final boolean physical = HobgoblinJourneyRules.campMayPlaceBlocks(level.getGameRules().get(GameRules.MOB_GRIEFING));
        final Optional<Timber> payment = physical ? timber(traveler, level) : Optional.empty();
        final boolean supplied = !physical || (payment.isPresent()
            && traveler.countInventory(stack -> stack.is(Items.DIRT)) >= EARTH);
        if (!HobgoblinJourneyRules.campEligible(
            data.population(key), !traveler.isBaby(), !traveler.journeyTransient().hazardActive,
            traveler.journeyTransient().insideExcludedSpace, true, clear(level, site),
            level.getWorldBorder().isWithinBounds(site), supplied, data.caravanHasCamp(key), data.campCount()
        )) {
            return false;
        }
        final long camp = HobgoblinJourneyRules.campKey(key);
        if (!data.openCamp(camp, key, site, physical ? EARTH : 0, physical ? LOGS : 0)) {
            return false;
        }
        // Debit once. Interrupted builders and other caravan members resume using this same stock.
        payment.ifPresent(wood -> {
            traveler.consumeInventory(stack -> stack.is(Items.DIRT), EARTH);
            traveler.consumeInventory(stack -> stack.is(wood.source()), wood.cost());
            data.setCampStock(camp, new CampStock(BuiltInRegistries.BLOCK.getKey(wood.boards()), EARTH, BOARDS));
        });
        final CampPhase phase = physical ? CampPhase.COMMIT : CampPhase.ACTIVE;
        data.setCampPhase(camp, phase);
        traveler.setJourneyState(traveler.journeyState().withCamp(HobgoblinJourneyState.Camp.at(camp, phase)));
        return true;
    }

    static Optional<CampRecord> current(final HobgoblinEntity traveler, final ServerLevel level) {
        return traveler.journeyState().camp().key().map(key -> HobgoblinJourneyData.get(level).camp(key))
            .filter(CampRecord::present);
    }

    private static boolean loaded(final ServerLevel level, final BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.isLoaded(pos);
    }

    /** At most 100 reads across a 5 x 5 pad, including its floor. Never flatten a plant or dig a slope. */
    static boolean clear(final ServerLevel level, final BlockPos site) {
        for (final BlockPos pos : BlockPos.betweenClosed(site.offset(-RADIUS, -1, -RADIUS),
            site.offset(RADIUS, HobgoblinJourneyRules.CAMP_FOOTPRINT_VERTICAL - 1, RADIUS))) {
            if (!loaded(level, pos)) {
                return false;
            }
            final BlockState state = level.getBlockState(pos);
            if (pos.getY() < site.getY()) {
                if (!floor(level, pos, state)) {
                    return false;
                }
            } else if (!state.isAir()) {
                return false;
            }
        }
        return true;
    }

    private static boolean floor(final ServerLevel level, final BlockPos pos, final BlockState state) {
        return !state.hasBlockEntity() && state.getFluidState().isEmpty()
            && state.isFaceSturdy(level, pos, Direction.UP)
            && !state.is(Blocks.MAGMA_BLOCK) && !state.is(Blocks.CACTUS);
    }

    /** Facing and timing are local animation state. Only an impact can mutate the journal or world. */
    static final class Stroke {
        private int age;
        private BlockPos target;

        void cancel(final HobgoblinEntity traveler) {
            if (target != null) {
                traveler.showWork(WorkGesture.NONE, BlockPos.ZERO);
            }
            reset();
        }

        void reset() {
            target = null;
            age = 0;
        }

        boolean impact(final HobgoblinEntity traveler, final BlockPos next, final boolean board, final boolean removing) {
            if (age == 0) {
                target = next;
                traveler.showWork(removing ? WorkGesture.FIT : board ? WorkGesture.TIMBER : WorkGesture.EARTH, target);
            }
            traveler.getLookControl().setLookAt(target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);
            final boolean hit = age == HobgoblinJourneyRules.CAMP_IMPACT_TICK && next.equals(target);
            if (++age >= HobgoblinJourneyRules.CAMP_STEP_TICKS) {
                reset();
            }
            return hit;
        }
    }

    static void work(final HobgoblinEntity traveler, final ServerLevel level, final CampRecord record,
                     final boolean removing) {
        final Stroke hand = traveler.journeyTransient().campStroke;
        final HobgoblinJourneyData data = HobgoblinJourneyData.get(level);
        final BlockPos origin = record.anchor().orElseThrow();
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING) || !loaded(level, origin)
            || traveler.journeyTransient().hazardActive || traveler.journeyTransient().insideExcludedSpace
            || record.eventHeld() || traveler.isTrading() || level.isVillage(origin)) {
            hand.cancel(traveler);
            return;
        }
        final int count = record.journal().size();
        if (removing ? count == 0 : count >= PLAN.size() || record.stock().isEmpty()) {
            return;
        }
        final BlockPos position = removing ? record.journal().getLast().position() : origin.offset(PLAN.get(count));
        if (!loaded(level, position)) {
            hand.cancel(traveler);
            return;
        }
        // A builder within working reach can still straddle a doorway corner.
        // Walk clear of the next block before swinging. Never place through an entity.
        if (!removing && traveler.getBoundingBox().intersects(new AABB(position))) {
            final Vec3 feet = Vec3.atBottomCenterOf(origin);
            if (level.noCollision(traveler, traveler.getBoundingBox().expandTowards(feet.subtract(traveler.position())))) {
                hand.cancel(traveler);
                traveler.getMoveControl().setWantedPosition(feet.x, feet.y, feet.z, 0.85D);
                return;
            }
        }
        final boolean board = count >= EARTH;
        if (!hand.impact(traveler, position, board, removing)) {
            return;
        }
        if (traveler.workTarget() == null || !position.equals(traveler.workTarget())) {
            return;
        }
        if (removing) {
            takeDown(traveler, level, data, record, record.journal().getLast());
            return;
        }
        final CampStock stock = record.stock().orElseThrow();
        // Compact ordinary dirt for the night. Grass cannot spread into coarse dirt, so
        // the journal can still distinguish our benches from a player's replacement.
        final Block block = board ? BuiltInRegistries.BLOCK.getValue(stock.planks()) : Blocks.COARSE_DIRT;
        final BlockPos ground = position.atY(origin.getY() - 1);
        final BlockState before = level.getBlockState(position);
        if (block == null || block == Blocks.AIR || (board ? stock.timber() : stock.earth()) <= 0
            || !loaded(level, ground) || !floor(level, ground, level.getBlockState(ground))
            || !HobgoblinJourneyRules.canPlaceCampBlock(true, true, true, before.isAir(),
                level.getBlockEntity(position) != null, !before.getFluidState().isEmpty())
            || !intact(level, record)) {
            // Stale site or player intervention. Dismantle only the still-owned part of the plan.
            data.setCampPhase(record.key(), CampPhase.TEARDOWN);
            return;
        }
        if (BoundedEntityQuery.any(level, Entity.class, new AABB(position), entity ->
            entity.isAlive() && !entity.isSpectator())) {
            return;
        }
        final String id = BuiltInRegistries.BLOCK.getKey(block).toString();
        if (!data.recordCampEdit(record.key(), position, id)) {
            data.setCampPhase(record.key(), CampPhase.TEARDOWN);
            return;
        }
        final BlockState placed = block.defaultBlockState();
        if (!level.setBlockAndUpdate(position, placed)) {
            data.removeCampEdit(record.key(), position);
            data.setCampPhase(record.key(), CampPhase.TEARDOWN);
            return;
        }
        data.setCampStock(record.key(), stock.transfer(board, -1));
        placed.getSounds(level).placeSound().ifPresent(sound -> level.playSound(null, position, sound.value(), SoundSource.BLOCKS,
            0.75F, 0.92F + traveler.getRandom().nextFloat() * 0.16F));
        if (count + 1 == PLAN.size()) {
            data.setCampPhase(record.key(), CampPhase.ACTIVE);
        }
    }

    private static boolean intact(final ServerLevel level, final CampRecord record) {
        final BlockPos center = record.anchor().orElseThrow();
        // Keep the full approach and the doorway passable, including during the roof stage.
        for (int z = -1; z <= 2; z++) {
            final BlockPos feet = center.offset(0, 0, z);
            if (!loaded(level, feet) || !level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above())
                || !floor(level, feet.below(), level.getBlockState(feet.below()))) {
                return false;
            }
        }
        for (final CampEdit edit : record.journal()) {
            if (!loaded(level, edit.position()) || !matches(level, edit)) {
                return false;
            }
        }
        return true;
    }

    private static boolean matches(final ServerLevel level, final CampEdit edit) {
        final BlockState current = level.getBlockState(edit.position());
        return !current.hasBlockEntity() && current == current.getBlock().defaultBlockState()
            && BuiltInRegistries.BLOCK.getKey(current.getBlock()).toString().equals(edit.placedBlockId());
    }

    private static void takeDown(final HobgoblinEntity traveler, final ServerLevel level,
                                 final HobgoblinJourneyData data, final CampRecord record, final CampEdit edit) {
        final BlockPos pos = edit.position();
        if (matches(level, edit)) {
            final BlockState block = level.getBlockState(pos);
            if (!level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())) {
                return;
            }
            traveler.journeyCounters().campEditsRemoved++;
            // Older camps recorded ordinary dirt. Both kinds pack back into the same supply.
            final boolean earth = block.is(Blocks.COARSE_DIRT) || block.is(Blocks.DIRT);
            record.stock().ifPresent(stock -> data.setCampStock(record.key(), stock.transfer(!earth, 1)));
            level.levelEvent(2001, pos, Block.getId(block));
        }
        data.removeCampEdit(record.key(), pos);
    }
}
