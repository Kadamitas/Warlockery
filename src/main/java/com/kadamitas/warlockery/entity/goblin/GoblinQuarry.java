package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/** A quarry order is opt-in. Wild miners never derive a quarry from nearby buildings. */
public final class GoblinQuarry {
    private static final String KEY = "WarlockeryQuarry";
    private String dimension = "";
    private BlockPos heart = BlockPos.ZERO;
    private BlockPos center = BlockPos.ZERO;
    private int width;
    private int workY;
    private boolean miner;
    private boolean returning;
    private int loadTicks;
    private boolean supportingMiner;
    private String storageIssue = "";
    private BlockPos lastStep = BlockPos.ZERO;
    private int lastWalk;
    private int stalled;
    private final GoblinQuarryDig dig = new GoblinQuarryDig();

    boolean assigned() { return width > 0; }
    boolean worksAt(final BlockPos site) { return assigned() && center.equals(site); }
    boolean sharesPit(final GoblinQuarry other, final int y) {
        return y < center.getY() && assigned() && other.worksAt(center) && other.heart.equals(heart);
    }
    boolean isMiner() { return miner; }
    void supportingMiner(final boolean present) { supportingMiner = present; }
    int workY() { return workY; }

    /** Inspect the last real work attempt without starting another scan, path or transfer. */
    String issue(final GoblinEntity worker, final ServerLevel level) {
        if (!assigned() || !dimension.equals(level.dimension().identifier().toString())
            || !GoblinQuarryPlan.valid(level, heart, center, width)) return "markers";
        final boolean equipped = worker.getMainHandItem().is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS);
        final boolean cargo = GoblinQuarryHauling.hasCargo(worker);
        if (workY < level.getMinY() && !cargo) return "bottom";
        final String storage = GoblinQuarryHauling.issue(worker, level, center, width);
        if (!storage.equals("ok")) return storage;
        final String problem = dig.issue(worker);
        if (problem.equals("stone")) return problem;
        final boolean walking = worker.tickCount - lastWalk < 2 * GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS;
        if (walking && stalled >= 3 && lastStep.equals(worker.blockPosition())) return "path";
        if (!equipped && !cargo && !walking && !supportingMiner) return "pick";
        if (equipped && !returning && !problem.equals("ok")) return problem;
        if (!cargo) return "ok";
        if (worker.returningLoad()) return "bringing";
        return equipped && !returning ? "carrying" : "ok";
    }

    /** A slow descent is normal. Report a failed route only after several requests without movement. */
    void walking(final GoblinEntity worker) {
        stalled = worker.tickCount - lastWalk <= 2 * GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS
            && lastStep.equals(worker.blockPosition()) ? stalled + 1 : 0;
        lastStep = worker.blockPosition();
        lastWalk = worker.tickCount;
    }

    boolean start(final ServerLevel level, final BlockPos base, final GoblinEntity worker) {
        final var crown = HollowCrown.find(level, base);
        final boolean equipped = worker.getMainHandItem().is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS);
        if (crown.isPresent()) {
            final int side = GoblinQuarryPlan.markedWidth(level, crown.get());
            if (side == 0) return false;
            assign(level, base, crown.get().center(), side, equipped);
        } else {
            if (HollowCrown.started(level, base)) return false;
            final BlockPos site = GoblinQuarryPlan.starter(level, base);
            if (!GoblinQuarryPlan.available(level, site, GoblinQuarryPlan.MIN_WIDTH)) return false;
            assign(level, base, site, GoblinQuarryPlan.MIN_WIDTH, equipped);
        }
        return true;
    }

    void assign(final ServerLevel level, final BlockPos base, final BlockPos origin, final int side,
                final boolean mining) {
        dimension = level.dimension().identifier().toString();
        heart = base.immutable();
        center = origin.immutable();
        width = side;
        workY = center.getY() - 1;
        miner = mining;
        resetProgress();
    }

    private void resetProgress() {
        returning = false;
        loadTicks = 0;
        storageIssue = "";
        stalled = 0;
        lastWalk = -2 * GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS;
        supportingMiner = false;
        dig.reset();
    }

    void clear(final GoblinEntity worker) {
        width = 0;
        worker.setReturningLoad(false);
        worker.interruptMining();
        worker.getNavigation().stop();
        resetProgress();
    }

    void tick(final GoblinEntity worker, final ServerLevel level) {
        final BoundStatueData data = BoundStatueData.get(level);
        final var owner = worker.colony().owner();
        if (!assigned() || worker.isBaby() || !dimension.equals(level.dimension().identifier().toString())
            || owner.isEmpty() || !data.isQuarryEnabled(heart)
            || data.binding(heart).filter(b -> b.targetId().equals(owner.get())).isEmpty()) {
            clear(worker);
            return;
        }
        final Player player = level.getPlayerByUUID(owner.get());
        if (player == null || !level.getGameRules().get(GameRules.MOB_GRIEFING)
            || !GoblinQuarryPlan.valid(level, heart, center, width)) {
            worker.setReturningLoad(false);
            worker.interruptMining();
            return;
        }
        miner = worker.getMainHandItem().is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS);
        if (workY < level.getMinY() && !GoblinQuarryHauling.hasCargo(worker)) {
            // A hauler may have collected the final load partway up the shaft.
            returning = false;
            worker.setReturningLoad(false);
            worker.interruptMining();
            GoblinQuarryHauling.returnToRim(worker, level, center, width);
            return;
        }
        if (storageIssue.isEmpty() || worker.tickCount % GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS == 0) {
            checkOutput(worker, level, player);
        }
        if (!storageIssue.equals("ok")) return;
        if (!miner) {
            GoblinQuarryHauling.tick(worker, level, center, width);
            return;
        }
        supportingMiner = false;
        if (worker.tickCount % GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS == 0) {
            // Count only time spent carrying goods. A deep descent can itself take over 30 seconds.
            loadTicks = GoblinQuarryHauling.hasCargo(worker) ? loadTicks + GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS : 0;
            returning = GoblinQuarryHauling.unload(worker, level, center, width,
                returning || loadTicks >= 600 || workY < level.getMinY() || !data.spendQuarryMana(heart, 0));
            if (!GoblinQuarryHauling.hasCargo(worker)) loadTicks = 0;
        }
        if (returning || workY < level.getMinY() || !data.spendQuarryMana(heart, 0)) {
            worker.interruptMining();
            return;
        }
        if (dig.tick(worker, level, player, center, width, workY, heart)) {
            workY--;
            dig.reset();
        }
    }

    /** Check the actual load against the automation face. Keep the order and cargo until room opens. */
    private void checkOutput(final GoblinEntity worker, final ServerLevel level, final Player player) {
        final String problem = GoblinQuarryHauling.issue(worker, level, center, width);
        if (problem.equals(storageIssue)) return;
        storageIssue = problem;
        if (problem.equals("ok")) return;
        worker.interruptMining();
        worker.getNavigation().stop();
        worker.setReturningLoad(false);
        stalled = 0;
        // One chat warning per blockage, even with several carriers. Leave delivery receipts on the hotbar.
        final int radius = width / 2 + 8;
        final var site = new AABB(center.getX() - radius, level.getMinY(), center.getZ() - radius,
            center.getX() + radius, center.getY() + 8, center.getZ() + radius);
        if (!BoundedEntityQuery.any(level, GoblinEntity.class, site, other -> other != worker && other.isAlive()
            && other.quarry().worksAt(center) && other.quarry().heart.equals(heart)
            && problem.equals(other.quarry().storageIssue))) {
            player.sendSystemMessage(Component.translatable("message.warlockery.colony." + problem)
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" (" + heart.toShortString() + ")").withStyle(ChatFormatting.GRAY)));
        }
    }

    /** A worker knocked through a cave roof may have to build the same staircase from below. */
    boolean climb(final GoblinEntity worker, final ServerLevel level) {
        final int y = worker.getBlockY();
        if (!worker.onGround() || y >= center.getY() || y <= level.getMinY()) return false;
        final BlockPos next = GoblinQuarryPlan.step(center, width, y);
        final BlockPos landing = GoblinQuarryPlan.step(center, width, y - 1);
        if (!level.isLoaded(next) || !level.isLoaded(landing) || !level.isEmptyBlock(next)
            || !level.isEmptyBlock(next.above()) || !level.isEmptyBlock(next.above(2))
            || !level.getBlockState(landing).isFaceSturdy(level, landing, Direction.UP)
            || !BoundStatueData.get(level).spendQuarryMana(heart, 0)) return false;
        if (!landing.above().equals(worker.blockPosition())) {
            // A partial path cannot cross an isolated ledge. Allow reconnect to extend it instead.
            final var path = worker.getNavigation().createPath(landing.above(), 0);
            return path != null && path.canReach() && worker.getNavigation().moveTo(path, .8D);
        }
        final var owner = worker.colony().owner().map(level::getPlayerByUUID).orElse(null);
        if (owner == null || !dig.buildStep(worker, level, owner, heart, center, width, next)) return false;
        worker.navigateToBlock(next.above(), .8D);
        return true;
    }

    boolean reconnect(final GoblinEntity worker, final ServerLevel level) {
        if (stalled < 3 || !worker.onGround() || worker.getBlockY() >= center.getY()
            || !BoundStatueData.get(level).spendQuarryMana(heart, 0)) return false;
        final Player player = worker.colony().owner().map(level::getPlayerByUUID).orElse(null);
        return player != null && dig.bridge(worker, level, player, heart, center, width,
            GoblinQuarryPlan.step(center, width, worker.getBlockY()), true);
    }

    void descend(final GoblinEntity worker, final ServerLevel level) {
        // A faster miner may already have taken down the cave roof between this worker and the stair.
        if (reconnect(worker, level)) return;
        final int next = Math.max(workY, worker.getBlockY() - 5);
        final BlockPos step = GoblinQuarryPlan.step(center, width, next).above();
        if (level.hasChunksAt(worker.blockPosition(), step)) worker.navigateToBlock(step, .85D);
    }

    void save(final ValueOutput out) {
        if (!assigned()) return;
        final CompoundTag state = new CompoundTag();
        state.putString("Dimension", dimension);
        state.putLong("Heart", heart.asLong());
        state.putLong("Center", center.asLong());
        state.putInt("Width", width);
        state.putInt("Y", workY);
        state.putBoolean("Miner", miner);
        out.store(KEY, CompoundTag.CODEC, state);
    }

    void load(final ValueInput input, final String currentDimension) {
        width = 0;
        resetProgress();
        input.read(KEY, CompoundTag.CODEC).ifPresent(state -> {
            final int side = state.getIntOr("Width", 0);
            if (side < GoblinQuarryPlan.MIN_WIDTH || side > GoblinQuarryPlan.MAX_WIDTH
                || !currentDimension.equals(state.getStringOr("Dimension", ""))
                || !state.contains("Heart") || !state.contains("Center")) return;
            final BlockPos saved = BlockPos.of(state.getLongOr("Center", 0L));
            final BlockPos base = BlockPos.of(state.getLongOr("Heart", 0L));
            final boolean starter = side == GoblinQuarryPlan.MIN_WIDTH && base.getY() == saved.getY()
                && base.distSqr(saved) == 25;
            if (!starter && (base.getY() != saved.getY() + 1 || base.below().distSqr(saved) != 4)) return;
            dimension = currentDimension;
            heart = base;
            center = saved;
            width = side;
            workY = Math.min(center.getY() - 1, state.getIntOr("Y", center.getY() - 1));
            miner = state.getBooleanOr("Miner", false);
        });
    }
}
