package com.kadamitas.warlockery.entity.infernal;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.infernal.ImpLifeRules.Authority;
import com.kadamitas.warlockery.item.InfernalPactEffects;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

public final class ImpGameTests {
    private ImpGameTests() {
    }

    public static void impFamiliarBindRecallAndOwnerConflictRemainExact(final GameTestHelper helper) {
        final FixtureScope fixture = new FixtureScope(helper);
        try {
            final ImpEntity imp = spawnImp(fixture, new BlockPos(1, 1, 1));
            final ServerPlayer ownerA = fixture.connectedPlayer(new BlockPos(1, 1, 2));
            final ServerPlayer strangerB = fixture.connectedPlayer(new BlockPos(2, 1, 2));
            ownerA.experienceLevel = 30;
            strangerB.experienceLevel = 30;
            ownerA.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ModItems.ALL.get("ingredient_contract").get(), 1));
            com.kadamitas.warlockery.item.SympatheticBinding.from(ownerA).write(ownerA.getMainHandItem());
            helper.assertTrue(imp.mobInteract(ownerA, InteractionHand.MAIN_HAND).consumesAction(),
                "the binding fixture binds the imp to player A");

            strangerB.setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(ModItems.ALL.get("ingredient_contract").get(), 1));
            com.kadamitas.warlockery.item.SympatheticBinding.from(strangerB).write(strangerB.getMainHandItem());
            helper.assertFalse(imp.mobInteract(strangerB, InteractionHand.MAIN_HAND).consumesAction(),
                "a differently owned imp refuses a second binding");
            helper.assertValueEqual(strangerB.experienceLevel, 30,
                "the refused contract consumes no levels");
            helper.assertValueEqual(strangerB.getMainHandItem().getCount(), 1,
                "the refused contract consumes no item");
            helper.assertValueEqual(CreatureBehaviorState.owner(imp).orElseThrow(), ownerA.getUUID(),
                "the original owner key survives the conflicting attempt untouched");
            helper.assertFalse(CreatureBehaviorState.bind(imp, strangerB.getUUID()),
                "the shared owner transaction refuses silent retargeting");
            strangerB.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND));
            helper.assertTrue(imp.mobInteract(strangerB, InteractionHand.MAIN_HAND).consumesAction(),
                "a visitor can give a bound imp a gift");
            helper.assertTrue(strangerB.getMainHandItem().isEmpty(), "the imp takes exactly one diamond");
            helper.assertValueEqual(CreatureBehaviorState.owner(imp).orElseThrow(), ownerA.getUUID(),
                "the visitor's gift does not transfer ownership");

            WarlockeryEntityData.get(imp).putString(InfernalPactEffects.OWNER_KEY, strangerB.getStringUUID());
            final long now = helper.getLevel().getGameTime();
            helper.assertValueEqual(ImpLifeRuntime.effectiveAuthority(imp, now), Authority.CONFLICTED,
                "different players in the two legacy keys resolve to a refused conflict");
            helper.assertFalse(ImpLifeRules.infernalSacrificeAuthorized(Authority.CONFLICTED),
                "a conflicting infernal key cannot consume the imp");
            ownerA.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            helper.assertTrue(imp.mobInteract(ownerA, InteractionHand.MAIN_HAND).consumesAction(),
                "the contract owner keeps duty command under the conflict");
            strangerB.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            final boolean strangerCommanded = imp.mobInteract(strangerB, InteractionHand.MAIN_HAND)
                .consumesAction();
            helper.assertFalse(strangerCommanded && imp.lifeState().steadyDuty().isEmpty(),
                "the conflicting infernal holder gains no duty command");
            helper.assertValueEqual(CreatureBehaviorState.owner(imp).orElseThrow(), ownerA.getUUID(),
                "neither legacy key is transferred or deleted by the conflict");
            helper.assertValueEqual(
                WarlockeryEntityData.get(imp).getStringOr(InfernalPactEffects.OWNER_KEY, ""),
                strangerB.getStringUUID(),
                "the conflicting infernal key also survives without settlement");

            WarlockeryEntityData.get(imp).putString(InfernalPactEffects.OWNER_KEY, ownerA.getStringUUID());
            helper.assertValueEqual(ImpLifeRuntime.effectiveAuthority(imp, now),
                Authority.SAME_PLAYER_DUAL,
                "a same-player dual record stays fully compatible");
            helper.assertTrue(ImpLifeRules.infernalSacrificeAuthorized(Authority.SAME_PLAYER_DUAL),
                "the same player keeps the existing fire-sacrifice outcome");
            helper.succeed();
        } finally {
            fixture.close();
        }
    }

    public static void impProjectileAlliesGriefingAndProtectedBlocksAreSafe(final GameTestHelper helper) {
        final FixtureScope fixture = new FixtureScope(helper);
        try {
            final var level = helper.getLevel();
            final boolean previousGriefing = level.getGameRules().get(GameRules.MOB_GRIEFING);
            fixture.onClose(() -> level.getGameRules().set(
                GameRules.MOB_GRIEFING, previousGriefing, level.getServer()));
            level.getGameRules().set(GameRules.MOB_GRIEFING, false, level.getServer());

            // Feet at relative y=1: the imp's 1.05-block hitbox stays clear of the barrier ceiling
            // at y=3, and both imps stand inside the enclosed interior instead of inside its walls.
            final ImpEntity shooter = spawnImp(fixture, new BlockPos(0, 1, 1));
            shooter.setNoAi(true);
            final ImpEntity ally = spawnImp(fixture, new BlockPos(2, 1, 1));
            ally.setNoAi(true);
            final ServerPlayer owner = fixture.connectedPlayer(new BlockPos(0, 1, 0));
            CreatureBehaviorState.bind(shooter, owner.getUUID());
            CreatureBehaviorState.bind(ally, owner.getUUID());
            final float allyHealth = ally.getHealth();

            shooter.performRangedAttack(ally, 1.0F);
            final List<Snowball> shots = level.getEntitiesOfClass(
                Snowball.class, shooter.getBoundingBox().inflate(16.0D));
            helper.assertFalse(shots.isEmpty(), "the Nymph launches a snowball");
            for (final Snowball shot : shots) {
                fixture.track(shot);
                helper.assertTrue(shot instanceof ImpFireball,
                    "the snowball carries the server-side relationship filter");
                helper.assertTrue(shot.getOwner() == shooter,
                    "the Nymph owns the shot");
                helper.assertFalse(shot.shouldBeSaved(),
                    "the shot cannot reload as an unfiltered vanilla snowball");
            }
            helper.runAfterDelay(10L, () -> {
                try {
                    helper.assertValueEqual(ally.getHealth(), allyHealth,
                        "an ally of the same owner takes no snowball damage");
                    helper.assertFalse(ally.isFullyFrozen(), "the ally is never frozen");

                    level.getGameRules().set(GameRules.MOB_GRIEFING, false, level.getServer());
                    final BlockPos wall = helper.absolutePos(new BlockPos(5, 2, 1));
                    level.setBlock(wall, Blocks.STONE.defaultBlockState(), 3);
                    fixture.onClose(() -> level.setBlock(wall, Blocks.AIR.defaultBlockState(), 3));
                    final ImpFireball griefTest = new ImpFireball(
                        level, shooter, new Vec3(1.0D, 0.0D, 0.0D));
                    griefTest.setPos(wall.getX() - 0.5D, wall.getY() + 0.5D, wall.getZ() + 0.5D);
                    level.addFreshEntity(griefTest);
                    fixture.track(griefTest);
                } catch (final RuntimeException | Error failure) {
                    fixture.close();
                    throw failure;
                }
            });
            helper.runAfterDelay(20L, () -> {
                try {
                    final BlockPos wall = helper.absolutePos(new BlockPos(5, 2, 1));
                    helper.assertFalse(anyFireNear(helper, wall),
                        "a snowball leaves no fire with mobGriefing off");

                    level.getGameRules().set(GameRules.MOB_GRIEFING, true, level.getServer());
                    final BlockPos altar = helper.absolutePos(new BlockPos(5, 2, 3));
                    level.setBlock(altar,
                        com.kadamitas.warlockery.registry.ModBlocks.ALTAR.get().defaultBlockState(), 3);
                    fixture.onClose(() -> level.setBlock(altar, Blocks.AIR.defaultBlockState(), 3));
                    helper.assertTrue(level.getBlockState(altar).is(ImpFireball.PROTECTED_BLOCKS),
                        "the opt-out tag covers the protected ritual infrastructure by default");
                    final ImpFireball protectedTest = new ImpFireball(
                        level, shooter, new Vec3(1.0D, 0.0D, 0.0D));
                    protectedTest.setPos(altar.getX() - 0.5D, altar.getY() + 0.5D, altar.getZ() + 0.5D);
                    level.addFreshEntity(protectedTest);
                    fixture.track(protectedTest);
                } catch (final RuntimeException | Error failure) {
                    fixture.close();
                    throw failure;
                }
            });
            helper.runAfterDelay(30L, () -> {
                try {
                    final BlockPos altar = helper.absolutePos(new BlockPos(5, 2, 3));
                    helper.assertFalse(anyFireNear(helper, altar),
                        "a snowball leaves no fire even with mobGriefing on");
                    helper.assertTrue(level.getBlockState(altar).is(
                            com.kadamitas.warlockery.registry.ModBlocks.ALTAR.get()),
                        "the protected altar itself survives the impact");

                    // In 26.4.1 all undead are immune to freezing, including ordinary zombies.
                    final Zombie undead = fixture.spawn(EntityTypes.ZOMBIE, new BlockPos(2, 1, 2),
                        EntitySpawnReason.EVENT);
                    undead.setNoAi(true);
                    undead.damageCooldownTime = 0;
                    helper.assertTrue(shooter.doHurtTarget(level, undead), "melee still damages undead");
                    helper.assertTrue(undead.getTicksFrozen() == 0 && !undead.isOnFire(),
                        "Nymph melee respects vanilla freeze immunity");
                    final var victim = fixture.spawn(EntityTypes.CREEPER, new BlockPos(1, 1, 2),
                        EntitySpawnReason.EVENT);
                    victim.setNoAi(true);
                    victim.damageCooldownTime = 0;
                    helper.assertTrue(shooter.doHurtTarget(level, victim),
                        "the cornered melee path lands one ordinary attributed attack");
                    helper.assertTrue(victim.isFullyFrozen() && !victim.isOnFire(),
                        "a successful melee hit freezes the target without setting it on fire");
                } finally {
                    fixture.close();
                }
                helper.succeed();
            });
        } catch (final RuntimeException | Error failure) {
            fixture.close();
            throw failure;
        }
    }

    private static boolean anyFireNear(final GameTestHelper helper, final BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (helper.getLevel().getBlockState(center.offset(dx, dy, dz)).is(Blocks.FIRE)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static EntityType<ImpEntity> impType() {
        return (EntityType<ImpEntity>) ModEntities.ALL.get("imp").get();
    }

    private static ImpEntity spawnImp(final FixtureScope fixture, final BlockPos position) {
        final ImpEntity imp = fixture.spawn(impType(), position, EntitySpawnReason.EVENT);
        imp.setDeltaMovement(Vec3.ZERO);
        return imp;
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
            if (closed) {
                return;
            }
            closed = true;
            entities.forEach(GameTestMockPlayers::release);
            entities.clear();
            cleanupActions.forEach(Runnable::run);
            cleanupActions.clear();
        }
    }
}
