package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.block.StatueBlock;
import com.kadamitas.warlockery.block.StatueProfile;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Render anchor with no tickers, saved animation progress or update packets. */
public final class RelicBlockEntity extends BlockEntity {
    private Optional<SympatheticBinding> removedBinding = Optional.empty();

    public RelicBlockEntity(final BlockPos pos, final BlockState state) {
        super(ModBlockEntities.RELIC.get(), pos, state);
    }

    @Override
    public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
        // Player loot is evaluated on this removed entity after the statue has cleared its saved binding.
        removedBinding = patronBinding();
        super.preRemoveSideEffects(pos, state);
    }

    public Optional<SympatheticBinding> patronBinding() {
        if (!isRemoved() && level instanceof ServerLevel serverLevel
            && getBlockState().getBlock() instanceof StatueBlock statue
            && statue.profile().effect() == StatueProfile.Effect.PATRON_BLESSING) {
            return BoundStatueData.get(serverLevel).binding(StatueBlock.basePosition(getBlockState(), getBlockPos()));
        }
        return removedBinding;
    }
}
