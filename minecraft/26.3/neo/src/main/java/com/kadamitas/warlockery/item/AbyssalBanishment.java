package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.Warlockery;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

public final class AbyssalBanishment {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(
        Registries.DIMENSION,
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "abyss")
    );

    private AbyssalBanishment() {
    }

    public static boolean canBanish(final LivingEntity target) {
        return target.isAlive() && !(target instanceof Player);
    }

    public static BlockPos arrivalFor(final UUID targetId) {
        final int hash = targetId.hashCode();
        final int x = (Math.floorMod(hash, 257) - 128) * 32;
        final int z = (Math.floorMod(Integer.rotateLeft(hash, 13), 257) - 128) * 32;
        return new BlockPos(x, 64, z);
    }

    public static boolean banish(final ServerLevel source, final LivingEntity target) {
        if (!canBanish(target)) {
            return false;
        }
        final ServerLevel destination = source.getServer().getLevel(DIMENSION);
        if (destination == null) {
            return false;
        }
        final BlockPos preferred = arrivalFor(target.getUUID());
        final BlockPos arrival = prepareArrival(destination, preferred) ? preferred : preferred.above(76);
        if (!arrival.equals(preferred) && !prepareArrival(destination, arrival)) return false;
        return target.teleport(new TeleportTransition(
            destination,
            Vec3.atBottomCenterOf(arrival),
            Vec3.ZERO,
            target.getYRot(),
            target.getXRot(),
            TeleportTransition.PLAY_PORTAL_SOUND
        )) != null;
    }

    private static boolean prepareArrival(final ServerLevel level, final BlockPos arrival) {
        // Soul items strand mobs on a separate platform. Never clear a structure, terrain or a maze site.
        if (Math.abs(arrival.getX()) <= 48 && Math.abs(arrival.getZ()) <= 80) return false;
        final BlockPos low = arrival.offset(-2, -1, -2);
        final BlockPos high = arrival.offset(2, 3, 2);
        if (!level.getWorldBorder().isWithinBounds(low) || !level.getWorldBorder().isWithinBounds(high)) return false;
        for (BlockPos pos : BlockPos.betweenClosed(low, high)) {
            if (!level.isEmptyBlock(pos) || level.getBlockEntity(pos) != null) return false;
        }
        if (!level.getEntities((net.minecraft.world.entity.Entity) null,
                net.minecraft.world.phys.AABB.encapsulatingFullBlocks(low, high), e -> true).isEmpty()) return false;
        for (BlockPos pos : BlockPos.betweenClosed(low, arrival.offset(2, -1, 2))) {
            level.setBlockAndUpdate(pos, Blocks.BLACKSTONE.defaultBlockState());
        }
        return true;
    }
}
