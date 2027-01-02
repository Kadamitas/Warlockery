package com.kadamitas.warlockery.block.fetish;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jspecify.annotations.Nullable;

/** The matched coordinates and block type identify a pair. Ordinary builds never carry either link role. */
public final class FetishProjection {
    public enum Role implements StringRepresentable {
        LOCAL("local"), SOURCE("source"), SPECTRAL("spectral");

        private final String name;

        Role(final String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final EnumProperty<Role> LINK = EnumProperty.create("spirit_link", Role.class);

    private FetishProjection() {}

    public static boolean isLinked(final BlockState state) {
        return state.hasProperty(LINK) && state.getValue(LINK) != Role.LOCAL;
    }

    public static boolean isSpectral(final BlockState state) {
        return state.hasProperty(LINK) && state.getValue(LINK) == Role.SPECTRAL;
    }

    public static void placed(final Level level, final BlockPos pos, final BlockState state,
                              final @Nullable LivingEntity placer) {
        if (!(level instanceof ServerLevel spirit) || !SpiritWorldRuntime.isSpiritWorld(spirit)
            || !(placer instanceof ServerPlayer player) || state.getValue(LINK) != Role.LOCAL) return;
        // The loader may still cancel the original placement after setPlacedBy. Wait for it to commit.
        final BlockPos cell = pos.immutable();
        final var server = spirit.getServer();
        server.schedule(new TickTask(server.getTickCount(), () -> {
            if (player.isRemoved() || spirit.getBlockState(cell) != state
                || !MagicBlockProtection.accessible(spirit, cell, player)) return;
            final ServerLevel world = server.overworld();
            if (!prepare(world, cell) || !world.getBlockState(cell).isAir()
                || !MagicBlockProtection.mayReplace(world, cell, player)
                || !world.getBlockState(cell).isAir() || spirit.getBlockState(cell) != state) return;
            final BlockState image = projection(state);
            if (!world.setBlockAndUpdate(cell, image) || world.getBlockState(cell) != image) return;
            if (spirit.getBlockState(cell) != state
                || !spirit.setBlock(cell, state.setValue(LINK, Role.SOURCE), Block.UPDATE_CLIENTS)) {
                if (world.getBlockState(cell) == image) world.removeBlock(cell, false);
            }
        }));
    }

    private static BlockState projection(final BlockState state) {
        final BlockState image = state.setValue(LINK, Role.SPECTRAL);
        // A ladder can hang in the air as a ghost, but may never carry water across the boundary.
        return image.hasProperty(BlockStateProperties.WATERLOGGED)
            ? image.setValue(BlockStateProperties.WATERLOGGED, false) : image;
    }

    private static boolean prepare(final ServerLevel world, final BlockPos pos) {
        if (!world.isInWorldBounds(pos) || !world.getWorldBorder().isWithinBounds(pos)) return false;
        // Only a deliberate placement, configuration or removal touches the corresponding chunk.
        if (!world.isLoaded(pos)) world.getChunkAt(pos);
        return world.isLoaded(pos);
    }

    public static void changed(final Level level, final BlockPos pos, final BlockState state,
                               final net.minecraft.world.entity.player.Player player) {
        if (!(level instanceof ServerLevel spirit) || state.getValue(LINK) != Role.SOURCE
            || !SpiritWorldRuntime.isSpiritWorld(spirit) || spirit.getBlockState(pos) != state) return;
        final ServerLevel world = spirit.getServer().overworld();
        if (!prepare(world, pos)) return;
        final BlockState other = world.getBlockState(pos);
        if (other.is(state.getBlock()) && isSpectral(other) && MagicBlockProtection.mayUse(world, pos, player)
            && world.getBlockState(pos) == other) {
            FetishWatch.copy(spirit, world, pos);
            if (world.setBlockAndUpdate(pos, projection(state))) {
                world.scheduleTick(pos, state.getBlock(), FetishMode.TICK_INTERVAL);
            }
        }
    }

    public static void removed(final ServerLevel spirit, final BlockPos pos, final BlockState state) {
        if (spirit.getBlockState(pos).is(state.getBlock())) return;
        FetishWatch.removed(spirit, pos);
        if (state.getValue(LINK) != Role.SOURCE || !SpiritWorldRuntime.isSpiritWorld(spirit)) return;
        final ServerLevel world = spirit.getServer().overworld();
        if (!prepare(world, pos)) return;
        final BlockState other = world.getBlockState(pos);
        // Removing our own image never grants a drop or permission to replace its successor.
        if (other.is(state.getBlock()) && isSpectral(other)) world.removeBlock(pos, false);
    }
}
