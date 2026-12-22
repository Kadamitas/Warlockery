package com.kadamitas.warlockery.dream;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.util.DataParsing;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import com.kadamitas.warlockery.fabric.event.PlayerCloneContext;

public final class SpiritWorldState {
    private static final String ROOT = "WarlockerySpiritWorldSession";
    private static final String DREAM = "WarlockerySleepingInventory";
    private static final String WAKING = "waking_vitals";
    private static final String ENTERING = "entering";
    private static final String RETURNING = "returning";
    private static final String INVENTORY = "inventory";
    private static final String HEALTH = "health";
    static final String NIGHTMARE_KILL = "WarlockeryLastNightmareKill";
    private static final String NIGHTMARE = "nightmare";
    private static final String DEMONIC_NIGHTMARE = "demonic_nightmare";
    private static final String SOURCE_DIMENSION = "source_dimension";
    private static final String SOURCE_X = "source_x";
    private static final String SOURCE_Y = "source_y";
    private static final String SOURCE_Z = "source_z";
    private static final String SOURCE_YAW = "source_yaw";
    private static final String SOURCE_PITCH = "source_pitch";
    private static final String BODY = "body";
    private static final String PORTAL = "portal";
    private static final String ORIGINAL_INVENTORY = "original_inventory";
    private static final String SELECTED_SLOT = "selected_slot";
    private static final Codec<List<ItemStackWithSlot>> INVENTORY_CODEC = ItemStackWithSlot.CODEC.listOf();

    private SpiritWorldState() {
    }

    static CompoundTag data(final Entity entity) {
        return WarlockeryEntityData.get(entity);
    }

    public static boolean active(final net.minecraft.world.entity.player.Player player) {
        return WarlockeryEntityData.get(player).getCompound(ROOT).isPresent();
    }

    public static void begin(final ServerPlayer player, final Session session) {
        // A native transfer can relocate the portal after entry. Keep the original body's vitals.
        final CompoundTag root = data(player).getCompound(ROOT).orElseGet(() -> {
            final CompoundTag fresh = new CompoundTag();
            fresh.put(WAKING, vitals(player));
            fresh.putBoolean(ENTERING, true);
            return fresh;
        });
        root.putBoolean(NIGHTMARE, session.nightmare());
        root.putBoolean(DEMONIC_NIGHTMARE, session.demonicNightmare());
        root.putString(SOURCE_DIMENSION, session.sourceDimension().toString());
        root.putDouble(SOURCE_X, session.sourceX());
        root.putDouble(SOURCE_Y, session.sourceY());
        root.putDouble(SOURCE_Z, session.sourceZ());
        root.putFloat(SOURCE_YAW, session.sourceYaw());
        root.putFloat(SOURCE_PITCH, session.sourcePitch());
        root.putBoolean("body_required", session.body() != null);
        if (session.body() != null) root.putString(BODY, session.body().toString());
        root.putLong(PORTAL, session.portal().asLong());
        root.putInt(SELECTED_SLOT, session.selectedSlot());
        root.store(
            ORIGINAL_INVENTORY,
            INVENTORY_CODEC,
            player.registryAccess().createSerializationContext(NbtOps.INSTANCE),
            session.originalInventory()
        );
        WarlockeryEntityData.get(player).put(ROOT, root);
    }

    public static Optional<Session> read(final ServerPlayer player) {
        return WarlockeryEntityData.get(player).getCompound(ROOT).flatMap(root -> read(player, root));
    }

    public static void clear(final net.minecraft.world.entity.player.Player player) {
        WarlockeryEntityData.get(player).remove(ROOT);
    }

    /** Settle cursor and crafting inputs while their source dimension still owns any overflow drops. */
    public static void settleMenus(final ServerPlayer player) {
        final boolean inventoryWasOpen = player.containerMenu == player.inventoryMenu;
        player.closeContainer();
        if (!inventoryWasOpen) player.inventoryMenu.removed(player);
    }

    public static List<ItemStackWithSlot> settledSnapshot(final ServerPlayer player) {
        settleMenus(player);
        return snapshot(player.getInventory());
    }

    /** Restore only withheld stacks; current allowed stacks may already have been consumed or dropped. */
    public static void rollbackBoundary(final ServerPlayer player, final List<ItemStackWithSlot> original,
        final java.util.function.Predicate<ItemStack> carried, final int selectedSlot) {
        final List<ItemStackWithSlot> current = settledSnapshot(player);
        restore(player.getInventory(), original.stream().filter(entry -> !carried.test(entry.stack())).toList(), selectedSlot);
        merge(player, current);
    }

    private static void merge(final ServerPlayer player, final List<ItemStackWithSlot> current) {
        for (ItemStackWithSlot entry : current) {
            final ItemStack stack = entry.stack().copy();
            if (entry.isValidInContainer(player.getInventory().getContainerSize())
                && player.getInventory().getItem(entry.slot()).isEmpty()) {
                player.getInventory().setItem(entry.slot(), stack);
            } else {
                player.getInventory().add(stack);
                if (!stack.isEmpty()) player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
    }

    public static List<ItemStackWithSlot> snapshot(final Inventory inventory) {
        return java.util.stream.IntStream.range(0, inventory.getContainerSize())
            .mapToObj(slot -> new ItemStackWithSlot(slot, inventory.getItem(slot).copy()))
            .filter(entry -> !entry.stack().isEmpty())
            .toList();
    }

    public static void restore(final Inventory inventory, final List<ItemStackWithSlot> snapshot, final int selectedSlot) {
        inventory.clearContent();
        snapshot.stream()
            .filter(entry -> entry.isValidInContainer(inventory.getContainerSize()))
            .forEach(entry -> inventory.setItem(entry.slot(), entry.stack().copy()));
        inventory.setSelectedSlot(Math.clamp(selectedSlot, 0, Inventory.getSelectionSize() - 1));
        inventory.setChanged();
    }

    public static void copyAfterClone(final PlayerCloneContext event) {
        final CompoundTag original = data(event.getOriginal());
        final CompoundTag destination = data(event.getEntity());
        for (String key : List.of(ROOT, DREAM)) {
            original.getCompound(key).ifPresent(value -> destination.put(key, value.copy()));
        }
        if (original.contains(NIGHTMARE_KILL)) {
            destination.putLong(NIGHTMARE_KILL, original.getLongOr(NIGHTMARE_KILL, 0L));
        }
    }

    private static CompoundTag vitals(final ServerPlayer player) {
        final TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.registryAccess());
        player.getFoodData().addAdditionalSaveData(output);
        final CompoundTag saved = output.buildResult();
        saved.putFloat(HEALTH, player.getHealth());
        return saved;
    }

    private static void applyVitals(final ServerPlayer player, final CompoundTag saved, final boolean dreaming) {
        player.setHealth(Math.max(dreaming ? 10.0F : 1.0F, saved.getFloatOr(HEALTH, player.getHealth())));
        player.getFoodData().readAdditionalSaveData(TagValueInput.create(
            ProblemReporter.DISCARDING, player.registryAccess(), saved));
        if (dreaming) player.getFoodData().eat(16, 0.8F);
    }

    private static Optional<List<ItemStackWithSlot>> inventory(final ServerPlayer player, final CompoundTag saved) {
        return saved.read(INVENTORY, INVENTORY_CODEC, player.registryAccess().createSerializationContext(NbtOps.INSTANCE));
    }

    /** Refuse entry before touching inventory if a removed mod made the sleeping inventory unreadable. */
    static boolean canResume(final ServerPlayer player) {
        return data(player).getCompound(DREAM).map(saved -> inventory(player, saved).isPresent()).orElse(true);
    }

    static boolean entering(final ServerPlayer player) {
        return data(player).getCompound(ROOT).map(root -> root.getBooleanOr(ENTERING, false)).orElse(false);
    }

    /** Only expose the previous dream after the dimension transfer has committed. */
    static void resumeDream(final ServerPlayer player) {
        final CompoundTag storage = data(player);
        final CompoundTag root = storage.getCompound(ROOT).orElseThrow();
        if (!root.getBooleanOr(ENTERING, false)) return;
        final Optional<CompoundTag> saved = storage.getCompound(DREAM);
        if (saved.isPresent()) {
            final CompoundTag dream = saved.orElseThrow();
            final List<ItemStackWithSlot> carried = snapshot(player.getInventory());
            restore(player.getInventory(), inventory(player, dream).orElseThrow(), dream.getIntOr(SELECTED_SLOT, 0));
            storage.remove(DREAM);
            merge(player, carried);
            applyVitals(player, dream, true);
        }
        root.remove(ENTERING);
    }

    /** Save withheld stacks before the loader exposes the filtered inventory to the destination. */
    static boolean stageReturn(final ServerPlayer player, final List<ItemStackWithSlot> complete, final int selectedSlot) {
        final CompoundTag root = data(player).getCompound(ROOT).orElseThrow();
        if (root.contains(RETURNING)) return false;
        final CompoundTag saved = vitals(player);
        saved.putInt(SELECTED_SLOT, selectedSlot);
        saved.store(INVENTORY, INVENTORY_CODEC, player.registryAccess().createSerializationContext(NbtOps.INSTANCE),
            complete.stream().filter(entry -> !entry.stack().is(WarlockeryTags.Items.SPIRIT_WORLD_EXPORTS)).toList());
        root.put(RETURNING, saved);
        return true;
    }

    static void recoverCanceledReturn(final ServerPlayer player) {
        final CompoundTag root = data(player).getCompound(ROOT).orElse(null);
        if (root == null) return;
        root.getCompound(RETURNING).ifPresent(saved -> {
            rollbackBoundary(player, inventory(player, saved).orElseThrow(), stack -> false, saved.getIntOr(SELECTED_SLOT, 0));
            root.remove(RETURNING);
        });
    }

    static void finishReturn(final ServerPlayer player) {
        final CompoundTag storage = data(player);
        final CompoundTag root = storage.getCompound(ROOT).orElseThrow();
        storage.put(DREAM, root.getCompound(RETURNING).orElseThrow());
        // A player who was asleep before this save format has no recorded waking stats.
        root.getCompound(WAKING).ifPresent(saved -> applyVitals(player, saved, false));
        clear(player);
    }

    private static Optional<Session> read(final ServerPlayer player, final CompoundTag root) {
        final Identifier sourceDimension = Identifier.tryParse(root.getStringOr(SOURCE_DIMENSION, ""));
        final UUID body = DataParsing.uuid(root.getStringOr(BODY, "")).orElse(null);
        final Optional<List<ItemStackWithSlot>> originalInventory = root.read(
            ORIGINAL_INVENTORY,
            INVENTORY_CODEC,
            player.registryAccess().createSerializationContext(NbtOps.INSTANCE)
        );
        if (sourceDimension == null || (body == null && root.getBooleanOr("body_required", true))
            || originalInventory.isEmpty() || !root.contains(PORTAL)) {
            return Optional.empty();
        }
        return Optional.of(new Session(
            root.getBooleanOr(NIGHTMARE, false),
            root.getBooleanOr(DEMONIC_NIGHTMARE, false),
            sourceDimension,
            root.getDoubleOr(SOURCE_X, 0.5),
            root.getDoubleOr(SOURCE_Y, 64.0),
            root.getDoubleOr(SOURCE_Z, 0.5),
            root.getFloatOr(SOURCE_YAW, 0.0F),
            root.getFloatOr(SOURCE_PITCH, 0.0F),
            body,
            BlockPos.of(root.getLongOr(PORTAL, BlockPos.ZERO.asLong())),
            List.copyOf(originalInventory.orElseThrow()),
            root.getIntOr(SELECTED_SLOT, 0)
        ));
    }

    public record Session(
        boolean nightmare,
        boolean demonicNightmare,
        Identifier sourceDimension,
        double sourceX,
        double sourceY,
        double sourceZ,
        float sourceYaw,
        float sourcePitch,
        @org.jspecify.annotations.Nullable UUID body,
        BlockPos portal,
        List<ItemStackWithSlot> originalInventory,
        int selectedSlot
    ) {
        public Session {
            originalInventory = List.copyOf(originalInventory);
            portal = portal.immutable();
        }
    }
}
