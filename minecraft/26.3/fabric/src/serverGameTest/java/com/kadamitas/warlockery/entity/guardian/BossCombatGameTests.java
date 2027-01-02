package com.kadamitas.warlockery.entity.guardian;

import com.kadamitas.warlockery.block.WickerBundleBlock;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronEntity;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import com.kadamitas.warlockery.magic.BranchTerrain;
import com.kadamitas.warlockery.magic.SymbolSpell;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.ritual.HuntsmanSummoningStructure;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Observe the first move selected by the encounter itself, from acquisition through recovery. */
public final class BossCombatGameTests {
    private static final BlockPos START = new BlockPos(12, 1, 16);

    private BossCombatGameTests() {
    }

    public static void huntCallsSixWolves(final GameTestHelper helper) {
        observePack(helper, false);
    }

    public static void huntAvoidsBlockedFlank(final GameTestHelper helper) {
        observePack(helper, true);
    }

    private static void observePack(final GameTestHelper helper, final boolean blocked) {
        final var player = challenger(helper, 12);
        final var level = helper.getLevel();
        if (blocked) {
            // A solid wall closes one flank while leaving the hunter's sight line and opposite flank clear.
            BlockPos.betweenClosedStream(START.offset(-6, 0, -7), START.offset(6, 4, -2))
                .forEach(p -> helper.setBlock(p, Blocks.STONE));
            // Obstruct the nearest primary position on the other side but leave its fallback open.
            for (int y = 0; y < 3; y++) helper.setBlock(START.south(2).above(y), Blocks.STONE);
        }
        final var hunter = (ThornedPursuerEntity) spawn(helper, "thorned_pursuer");
        final var area = new AABB(helper.absolutePos(START)).inflate(13);
        final Vec3 towardWall = Vec3.atCenterOf(helper.absolutePos(START.north()))
            .subtract(Vec3.atCenterOf(helper.absolutePos(START)));
        final int expected = blocked ? 3 : 6;
        helper.onEachTick(new Runnable() {
            private List<UUID> pack = List.of();
            private Wolf bystander;
            private int elapsed;

            @Override
            public void run() {
                final List<UUID> tracked = hunter.pursuerRuntime().escortIds();
                final var wolves = level.getEntitiesOfClass(Wolf.class, area, wolf -> wolf != bystander);
                if (pack.isEmpty()) {
                    if (tracked.isEmpty() && wolves.isEmpty()) return;
                    helper.assertValueEqual(wolves.size(), expected, "one wolf per clear flank position");
                    helper.assertValueEqual(tracked.size(), expected, "the hunter tracks the whole pack");
                    helper.assertValueEqual(tracked.stream().distinct().count(), (long) expected, "distinct wolf IDs");
                    int north = 0;
                    for (final Wolf wolf : wolves) {
                        helper.assertTrue(tracked.contains(wolf.getUUID()), "each wolf belongs to this pack");
                        helper.assertValueEqual(WarlockeryEntityData.get(wolf).getStringOr("WarlockeryHuntEscort", ""),
                            hunter.getStringUUID(), "wolf carries this hunter's ownership mark");
                        helper.assertTrue(wolf.get(DataComponents.WOLF_VARIANT).is(WolfVariants.BLACK),
                            "the horn calls black wolves");
                        helper.assertTrue(wolf.getTarget() == player, "the pack attacks the challenger");
                        final var bounds = wolf.getBoundingBox();
                        helper.assertTrue(level.noCollision(wolf, bounds) && !bounds.intersects(hunter.getBoundingBox())
                            && wolves.stream().noneMatch(other -> other != wolf && bounds.intersects(other.getBoundingBox())),
                            "each wolf arrives in its own clear space");
                        if (wolf.position().subtract(hunter.position()).dot(towardWall) > 0) north++;
                    }
                    helper.assertValueEqual(north, blocked ? 0 : 3, "wolves divide across the available flanks");
                    if (blocked) {
                        final BlockPos fallback = helper.absolutePos(START.south(2).west(2));
                        helper.assertTrue(wolves.stream().anyMatch(wolf -> wolf.blockPosition().equals(fallback)),
                            "the obstructed wolf falls back two blocks on its own flank");
                    }
                    pack = tracked;
                    return;
                }
                ++elapsed;
                if (elapsed <= 10) {
                    helper.assertValueEqual(wolves.size(), expected, "the call cannot double the pack");
                    helper.assertValueEqual(tracked, pack, "the original pack remains together");
                    helper.assertTrue(wolves.stream().allMatch(wolf -> wolf.getTarget() == player),
                        "wolves keep pursuing the player after their first AI ticks");
                    if (elapsed == 10) {
                        bystander = helper.spawn(net.minecraft.world.entity.EntityTypes.WOLF, START.west(5));
                        bystander.setNoAi(true);
                        if (blocked) hunter.kill(level);
                        else player.setGameMode(GameType.CREATIVE);
                    }
                    return;
                }
                // Allow vanilla death removal, then keep watching for a second call.
                if (elapsed < (blocked ? 34 : 13)) return;
                helper.assertTrue(tracked.isEmpty() && wolves.isEmpty()
                    && pack.stream().allMatch(id -> level.getEntity(id) == null), "the entire pack departs with the hunt");
                helper.assertTrue(bystander.isAlive(), "an unrelated wolf is left alone");
                if (elapsed >= 42) helper.succeed();
            }
        });
    }

    public static void hornNeedsSpace(final GameTestHelper helper) {
        final var player = challenger(helper, 0);
        final var level = helper.getLevel();
        final var horn = ModItems.ALL.get("hornofthehunt").get();
        final var hand = InteractionHand.MAIN_HAND;
        player.setItemInHand(hand, new ItemStack(horn));
        player.setYRot(-90F);
        final AABB area = new AABB(player.blockPosition()).inflate(8);
        helper.assertValueEqual(player.getItemInHand(hand).getMaxDamage(), 1, "a single-use horn");
        helper.assertValueEqual(horn.getUseDuration(player.getItemInHand(hand), player), 40, "a two-second call");
        BlockPos.betweenClosedStream(START.offset(-8, -1, -8), START.offset(8, -1, 8))
            .forEach(p -> helper.setBlock(p, Blocks.STONE));
        // Five clear blocks do not fit the hunter. Keep a second roof for the exact six-block clearance.
        BlockPos.betweenClosedStream(START.offset(-6, 5, -6), START.offset(6, 6, 6))
            .forEach(p -> helper.setBlock(p, Blocks.STONE));
        helper.assertValueEqual(horn.use(level, player, hand), InteractionResult.FAIL, "refuse a low ceiling");
        helper.assertTrue(player.getItemInHand(hand).is(horn), "a failed call retains the horn");
        helper.assertTrue(level.getEntitiesOfClass(ThornedPursuerEntity.class, area).isEmpty(),
            "a blocked horn cannot create a hunter");

        BlockPos.betweenClosedStream(START.offset(-6, 5, -6), START.offset(6, 5, 6))
            .forEach(p -> helper.setBlock(p, Blocks.AIR));
        helper.assertValueEqual(horn.use(level, player, hand), InteractionResult.SUCCESS, "six clear blocks suffice");
        player.stopUsingItem();
        helper.assertTrue(player.getItemInHand(hand).is(horn) && level.getEntitiesOfClass(
            ThornedPursuerEntity.class, area).isEmpty(), "interruption costs nothing and summons nothing");
        helper.assertValueEqual(horn.use(level, player, hand), InteractionResult.SUCCESS, "start another call");
        helper.setBlock(START.above(5), Blocks.STONE);
        horn.finishUsingItem(player.getItemInHand(hand), level, player);
        player.stopUsingItem();
        helper.assertTrue(player.getItemInHand(hand).is(horn) && level.getEntitiesOfClass(
            ThornedPursuerEntity.class, area).isEmpty(), "clearance is checked again at the end of the call");
        helper.setBlock(START.above(5), Blocks.AIR);
        helper.assertValueEqual(horn.use(level, player, hand), InteractionResult.SUCCESS, "finish an open call");
        horn.finishUsingItem(player.getItemInHand(hand), level, player);
        player.stopUsingItem();
        helper.assertTrue(player.getItemInHand(hand).isEmpty(), "a successful survival call spends the horn");
        final var hunters = level.getEntitiesOfClass(ThornedPursuerEntity.class, area);
        helper.assertValueEqual(hunters.size(), 1, "one hunter answers the horn");
        final var hunter = hunters.getFirst();
        final int dx = hunter.blockPosition().getX() - player.blockPosition().getX();
        final int dz = hunter.blockPosition().getZ() - player.blockPosition().getZ();
        helper.assertTrue(Math.abs(dx) >= 2 && Math.abs(dx) <= 8 && Math.abs(dz) >= 2 && Math.abs(dz) <= 8,
            "on open ground the hunter rolls both axes around the caller");
        helper.assertValueEqual(hunter.getHealth(), hunter.getMaxHealth() / 4.0F, "the entrance starts at quarter health");
        helper.assertFalse(hunter.hurtServer(level, hunter.damageSources().generic(), 2.0F),
            "the hunter is invulnerable during its explosive entrance");
        helper.assertValueEqual(hunter.getY(), player.getY(), "the hunter starts on solid ground");
        helper.assertTrue(level.noCollision(hunter, hunter.getBoundingBox()), "the hunter fits beneath the roof");
        helper.succeed();
    }

    public static void circleNeedsSpace(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final BlockPos center = helper.absolutePos(START);
        final var wicker = ModBlocks.ALL.get("wickerbundle").get().defaultBlockState()
            .setValue(WickerBundleBlock.BLOODIED, true);
        challenger(helper, 9);
        BlockPos.betweenClosedStream(START.offset(-5, 5, -5), START.offset(5, 5, 5))
            .forEach(p -> helper.setBlock(p, Blocks.STONE));
        HuntsmanSummoningStructure.positions(center).forEach(p -> level.setBlockAndUpdate(p, wicker));
        helper.assertFalse(HuntsmanSummoningStructure.summon(level, center),
            "a five-block ceiling is too low for the hunter");
        helper.assertValueEqual(HuntsmanSummoningStructure.completedBundles(level, center), 4,
            "a blocked summon leaves every bloodied bundle in place");
        // A single empty column still clips the hunter's shoulders.
        helper.setBlock(START.offset(2, 5, 2), Blocks.AIR);
        helper.assertTrue(HuntsmanSummoningStructure.spawnPoint(level, center).isEmpty(),
            "the full footprint must clear the ceiling");
        BlockPos.betweenClosedStream(START.offset(1, 5, 1), START.offset(3, 5, 3))
            .forEach(p -> helper.setBlock(p, Blocks.AIR));
        helper.assertTrue(HuntsmanSummoningStructure.summon(level, center), "a clear site permits the summon");
        helper.assertValueEqual(HuntsmanSummoningStructure.completedBundles(level, center), 0,
            "the circle spends its bundles at a successful spawn");
        checkSpawn(helper, center);
    }

    public static void effigyNeedsSpace(final GameTestHelper helper) {
        final var player = challenger(helper, 9);
        final var level = helper.getLevel();
        final BlockPos foot = helper.absolutePos(START);
        final var wicker = ModBlocks.ALL.get("wickerbundle").get().defaultBlockState()
            .setValue(WickerBundleBlock.BLOODIED, true);
        BlockPos.betweenClosedStream(START.offset(-5, 5, -5), START.offset(5, 5, 5))
            .forEach(p -> helper.setBlock(p, Blocks.STONE));
        for (int y = 0; y < 7; y++) {
            final int arm = y >= 2 && y <= 4 ? 1 : 0;
            for (int x = -arm; x <= 1 + arm; x++) helper.setBlock(START.offset(x, y, 0), wicker);
        }
        final var hit = new BlockHitResult(Vec3.atCenterOf(foot), Direction.UP, foot, false);
        helper.assertFalse(BranchTerrain.cast(SymbolSpell.KINDLE, player, hit, 1),
            "do not light the effigy without room for the boss");
        helper.assertTrue(level.getBlockState(foot).equals(wicker), "a blocked effigy is untouched");
        BlockPos.betweenClosedStream(START.offset(1, 5, 1), START.offset(3, 5, 3))
            .forEach(p -> helper.setBlock(p, Blocks.AIR));
        helper.assertTrue(BranchTerrain.cast(SymbolSpell.KINDLE, player, hit, 1),
            "the branch awakens the effigy once the opening is wide enough");
        helper.assertFalse(level.getBlockState(foot).equals(wicker), "a successful cast consumes the effigy base");
        final var hunter = level.getEntitiesOfClass(ThornedPursuerEntity.class, new AABB(foot).inflate(7)).getFirst();
        helper.assertValueEqual(hunter.getHealth(), hunter.getMaxHealth() / 4.0F, "Kindle starts the wicker awakening");
        checkSpawn(helper, foot);
    }

    private static void checkSpawn(final GameTestHelper helper, final BlockPos center) {
        final var level = helper.getLevel();
        final var hunters = level.getEntitiesOfClass(ThornedPursuerEntity.class, new AABB(center).inflate(7));
        helper.assertValueEqual(hunters.size(), 1, "one hunter answers the call");
        final var hunter = hunters.getFirst();
        helper.assertValueEqual(hunter.getBbWidth(), 1.8F, "hunter width");
        helper.assertValueEqual(hunter.getBbHeight(), 5.4F, "hunter height");
        helper.assertTrue(level.noCollision(hunter, hunter.getBoundingBox()), "the hunter stands clear of all blocks");
        helper.succeed();
    }

    public static void cleaveExposesRecovery(final GameTestHelper helper) {
        final var player = challenger(helper, 2);
        observe(helper, huntsman(helper), player, BossMove.HUNT_CLEAVE, false);
    }

    public static void skewerKeepsWarnedLane(final GameTestHelper helper) {
        final var player = challenger(helper, 7);
        // Nearby wildlife cannot take the horn call from a visible player.
        helper.spawn(net.minecraft.world.entity.EntityTypes.SHEEP, START.north(2)).setNoAi(true);
        observe(helper, huntsman(helper), player, BossMove.HUNT_THROW, true);
    }

    public static void spearRequiresContact(final GameTestHelper helper) {
        testSpearFlight(helper, false);
    }

    public static void spearStopsAtCover(final GameTestHelper helper) {
        testSpearFlight(helper, true);
    }

    private static void testSpearFlight(final GameTestHelper helper, final boolean covered) {
        final var player = challenger(helper, 7);
        final var hunter = huntsman(helper);
        final float full = player.getHealth();
        final var action = hunter.bossAction();
        final BlockPos wall = START.east(3);
        final int wallHeight = covered ? 3 : 2;
        helper.onEachTick(new Runnable() {
            private HuntSpear shot;

            @Override
            public void run() {
                if (shot == null) {
                    helper.assertValueEqual(player.getHealth(), full, "a spear must travel before dealing damage");
                    if (!action.released()) return;
                    helper.assertValueEqual(action.move(), BossMove.HUNT_THROW, "open with the ranged throw");
                    final var spears = helper.getLevel().getEntitiesOfClass(HuntSpear.class,
                        hunter.getBoundingBox().inflate(6), spear -> spear.getOwner() == hunter);
                    helper.assertValueEqual(spears.size(), 1, "the hunter released one spear");
                    shot = spears.getFirst();
                    final double releaseHeight = shot.getY() - hunter.getY();
                    helper.assertTrue(releaseHeight >= 3.45 && releaseHeight <= 3.6,
                        "the giant casts overhand at shoulder height, got " + releaseHeight);
                    helper.assertTrue(shot.pickup == HuntSpear.Pickup.DISALLOWED, "the throw cannot award an item");
                    // After release the same arc clears a two-block wall but strikes a three-block wall.
                    for (int y = 0; y < wallHeight; y++) helper.setBlock(wall.above(y), Blocks.TARGET);
                    return;
                }
                if (!shot.isRemoved()) {
                    helper.assertTrue(shot.tickCount < 10, "the spear resolves in a single short flight");
                    return;
                }
                helper.assertTrue(shot.tickCount > 1, "the spear travelled away from its owner before impact");
                if (covered) {
                    helper.assertValueEqual(player.getHealth(), full, "solid cover stops the throw");
                    for (int y = 0; y < wallHeight; y++) {
                        final var state = helper.getBlockState(wall.above(y));
                        helper.assertTrue(state.is(Blocks.TARGET) && state.getValue(BlockStateProperties.POWER) == 0,
                            "a spear cannot break or power the target block");
                    }
                } else {
                    final var source = player.getLastDamageSource();
                    helper.assertTrue(source != null && source.getDirectEntity() == shot && source.getEntity() == hunter,
                        "the spear owns the impact and the hunter receives attribution");
                    final float loss = full - player.getHealth();
                    helper.assertTrue(loss > 0, "a stationary target takes projectile damage");
                    if (helper.getLevel().getDifficulty() == Difficulty.NORMAL) {
                        helper.assertTrue(loss >= 10 && loss <= 11, "normal unarmored damage was " + loss);
                    }
                }
                helper.succeed();
            }
        });
    }

    public static void netSlowsAtHalfHealth(final GameTestHelper helper) {
        final var player = challenger(helper, 5);
        final var hunter = huntsman(helper);
        hunter.setHealth(hunter.getMaxHealth() / 2);
        observe(helper, hunter, player, BossMove.HUNT_SNARE, false);
    }

    public static void brambleRootsCanBeDodged(final GameTestHelper helper) {
        final var player = challenger(helper, 5);
        player.setOnGround(true);
        final var colossus = (BrambleColossusEntity) spawn(helper, "bramble_colossus");
        challengeAfterSpawn(helper, colossus, player);
        observe(helper, colossus, player, BossMove.BRAMBLE_ROOTS, true);
    }

    public static void sentinelChimeCanBeDodged(final GameTestHelper helper) {
        final var player = challenger(helper, 5);
        // A wild Sentinel can engage a player. The ritual-bound variant protects players.
        final var sentinel = (IronboundSentinelEntity) spawn(helper, "ironbound_sentinel");
        challengeAfterSpawn(helper, sentinel, player);
        observe(helper, sentinel, player, BossMove.SENTINEL_CHIME, true);
    }

    private static void challengeAfterSpawn(final GameTestHelper helper, final Mob guardian, final ServerPlayer player) {
        // Give the guardian time to establish its post before provoking it.
        helper.runAfterDelay(4, () -> helper.assertTrue(
            guardian.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 3),
            "the guardian registers a direct challenge"));
    }

    public static void statueSlamCanBeDodged(final GameTestHelper helper) {
        final var player = challenger(helper, 5);
        final var warden = (GoblinPatronEntity) spawn(helper, "forgewarden");
        warden.beginStatueChallenge();
        observe(helper, warden, player, BossMove.FORGE_SLAM, true);
    }

    public static void stonebrokerDeadeyeCanBeDodged(final GameTestHelper helper) {
        final var player = challenger(helper, 10);
        final var broker = (GoblinPatronEntity) spawn(helper, "stonebroker");
        broker.beginStatueChallenge();
        observeArcher(helper, broker, player, BossMove.BROKER_DEADEYE, true);
    }

    public static void stonebrokerFanFiresThreeArrows(final GameTestHelper helper) {
        final var player = challenger(helper, 4);
        final var broker = (GoblinPatronEntity) spawn(helper, "stonebroker");
        broker.beginStatueChallenge();
        observeArcher(helper, broker, player, BossMove.BROKER_FAN, false);
    }

    public static void hostileStonebrokerUsesBow(final GameTestHelper helper) {
        final var player = challenger(helper, 9);
        final var broker = (GoblinPatronEntity) spawn(helper, "stonebroker");
        helper.assertTrue(broker.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 3),
            "the trading Stonebroker registers the challenge");
        observeArcher(helper, broker, player, BossMove.BROKER_DEADEYE, false);
    }

    private static void observeArcher(
        final GameTestHelper helper, final GoblinPatronEntity broker, final ServerPlayer player,
        final BossMove move, final boolean dodge
    ) {
        final var level = helper.getLevel();
        final var action = broker.bossAction();
        final float full = player.getHealth();
        final boolean fan = move == BossMove.BROKER_FAN;
        // A missed shot should stay inside this fixture. Test a point-blank attack before
        // the special itself locks out ordinary attacks.
        BlockPos.betweenClosedStream(START.offset(13, 0, -7), START.offset(13, 2, 7))
            .forEach(p -> helper.setBlock(p, Blocks.STONE));
        final Vec3 origin = player.position();
        teleport(player, broker.position().add(1, 0, 0));
        helper.assertFalse(broker.doHurtTarget(level, player), "the archer refuses a direct melee attack");
        teleport(player, origin);
        helper.onEachTick(new Runnable() {
            private Vec3 aim;
            private List<Arrow> released = List.of();

            @Override
            public void run() {
                if (released.isEmpty()) {
                    helper.assertValueEqual(player.getHealth(), full, "only a flying arrow can hurt the player");
                    if (!action.active()) {
                        helper.assertTrue(aim == null, "the draw was cancelled early");
                        return;
                    }
                    helper.assertValueEqual(action.move(), move, "choose bow shot by distance");
                    helper.assertValueEqual(action.targetId(), player.getUUID(), "aim at the challenger");
                    if (aim == null) aim = action.aim();
                    helper.assertValueEqual(action.aim(), aim, "hold the original aim through the draw");
                    final Vec3 forward = action.direction();
                    if (dodge && action.age() == move.windup() / 2) {
                        teleport(player, aim.add(-forward.z * 4, 0, forward.x * 4));
                    }
                    final var arrows = level.getEntitiesOfClass(Arrow.class, broker.getBoundingBox().inflate(12),
                        arrow -> arrow.getOwner() == broker);
                    if (action.age() < move.windup()) {
                        helper.assertTrue(arrows.isEmpty(), "no arrow before release");
                        return;
                    }
                    helper.assertValueEqual(action.age(), fan ? 24 : 22, "release at the end of the draw");
                    helper.assertValueEqual(arrows.size(), fan ? 3 : 1, "one owned arrow per marked direction");
                    final double[] angles = arrows.stream().mapToDouble(arrow -> {
                        final Vec3 v = arrow.getDeltaMovement();
                        return Math.toDegrees(Math.atan2(v.x * forward.z - v.z * forward.x, v.dot(forward)));
                    }).sorted().toArray();
                    for (int i = 0; i < angles.length; i++) {
                        final int expected = fan ? (i - 1) * 21 : 0;
                        helper.assertTrue(Math.abs(angles[i] - expected) < 1,
                            "expected arrow bearing " + expected + " degrees, got " + angles[i]);
                    }
                    released = arrows;
                    return;
                }
                if (dodge) {
                    helper.assertValueEqual(player.getHealth(), full, "the arrow misses the sidestep");
                    if (!action.active()) helper.succeed();
                } else if (player.getHealth() < full) {
                    final var source = player.getLastDamageSource();
                    helper.assertTrue(source != null && source.getEntity() == broker
                        && released.contains(source.getDirectEntity()), "the released arrow caused the damage");
                    helper.succeed();
                } else {
                    helper.assertTrue(action.active(), "the aimed shot missed a stationary challenger");
                }
            }
        });
    }

    public static void tidefiendCrashCanBeDodged(final GameTestHelper helper) {
        final var player = challenger(helper, 5);
        final var tidefiend = (InfernalHierarchyEntity) spawn(helper, "emberhorn_archfiend");
        helper.assertTrue(tidefiend.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 3),
            "a player can challenge the Arch Tidefiend");
        observe(helper, tidefiend, player, BossMove.TIDEFIEND_CRASH, true);
    }

    private static <T extends Mob & BossFighter> void observe(
        final GameTestHelper helper, final T boss, final ServerPlayer player, final BossMove move,
        final boolean sidestep
    ) {
        final BossAction action = boss.bossAction();
        final float full = player.getHealth();
        helper.onEachTick(new Runnable() {
            private Vec3 locked;
            private int previous = -1;
            private float after = full;

            @Override
            public void run() {
                if (previous == move.total() - 1) {
                    helper.assertFalse(action.active() || action.pose(0).active(), move + " clears at the end of recovery");
                    helper.assertValueEqual(player.getHealth(), after, move + " cannot chain into an instant hit");
                    helper.succeed();
                    return;
                }
                if (!action.active()) {
                    helper.assertTrue(locked == null, move + " ended early at " + previous);
                    helper.assertValueEqual(player.getHealth(), full, move + " was preempted by an ordinary hit");
                    return;
                }
                helper.assertValueEqual(action.move(), move, "encounter selects the expected opening");
                final int age = action.age();
                if (locked == null) {
                    helper.assertValueEqual(action.targetId(), player.getUUID(), "the player is the challenger");
                    locked = action.aim();
                    helper.assertTrue(locked.distanceToSqr(player.position()) < 0.01, "commit to the current player position");
                }
                helper.assertValueEqual(age, previous + 1, move + " progresses once per server tick");
                previous = age;
                helper.assertValueEqual(action.aim(), locked, move + " must not track a dodge");
                if (age == move.windup() / 2) {
                    final var pose = action.pose(0.5F);
                    helper.assertTrue(pose.move() == move && pose.windup() > 0 && pose.windup() < 1 && pose.strike() == 0,
                        move + " announces the windup before the strike");
                    if (sidestep) {
                        // Cross the actual lane regardless of test structure rotation. A chime dodge must
                        // keep the player in the guard's ward or the encounter legitimately cancels.
                        final var forward = action.direction();
                        final double step = move == BossMove.SENTINEL_CHIME ? 2.25D : 4.0D;
                        teleport(player, locked.add(-forward.z * step, 0, forward.x * step));
                        if (move == BossMove.SENTINEL_CHIME) {
                            helper.assertTrue(IronboundSentinelRules.withinReach(boss.distanceToSqr(player)),
                                "the sidestep is inside Sentinel reach");
                        }
                    }
                }
                if (move == BossMove.HUNT_THROW && age <= move.windup()) {
                    final var spears = helper.getLevel().getEntitiesOfClass(HuntSpear.class,
                        boss.getBoundingBox().inflate(6), shot -> shot.getOwner() == boss
                            && shot.getType() == ModEntities.HUNT_SPEAR.get());
                    if (!action.released()) {
                        helper.assertTrue(spears.isEmpty(), "the spear stays in hand until release");
                    } else {
                        helper.assertValueEqual(age, 24, "the hunter releases on tick 24");
                        helper.assertValueEqual(spears.size(), 1, "the hunter throws one spear");
                        final var velocity = spears.getFirst().getDeltaMovement();
                        final var heading = velocity.multiply(1, 0, 1).normalize();
                        helper.assertTrue(heading.dot(action.direction()) > 0.99,
                            "the thrown spear follows the marked lane after a sidestep");
                    }
                }
                if (age < move.windup()) {
                    helper.assertValueEqual(player.getHealth(), full, move + " cannot damage during windup");
                    helper.assertFalse(player.hasEffect(MobEffects.SLOWNESS), move + " cannot slow during windup");
                } else if (age == move.windup()) {
                    helper.assertTrue(action.released(), move + " reaches its release on schedule");
                    after = player.getHealth();
                    if (sidestep) {
                        helper.assertTrue(after == full && !player.isOnFire() && !player.hasEffect(MobEffects.SLOWNESS),
                            move + " misses the sidestepping player");
                    } else {
                        helper.assertTrue(after < full && player.getLastHurtByMob() == boss,
                            move + " deals damage from the boss on release");
                        if (move == BossMove.HUNT_SNARE) {
                            helper.assertTrue(player.hasEffect(MobEffects.SLOWNESS), "the net slows its trapped quarry");
                        }
                    }
                    // Prevent vanilla invulnerability from hiding a second hit.
                    player.damageCooldownTime = 0;
                }
                if (age == move.windup() + move.strike()) {
                    helper.assertTrue(action.recovering(), move + " must have a punishable recovery");
                    teleport(player, boss.position().add(1.6, 0, 0));
                    if (boss instanceof ThornedPursuerEntity || boss instanceof BrambleColossusEntity) {
                        final float before = boss.getHealth();
                        boss.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 4);
                        helper.assertTrue(boss.getHealth() < before, move + " leaves the boss open to a counterattack");
                    }
                }
                helper.assertValueEqual(player.getHealth(), after, move + " cannot double-hit or punish a recovery counter");
            }
        });
    }

    public static void cancelForCreativePlayer(final GameTestHelper helper) {
        interrupt(helper, false);
    }

    public static void deathStopsPendingStrike(final GameTestHelper helper) {
        interrupt(helper, true);
    }

    private static void interrupt(final GameTestHelper helper, final boolean lethal) {
        final ServerPlayer player = challenger(helper, 2);
        final ThornedPursuerEntity hunter = huntsman(helper);
        final BossAction action = hunter.bossAction();
        final float before = player.getHealth();
        helper.onEachTick(new Runnable() {
            private int interrupted;

            @Override
            public void run() {
                helper.assertValueEqual(player.getHealth(), before, "no damage after the hunt is interrupted");
                if (interrupted > 0) {
                    helper.assertFalse(action.released(), "an interrupted hunt must never release a hit");
                    if (!lethal) helper.assertFalse(action.active(), "a creative player is no longer valid quarry");
                    if (++interrupted > BossMove.HUNT_CLEAVE.total()) {
                        helper.assertFalse(action.active() || action.pose(0).active(), "clear interrupted attacks");
                        helper.succeed();
                    }
                } else if (action.move() == BossMove.HUNT_CLEAVE && action.age() == BossMove.HUNT_CLEAVE.windup() / 2) {
                    if (lethal) {
                        hunter.kill(helper.getLevel());
                        helper.assertFalse(hunter.isAlive(), "the hunter died during windup");
                    } else {
                        player.setGameMode(GameType.CREATIVE);
                        helper.assertTrue(player.isCreative(), "the challenger is now protected");
                    }
                    interrupted = 1;
                }
            }
        });
    }

    private static Mob spawn(final GameTestHelper helper, final String id) {
        return (Mob) helper.spawn(ModEntities.ALL.get(id).get(), START, EntitySpawnReason.EVENT);
    }

    private static ThornedPursuerEntity huntsman(final GameTestHelper helper) {
        final var hunter = (ThornedPursuerEntity) spawn(helper, "thorned_pursuer");
        // Isolate the hunter's damage from that of his wolf escorts.
        hunter.escortCooldown = ThornedPursuerRules.ESCORT_COOLDOWN;
        return hunter;
    }

    private static ServerPlayer challenger(final GameTestHelper helper, final int range) {
        BlockPos.betweenClosedStream(START.offset(-6, -1, -7), START.offset(13, -1, 7))
            .forEach(p -> helper.setBlock(p, Blocks.STONE));
        // A real player can change game modes during windup. Vanilla mocks pin their initial game mode.
        final var server = helper.getLevel().getServer();
        final UUID id = UUID.randomUUID();
        final var player = new ServerPlayer(server, helper.getLevel(),
            new GameProfile(id, "duel_" + id.toString().substring(0, 8)), ClientInformation.createDefault());
        final var connection = new Connection(PacketFlow.SERVERBOUND);
        final var channel = new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
        GameTestCleanup.add(helper, passed -> {
            GameTestMockPlayers.disconnect(player);
            channel.finishAndReleaseAll();
        });
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        player.setGameMode(GameType.SURVIVAL);
        player.getFoodData().setFoodLevel(16);
        teleport(player, Vec3.atBottomCenterOf(helper.absolutePos(START.east(range))));
        return player;
    }

    private static void teleport(final ServerPlayer player, final Vec3 point) {
        player.teleportTo(point.x, point.y, point.z);
        player.setDeltaMovement(Vec3.ZERO);
    }
}
