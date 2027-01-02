package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EntityBasedExplosionDamageCalculator;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Keep the vanilla blast, including entity damage, while consulting protection once per struck block. */
public final class BrewExplosion extends ExplosionDamageCalculator {
    private final ExplosionDamageCalculator original;
    private final @Nullable Entity actor;
    private final Map<BlockPos, Boolean> decisions = new HashMap<>();

    private BrewExplosion(final @Nullable Entity source, final @Nullable Entity actor) {
        original = source == null ? new ExplosionDamageCalculator() : new EntityBasedExplosionDamageCalculator(source);
        this.actor = actor;
    }

    public static void detonate(final ServerLevel level, final @Nullable Entity source, final @Nullable Entity actor,
        final Vec3 center, final float radius, final Level.ExplosionInteraction interaction) {
        level.explode(source, null, new BrewExplosion(source, actor), center, radius, false, interaction);
    }

    @Override
    public Optional<Float> getBlockExplosionResistance(final Explosion blast, final BlockGetter level,
        final BlockPos pos, final BlockState state, final FluidState fluid) {
        return original.getBlockExplosionResistance(blast, level, pos, state, fluid);
    }

    @Override
    public boolean shouldBlockExplode(final Explosion blast, final BlockGetter level, final BlockPos pos,
        final BlockState state, final float power) {
        if (!original.shouldBlockExplode(blast, level, pos, state, power)) return false;
        if (state.isAir() || blast.getBlockInteraction() == Explosion.BlockInteraction.KEEP) return true;
        return decisions.computeIfAbsent(pos.immutable(), cell -> MagicBlockProtection.mayReplace(blast.level(), cell, actor));
    }
}
