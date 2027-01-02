package com.kadamitas.warlockery.entity.infernal;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.Intent;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.OrderKind;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.PhaseState;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules.Rank;
import com.kadamitas.warlockery.item.InfernalPactEffects;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

public final class InfernalHierarchyGameTests {

    private InfernalHierarchyGameTests() {
    }

    public static void demonConflictingOwnersPreserveDirectPact(final GameTestHelper helper) {
        final FixtureScope fixture = new FixtureScope(helper);
        try {
            final InfernalHierarchyEntity demon = spawnRank(fixture, "demon", new BlockPos(1, 1, 1));
            final UUID direct = UUID.randomUUID();
            final UUID animus = UUID.randomUUID();
            helper.assertTrue(CreatureBehaviorState.bind(demon, direct),
                "the direct-bargain fixture binds the legacy owner key");
            WarlockeryEntityData.get(demon).putString(InfernalPactEffects.OWNER_KEY, animus.toString());
            helper.assertValueEqual(InfernalHierarchyRuntime.directPactOwner(demon).orElseThrow(), direct,
                "the direct legacy key stays readable");
            helper.assertValueEqual(InfernalHierarchyRuntime.animusOwner(demon).orElseThrow(), animus,
                "the conflicting Animus key stays readable rather than deleted");
            makeDue(demon);
            InfernalHierarchyRuntime.tick(demon, helper.getLevel());
            helper.assertValueEqual(demon.hierarchyState().authorityClass(),
                InfernalHierarchyRules.AuthorityClass.DIRECT_PACT,
                "conflicting owners resolve to the direct pact");
            helper.assertValueEqual(demon.hierarchyState().authorityId().orElseThrow(), direct,
                "the effective authority is the direct-bargain player");
            helper.assertFalse(InfernalHierarchyRules.commandAccepted(
                animus,
                InfernalHierarchyRuntime.directPactOwner(demon),
                InfernalHierarchyRuntime.animusOwner(demon)
            ), "commands from the conflicting Animus key are rejected");

            final ServerPlayer thief = fixture.connectedPlayer(new BlockPos(1, 1, 2));
            final ItemStack animusStack = new ItemStack(ModItems.ALL.get("ingredient_infernal_animus").get(), 2);
            thief.setItemInHand(InteractionHand.MAIN_HAND, animusStack);
            final InteractionResult theft = animusStack.getItem().interactLivingEntity(
                animusStack, thief, demon, InteractionHand.MAIN_HAND
            );
            helper.assertValueEqual(theft, InteractionResult.FAIL,
                "Animus cannot steal a Demon with a different direct owner");
            helper.assertValueEqual(animusStack.getCount(), 2, "a refused Animus is not consumed");
            helper.assertValueEqual(CreatureBehaviorState.owner(demon).orElseThrow(), direct,
                "the direct pact survives the attempted theft");
            helper.assertValueEqual(InfernalHierarchyRuntime.animusOwner(demon).orElseThrow(), animus,
                "the stored legacy Animus value survives the attempted theft");

            for (final String immune : List.of("emberhorn_archfiend", "abyssal_regent")) {
                final InfernalHierarchyEntity boss = spawnRank(fixture, immune, new BlockPos(0, 1, 2));
                final InteractionResult refused = animusStack.getItem().interactLivingEntity(
                    animusStack, thief, boss, InteractionHand.MAIN_HAND
                );
                helper.assertValueEqual(refused, InteractionResult.PASS,
                    "enthrallment-immune ranks refuse the Animus: " + immune);
                helper.assertValueEqual(animusStack.getCount(), 2,
                    "a refused boss Animus is not consumed: " + immune);
                helper.assertTrue(InfernalHierarchyRuntime.animusOwner(boss).isEmpty(),
                    "no ownership is written to an immune rank: " + immune);
            }

            final InfernalHierarchyEntity unbound = spawnRank(fixture, "demon", new BlockPos(2, 1, 2));
            final InteractionResult bound = animusStack.getItem().interactLivingEntity(
                animusStack, thief, unbound, InteractionHand.MAIN_HAND
            );
            helper.assertValueEqual(bound, InteractionResult.SUCCESS,
                "a valid unbound Demon still accepts the Animus binding");
            helper.assertValueEqual(animusStack.getCount(), 1, "a successful binding consumes exactly one item");
            helper.assertValueEqual(InfernalHierarchyRuntime.animusOwner(unbound).orElseThrow(),
                thief.getUUID(), "the Animus key records the binding player");
            helper.assertTrue(unbound.isPersistenceRequired(), "a bound Demon persists");
            makeDue(unbound);
            InfernalHierarchyRuntime.tick(unbound, helper.getLevel());
            helper.assertValueEqual(unbound.hierarchyState().authorityClass(),
                InfernalHierarchyRules.AuthorityClass.ANIMUS,
                "an Animus-only Demon resolves to Animus authority");
            helper.succeed();
        } finally {
            fixture.close();
        }
    }

    public static void infernalSaveReloadTruncatesAndMigratesState(final GameTestHelper helper) {
        final FixtureScope fixture = new FixtureScope(helper);
        try {
            final long now = helper.getLevel().getGameTime();
            final InfernalHierarchyEntity demon = spawnRank(fixture, "demon", new BlockPos(1, 1, 1));
            demon.setHierarchyState(demon.hierarchyState()
                .withLeader(Optional.of(UUID.randomUUID()), Optional.of(Rank.ABYSSAL_REGENT), now + 50_000L)
                .withOrder(Optional.of(new InfernalHierarchyState.Order(
                    OrderKind.HOLD_COURT, Optional.empty(), now + 50_000L, 1L, Rank.ABYSSAL_REGENT
                )))
                .withTruce(Optional.of(UUID.randomUUID()), Long.MAX_VALUE, now, Long.MAX_VALUE)
                .withAggressor(Optional.of(UUID.randomUUID()), Long.MAX_VALUE)
                .withMorale(200, now)
                .withIntent(Intent.PRESS));
            final CompoundTag saved = save(helper, demon);
            final InfernalHierarchyEntity loaded = createRank(helper, "demon", EntitySpawnReason.LOAD);
            fixture.track(loaded);
            loaded.load(TagValueInput.create(
                ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved
            ));
            final long later = helper.getLevel().getGameTime();
            final InfernalHierarchyState reloaded = loaded.hierarchyState();
            helper.assertTrue(reloaded.membershipLeaseUntil()
                    <= later + InfernalHierarchyRules.MEMBERSHIP_LEASE_TICKS,
                "implausible lease deadlines clamp to the four hundred tick horizon");
            helper.assertTrue(reloaded.order().isEmpty() || reloaded.order().orElseThrow().expiresAt()
                    <= later + InfernalHierarchyRules.REGENT_ORDER_TICKS,
                "order deadlines clamp to the issuer lifetime");
            helper.assertTrue(reloaded.truceExpiresAt() <= later + InfernalHierarchyRules.TRUCE_TICKS,
                "truce deadlines clamp to two hundred ticks");
            helper.assertTrue(reloaded.truceBreachUntil() <= later + InfernalHierarchyRules.TRUCE_BREACH_TICKS,
                "breach deadlines clamp to six hundred ticks");
            helper.assertTrue(reloaded.aggressorExpiresAt() <= later + InfernalHierarchyRules.AGGRESSOR_TICKS,
                "aggressor deadlines clamp to six hundred ticks");
            helper.assertValueEqual(reloaded.intent(), Intent.IDLE,
                "no live semantic action resumes from disk");
            helper.assertTrue(loaded.getTarget() == null, "no target resumes from disk");
            helper.assertTrue(loaded.getNavigation().isDone(), "no path resumes from disk");
            helper.assertValueEqual(reloaded.morale(), 200,
                "morale reloads without free recovery at the same instant");

            final InfernalHierarchyEntity regent = spawnRank(fixture, "abyssal_regent", new BlockPos(2, 1, 2));
            final CompoundTag oversized = save(helper, regent);
            final CompoundTag stateTag = oversized.getCompound(InfernalHierarchyEntity.STATE_KEY).orElseThrow();
            stateTag.putInt("MemberCount", 12);
            for (int index = 0; index < 12; index++) {
                final CompoundTag row = new CompoundTag();
                row.putString("Id", new UUID(50L, index).toString());
                row.putString("Rank", "demon");
                row.putLong("LeaseUntil", helper.getLevel().getGameTime() + 300L);
                stateTag.put("Member" + index, row);
            }
            stateTag.putInt("SummonCount", 5);
            for (int index = 0; index < 5; index++) {
                stateTag.putString("Summon" + index, new UUID(60L, index).toString());
            }
            stateTag.putLong("SummonExpiresAt", helper.getLevel().getGameTime() + 100L);
            oversized.put(InfernalHierarchyEntity.STATE_KEY, stateTag);
            final InfernalHierarchyEntity truncated = createRank(helper, "abyssal_regent", EntitySpawnReason.LOAD);
            fixture.track(truncated);
            truncated.load(TagValueInput.create(
                ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), oversized
            ));
            helper.assertValueEqual(truncated.hierarchyState().roster().size(),
                InfernalHierarchyRules.COURT_MEMBER_CAP,
                "oversized rosters truncate deterministically to the court cap");
            helper.assertValueEqual(truncated.hierarchyState().summons().size(),
                InfernalHierarchyRules.PHASE_SUMMON_CAP,
                "oversized summon lists truncate to the two-summon cap");

            final InfernalHierarchyEntity summon = spawnRank(fixture, "demon", new BlockPos(0, 1, 0));
            final UUID summoner = UUID.randomUUID();
            final long summonExpiry = helper.getLevel().getGameTime()
                + InfernalHierarchyRules.SUMMON_LIFE_TICKS;
            summon.setHierarchyState(summon.hierarchyState()
                .withSummoner(Optional.of(summoner), summonExpiry));
            helper.assertTrue(summon.hierarchyState().summons().isEmpty(),
                "a temporary phase demon owns no summons of its own");
            final CompoundTag summonTag = save(helper, summon);
            final CompoundTag summonState = summonTag
                .getCompound(InfernalHierarchyEntity.STATE_KEY).orElseThrow();
            helper.assertValueEqual(summonState.getIntOr("SummonCount", -1), 0,
                "the persisted summon list stays empty for a temporary body");
            helper.assertValueEqual(summonState.getLongOr("SummonExpiresAt", 0L), summonExpiry,
                "the temporary body persists its own life deadline");
            final InfernalHierarchyEntity reloadedSummon = createRank(helper, "demon", EntitySpawnReason.LOAD);
            fixture.track(reloadedSummon);
            reloadedSummon.load(TagValueInput.create(
                ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), summonTag
            ));
            helper.assertValueEqual(reloadedSummon.hierarchyState().summonerId().orElseThrow(), summoner,
                "the summoner link survives reload");
            helper.assertTrue(reloadedSummon.hierarchyState().summonExpiresAt() > 0L,
                "a reloaded reinforcement keeps a live expiry instead of leaking permanently");
            helper.assertTrue(reloadedSummon.hierarchyState().summonExpiresAt()
                    <= helper.getLevel().getGameTime() + InfernalHierarchyRules.SUMMON_LIFE_TICKS,
                "the reloaded expiry stays inside the twelve hundred tick bound");
            reloadedSummon.setHierarchyState(reloadedSummon.hierarchyState()
                .withSummoner(Optional.of(summoner), helper.getLevel().getGameTime()));
            makeDue(reloadedSummon);
            InfernalHierarchyRuntime.tick(reloadedSummon, helper.getLevel());
            helper.assertFalse(reloadedSummon.isAlive(),
                "a reloaded reinforcement still self-expires on its own preserved deadline");

            final InfernalHierarchyEntity legacy = spawnRank(fixture, "abyssal_regent", new BlockPos(0, 1, 2));
            final CompoundTag legacyTag = save(helper, legacy);
            legacyTag.remove(InfernalHierarchyEntity.STATE_KEY);
            final CompoundTag forgeData = legacyTag.getCompound("ForgeData").orElseGet(CompoundTag::new);
            forgeData.putBoolean(InfernalHierarchyEntity.LEGACY_PHASE_KEY, true);
            legacyTag.put("ForgeData", forgeData);
            final InfernalHierarchyEntity migrated = createRank(helper, "abyssal_regent", EntitySpawnReason.LOAD);
            fixture.track(migrated);
            migrated.load(TagValueInput.create(
                ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), legacyTag
            ));
            helper.assertTrue(migrated.hierarchyState().phaseCompleted(),
                "a true 1.4.0 latch migrates to a completed phase");
            helper.assertValueEqual(migrated.hierarchyState().phaseState(), PhaseState.DONE,
                "migration marks the phase done");
            helper.assertFalse(InfernalHierarchyRules.beginsTormentPhase(100.0D,
                migrated.hierarchyState().phaseCompleted()), "migration never replays the phase");
            legacyTag.getCompound("ForgeData").orElseThrow()
                .remove(InfernalHierarchyEntity.LEGACY_PHASE_KEY);
            final InfernalHierarchyEntity untriggered = createRank(helper, "abyssal_regent", EntitySpawnReason.LOAD);
            fixture.track(untriggered);
            untriggered.load(TagValueInput.create(
                ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), legacyTag
            ));
            helper.assertFalse(untriggered.hierarchyState().phaseCompleted(),
                "an absent latch migrates to the untriggered phase");

            // A save inside the thirty-tick telegraph window resumes that exact window on reload.
            // Mapping it to a completed phase would permanently cancel the once-per-Regent phase.
            final InfernalHierarchyEntity phased = spawnRank(fixture, "abyssal_regent", new BlockPos(1, 1, 2));
            phased.setHealth(250.0F);
            InfernalHierarchyRuntime.tickAbyssalTorment(phased, helper.getLevel());
            helper.assertValueEqual(phased.hierarchyState().phaseState(), PhaseState.TELEGRAPH,
                "the resume fixture saves from inside a real telegraph window");
            final CompoundTag midPhase = save(helper, phased);
            final InfernalHierarchyEntity resumed = createRank(helper, "abyssal_regent", EntitySpawnReason.LOAD);
            fixture.track(resumed);
            resumed.load(TagValueInput.create(
                ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), midPhase
            ));
            helper.assertValueEqual(resumed.hierarchyState().phaseState(), PhaseState.TELEGRAPH,
                "a save during the telegraph resumes the telegraph rather than cancelling the phase");
            helper.assertTrue(resumed.hierarchyState().phaseCompleted(),
                "the resumed window keeps the once-per-regent latch, so the phase can never replay");
            helper.assertTrue(resumed.hierarchyState().phaseDeadline()
                    <= helper.getLevel().getGameTime() + InfernalHierarchyRules.PHASE_TELEGRAPH_TICKS,
                "the resumed telegraph deadline clamps to the thirty-tick window");
            // The reinforcement branch is parked through the one-phase-group rule so a reload fixture
            // never constructs bodies, and the due telegraph still commits its exact effects.
            resumed.setHierarchyState(resumed.hierarchyState()
                .withSummons(List.of(phased.getUUID()), helper.getLevel().getGameTime() + 100L)
                .withPhase(PhaseState.TELEGRAPH, true, 0L));
            makeDue(resumed);
            InfernalHierarchyRuntime.tick(resumed, helper.getLevel());
            helper.assertValueEqual(resumed.hierarchyState().phaseState(), PhaseState.COMMIT,
                "the resumed telegraph still commits on its own preserved deadline");
            helper.assertTrue(resumed.hasEffect(MobEffects.RESISTANCE),
                "the resumed phase applies its exact commit effects");

            final InfernalHierarchyEntity owned = spawnRank(fixture, "demon", new BlockPos(2, 1, 0));
            final UUID direct = UUID.randomUUID();
            final UUID animus = UUID.randomUUID();
            final CompoundTag ownedTag = save(helper, owned);
            final CompoundTag ownerData = ownedTag.getCompound("ForgeData").orElseGet(CompoundTag::new);
            ownerData.putString("WarlockeryCreatureOwner", direct.toString());
            ownerData.putString(InfernalPactEffects.OWNER_KEY, animus.toString());
            ownedTag.put("ForgeData", ownerData);
            final InfernalHierarchyEntity inherited = createRank(helper, "demon", EntitySpawnReason.LOAD);
            fixture.track(inherited);
            inherited.load(TagValueInput.create(
                ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), ownedTag
            ));
            helper.assertValueEqual(InfernalHierarchyRuntime.directPactOwner(inherited).orElseThrow(), direct,
                "the 1.4.0 direct owner key survives reload");
            helper.assertValueEqual(InfernalHierarchyRuntime.animusOwner(inherited).orElseThrow(), animus,
                "the conflicting legacy Animus value is preserved rather than deleted");
            final InfernalHierarchyState resolved = InfernalHierarchyRuntime.reconcileAuthority(
                inherited, inherited.hierarchyState()
            );
            helper.assertValueEqual(resolved.authorityClass(),
                InfernalHierarchyRules.AuthorityClass.DIRECT_PACT,
                "reconciliation resolves the conflict to the direct pact");
            helper.assertValueEqual(resolved.authorityId().orElseThrow(), direct,
                "the direct owner remains authoritative after reload");
            helper.succeed();
        } finally {
            fixture.close();
        }
    }

    private static CompoundTag save(final GameTestHelper helper, final InfernalHierarchyEntity entity) {
        final TagValueOutput output = TagValueOutput.createWithContext(
            ProblemReporter.DISCARDING, helper.getLevel().registryAccess()
        );
        entity.saveWithoutId(output);
        return output.buildResult().copy();
    }

    private static InfernalHierarchyEntity createRank(
        final GameTestHelper helper,
        final String id,
        final EntitySpawnReason reason
    ) {
        final Entity created = ModEntities.ALL.get(id).get().create(helper.getLevel(), reason);
        if (!(created instanceof InfernalHierarchyEntity entity)) {
            throw new IllegalStateException("The registered id must create the hierarchy adapter: " + id);
        }
        return entity;
    }

    private static void makeDue(final InfernalHierarchyEntity entity) {
        entity.setHierarchyState(entity.hierarchyState()
            .withCadence(InfernalHierarchyState.Cadence.due()));
    }

    private static InfernalHierarchyEntity spawnRank(
        final FixtureScope fixture,
        final String id,
        final BlockPos position
    ) {
        final InfernalHierarchyEntity entity = (InfernalHierarchyEntity) fixture.spawn(
            ModEntities.ALL.get(id).get(), position, EntitySpawnReason.EVENT
        );
        entity.setNoAi(true);
        entity.setDeltaMovement(Vec3.ZERO);
        final BlockPos absolute = fixture.helper.absolutePos(position);
        entity.snapTo(absolute.getX() + 0.5D, absolute.getY(), absolute.getZ() + 0.5D, 0.0F, 0.0F);
        return entity;
    }

    private static final class FixtureScope implements AutoCloseable {
        private final GameTestHelper helper;
        private final List<Entity> entities = new ArrayList<>();
        private final List<Runnable> cleanupActions = new ArrayList<>();
        private boolean closed;

        private FixtureScope(final GameTestHelper helper) {
            this.helper = helper;
        }

        private <T extends Entity> T spawn(
            final EntityType<T> type,
            final BlockPos position,
            final EntitySpawnReason reason
        ) {
            return track(helper.spawn(type, position, reason));
        }

        private <T extends Entity> T track(final T entity) {
            entities.add(entity);
            return entity;
        }

        private void placeBlock(final BlockPos position, final net.minecraft.world.level.block.state.BlockState state) {
            final net.minecraft.world.level.block.state.BlockState previous =
                helper.getLevel().getBlockState(position);
            helper.getLevel().setBlock(position, state, 3);
            onClose(() -> helper.getLevel().setBlock(position, previous, 3));
        }

        private ServerPlayer connectedPlayer(final BlockPos position) {
            final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
            final net.minecraft.network.Connection connection =
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(connection);
            final net.minecraft.server.network.CommonListenerCookie cookie =
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false);
            helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
            player.setGameMode(GameType.SURVIVAL);
            final BlockPos absolute = helper.absolutePos(position);
            player.teleportTo(absolute.getX() + 0.5D, absolute.getY(), absolute.getZ() + 0.5D);
            return track(player);
        }

        private void onClose(final Runnable action) {
            cleanupActions.add(action);
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            entities.forEach(GameTestMockPlayers::release);
            entities.clear();
            cleanupActions.forEach(Runnable::run);
            cleanupActions.clear();
        }
    }
}
