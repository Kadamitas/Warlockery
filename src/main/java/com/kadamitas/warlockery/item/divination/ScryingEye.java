package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.item.DollWorldBoundary;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.SympatheticVialItem;
import com.kadamitas.warlockery.item.WaystoneItem;
import com.kadamitas.warlockery.item.WaystoneState;
import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** One local camera. A fixed eye is never spawned and a living target is never moved. */
public final class ScryingEye {
    private static final double OVERHEAD_HEIGHT = 8.0;
    public static final int DURATION = 1200;
    private record View(Player owner, InteractionHand hand, Vec3 origin, WaystoneState.@Nullable Location position,
                        @Nullable SympatheticBinding sample, LivingEntity eye) {}
    private @Nullable View view;
    private int age;

    public static boolean channeling(final @Nullable Player player) {
        if (player == null || !player.isUsingItem()) return false;
        final var item = player.getUseItem().getItem();
        return item instanceof SympatheticVialItem
            || item instanceof WaystoneItem stone && stone.kind() == WaystoneItem.Kind.POSITION;
    }

    /** Resolve only in the reader's current level. Never load a chunk or ask for a new entity pairing. */
    public static @Nullable LivingEntity vialTarget(final Player reader, final SympatheticBinding sample) {
        if (!reader.isAlive() || reader.isRemoved() || reader.isSpectator()) return null;
        if (sample.targets(reader)) return reader;
        final var level = reader.level();
        if (!(level.getEntity(sample.targetId()) instanceof LivingEntity target)
                || !sample.targets(target) || target.level() != level || !target.isAlive() || target.isRemoved()
                || target.isSpectator() || target.isInvisibleTo(reader) || !level.isLoaded(target.blockPosition())) {
            return null;
        }
        if (reader instanceof ServerPlayer serverReader) {
            final var chunk = target.chunkPosition();
            if (serverReader.connection == null || serverReader.hasDisconnected()
                    || !serverReader.level().getChunkSource().chunkMap.isChunkTracked(serverReader, chunk.x(), chunk.z())
                    || !target.broadcastToPlayer(serverReader) || !DollWorldBoundary.sameSide(reader, target)) return null;
            if (target instanceof ServerPlayer other && (other.connection == null || other.hasDisconnected()
                    || !other.connection.isAcceptingMessages()
                    || other.level().getServer().getPlayerList().getPlayer(sample.targetId()) != other)) return null;
        }
        return target;
    }

    /** The chunk may be visible before the entity is paired, or beyond its individual tracking range. */
    public static boolean tracked(final ServerPlayer reader, final LivingEntity target) {
        if (target == reader) return true;
        final boolean[] paired = {false};
        reader.level().getChunkSource().chunkMap.forEachEntityTrackedBy(reader, entity -> {
            if (entity == target) paired[0] = true;
        });
        return paired[0];
    }

    public boolean active() {
        return view != null;
    }

    public boolean owns(final @Nullable Entity camera) {
        return view != null && view.eye() == camera;
    }

    /** Never replace an intervening spectator camera, another effect or a new world's camera. */
    public @Nullable Entity close(final @Nullable Player player, final @Nullable Entity current) {
        final boolean restore = owns(current) || view != null && current == null;
        view = null;
        age = 0;
        return restore ? player : current;
    }

    /** Anchor the lens, not the stand's feet. Resolve the ceiling once, never chase the terrain. */
    private static @Nullable ArmorStand fixedEye(final Player reader, final Vec3 mark) {
        final var level = reader.level();
        final var top = mark.add(0, OVERHEAD_HEIGHT, 0);
        final var hit = level.clip(new net.minecraft.world.level.ClipContext(mark.add(0, 0.01, 0), top.add(0, 0.1, 0),
            net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, reader));
        final double y = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
            ? top.y() : Math.min(top.y(), hit.getLocation().y() - 0.1);
        if (y <= mark.y() + 0.1) return null;
        final var eye = new ArmorStand(level, mark.x(), y, mark.z());
        eye.setNoGravity(true);
        eye.snapTo(new Vec3(mark.x(), y - eye.getEyeHeight(), mark.z()), reader.getYRot(), 90.0F);
        eye.setYHeadRot(reader.getYRot());
        eye.setOldPosAndRot();
        return eye;
    }

    public @Nullable Entity update(final @Nullable Player player, final @Nullable Entity current) {
        if (player == null || !player.isAlive() || player.isRemoved() || !channeling(player)
                || player.hurtTime > 0 || age >= DURATION) return close(player, current);
        final ItemStack held = player.getUseItem();
        final boolean vial = held.getItem() instanceof SympatheticVialItem;
        final var position = vial ? null : WaystoneState.read(held).orElse(null);
        final var sample = vial ? SympatheticBinding.read(held).orElse(null) : null;
        final var target = sample == null ? null : vialTarget(player, sample);
        if (vial ? target == null : position == null || !position.dimension().equals(player.level().dimension().identifier())) {
            return close(player, current);
        }
        final boolean follow = target != null && target != player;
        if (view != null) {
            if (!owns(current) || view.owner() != player || view.eye().level() != player.level()
                    || view.hand() != player.getUsedItemHand() || !Objects.equals(view.position(), position)
                    || !Objects.equals(view.sample(), sample) || follow && target != view.eye()
                    || player.position().distanceToSqr(view.origin()) > 0.25) {
                return close(player, current);
            }
        } else {
            if (current != player) return current;
            final LivingEntity eye;
            if (follow) {
                eye = target;
            } else {
                final var pos = position == null ? player.position() : Vec3.atBottomCenterOf(position.position());
                eye = fixedEye(player, pos);
                if (eye == null) return current;
            }
            view = new View(player, player.getUsedItemHand(), player.position(), position, sample, eye);
        }
        age++;
        return view.eye();
    }
}
