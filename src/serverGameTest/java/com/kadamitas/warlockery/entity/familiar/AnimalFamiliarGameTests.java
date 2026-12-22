package com.kadamitas.warlockery.entity.familiar;

import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.ritual.ChalkCircleLayout;
import com.kadamitas.warlockery.ritual.RitualManager;
import com.kadamitas.warlockery.util.GameTestAltars;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

public final class AnimalFamiliarGameTests {

    private AnimalFamiliarGameTests() {
    }

    // =================================================================================
    // F5: one defensive lease, two owners stay isolated, and a reload replays nothing
    // =================================================================================

    public static void familiarOwnerDefenceIsOneLeaseAndReloadNeverReplays(
        final GameTestHelper helper
    ) {
        final FixtureScope fixture = new FixtureScope(helper);
        try {
            fixture.floor(0, 2, 0, 2);
            final Map<BlockPos, BlockState> before = fixture.snapshot(
                new BlockPos(-1, -1, -1), new BlockPos(3, 4, 3));
            final AnimalFamiliarMob mine = fixture.spawnCat(new BlockPos(0, 1, 0));
            final AnimalFamiliarMob theirs = fixture.spawnToad(new BlockPos(2, 1, 0));
            final ServerPlayer owner = fixture.connectedPlayer(new BlockPos(2, 1, 2));
            CreatureBehaviorState.bind(mine, owner.getUUID());
            CreatureBehaviorState.bind(theirs, java.util.UUID.randomUUID());

            // Inside the cat's melee reach from the start, so the one intercept the lease buys is
            // taken on the tick it is opened rather than depending on a navigation race.
            final Aggressor aggressor = fixture.spawnAggressor(new BlockPos(1, 1, 0));
            aggressor.setNoAi(true);
            owner.setLastHurtByMob(aggressor);

            helper.runAfterDelay(5L, () -> {
                try {
                    helper.assertValueEqual(mine.familiarCounters().defenceLeases(), 1L,
                        "a direct legal attack on the owner yields exactly one defensive lease");
                    // An attacker already in reach spends the lease on the opening tick.
                    helper.assertValueEqual(mine.familiarCounters().meleeOpportunities(), 1L,
                        "and spends it on exactly one ordinary melee opportunity");
                    helper.assertTrue(aggressor.getLastHurtByMob() == mine,
                        "the swing landed: the attacker records this cat as what hurt it");
                    helper.assertTrue(mine.familiarState().defenceCooldownUntil() > 0L,
                        "and spending it armed the one-intercept window");

                    // The contamination the brewing bug is about: another player's familiar
                    // standing right here is not co-opted by this player's fight.
                    helper.assertValueEqual(theirs.familiarCounters().defenceLeases(), 0L,
                        "another player's familiar never takes a lease from this owner's attacker");
                    helper.assertTrue(theirs.getTarget() == null,
                        "and never acquires a target from it either");
                    helper.assertValueEqual(theirs.familiarCounters().auraPulses(), 0L,
                        "nor does it pulse an aura for an owner that is not loaded for it");
                } catch (final RuntimeException | Error failure) {
                    fixture.close();
                    throw failure;
                }
            });

            helper.runAfterDelay(60L, () -> {
                try {
                    helper.assertValueEqual(mine.familiarCounters().defenceLeases(), 1L,
                        "one attack event yields one lease and never a stream of them");
                    // Exactly one, not "at most one". At most one is satisfied by none, which is
                    // how a defence that never connected would have passed this fixture.
                    helper.assertValueEqual(mine.familiarCounters().meleeOpportunities(), 1L,
                        "a lease is exactly one ordinary melee opportunity, never a chain");
                    helper.assertTrue(mine.familiarCounters().auraPulses() > 0L,
                        "the bound cat keeps pulsing its own owner's frozen Luck aura throughout");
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
                    helper.assertValueEqual(mine.familiarCounters().defenceLeases(), 1L,
                        "ninety-five ticks beside its attacker bought exactly one lease, not ninety");
                    helper.assertValueEqual(mine.familiarCounters().meleeOpportunities(), 1L,
                        "and exactly one ordinary melee opportunity came out of it");

                    final TagValueOutput output = TagValueOutput.createWithContext(
                        ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
                    mine.saveWithoutId(output);
                    final var saved = output.buildResult().copy();
                    // The saved NBT carries the original UUID, so the original must be discarded
                    // before the copy is created or the level silently rejects the duplicate.
                    mine.discard();
                    final AnimalFamiliarMob reloaded = (AnimalFamiliarMob)
                        ModEntities.ALL.get("familiar_cat").get()
                            .create(helper.getLevel(), EntitySpawnReason.LOAD);
                    helper.assertTrue(reloaded != null,
                        "the registered type must recreate the saved familiar");
                    reloaded.load(TagValueInput.create(
                        ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved));
                    fixture.track(reloaded);

                    helper.assertValueEqual(reloaded.familiarState().phase(),
                        AnimalFamiliarState.Phase.NONE,
                        "no signature action resumes across the seam, so no attack can replay");
                    helper.assertTrue(reloaded.familiarState().defenceTargetId().isEmpty(),
                        "no defence lease survives a reload");
                    helper.assertTrue(reloaded.getTarget() == null, "no live target survives a load");
                    helper.assertValueEqual(reloaded.familiarCounters().meleeOpportunities(), 0L,
                        "a reloaded familiar has taken no swing merely because time passed");
                    helper.assertTrue(CreatureBehaviorState.isOwnedBy(reloaded, owner.getUUID()),
                        "the binding itself does survive the reload");
                    helper.assertValueEqual(reloaded.creatureKind(), CreatureKind.CAT,
                        "and it comes back as the same species it was saved as");
                    fixture.assertUnchanged(before);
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

    public static void familiarBindingConvertsVanillaCatAndFrogTransactionally(final GameTestHelper helper) {
        final FixtureScope fixture = new FixtureScope(helper);
        try {
            fixture.floor(0, 4, 0, 2);
            final ServerPlayer caster = fixture.connectedPlayer(new BlockPos(0, 1, 0));
            final Cat cat = fixture.track(EntityTypes.CAT.create(helper.getLevel(), EntitySpawnReason.EVENT));
            final Frog frog = fixture.track(EntityTypes.FROG.create(helper.getLevel(), EntitySpawnReason.EVENT));
            helper.assertTrue(cat != null && frog != null, "vanilla conversion sources must construct");
            cat.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 1, 0))));
            frog.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 0))));
            cat.setCustomName(net.minecraft.network.chat.Component.empty().append("Blackthorn"));
            cat.setCustomNameVisible(true);
            cat.setBaby(true);
            cat.tame(caster);
            final java.util.UUID catSourceId = cat.getUUID();
            final java.util.UUID frogSourceId = frog.getUUID();
            helper.getLevel().addFreshEntity(cat);
            helper.getLevel().addFreshEntity(frog);

            helper.assertTrue(AnimalFamiliarMob.bind(helper.getLevel(), cat, caster, 2_400),
                "an eligible caster-owned vanilla cat converts");
            helper.assertTrue(AnimalFamiliarMob.bind(helper.getLevel(), frog, caster, 2_400),
                "an eligible vanilla frog converts");

            final AnimalFamiliarMob replacementCat = helper.getLevel()
                .getEntitiesOfClass(AnimalFamiliarMob.class, cat.getBoundingBox().inflate(2.0),
                    mob -> mob.creatureKind() == CreatureKind.CAT).stream()
                .findFirst().orElseThrow();
            final AnimalFamiliarMob replacementToad = helper.getLevel()
                .getEntitiesOfClass(AnimalFamiliarMob.class, frog.getBoundingBox().inflate(2.0),
                    mob -> mob.creatureKind() == CreatureKind.TOAD).stream()
                .findFirst().orElseThrow();
            fixture.track(replacementCat);
            fixture.track(replacementToad);
            helper.assertFalse(cat.isAlive(), "the cat source is discarded only after replacement addition");
            helper.assertFalse(frog.isAlive(), "the frog source is discarded only after replacement addition");
            helper.assertFalse(replacementCat.getUUID().equals(catSourceId), "cat replacement receives a new UUID");
            helper.assertFalse(replacementToad.getUUID().equals(frogSourceId), "toad replacement receives a new UUID");
            helper.assertValueEqual(replacementCat.getCustomName().getString(), "Blackthorn", "custom name transfers");
            helper.assertTrue(replacementCat.isCustomNameVisible(), "name visibility transfers");
            helper.assertTrue(replacementCat.isBaby(), "baby state transfers");
            helper.assertValueEqual(CreatureBehaviorState.owner(replacementCat).orElseThrow(), caster.getUUID(),
                "converted cat belongs to the caster");
            helper.assertValueEqual(CreatureBehaviorState.owner(replacementToad).orElseThrow(), caster.getUUID(),
                "converted frog becomes the caster's toad");
            // The rite scans its full five-block radius. Retire the successful subjects before
            // each refusal case so that the assertion addresses that exact source, not a nearer
            // already-bound familiar from the preceding transaction.
            replacementCat.discard();
            replacementToad.discard();

            final ServerPlayer foreignOwner = fixture.connectedPlayer(new BlockPos(0, 1, 2));
            final Cat foreignCat = fixture.track(EntityTypes.CAT.create(helper.getLevel(), EntitySpawnReason.EVENT));
            foreignCat.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 1, 2))));
            foreignCat.tame(foreignOwner);
            helper.getLevel().addFreshEntity(foreignCat);
            helper.assertFalse(AnimalFamiliarMob.bind(helper.getLevel(), foreignCat, caster, 2_400),
                "another player's tame cat is rejected");
            helper.assertTrue(foreignCat.isAlive(), "rejected foreign cat remains alive");
            helper.assertValueEqual(foreignCat.getOwnerReference().getUUID(), foreignOwner.getUUID(),
                "rejection preserves the foreign owner");

            final Frog passenger = fixture.track(EntityTypes.FROG.create(helper.getLevel(), EntitySpawnReason.EVENT));
            passenger.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 2))));
            helper.getLevel().addFreshEntity(passenger);
            passenger.startRiding(foreignCat, true, true);
            helper.assertFalse(AnimalFamiliarMob.bind(helper.getLevel(), passenger, caster, 2_400),
                "a passenger transfer is rejected");
            helper.assertTrue(passenger.isAlive() && passenger.isPassenger(),
                "rejected passenger source remains alive and attached");

            final AnimalFamiliarMob foreignFamiliar = fixture.spawnCat(new BlockPos(0, 1, 2));
            helper.assertTrue(CreatureBehaviorState.bind(foreignFamiliar, foreignOwner.getUUID()),
                "fixture familiar starts bound to the other player");
            helper.assertFalse(AnimalFamiliarMob.bind(
                helper.getLevel(), foreignFamiliar, caster, 2_400),
                "an existing foreign familiar cannot be rebound");
            helper.assertValueEqual(CreatureBehaviorState.owner(foreignFamiliar).orElseThrow(),
                foreignOwner.getUUID(), "failed rebind preserves the existing familiar owner");

            final Frog failedAddition = fixture.track(
                EntityTypes.FROG.create(helper.getLevel(), EntitySpawnReason.EVENT));
            helper.assertTrue(failedAddition != null, "failed-addition source must construct");
            failedAddition.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 1))));
            failedAddition.setCustomName(net.minecraft.network.chat.Component.empty().append("Still here"));
            helper.getLevel().addFreshEntity(failedAddition);
            final java.util.UUID failedSourceId = failedAddition.getUUID();
            helper.assertFalse(AnimalFamiliarMob.bind(
                helper.getLevel(), failedAddition, caster, 2_400, _ -> false
            ), "a rejected replacement addition fails the conversion");
            helper.assertTrue(failedAddition.isAlive(), "failed replacement addition leaves its source alive");
            helper.assertValueEqual(failedAddition.getUUID(), failedSourceId,
                "failed replacement addition does not mutate source identity");
            helper.assertValueEqual(failedAddition.getCustomName().getString(), "Still here",
                "failed replacement addition leaves source data untouched");
            foreignCat.discard();
            passenger.discard();
            foreignFamiliar.discard();
            failedAddition.discard();
            beginRealBindFamiliarChargeProof(helper, fixture, caster);
        } finally {
            // The asynchronous charge proof owns fixture cleanup on both success and failure.
        }
    }

    private static void beginRealBindFamiliarChargeProof(
        final GameTestHelper helper, final FixtureScope fixture, final ServerPlayer caster
    ) {
        final BlockPos relativeCenter = new BlockPos(9, 2, 9);
        final BlockPos center = helper.absolutePos(relativeCenter);
        helper.setBlock(relativeCenter.below(), Blocks.STONE);
        helper.setBlock(relativeCenter, ModBlocks.ALL.get("circle").get());
        final var definition = RitualManager.INSTANCE.byId(
            Identifier.fromNamespaceAndPath("warlockery", "bind_familiar")
        ).orElseThrow().definition();
        ChalkCircleLayout.rings(definition.glyphs()).forEach(ring -> ring.size().offsets().forEach(offset -> {
            final BlockPos relative = relativeCenter.offset(offset);
            helper.setBlock(relative.below(), Blocks.STONE);
            helper.setBlock(relative, ModBlocks.ALL.get(ring.glyph()).get());
        }));

        final BlockPos relativeAltar = relativeCenter.east(8);
        GameTestAltars.place(helper, relativeAltar);
        helper.setBlock(relativeAltar.above(), ModBlocks.ALL.get("paradox_egg").get());
        BlockPos.betweenClosedStream(relativeAltar.below(), relativeAltar.offset(2, -1, 1))
            .forEach(position -> helper.setBlock(position, ModBlocks.ALL.get("demonheart").get()));
        helper.runAfterDelay(165L, () -> {
            try {
                final AltarBlockEntity altar = helper.getLevel().getBlockEntity(
                    helper.absolutePos(relativeAltar)) instanceof AltarBlockEntity found ? found : null;
                helper.assertTrue(altar != null && altar.isMultiblockValid(),
                    "the six-block ritual altar becomes valid");
                BlockPos.betweenClosedStream(relativeAltar, relativeAltar.offset(2, 0, 1))
                    .map(helper::absolutePos)
                    .map(helper.getLevel()::getBlockEntity)
                    .filter(AltarBlockEntity.class::isInstance)
                    .map(AltarBlockEntity.class::cast)
                    .forEach(found -> found.consumePower(found.availablePower()));
                final int ambientPower = altar.getPower();
                final int charge = 8_000;
                helper.assertValueEqual(definition.power(), charge, "binding a familiar costs 8000 power");
                helper.assertValueEqual(altar.receivePower(charge), charge,
                    "the altar accepts exactly one bind-familiar charge");
                final int fundedPower = ambientPower + charge;

                final BlockPos casterSpot = relativeCenter.west(2);
                final BlockPos ownerSpot = relativeCenter.south(9);
                helper.setBlock(casterSpot.below(), Blocks.STONE);
                helper.setBlock(ownerSpot.below(), Blocks.STONE);
                final BlockPos casterFeet = helper.absolutePos(casterSpot);
                caster.teleportTo(casterFeet.getX() + 0.5, casterFeet.getY(), casterFeet.getZ() + 0.5);
                final Cat foreign = fixture.track(
                    EntityTypes.CAT.create(helper.getLevel(), EntitySpawnReason.EVENT));
                foreign.setPos(Vec3.atBottomCenterOf(center));
                final ServerPlayer owner = fixture.connectedPlayer(ownerSpot);
                foreign.tame(owner);
                helper.getLevel().addFreshEntity(foreign);
                final List<ItemEntity> offerings = new ArrayList<>();
                for (final ItemStack offering : List.of(
                    new ItemStack(ModItems.ALL.get("ingredient_tear_of_the_goddess").get()),
                    new ItemStack(ModItems.ALL.get("ingredient_odour_of_purity").get()),
                    new ItemStack(ModItems.ALL.get("ingredient_whiff_of_magic").get()),
                    new ItemStack(net.minecraft.world.item.Items.DIAMOND),
                    new ItemStack(ModItems.ALL.get("ingredient_infernal_blood").get())
                )) {
                    final ItemEntity dropped = fixture.track(new ItemEntity(helper.getLevel(),
                        center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5, offering));
                    helper.getLevel().addFreshEntity(dropped);
                    offerings.add(dropped);
                }
                final Identifier rite = Identifier.fromNamespaceAndPath("warlockery", "bind_familiar");
                helper.assertFalse(RitualManager.INSTANCE.activate(
                    helper.getLevel(), center, caster, rite).isEmpty(),
                    "a tame cat refuses while its owner is outside the circle");
                helper.assertTrue(offerings.stream().allMatch(item -> item.isAlive() && item.getItem().getCount() == 1),
                    "a refused activation leaves all five offerings intact");
                helper.assertValueEqual(altar.getPower(), fundedPower, "refusal drains no altar power");
                helper.assertValueEqual(altar.getEscrowedPower(), 0, "refusal creates no escrow");
                foreign.discard();

                final Frog source = fixture.track(
                    EntityTypes.FROG.create(helper.getLevel(), EntitySpawnReason.EVENT));
                source.setPos(Vec3.atBottomCenterOf(center));
                source.setNoAi(true);
                source.setPermanentlyInvulnerable(true);
                helper.getLevel().addFreshEntity(source);
                final var sourceBox = source.getBoundingBox();
                helper.assertTrue(RitualManager.INSTANCE.activate(
                    helper.getLevel(), center, caster, rite).isEmpty(),
                    "the genuine bind-familiar activation starts");
                helper.assertTrue(offerings.stream().noneMatch(ItemEntity::isAlive),
                    "activation consumes exactly one of each real offering");
                helper.assertValueEqual(altar.getPower(), fundedPower,
                    "activation promises power without draining it early");
                helper.assertValueEqual(altar.getEscrowedPower(), charge,
                    "exactly one ritual power charge is escrowed");

                helper.runAfterDelay(definition.castingTime() + 1L, () -> {
                    try {
                        helper.assertFalse(source.isAlive(),
                            "normal session completion discards the converted source");
                        helper.assertValueEqual(altar.getEscrowedPower(), 0,
                            "completion settles the escrow exactly once");
                        // A 140-tick cast can span up to four 40-tick recharge scans.
                        final var display = altar.getDisplay();
                        final int recharge = Math.max(1, display.environmentalPower() / 10)
                            * display.rechargeMultiplier();
                        helper.assertTrue(altar.getPower() >= fundedPower - charge
                                && altar.getPower() <= fundedPower - charge + 4 * recharge,
                            "completion spends the 8000 escrow, allowing only ambient recharge");
                        final List<AnimalFamiliarMob> replacements = helper.getLevel().getEntitiesOfClass(
                            AnimalFamiliarMob.class, sourceBox.inflate(8.0)).stream()
                            .filter(entity -> CreatureBehaviorState.isOwnedBy(entity, caster.getUUID()))
                            .toList();
                        helper.assertValueEqual(replacements.size(), 1,
                            "completion leaves the newly bound familiar body near its source");
                        final AnimalFamiliarMob replacement = replacements.getFirst();
                        fixture.track(replacement);
                        helper.assertValueEqual(replacement.creatureKind(), CreatureKind.TOAD,
                            "the genuine frog ritual creates the existing red toad body");
                        helper.assertValueEqual(CreatureBehaviorState.owner(replacement).orElseThrow(),
                            caster.getUUID(), "the normal ritual path creates the caster's toad");
                        helper.succeed();
                    } finally {
                        fixture.close();
                    }
                });
            } catch (final RuntimeException | Error failure) {
                fixture.close();
                throw failure;
            }
        });
    }

    // ---- fixture plumbing ----

    /** The arena's disposable hostile body. Not a familiar, not owned, and legal to defend against. */
    private static final class Aggressor extends net.minecraft.world.entity.monster.zombie.Zombie {
        private Aggressor(final ServerLevel level) {
            super(net.minecraft.world.entity.EntityTypes.ZOMBIE, level);
        }

        /** The control's goal names. {@code goalSelector} is protected, so only a subclass can read it. */
        private List<String> goalNames() {
            return goalSelector.getAvailableGoals().stream()
                .map(goal -> goal.getGoal().getClass().getSimpleName())
                .toList();
        }
    }

    private static final class FixtureScope implements AutoCloseable {
        private final GameTestHelper helper;
        private final List<Entity> entities = new ArrayList<>();
        private final List<Runnable> cleanupActions = new ArrayList<>();
        private boolean closed;

        private FixtureScope(final GameTestHelper helper) {
            this.helper = helper;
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

        /**
         * Builds a body through its registered type rather than through its constructor, so the
         * "the registered id constructs the dedicated body" claim is about the registry. Calling
         * the constructor and then asserting the constructed class is what made the three original
         * assertions tautologies.
         */
        private <T extends AnimalFamiliarMob> T spawnRegistered(
            final String id,
            final Class<T> dedicated,
            final BlockPos position
        ) {
            final Entity created = ModEntities.ALL.get(id).get()
                .create(helper.getLevel(), EntitySpawnReason.EVENT);
            helper.assertTrue(created != null,
                "the registered warlockery:" + id + " must construct an entity at all");
            helper.assertValueEqual(created.getClass().getName(), dedicated.getName(),
                "the exact registered warlockery:" + id + " must construct the dedicated "
                    + dedicated.getSimpleName());
            return place(dedicated.cast(created), position);
        }

        private AnimalFamiliarMob spawnCat(final BlockPos position) {
            return spawnRegistered("familiar_cat", AnimalFamiliarMob.class, position);
        }

        private AnimalFamiliarMob spawnOwl(final BlockPos position) {
            return spawnRegistered("owl", AnimalFamiliarMob.class, position);
        }

        private AnimalFamiliarMob spawnToad(final BlockPos position) {
            return spawnRegistered("toad", AnimalFamiliarMob.class, position);
        }

        private Aggressor spawnAggressor(final BlockPos position) {
            return place(new Aggressor(helper.getLevel()), position);
        }

        /**
         * A solid floor across the given footprint at relative y zero. A cat and a toad both
         * require solid footing directly beneath the position they claim, so an arena whose bottom
         * layer is air has nothing either of them could ever claim.
         */
        private void floor(final int fromX, final int toX, final int fromZ, final int toZ) {
            for (int x = fromX; x <= toX; x++) {
                for (int z = fromZ; z <= toZ; z++) {
                    placeBlock(new BlockPos(x, 0, z), Blocks.STONE);
                }
            }
        }

        private void placeBlock(final BlockPos position, final net.minecraft.world.level.block.Block block) {
            placeBlock(position, block.defaultBlockState());
        }

        private void placeBlock(final BlockPos position, final BlockState state) {
            final BlockState previous = helper.getBlockState(position);
            helper.setBlock(position, state);
            cleanupActions.add(() -> helper.setBlock(position, previous));
        }

        private void clearTaggedHerbLandmarks(
            final BlockPos center, final int horizontalRadius, final int verticalRadius
        ) {
            for (int x = -horizontalRadius; x <= horizontalRadius; x++) {
                for (int y = -verticalRadius; y <= verticalRadius; y++) {
                    for (int z = -horizontalRadius; z <= horizontalRadius; z++) {
                        final BlockPos position = center.offset(x, y, z);
                        if (helper.getBlockState(position).is(WarlockeryTags.Blocks.TOAD_HERB_LANDMARKS)) {
                            placeBlock(position, Blocks.AIR);
                        }
                    }
                }
            }
        }

        /**
         * Every block state in a relative box, recorded so the run can be compared against it.
         * This is the honest form of the claim the deleted {@code worldEdits} counter carried.
         */
        private Map<BlockPos, BlockState> snapshot(final BlockPos first, final BlockPos second) {
            final Map<BlockPos, BlockState> states = new LinkedHashMap<>();
            for (int x = first.getX(); x <= second.getX(); x++) {
                for (int y = first.getY(); y <= second.getY(); y++) {
                    for (int z = first.getZ(); z <= second.getZ(); z++) {
                        final BlockPos relative = new BlockPos(x, y, z);
                        states.put(relative, helper.getBlockState(relative));
                    }
                }
            }
            return Map.copyOf(states);
        }

        private void assertUnchanged(final Map<BlockPos, BlockState> before) {
            before.forEach((relative, state) -> helper.assertValueEqual(
                helper.getBlockState(relative), state,
                "no familiar places, breaks, grows or fertilises anything, and " + relative
                    + " proves it against the arena rather than against a counter"));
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
