package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.registry.ModBlockEntities;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A single sample belongs to the flower, even after the visitor leaves the area. */
public final class BloodPoppyBlockEntity extends BlockEntity {
    private @Nullable UUID visitor;

    public BloodPoppyBlockEntity(final BlockPos pos, final BlockState state) {
        super(ModBlockEntities.BLOOD_POPPY.get(), pos, state);
    }

    public void recordVisit(final Player player) {
        if (player.getUUID().equals(visitor)) return;
        visitor = player.getUUID();
        setChanged();
    }

    public @Nullable Player sample(final ServerLevel level) {
        return visitor == null ? null : level.getPlayerByUUID(visitor);
    }

    public void clearSample() {
        visitor = null;
        setChanged();
    }

    @Override
    protected void loadAdditional(final ValueInput input) {
        super.loadAdditional(input);
        visitor = input.read("Visitor", UUIDUtil.CODEC).orElse(null);
    }

    @Override
    protected void saveAdditional(final ValueOutput output) {
        super.saveAdditional(output);
        if (visitor != null) output.store("Visitor", UUIDUtil.CODEC, visitor);
    }
}
