package com.kadamitas.warlockery.entity.spectral;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.spectral.SpectralFamiliarRules.Action;
import com.kadamitas.warlockery.entity.spectral.SpectralFamiliarRules.Phase;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

public final class SpectralFamiliarGameTests {

    private SpectralFamiliarGameTests() {
    }

    public static void spectralFamiliarOwnerDefenseInterruptsThenReturns(final GameTestHelper helper) {
        final FixtureScope fixture = new FixtureScope(helper);
        try {
            fixture.floor();
            final SpectralFamiliarEntity mine = fixture.spawnFamiliar(new BlockPos(0, 1, 0));
            final SpectralFamiliarEntity theirs = fixture.spawnFamiliar(new BlockPos(2, 1, 0));
            final ServerPlayer owner = fixture.connectedPlayer(new BlockPos(1, 1, 0));
            CreatureBehaviorState.bind(mine, owner.getUUID());
            CreatureBehaviorState.bind(theirs, UUID.randomUUID());

            final Aggressor aggressor = fixture.spawnAggressor(new BlockPos(2, 1, 2));
            // This fixture owns the hostile body only as a stable defence target. Letting its
            // ordinary zombie goals wander it around made the familiar's intercept distance depend
            // on unrelated AI scheduling in the full suite.
            aggressor.setNoAi(true);
            owner.setLastHurtByMob(aggressor);

            final List<BlockState> arena = fixture.snapshotArena();
            final boolean[] interceptObserved = {false};
            final long interceptDeadline = helper.getLevel().getGameTime() + 80L;

            helper.runAfterDelay(5L, () -> {
                try {
                    helper.assertValueEqual(mine.spectralCounters().defenceLeases(), 1L,
                        "a direct legal attack on the owner yields exactly one defensive lease");
                    helper.assertValueEqual(mine.lastSpectralDecision(),
                        Action.DEFEND_OWNER, "defence outranks every routine rung");
                    helper.assertTrue(mine.spectralState().defenceTargetId().isPresent(),
                        "the lease names its one attacker");

                    // Two-owner isolation, which is the same shape as the brewing gate's defect.
                    helper.assertValueEqual(theirs.spectralCounters().defenceLeases(), 0L,
                        "another player's familiar never takes a lease from this owner's attacker");
                    helper.assertTrue(theirs.getTarget() == null,
                        "and never acquires a target from it either");
                    helper.assertValueEqual(theirs.spectralCounters().auraPulses(), 0L,
                        "nor does it pulse Haste for an owner that is not loaded for it");
                } catch (final RuntimeException | Error failure) {
                    fixture.close();
                    throw failure;
                }
            });

            helper.onEachTick(() -> {
                if (interceptObserved[0]) {
                    return;
                }
                try {
                    final long opportunities = mine.spectralCounters().meleeOpportunities();
                    helper.assertTrue(opportunities <= 1L,
                        "one defensive lease must never yield a chain of melee opportunities");
                    if (opportunities == 0L) {
                        helper.assertTrue(helper.getLevel().getGameTime() <= interceptDeadline,
                            "the familiar must close on its stationary attacker by the bounded deadline");
                        return;
                    }
                    helper.assertValueEqual(mine.spectralCounters().defenceLeases(), 1L,
                        "one attack event yields one lease and never a stream of them");
                    // EXACTLY one, from both sides. The upper bound alone was satisfied by zero,
                    // so the fix it was meant to pin - one intercept means one opportunity, because
                    // completion spends the opportunity and releases the lease in the same tick -
                    // was not pinned from below at all: a familiar that never reached its attacker
                    // passed it just as happily as one that reached it once.
                    helper.assertValueEqual(mine.spectralCounters().meleeOpportunities(), 1L,
                        "the familiar really did close on its attacker, and a hundred-tick lease "
                            + "spent beside it bought exactly one melee opportunity, not a chain");
                    helper.assertTrue(mine.spectralState().defenceTargetId().isEmpty(),
                        "and completing the intercept released the lease in the same tick");
                    helper.assertFalse(
                        mine.spectralState().defenceReady(helper.getLevel().getGameTime()),
                        "and armed the window that stops the very next tick taking a fresh lease");
                    fixture.assertArenaUnedited(arena, "defending edits no blocks");
                    interceptObserved[0] = true;
                } catch (final RuntimeException | Error failure) {
                    fixture.close();
                    throw failure;
                }
            });

            // Deliberately inside the first lease-plus-window span. A permanently aggressive
            // attacker does eventually earn a second bounded intercept, which is the design; what
            // must never happen is a fresh lease every tick, and that is what this pins.
            helper.runAfterDelay(95L, () -> {
                try {
                    helper.assertTrue(interceptObserved[0],
                        "the bounded defensive intercept must complete before reload");
                    helper.assertValueEqual(mine.spectralCounters().defenceLeases(), 1L,
                        "ninety-five ticks beside its attacker bought one lease, not ninety-five");
                    helper.assertValueEqual(mine.spectralCounters().meleeOpportunities(), 1L,
                        "and exactly one ordinary melee opportunity came out of it, still, thirty "
                            + "five ticks later: the intercept is bounded from above AND below");
                    helper.assertTrue(mine.spectralCounters().auraPulses() > 0L,
                        "the bound familiar keeps pulsing its owner's frozen Haste aura throughout");

                    final TagValueOutput output = TagValueOutput.createWithContext(
                        ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
                    mine.saveWithoutId(output);
                    final var saved = output.buildResult().copy();
                    // The saved NBT carries the original UUID, so the original must be discarded
                    // before the copy is created or the level silently rejects the duplicate.
                    mine.discard();
                    final SpectralFamiliarEntity reloaded = (SpectralFamiliarEntity)
                        ModEntities.ALL.get("spectral_familiar").get()
                            .create(helper.getLevel(), EntitySpawnReason.LOAD);
                    helper.assertTrue(reloaded != null,
                        "the registered type must recreate the saved familiar");
                    reloaded.load(TagValueInput.create(
                        ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved));
                    fixture.track(reloaded);

                    helper.assertValueEqual(reloaded.spectralState().phase(), Phase.DORMANT,
                        "no episode resumes across the seam, so no signal can replay");
                    helper.assertFalse(reloaded.spectralState().signalSpent(),
                        "and the spent flag comes back cleared with the episode that owned it");
                    helper.assertTrue(reloaded.spectralState().guideBlock().isEmpty(),
                        "no remembered guide position survives a reload");
                    helper.assertTrue(reloaded.spectralState().defenceTargetId().isEmpty(),
                        "no defence lease survives a reload");
                    helper.assertTrue(reloaded.getTarget() == null,
                        "no live target survives a load");
                    helper.assertValueEqual(reloaded.spectralCounters().meleeOpportunities(), 0L,
                        "a reloaded familiar has taken no swing merely because time passed");
                    helper.assertValueEqual(reloaded.spectralCounters().signalsEmitted(), 0L,
                        "and emitted no signal merely because it loaded");
                    helper.assertTrue(CreatureBehaviorState.isOwnedBy(reloaded, owner.getUUID()),
                        "the binding itself does survive the reload");
                    helper.assertTrue(reloaded.isPersistenceRequired(),
                        "and so does the clearable reason it persists for");
                    helper.succeed();
                } finally {
                    fixture.close();
                }
            });
        } catch (final RuntimeException | Error failure) {
            fixture.close();
            throw failure;
        }
    }

    // ---- fixture plumbing ----

    /** The arena's disposable hostile body. Not a familiar, not owned, and legal to defend against. */
    private static final class Aggressor extends net.minecraft.world.entity.monster.zombie.Zombie {
        private Aggressor(final ServerLevel level) {
            super(net.minecraft.world.entity.EntityTypes.ZOMBIE, level);
        }
    }

    private static final class FixtureScope implements AutoCloseable {

        /**
         * Every position this fixture is allowed to claim: the arena interior plus the floor plate
         * directly beneath it.
         *
         * <p>Thirty-six relative coordinates, all inside -1 to 2 and so well under sixteen, which
         * keeps every read inside the arena's own ticked chunk and out of a neighbour's. The floor
         * plate is in the list because leaving it out was a real blind spot: this chassis settles one
         * layer lower than it is placed - {@code Vex.tick} only disables gravity once the body has
         * ticked - so the block a hovering familiar sits directly above is at {@code y = -1}, and a
         * familiar that broke or replaced exactly that block would have been invisible to a snapshot
         * of the interior alone. Found by sabotaging the runtime into a real block edit and watching
         * the interior-only snapshot pass.</p>
         */
        private static final List<BlockPos> ARENA_FOOTPRINT = arenaFootprint();

        private final GameTestHelper helper;
        private final List<Entity> entities = new ArrayList<>();
        private final List<Runnable> cleanupActions = new ArrayList<>();
        private boolean closed;

        private FixtureScope(final GameTestHelper helper) {
            this.helper = helper;
        }

        private static List<BlockPos> arenaFootprint() {
            final List<BlockPos> positions = new ArrayList<>(36);
            for (int x = 0; x <= 2; x++) {
                for (int y = -1; y <= 2; y++) {
                    for (int z = 0; z <= 2; z++) {
                        positions.add(new BlockPos(x, y, z));
                    }
                }
            }
            return List.copyOf(positions);
        }

        /** The arena exactly as the fixture built it, captured once placement has finished. */
        private List<BlockState> snapshotArena() {
            final List<BlockState> states = new ArrayList<>(ARENA_FOOTPRINT.size());
            for (final BlockPos position : ARENA_FOOTPRINT) {
                states.add(helper.getBlockState(position));
            }
            return List.copyOf(states);
        }

        /**
         * The real "this family never edits a block" assertion.
         *
         * <p>It replaces an asserted zero on a world-edit counter that had no increment site
         * anywhere and therefore could not fail however the runtime behaved. This walks the arena's
         * actual block states instead: a familiar that placed, broke, replaced or waterlogged
         * anything moves one of these twenty-seven states and the fixture says which position
         * changed and into what. Block states are canonical instances, so identity is the exact
         * comparison.</p>
         */
        private void assertArenaUnedited(final List<BlockState> before, final String claim) {
            for (int index = 0; index < ARENA_FOOTPRINT.size(); index++) {
                final BlockPos position = ARENA_FOOTPRINT.get(index);
                final BlockState now = helper.getBlockState(position);
                helper.assertTrue(now == before.get(index),
                    claim + ": the block at relative " + position.toShortString() + " changed from "
                        + before.get(index) + " to " + now);
            }
        }

        private <T extends Entity> T place(final T entity, final BlockPos position) {
            final BlockPos absolute = helper.absolutePos(position);
            entity.snapTo(absolute.getX() + 0.5D, absolute.getY(), absolute.getZ() + 0.5D, 0.0F, 0.0F);
            entity.setDeltaMovement(Vec3.ZERO);
            helper.getLevel().addFreshEntity(entity);
            if (entity instanceof net.minecraft.world.entity.Mob mob) {
                // Sensing caches line of sight per server tick; repositioning invalidates that cache.
                mob.getSensing().tick();
            }
            entities.add(entity);
            return entity;
        }

        @SuppressWarnings("unchecked")
        private SpectralFamiliarEntity spawnFamiliar(final BlockPos position) {
            return place(new SpectralFamiliarEntity(
                (net.minecraft.world.entity.EntityType<? extends Vex>)
                    ModEntities.ALL.get("spectral_familiar").get(),
                helper.getLevel()), position);
        }

        private Aggressor spawnAggressor(final BlockPos position) {
            return place(new Aggressor(helper.getLevel()), position);
        }

        /**
         * A solid floor across the bottom interior layer. The spectral familiar needs no footing,
         * but the mock player and the aggressor do, and an ore laid on air is not a scene.
         */
        private void floor() {
            for (int x = 0; x <= 2; x++) {
                for (int z = 0; z <= 2; z++) {
                    placeBlock(new BlockPos(x, 0, z), Blocks.STONE);
                }
            }
        }

        private void placeBlock(final BlockPos position, final net.minecraft.world.level.block.Block block) {
            final net.minecraft.world.level.block.state.BlockState previous =
                helper.getBlockState(position);
            helper.setBlock(position, block.defaultBlockState());
            cleanupActions.add(() -> helper.setBlock(position, previous));
        }

        private ServerPlayer connectedPlayer(final BlockPos position) {
            final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
            final net.minecraft.network.Connection connection =
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(connection);
            final net.minecraft.server.network.CommonListenerCookie cookie =
                net.minecraft.server.network.CommonListenerCookie.createInitial(
                    player.getGameProfile(), false);
            helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
            final BlockPos absolute = helper.absolutePos(position);
            player.teleportTo(absolute.getX() + 0.5D, absolute.getY(), absolute.getZ() + 0.5D);
            entities.add(player);
            return player;
        }

        private <T extends Entity> T track(final T entity) {
            entities.add(entity);
            return entity;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            entities.forEach(Entity::discard);
            entities.clear();
            for (int index = cleanupActions.size() - 1; index >= 0; index--) {
                cleanupActions.get(index).run();
            }
            cleanupActions.clear();
        }
    }
}
