package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class StockadeBlock extends FenceBlock {
    private final Function<BlockState, VoxelShape> stakes = getShapeForEachState(state -> stakes(state, false));
    private final Function<BlockState, VoxelShape> outlines = getShapeForEachState(state -> stakes(state, true));

    public StockadeBlock(final BlockBehaviour.Properties properties) {
        super(properties.strength(25.0F, 20.0F));
    }

    // A normal fence is too tall to walk onto. A row of stakes can be jumped onto
    // and deals contact damage. Intersecting rows reach a full block.
    private static VoxelShape stakes(final BlockState state, final boolean outline) {
        final boolean northSouth = state.getValue(NORTH) || state.getValue(SOUTH);
        final boolean eastWest = state.getValue(EAST) || state.getValue(WEST);
        final double height = northSouth && eastWest ? 16.0 : 14.4;
        if (outline) {
            return box(eastWest ? 0.8 : 4.8, 0.0, northSouth ? 0.8 : 4.8,
                eastWest ? 15.2 : 11.2, height, northSouth ? 15.2 : 11.2);
        }
        if (!northSouth && !eastWest) return box(4.8, 0.0, 4.8, 11.2, height, 11.2);
        final VoxelShape ns = box(4.8, 0.0, 0.8, 11.2, height, 15.2);
        final VoxelShape ew = box(0.8, 0.0, 4.8, 15.2, height, 11.2);
        return northSouth && eastWest ? Shapes.or(ns, ew) : northSouth ? ns : ew;
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        return outlines.apply(state);
    }

    @Override
    protected VoxelShape getCollisionShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        return stakes.apply(state);
    }

    @Override
    public void stepOn(final Level level, final BlockPos pos, final BlockState state, final Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (level instanceof ServerLevel server && entity instanceof LivingEntity living && living.isAlive()
            && !living.isSpectator() && !living.typeHolder().is(WarlockeryTags.EntityTypes.BEARTRAP_IMMUNE)) {
            living.hurtServer(server, server.damageSources().cactus(), 3.0F);
        }
    }

    @Override
    protected void entityInside(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Entity entity,
        final InsideBlockEffectApplier effectApplier,
        final boolean precise
    ) {
        if (!(level instanceof ServerLevel serverLevel) || !(entity instanceof LivingEntity living)) {
            return;
        }
        final boolean spectator = entity instanceof Player player && player.isSpectator();
        if (living.isAlive() && !spectator && living.fallDistance > 0.5F
            && !living.typeHolder().is(WarlockeryTags.EntityTypes.BEARTRAP_IMMUNE)) {
            final float damage = (float) Math.clamp(2.0 + living.fallDistance, 2.0, 10.0);
            living.hurtServer(serverLevel, serverLevel.damageSources().cactus(), damage);
            living.fallDistance = 0.0F;
        }
    }
}
