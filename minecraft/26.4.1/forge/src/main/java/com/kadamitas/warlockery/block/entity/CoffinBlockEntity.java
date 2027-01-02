package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.block.CoffinBlock;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

public final class CoffinBlockEntity extends BlockEntity {
    private static final int SWING_TICKS = 10;
    private int previous;
    private int progress;

    public CoffinBlockEntity(final BlockPos pos, final BlockState state) {
        super(ModBlockEntities.COFFIN.get(), pos, state);
        // Join in the saved pose without replaying the last occupant's sounds.
        previous = progress = state.getValue(BlockStateProperties.OPEN) ? SWING_TICKS : 0;
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(getBlockPos()).expandTowards(0, 1, 0);
    }

    // BlockItem puts the dye component on the foot. Each half saves its own copy for drops and chunk boundaries.
    public int liningColor() {
        final var color = components().get(DataComponents.DYED_COLOR);
        return color == null ? 0x9F203E : color.rgb();
    }

    public void setLining(final DyedItemColor color) {
        if (color.equals(components().get(DataComponents.DYED_COLOR))) return;
        setComponents(DataComponentMap.builder().addAll(components()).set(DataComponents.DYED_COLOR, color).build());
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(final HolderGetter.Provider registries) {
        final var tag = new CompoundTag();
        if (components().has(DataComponents.DYED_COLOR)) {
            tag.store("components", DataComponentMap.CODEC, components().filter(type -> type == DataComponents.DYED_COLOR));
        }
        return tag;
    }

    public float getOpenness(final float partialTick) {
        return (previous + (progress - previous) * partialTick) / SWING_TICKS;
    }

    public void tickLid(final Level level, final BlockState state) {
        final int target = state.getValue(BlockStateProperties.OPEN) ? SWING_TICKS : 0;
        previous = progress;
        progress += Integer.compare(target, progress);
        if (previous == progress || state.getValue(CoffinBlock.PART) == CoffinBlock.Part.FOOT) return;
        final boolean opening = previous == 0;
        if (opening || previous > SWING_TICKS / 2 && progress == SWING_TICKS / 2) {
            level.playLocalSound(getBlockPos(), opening ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE,
                SoundSource.BLOCKS, 0.5F, 0.9F + level.getRandom().nextFloat() * 0.1F, false);
        }
    }
}
