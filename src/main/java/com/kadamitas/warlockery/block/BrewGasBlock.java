package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.brew.custom.CustomBrewCloudRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewDelivery;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A replaceable gas cell. The carrier provides its colour, formula and lifetime. */
public final class BrewGasBlock extends Block {
    public BrewGasBlock(final Properties properties) {
        super(properties.noCollision().noOcclusion().replaceable().noLootTable().instabreak());
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context
    ) {
        return Shapes.empty();
    }

    @Override
    protected void entityInside(
        final BlockState state, final Level level, final BlockPos pos, final Entity entity,
        final InsideBlockEffectApplier effects, final boolean precise
    ) {
        CustomBrewCloudRuntime.touch(level, pos, entity, CustomBrewDelivery.GAS);
    }

    @Override
    protected void onPlace(
        final BlockState state, final Level level, final BlockPos pos, final BlockState oldState, final boolean moved
    ) {
        level.scheduleTick(pos, this, 40);
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        CustomBrewCloudRuntime.checkCell(level, pos, state, CustomBrewDelivery.GAS);
    }
}
