package com.kadamitas.warlockery.ritual.hex;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewArea;
import com.kadamitas.warlockery.item.DollItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Each pulse crosses one spherical shell and draws its horizontal rim on exposed ground. */
public final class BlightHex {
    private final ServerLevel level;
    private final BlockPos center;
    private final @Nullable Player caster;
    private final int limit;
    private final int duration;
    private final boolean blindness;
    private final boolean enhanced;

    public BlightHex(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                     final int limit, final int duration, final boolean blindness, final boolean enhanced) {
        this.level = level;
        this.center = center.immutable();
        this.caster = caster;
        this.limit = limit;
        this.duration = blindness && enhanced ? duration * 5 / 2 : duration;
        this.blindness = blindness;
        this.enhanced = enhanced;
    }

    public boolean crossShell(final int radius) {
        if (radius > limit) return false;
        if (radius == 4) level.playSound(null, center, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS);
        final Vec3 origin = Vec3.atCenterOf(center);
        final int inner = (radius - 1) * (radius - 1);
        final int outer = radius * radius;
        final var effect = blindness ? MobEffects.BLINDNESS : MobEffects.NAUSEA;
        for (final Player player : level.players()) {
            final double distance = player.distanceToSqr(origin);
            if (distance <= inner || distance > outer || !player.isAlive() || player.isSpectator()) continue;
            if (DollItem.blockRitual(player, caster, 6)) return false;
            if (!player.hasEffect(effect)) player.addEffect(new MobEffectInstance(effect, duration, blindness ? 0 : 1));
        }
        for (final Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(center).inflate(radius), Mob::isAlive)) {
            final double distance = mob.distanceToSqr(origin);
            if (distance <= inner || distance > outer) continue;
            if (blindness) {
                if (!mob.hasEffect(effect)) mob.addEffect(new MobEffectInstance(effect, duration));
            } else {
                afflict(mob);
            }
        }
        BrewArea.rim(center, radius).forEach(this::surface);
        return radius < limit;
    }

    private void afflict(final Mob mob) {
        if (mob instanceof Villager villager) {
            if (level.getRandom().nextInt(10) != 0) return;
            final var zombie = EntityTypes.ZOMBIE_VILLAGER.create(level, EntitySpawnReason.CONVERSION);
            if (zombie != null) {
                zombie.setBaby(villager.isBaby());
                zombie.setVillagerData(villager.getVillagerData());
                convert(mob, zombie);
            }
        } else if (mob instanceof Animal) {
            if ((mob.getType() == EntityTypes.COW || mob.getType() == EntityTypes.MOOSHROOM)
                && level.getRandom().nextInt(20) == 0) {
                final var cow = EntityTypes.MOOSHROOM.create(level, EntitySpawnReason.CONVERSION);
                if (cow != null) convert(mob, cow);
            } else if (level.getRandom().nextInt(3) == 0) {
                mob.hurtServer(level, mob.damageSources().magic(), 20.0F);
            }
        }
    }

    private void convert(final Mob old, final Mob replacement) {
        replacement.snapTo(old.getX(), old.getY(), old.getZ(), old.getYRot(), old.getXRot());
        if (!level.addFreshEntity(replacement)) return;
        old.discard();
        level.playSound(null, replacement.blockPosition(), SoundEvents.ZOMBIE_INFECT, SoundSource.HOSTILE);
    }

    private void surface(final BlockPos column) {
        if (!level.isLoaded(column)) return;
        for (int i = 0; i < 15; i++) {
            if (exposed(column.above(i)) || i > 0 && exposed(column.below(i))) break;
        }
    }

    private boolean exposed(final BlockPos pos) {
        if (level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) return false;
        level.sendParticles(ParticleTypes.WITCH, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
            1, 0.15, 0.2, 0.15, 0.01);
        if (!blindness) wither(pos);
        return true;
    }

    private void wither(final BlockPos pos) {
        final var state = level.getBlockState(pos);
        if (state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN)) {
            if (replace(pos, Blocks.AIR)) spoil(pos.below());
        } else if (state.is(BlockTags.SMALL_FLOWERS) || state.is(Blocks.CARROTS) || state.is(Blocks.WHEAT)
            || state.is(Blocks.POTATOES) || state.is(Blocks.PUMPKIN_STEM) || state.is(Blocks.MELON_STEM)
            || state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN)) {
            if (replace(pos, Blocks.DEAD_BUSH)) spoil(pos.below());
        } else if (state.is(Blocks.FARMLAND)) {
            replace(pos, Blocks.SAND);
        } else {
            spoil(state.isSolid() ? pos : pos.below());
        }
    }

    private void spoil(final BlockPos pos) {
        final var state = level.getBlockState(pos);
        if (!state.is(Blocks.DIRT) && !state.is(Blocks.GRASS_BLOCK) && !state.is(Blocks.MYCELIUM)
            && !state.is(Blocks.FARMLAND)) return;
        final int roll = level.getRandom().nextInt(enhanced ? 4 : 5);
        if (roll < 2) replace(pos, roll == 0 ? Blocks.SAND : Blocks.DIRT);
    }

    private boolean replace(final BlockPos pos, final Block block) {
        return MagicBlockProtection.mayReplace(level, pos, caster) && level.setBlockAndUpdate(pos, block.defaultBlockState());
    }
}
