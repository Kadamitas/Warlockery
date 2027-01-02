package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Count only loaded ticks. Recasting refreshes an individual cell and passes ownership to its new caster. */
public final class SentinelBarrierBlockEntity extends BlockEntity {
    private static final int LIFETIME = 200;
    private String owner = "";
    private int remaining = LIFETIME;
    private boolean ward;
    private boolean allowsPlayers;

    public boolean allowsPlayers() {
        return allowsPlayers;
    }

    public boolean isWard() {
        return ward;
    }

    public void refreshWard(final boolean open) {
        final boolean changed = !ward || allowsPlayers != open;
        ward = true;
        owner = "";
        remaining = 30;
        allowsPlayers = open;
        setChanged();
        if (changed && level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public SentinelBarrierBlockEntity(final BlockPos pos, final BlockState state) {
        super(ModBlockEntities.SENTINEL_BARRIER.get(), pos, state);
    }

    public boolean belongsTo(final Player player) {
        return owner.equals(player.getStringUUID());
    }

    public void renew(final @org.jspecify.annotations.Nullable Player player) {
        ward = false;
        allowsPlayers = false;
        owner = player == null ? "" : player.getStringUUID();
        remaining = LIFETIME;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public void tick(final Level level) {
        if (--remaining <= 0) {
            level.removeBlock(worldPosition, false);
        } else {
            setChanged();
        }
    }

    @Override
    protected void loadAdditional(final ValueInput input) {
        super.loadAdditional(input);
        owner = input.getStringOr("Owner", "");
        ward = input.getBooleanOr("Ward", false);
        allowsPlayers = input.getBooleanOr("AllowsPlayers", false);
        remaining = input.getIntOr("Remaining", LIFETIME);
    }

    @Override
    protected void saveAdditional(final ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Owner", owner);
        output.putBoolean("Ward", ward);
        output.putBoolean("AllowsPlayers", allowsPlayers);
        output.putInt("Remaining", remaining);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(final net.minecraft.core.HolderGetter.Provider registries) {
        return saveCustomOnly(registries);
    }
}
