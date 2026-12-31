package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronEntity;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules;
import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import com.kadamitas.warlockery.entity.goblin.HobgoblinEntity;
import com.kadamitas.warlockery.registry.ModEffects;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BranchWorship {
    private static final SpellParticleOption SPARKS = SpellParticleOption.create(
        ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F
    );

    private BranchWorship() {
    }

    private static Holder<MobEffect> effect() {
        return ModEffects.WORSHIP.getHolder().orElseThrow();
    }

    public static int rank(final ServerPlayer player) {
        final MobEffectInstance blessing = player.getEffect(effect());
        return blessing == null ? 1 : Math.min(3, blessing.getAmplifier() + 2);
    }

    /** Assigned worshippers walk back to their own statue before contributing to its next pulse. */
    public static void tickPrayer(final AbstractGoblinMerchantEntity worker, final ServerLevel level,
                                  final BlockPos heart) {
        if (!worker.colony().prayingAt(heart) || !worker.isAlive() || worker.isBaby()
            || worker.isTrading() || worker.getTarget() != null || !level.isLoaded(heart)
            || !BoundStatueData.get(level).isQuarryEnabled(heart)) {
            worker.endPrayer();
            return;
        }
        if (!heart.closerToCenterThan(worker.position(), 8.0)) {
            worker.endPrayer();
            if (worker.tickCount % 20 == 0 && worker.getNavigation().isDone()
                && heart.closerToCenterThan(worker.position(), 48.0)
                && level.hasChunksAt(worker.blockPosition(), heart)) {
                final var path = worker.getNavigation().createPath(heart, 3);
                if (path != null && path.canReach()) worker.getNavigation().moveTo(path, .8);
            }
            return;
        }
        if (!worker.getNavigation().isDone()) worker.getNavigation().stop();
        worker.getLookControl().setLookAt(heart.getX() + .5, heart.getY() + 1, heart.getZ() + .5);
        worker.sustainPrayer(heart);
    }

    /** A statue counts those already at prayer before inviting new worshippers. */
    public static void pulse(final ServerLevel level, final BlockPos pos, final UUID owner) {
        final Vec3 center = Vec3.atCenterOf(pos);
        final var data = BoundStatueData.get(level);
        final boolean quarry = data.isQuarryEnabled(pos);
        final var nearby = nearbyGoblins(level, pos, quarry);
        final int worshippers = quarry ? nearby.size() : updatePrayer(nearby, pos);
        if (quarry) {
            if (!data.routeQuarryPrayer(pos, owner, worshippers)) return;
            level.sendParticles(SPARKS, center.x, center.y + 1, center.z, 8, .5, 1, .5, .0);
        } else if (worshippers < 5) {
            return;
        }
        final ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || !player.isAlive()) {
            return;
        }
        if (!quarry && player.level() == level && player.position().distanceToSqr(center) <= 4096.0) {
            MagicPathState.selected(player).ifPresent(path -> {
                if (MagicPathState.reserve(player, path) < MagicPathState.maximumReserve(player, path)) {
                    MagicPathState.recharge(player, path, 30);
                    level.sendParticles(SPARKS, player.getX(), player.getY() + 1, player.getZ(), 8, .5, 1, .5, .0);
                    level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(),
                        SoundSource.PLAYERS, 1.0F, 1.0F);
                }
            });
        }
        if (!quarry && worshippers >= 10) {
            player.addEffect(new MobEffectInstance(effect(), 1200, worshippers >= 15 ? 1 : 0, true, true));
        }
        if (worshippers >= 15) {
            final int chance = WarlockeryConfig.hobgoblinPatronSpawnChance();
            if (chance > 0 && level.getRandom().nextDouble() < chance / 10_000.0) {
                summonPatrons(level, pos, player, 64, 16);
            }
        }
    }

    public static boolean offerNetherStar(final ServerLevel level, final BlockPos pos,
                                         final ServerPlayer owner, final ItemStack star) {
        final var goblins = nearbyGoblins(level, pos, BoundStatueData.get(level).isQuarryEnabled(pos));
        if (updatePrayer(goblins, pos) < 5 || !summonPatrons(level, pos, owner, 16, 8)) {
            level.sendParticles(ParticleTypes.SMOKE, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5,
                16, .5, .5, .5, 0);
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.BLOCKS, 1, 1);
            return false;
        }
        if (!owner.hasInfiniteMaterials()) {
            star.shrink(1);
            for (int i = 0; i < 5; i++) {
                final var goblin = goblins.get(i);
                goblin.hurtServer(level, level.damageSources().magic(), goblin.getMaxHealth());
            }
        }
        level.sendParticles(ParticleTypes.FLAME, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5,
            16, .5, .5, .5, 0);
        level.playSound(null, pos, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.BLOCKS, 1, 1);
        return true;
    }

    private static List<AbstractGoblinMerchantEntity> nearbyGoblins(final ServerLevel level, final BlockPos pos,
                                                                     final boolean quarry) {
        return level.getEntitiesOfClass(
            AbstractGoblinMerchantEntity.class, AABB.ofSize(Vec3.atCenterOf(pos), 16, 16, 16),
            entity -> {
                if (!entity.isAlive() || !(entity instanceof GoblinEntity || entity instanceof HobgoblinEntity)) return false;
                if (quarry) {
                    return entity.colony().prayingAt(pos) && entity.isPrayingTo(pos)
                        && pos.closerToCenterThan(entity.position(), 8.0)
                        && !entity.isBaby() && !entity.isTrading() && entity.getTarget() == null;
                }
                return !entity.colony().assigned() && !(entity instanceof GoblinEntity goblin && goblin.isQuarryWorker())
                    && (!entity.isWorshipping() || entity.isPrayingTo(pos));
            }
        );
    }

    private static int updatePrayer(final List<AbstractGoblinMerchantEntity> goblins, final BlockPos pos) {
        int count = 0;
        for (final var goblin : goblins) {
            if (goblin.isWorshipping()) count++;
            else goblin.inviteToPrayer(pos);
        }
        return count;
    }

    private static boolean summonPatrons(final ServerLevel level, final BlockPos pos, final ServerPlayer owner,
                                         final int detectionRadius, final int spawnRadius) {
        final double size = detectionRadius * 2.0;
        final AABB bounds = AABB.ofSize(Vec3.atCenterOf(pos), size, size, size);
        if (!level.getEntitiesOfClass(GoblinPatronEntity.class, bounds).isEmpty()) return false;

        // One random column per attempt. Start at statue height and look for the first floor below open air.
        final int width = 2 * spawnRadius + 1;
        BlockPos floor = pos.offset(level.getRandom().nextInt(width) - spawnRadius, 0,
            level.getRandom().nextInt(width) - spawnRadius);
        if (!level.isLoaded(floor) || !level.getWorldBorder().isWithinBounds(floor)) return false;
        while (floor.getY() < pos.getY() + 8 && !level.isEmptyBlock(floor)) floor = floor.above();
        while (floor.getY() > level.getMinY() && level.isEmptyBlock(floor)) floor = floor.below();
        if (floor.getY() + 2 > level.getMaxY() || level.isEmptyBlock(floor)
            || !level.isEmptyBlock(floor.above()) || !level.isEmptyBlock(floor.above(2))) return false;

        final var stonebroker = ModEntities.STONEBROKER.get().create(level, EntitySpawnReason.TRIGGERED);
        final var forgewarden = ModEntities.FORGEWARDEN.get().create(level, EntitySpawnReason.TRIGGERED);
        if (stonebroker == null || forgewarden == null) return false;
        for (final var patron : List.of(stonebroker, forgewarden)) {
            patron.beginStatueChallenge();
            patron.snapTo(floor.getX() + .5, floor.getY() + 1.05, floor.getZ() + .5, 0, 0);
            patron.finalizeSpawn(level, level.getCurrentDifficultyAt(floor.above()), EntitySpawnReason.TRIGGERED, null);
            // The patron AI retains its challenger ahead of closer candidates, including the worshippers.
            final var state = patron.goblinPatronState();
            patron.setGoblinPatronState(state.withCombat(state.combat().withChallenger(
                Optional.of(owner.getUUID()), GoblinPatronRules.ReleaseReason.NONE)));
            patron.setTarget(owner);
        }
        if (!level.addFreshEntity(stonebroker)) return false;
        if (!level.addFreshEntity(forgewarden)) {
            stonebroker.discard();
            return false;
        }
        level.sendParticles(ParticleTypes.FLAME, stonebroker.getX(), stonebroker.getY(), stonebroker.getZ(),
            16, 1, stonebroker.getBbHeight(), 1, 0);
        level.playSound(null, stonebroker.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1, 1);
        return true;
    }
}
