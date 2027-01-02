package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.block.MirrorWorld;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.item.AbyssalBanishment;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class OtherwhereInfusion {
    private OtherwhereInfusion() {
    }

    static InteractionResult release(final ServerPlayer player, final boolean secondary, final int elapsed) {
        final ItemStack focus = ModItems.ALL.get("arcane_focus").get().getDefaultInstance();
        if (player.getCooldowns().isOnCooldown(focus)) return InteractionResult.FAIL;
        if (secondary && elapsed >= 60) {
            MagicPathState.setRecall(player, player.level().dimension().identifier(), player.blockPosition());
            player.sendOverlayMessage(net.minecraft.network.chat.Component.literal(player.blockPosition().toShortString()));
            return InteractionResult.SUCCESS;
        }
        return MagicPathRuntime.cast(player, MagicPath.OTHERWHERE, secondary ? 2 : 1, () -> {
            final boolean moved = secondary ? recall(player, null) : blink(player, 40 + 20 * (elapsed / 20));
            if (moved) player.getCooldowns().addCooldown(focus, 30);
            return moved;
        });
    }

    static boolean blink(final ServerPlayer player, final int distance) {
        if (BrewMarkerState.inhibitsTeleport(player, 2)) return false;
        final HitResult hit = InfusionAim.pick(player, distance);
        if (hit.getType() == HitResult.Type.MISS) return false;
        Vec3 arrival = hit.getLocation();
        if (hit instanceof BlockHitResult block) {
            final Direction face = block.getDirection();
            if (face == Direction.DOWN) arrival = arrival.add(0, -2, 0);
            else if (face != Direction.UP) arrival = arrival.add(Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(0.5));
        }
        final ServerLevel level = (ServerLevel) player.level();
        if (!clear(level, player, arrival)) return false;
        player.teleportTo(arrival.x, arrival.y, arrival.z);
        player.resetFallDistance();
        return true;
    }

    static InteractionResult travel(final ServerPlayer player, final LivingEntity target, final boolean secondary) {
        return MagicPathRuntime.cast(player, MagicPath.OTHERWHERE, secondary ? 4 : 2, () -> {
            if (!InfusionAim.hostileTarget(player, target) || BrewMarkerState.inhibitsTeleport(player, 2)) return false;
            if (secondary) return recall(player, target);
            final int casterHeight = clearance(player);
            final int passengerHeight = clearance(target);
            if (casterHeight == 0 || passengerHeight == 0) return false;
            lift(player, casterHeight);
            if (!BrewMarkerState.inhibitsTeleport(target, 2)) lift(target, passengerHeight);
            return true;
        });
    }

    private static void lift(final LivingEntity traveler, final int height) {
        traveler.teleportTo(traveler.getX(), traveler.getY() + height, traveler.getZ());
        traveler.resetFallDistance();
    }

    private static int clearance(final LivingEntity traveler) {
        final ServerLevel level = (ServerLevel) traveler.level();
        for (int height = 1; height <= 8; height++) {
            if (!clear(level, traveler, traveler.position().add(0, height, 0))) return height - 1;
        }
        return 8;
    }

    private static boolean clear(final ServerLevel level, final LivingEntity traveler, final Vec3 at) {
        final BlockPos pos = BlockPos.containing(at);
        return level.isInWorldBounds(pos) && level.isInWorldBounds(BlockPos.containing(at.add(0, traveler.getBbHeight(), 0)))
            && level.getWorldBorder().isWithinBounds(pos) && level.isLoaded(pos)
            && level.noCollision(traveler, traveler.getBoundingBox().move(at.subtract(traveler.position())));
    }

    static boolean restricted(final Identifier id) {
        return id.equals(AbyssalBanishment.DIMENSION.identifier()) || id.equals(SpiritWorldRuntime.SPIRIT_WORLD.identifier())
            || id.equals(MirrorWorld.DIMENSION.identifier());
    }

    static boolean recall(final ServerPlayer player, final @Nullable LivingEntity target) {
        final var recall = MagicPathState.recall(player).orElse(null);
        if (recall == null || restricted(player.level().dimension().identifier()) || restricted(recall.dimension())
            || BrewMarkerState.inhibitsTeleport(player, 2)) return false;
        final ServerLevel level = player.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, recall.dimension()));
        if (level == null || !level.getWorldBorder().isWithinBounds(recall.position())) return false;
        level.getChunkAt(recall.position());
        final Vec3 arrival = Vec3.atBottomCenterOf(recall.position());
        final boolean accompany = target != null && !BrewMarkerState.inhibitsTeleport(target, 2);
        if (!clear(level, player, arrival) || accompany && !clear(level, target, arrival)) return false;
        if (!player.teleportTo(level, arrival.x, arrival.y, arrival.z, Set.of(), player.getYRot(), player.getXRot(), true)) {
            return false;
        }
        player.resetFallDistance();
        if (accompany) {
            target.resetFallDistance();
            target.teleport(new TeleportTransition(level, arrival, Vec3.ZERO,
                target.getYRot(), target.getXRot(), TeleportTransition.PLAY_PORTAL_SOUND));
        }
        return true;
    }
}
