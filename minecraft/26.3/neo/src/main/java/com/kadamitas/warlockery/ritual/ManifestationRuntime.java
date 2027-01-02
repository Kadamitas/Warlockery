package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.dream.DreamLanding;
import com.kadamitas.warlockery.dream.SpiritManifestationRules;
import com.kadamitas.warlockery.dream.SpiritManifestationState;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.dream.SpiritWorldState;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ManifestationRuntime {
    private static final Set<ServerPlayer> MANAGED_TRANSFERS = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<ServerPlayer, ReturnTransaction> PENDING_RETURNS = new java.util.WeakHashMap<>();

    public static boolean isManagedTransfer(final ServerPlayer player) {
        return MANAGED_TRANSFERS.contains(player);
    }

    private static boolean managedTeleport(final ServerPlayer player, final java.util.function.BooleanSupplier transfer) {
        final boolean first = MANAGED_TRANSFERS.add(player);
        try { return transfer.getAsBoolean(); }
        finally { if (first) MANAGED_TRANSFERS.remove(player); }
    }

    private ManifestationRuntime() {
    }

    static Diagnostic diagnose(final @Nullable ServerPlayer target) {
        if (target == null) {
            return Diagnostic.MISSING_BOUND_TARGET;
        }
        if (!com.kadamitas.warlockery.block.CoffinRest.isResting(target) && !SpiritWorldRuntime.isDreaming(target)) {
            return Diagnostic.TARGET_AWAKE;
        }
        return SpiritManifestationState.granted(target, target.level().getServer().getTickCount())
            ? Diagnostic.ALREADY_MANIFESTED : Diagnostic.READY;
    }

    static void charge(final ServerPlayer player, final int duration) {
        SpiritManifestationState.storeRitualTime(player, duration);
        player.sendSystemMessage(Component.translatable(
            "message.warlockery.manifestation.granted", duration / 20
        ));
    }

    public static boolean manifest(
        final ServerLevel level,
        final BlockPos center,
        final ServerPlayer dreamer,
        final int duration
    ) {
        if (diagnose(dreamer) != Diagnostic.READY) {
            return false;
        }
        final long expiration = level.getServer().getTickCount() + Math.max(20, duration);
        SpiritManifestationState.grant(dreamer, expiration);
        dreamer.sendSystemMessage(Component.translatable(
            "message.warlockery.manifestation.granted",
            Math.max(1, duration / 20)
        ));
        return true;
    }

    public static SpiritManifestationRules.Decision portalDecision(final ServerPlayer player) {
        final long tick = player.level().getServer().getTickCount();
        final boolean destination = SpiritWorldState.read(player).isPresent();
        return SpiritManifestationRules.enter(
            SpiritWorldRuntime.isDreaming(player),
            SpiritWorldRuntime.isSpiritWorld(player.level(), player),
            SpiritManifestationState.granted(player, tick),
            SpiritManifestationState.active(player),
            destination
        );
    }

    public static boolean canEnterPortal(final ServerPlayer player) {
        return portalDecision(player).ready();
    }

    public static boolean enterPortal(final ServerPlayer player, final BlockPos portal) {
        if (player.isPassenger() || player.isVehicle()) return false;
        final SpiritManifestationRules.Decision decision = portalDecision(player);
        if (!decision.ready()) {
            player.sendOverlayMessage(Component.translatable(
                "message.warlockery.manifestation." + decision.id()
            ));
            return false;
        }
        // Manifestation enters the Overworld. Waking is the separate trip back to the sleeping body.
        final ServerLevel destination = player.level().getServer().overworld();
        final Optional<Vec3> arrival = DreamLanding.column(destination, player.blockPosition(), player);
        if (arrival.isEmpty()) {
            player.sendOverlayMessage(Component.translatable(
                "message.warlockery.manifestation.destination_unavailable"
            ));
            return false;
        }
        final List<ItemStackWithSlot> completeInventory = SpiritWorldState.settledSnapshot(player);
        final List<ItemStackWithSlot> storedInventory = completeInventory.stream()
            .filter(entry -> !canCrossSpiritBoundary(entry.stack()))
            .toList();
        final List<ItemStackWithSlot> carriedItems = completeInventory.stream()
            .filter(entry -> canCrossSpiritBoundary(entry.stack()))
            .toList();
        final int selectedSlot = player.getInventory().getSelectedSlot();
        SpiritManifestationState.begin(
            player,
            player.level().dimension().identifier(),
            player.getX(),
            player.getY(),
            player.getZ(),
            player.getYRot(),
            player.getXRot(),
            storedInventory,
            selectedSlot
        );
        player.getInventory().clearContent();
        carriedItems.forEach(entry -> player.getInventory().setItem(entry.slot(), entry.stack().copy()));
        player.getInventory().setChanged();
        final Vec3 target = arrival.orElseThrow();
        final boolean teleported = managedTeleport(player, () -> player.teleportTo(
            destination,
            target.x(),
            target.y(),
            target.z(),
            Set.of(),
            player.getYRot(),
            player.getXRot(),
            true
        ));
        if (!teleported) {
            SpiritWorldState.rollbackBoundary(player, completeInventory, ManifestationRuntime::canCrossSpiritBoundary, selectedSlot);
            SpiritManifestationState.finish(player);
            return false;
        }
        player.setPortalCooldown(60);
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, true, false, true));
        player.sendSystemMessage(Component.translatable("message.warlockery.manifestation.entered"));
        return true;
    }

    public static boolean returnToSpiritWorld(final ServerPlayer player, final ReturnCause cause) {
        final Optional<SpiritManifestationState.ActiveManifestation> stored = SpiritManifestationState.read(player);
        if (stored.isEmpty()) {
            return false;
        }
        final SpiritManifestationState.ActiveManifestation manifestation = stored.orElseThrow();
        final ServerLevel destination = player.level().getServer().getLevel(ResourceKey.create(
            Registries.DIMENSION,
            manifestation.returnDimension()
        ));
        if (destination == null) {
            return false;
        }
        final Optional<Vec3> arrival = returnLanding(destination, player, manifestation);
        if (arrival.isEmpty()) return false;
        final Vec3 target = arrival.orElseThrow();
        prepareExternalReturn(player);
        final boolean teleported = managedTeleport(player, () -> player.teleportTo(
            destination, target.x(), target.y(), target.z(),
            Set.of(), player.getYRot(), player.getXRot(), true));
        finishReturn(player, teleported, cause);
        return teleported;
    }

    private static Optional<Vec3> returnLanding(final ServerLevel level, final ServerPlayer player,
                                               final SpiritManifestationState.ActiveManifestation saved) {
        return DreamLanding.column(level, player.blockPosition(), player).or(() ->
            DreamLanding.near(level, BlockPos.containing(saved.returnX(), saved.returnY(), saved.returnZ()), player));
    }

    /** Prepare while still outside, before a command or another mod transfers the manifested player. */
    public static void prepareExternalReturn(final ServerPlayer player) {
        if (PENDING_RETURNS.containsKey(player)) return;
        final var manifestation = SpiritManifestationState.read(player).orElseThrow();
        final List<ItemStackWithSlot> complete = SpiritWorldState.settledSnapshot(player);
        final int selected = player.getInventory().getSelectedSlot();
        PENDING_RETURNS.put(player, new ReturnTransaction(manifestation, player.level(), player.position(), complete, selected));
        SpiritWorldState.restore(player.getInventory(), complete.stream()
            .filter(entry -> canReturnWithGhost(entry.stack()))
            .toList(), selected);
    }

    public static boolean finishExternalReturn(final ServerPlayer player, final boolean succeeded) {
        if (isManagedTransfer(player)) return false;
        final var transaction = PENDING_RETURNS.get(player);
        if (transaction == null) return false;
        final var saved = transaction.manifestation();
        final boolean handled = finishReturn(player, succeeded, ReturnCause.PORTAL);
        if (succeeded && player.level().dimension().identifier().equals(saved.returnDimension())) {
            returnLanding(player.level(), player, saved)
                .ifPresent(point -> player.teleportTo(point.x(), point.y(), point.z()));
        }
        return handled;
    }

    private static boolean finishReturn(final ServerPlayer player, final boolean succeeded, final ReturnCause cause) {
        final ReturnTransaction transaction = PENDING_RETURNS.remove(player);
        if (transaction == null) return false;
        final var manifestation = transaction.manifestation();
        if (!succeeded || !player.level().dimension().identifier().equals(manifestation.returnDimension())) {
            SpiritWorldState.rollbackBoundary(player, transaction.inventory(),
                ManifestationRuntime::canReturnWithGhost, transaction.selectedSlot());
            player.containerMenu.broadcastChanges();
            return true;
        }
        // Physical acquisitions stay at the exact departure location, never at the newly arrived Spirit position.
        transaction.inventory().stream().map(ItemStackWithSlot::stack)
            .filter(stack -> !canReturnWithGhost(stack))
            .forEach(stack -> transaction.source().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(
                transaction.source(), transaction.position().x, transaction.position().y, transaction.position().z, stack.copy())));
        final List<ItemStackWithSlot> carried = SpiritWorldState.snapshot(player.getInventory());
        SpiritWorldState.restore(player.getInventory(), manifestation.storedInventory(), manifestation.selectedSlot());
        carried.forEach(entry -> addOrDrop(player, entry.stack().copy()));
        SpiritManifestationState.finish(player);
        player.removeEffect(MobEffects.GLOWING);
        player.setHealth(Math.max(1.0F, player.getHealth()));
        player.setDeltaMovement(Vec3.ZERO);
        player.setPortalCooldown(60);
        player.containerMenu.broadcastChanges();
        player.sendSystemMessage(Component.translatable("message.warlockery.manifestation.returned." + cause.id()));
        return true;
    }

    private record ReturnTransaction(SpiritManifestationState.ActiveManifestation manifestation,
        ServerLevel source, Vec3 position, List<ItemStackWithSlot> inventory, int selectedSlot) { }

    public static boolean isActive(final ServerPlayer player) {
        return SpiritManifestationState.active(player);
    }

    public static void tick(final ServerLevel level) {
        final long tick = level.getServer().getTickCount();
        level.players().stream()
            .filter(SpiritManifestationState::active)
            .toList() // Returning to the spirit world removes the player from this level.
            .forEach(player -> {
                final int remaining = SpiritManifestationState.remaining(player);
                if (remaining > 0 && player.tickCount % 100 == 0
                    && (!SpiritManifestationState.consumePause(player) || remaining <= 100)) {
                    final int next = Math.max(0, remaining - 100);
                    SpiritManifestationState.storeRitualTime(player, next);
                    if (next == 1200 || next == 600 || next == 300) {
                        player.sendSystemMessage(Component.translatable(
                            "message.warlockery.manifestation.countdown", next / 20
                        ));
                    }
                }
                if (!SpiritManifestationState.granted(player, tick)) {
                    returnToSpiritWorld(player, ReturnCause.EXPIRED);
                    return;
                }
                if (player.tickCount % 20 == 0) {
                    player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, true, false, true));
                    level.sendParticles(
                        ParticleTypes.SOUL,
                        player.getX(),
                        player.getY() + 1.0,
                        player.getZ(),
                        6,
                        0.3,
                        0.6,
                        0.3,
                        0.01
                    );
                }
            });
    }

    public static boolean pauseNextDeduction(final ServerPlayer player) {
        return SpiritManifestationState.pauseNextDeduction(player);
    }

    private static boolean canCrossSpiritBoundary(final ItemStack stack) {
        return stack.is(com.kadamitas.warlockery.registry.ModItems.ALL.get("ingredient_icy_needle").get());
    }

    private static boolean canReturnWithGhost(final ItemStack stack) {
        return canCrossSpiritBoundary(stack)
            || com.kadamitas.warlockery.block.fetish.FetishBindingState.read(stack).isPresent();
    }

    private static void addOrDrop(final ServerPlayer player, final ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    public enum ReturnCause {
        ICY_NEEDLE("icy_needle"),
        FATAL_DAMAGE("fatal_damage"),
        EXPIRED("expired"),
        PORTAL("portal");

        private final String id;

        ReturnCause(final String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    static int durationTicks(final int baseDuration, final int participants) {
        final long duration = Math.max(20, baseDuration) + (long) Math.max(0, participants - 1) * 500L;
        return (int) Math.min(Integer.MAX_VALUE, duration);
    }

    enum Diagnostic {
        MISSING_BOUND_TARGET("bound_sleeping_target"),
        TARGET_AWAKE("sleeping_target"),
        ALREADY_MANIFESTED("unmanifested_target"),
        READY("manifestation_ready");

        private final String id;

        Diagnostic(final String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }
}
