package com.kadamitas.warlockery.dream;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ItemStackWithSlot;
import com.kadamitas.warlockery.fabric.event.PlayerCloneContext;

public final class SpiritManifestationState {
    private static final String ROOT = "WarlockerySpiritManifestation";
    private static final String EXPIRATION = "expiration";
    private static final String ACTIVE = "active";
    private static final String REMAINING = "ritual_ticks";
    private static final String PAUSED = "skip_next_deduction";
    private static final String RETURN_DIMENSION = "return_dimension";
    private static final String RETURN_X = "return_x";
    private static final String RETURN_Y = "return_y";
    private static final String RETURN_Z = "return_z";
    private static final String RETURN_YAW = "return_yaw";
    private static final String RETURN_PITCH = "return_pitch";
    private static final String STORED_INVENTORY = "stored_inventory";
    private static final String SELECTED_SLOT = "selected_slot";
    private static final Codec<List<ItemStackWithSlot>> INVENTORY_CODEC = ItemStackWithSlot.CODEC.listOf();

    private SpiritManifestationState() {
    }

    /** The rite banks its remaining time across dreams. A fetish can hold only one deduction. */
    public static void storeRitualTime(final ServerPlayer player, final int ticks) {
        final CompoundTag root = root(player);
        root.putInt(REMAINING, Math.max(0, ticks));
        WarlockeryEntityData.get(player).put(ROOT, root);
    }

    public static int remaining(final ServerPlayer player) {
        return WarlockeryEntityData.get(player).getCompound(ROOT)
            .map(root -> root.getIntOr(REMAINING, 0)).orElse(0);
    }

    public static boolean pauseNextDeduction(final ServerPlayer player) {
        if (!active(player) || remaining(player) <= 100) return false;
        final var data = WarlockeryEntityData.get(player).getCompound(ROOT).orElseThrow();
        data.putBoolean(PAUSED, true);
        return true;
    }

    public static boolean consumePause(final ServerPlayer player) {
        final var data = WarlockeryEntityData.get(player).getCompound(ROOT).orElseThrow();
        if (!data.getBooleanOr(PAUSED, false)) return false;
        data.remove(PAUSED);
        return true;
    }

    public static void finishDream(final ServerPlayer player) {
        final int ticks = remaining(player);
        clear(player);
        if (ticks > 0) storeRitualTime(player, ticks);
    }

    public static void grant(final ServerPlayer player, final long expiration) {
        final CompoundTag root = root(player);
        root.putLong(EXPIRATION, SpiritManifestationRules.extend(
            root.getLongOr(EXPIRATION, 0L),
            expiration
        ));
        WarlockeryEntityData.get(player).put(ROOT, root);
    }

    public static boolean granted(final ServerPlayer player, final long serverTick) {
        return WarlockeryEntityData.get(player).getCompound(ROOT)
            .map(root -> root.getIntOr(REMAINING, 0) >= 100
                || !SpiritManifestationRules.expired(serverTick, root.getLongOr(EXPIRATION, 0L)))
            .orElse(false);
    }

    public static long expiration(final ServerPlayer player) {
        return WarlockeryEntityData.get(player).getCompound(ROOT)
            .map(root -> root.getLongOr(EXPIRATION, 0L))
            .orElse(0L);
    }

    public static boolean active(final ServerPlayer player) {
        return WarlockeryEntityData.get(player).getCompound(ROOT)
            .map(root -> root.getBooleanOr(ACTIVE, false))
            .orElse(false);
    }

    public static void begin(
        final ServerPlayer player,
        final Identifier returnDimension,
        final double returnX,
        final double returnY,
        final double returnZ,
        final float returnYaw,
        final float returnPitch,
        final List<ItemStackWithSlot> storedInventory,
        final int selectedSlot
    ) {
        final CompoundTag root = root(player);
        root.putBoolean(ACTIVE, true);
        root.putString(RETURN_DIMENSION, returnDimension.toString());
        root.putDouble(RETURN_X, returnX);
        root.putDouble(RETURN_Y, returnY);
        root.putDouble(RETURN_Z, returnZ);
        root.putFloat(RETURN_YAW, returnYaw);
        root.putFloat(RETURN_PITCH, returnPitch);
        root.putInt(SELECTED_SLOT, selectedSlot);
        root.store(
            STORED_INVENTORY,
            INVENTORY_CODEC,
            player.registryAccess().createSerializationContext(NbtOps.INSTANCE),
            List.copyOf(storedInventory)
        );
        WarlockeryEntityData.get(player).put(ROOT, root);
    }

    public static Optional<ActiveManifestation> read(final ServerPlayer player) {
        return WarlockeryEntityData.get(player).getCompound(ROOT).flatMap(root -> {
            if (!root.getBooleanOr(ACTIVE, false)) {
                return Optional.empty();
            }
            final Identifier dimension = Identifier.tryParse(root.getStringOr(RETURN_DIMENSION, ""));
            final Optional<List<ItemStackWithSlot>> inventory = root.read(
                STORED_INVENTORY,
                INVENTORY_CODEC,
                player.registryAccess().createSerializationContext(NbtOps.INSTANCE)
            );
            if (dimension == null || inventory.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new ActiveManifestation(
                root.getLongOr(EXPIRATION, 0L),
                dimension,
                root.getDoubleOr(RETURN_X, 0.5),
                root.getDoubleOr(RETURN_Y, 64.0),
                root.getDoubleOr(RETURN_Z, 0.5),
                root.getFloatOr(RETURN_YAW, 0.0F),
                root.getFloatOr(RETURN_PITCH, 0.0F),
                inventory.orElseThrow(),
                root.getIntOr(SELECTED_SLOT, 0)
            ));
        });
    }

    public static void finish(final ServerPlayer player) {
        WarlockeryEntityData.get(player).getCompound(ROOT).ifPresent(root -> {
            root.putBoolean(ACTIVE, false);
            root.remove(PAUSED);
            root.remove(RETURN_DIMENSION);
            root.remove(RETURN_X);
            root.remove(RETURN_Y);
            root.remove(RETURN_Z);
            root.remove(RETURN_YAW);
            root.remove(RETURN_PITCH);
            root.remove(STORED_INVENTORY);
            root.remove(SELECTED_SLOT);
            WarlockeryEntityData.get(player).put(ROOT, root);
        });
    }

    public static void clear(final ServerPlayer player) {
        WarlockeryEntityData.get(player).remove(ROOT);
    }

    public static void copyAfterClone(final PlayerCloneContext event) {
        WarlockeryEntityData.get(event.getOriginal()).getCompound(ROOT)
            .ifPresent(root -> WarlockeryEntityData.get(event.getEntity()).put(ROOT, root.copy()));
    }

    private static CompoundTag root(final ServerPlayer player) {
        return WarlockeryEntityData.get(player).getCompound(ROOT).map(CompoundTag::copy).orElseGet(CompoundTag::new);
    }

    public record ActiveManifestation(
        long expiration,
        Identifier returnDimension,
        double returnX,
        double returnY,
        double returnZ,
        float returnYaw,
        float returnPitch,
        List<ItemStackWithSlot> storedInventory,
        int selectedSlot
    ) {
        public ActiveManifestation {
            storedInventory = List.copyOf(storedInventory);
        }
    }
}
