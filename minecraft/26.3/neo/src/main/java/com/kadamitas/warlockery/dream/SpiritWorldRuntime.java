package com.kadamitas.warlockery.dream;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.SpiritPortalBlock;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverBlock;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverMode;
import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModChunkTickets;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.ritual.ManifestationRuntime;
import com.kadamitas.warlockery.util.DataParsing;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import com.kadamitas.warlockery.brew.BrewNightmare;
import com.kadamitas.warlockery.entity.spectral.SpectralSteedEntity;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class SpiritWorldRuntime {
    public static final ResourceKey<Level> SPIRIT_WORLD = ResourceKey.create(
        Registries.DIMENSION,
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "spirit_world")
    );
    public static final String BODY_DREAMER = "WarlockerySpiritWorldDreamer";
    private static final ResourceKey<WorldClock> SPIRIT_CLOCK = ResourceKey.create(
        Registries.WORLD_CLOCK,
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "spirit_world")
    );
    private static final String SLEEPING_BREW_ATTEMPT = "WarlockerySpiritWorldSleepingBrewAttempt";
    private static final int INFLUENCE_RADIUS = 8;
    private static final int BODY_CHECK_INTERVAL = 20;
    private static final int NIGHTMARE_CHECK_INTERVAL = 100;
    private static final long NIGHTMARE_RESPITE_MS = 30_000L;
    private static final String NIGHTMARE_VICTIM = "WarlockeryNightmareVictim";
    private static final int SPIRIT_INTERVAL = 300;
    private static final int SPIRIT_CAP = 4;
    private static final Set<MinecraftServer> CONFIGURED_CLOCKS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<ServerPlayer, ServerLevel> GAME_TEST_DESTINATIONS = new WeakHashMap<>();
    private static final Map<ServerPlayer, EntryTransaction> PENDING_ENTRIES = new WeakHashMap<>();
    private static final Set<ServerPlayer> PENDING_EXITS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<ServerPlayer> INTERNAL_WAKES = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<ServerPlayer> PENDING_NIGHTMARES = Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean registered;

    private SpiritWorldRuntime() {
    }

    public static synchronized void registerEvents() {
        if (registered) {
            return;
        }
        registered = true;
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            final ServerLevel target = player.level().getServer().getLevel(event.getDimension());
            if (target != null && !prepareExternalTransfer(player, target)) event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true,
            net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent.class, event -> {
                if (event.isCanceled() && event.getEntity() instanceof ServerPlayer player) finishExternalTransfer(player, false);
            });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) finishExternalTransfer(player, true);
        });
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> tickLevel(event));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> tickPlayer(event));
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event) -> handleDamage(event));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingDropsEvent event) ->
            event.getDrops().addAll(takeBodyEquipment(event.getEntity())));
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
            (net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) ->
                nightmareKilled(event.getEntity(), event.getSource()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> SpiritWorldState.copyAfterClone(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> SpiritManifestationState.copyAfterClone(event));
    }

    public static EntryResult enterFromSleepingApple(final ServerPlayer player) {
        return enterInternal(player, true, false);
    }

    public static EntryResult enterFromSleepingBrew(final ServerPlayer player) {
        final long attempt = sleepingBrewMarker(player);
        if (attempt <= 0L || player.getPersistentData().getLongOr(SLEEPING_BREW_ATTEMPT, Long.MIN_VALUE) == attempt) {
            return new EntryResult(SpiritWorldRules.EntryDiagnostic.ALREADY_DREAMING, false);
        }
        player.getPersistentData().putLong(SLEEPING_BREW_ATTEMPT, attempt);
        return enterInternal(player, false, true);
    }

    public static EntryResult enter(final ServerPlayer player, final boolean forcedNightmare) {
        return enterInternal(player, forcedNightmare, false);
    }

    public static boolean enterAt(final ServerPlayer player, final Vec3 arrival) {
        return enterInternal(player, false, false, Optional.of(arrival)).entered();
    }

    /** Called before an external native dimension transfer, while the source pose is still authoritative. */
    public static boolean prepareExternalTransfer(final ServerPlayer player, final ServerLevel target) {
        if (INTERNAL_WAKES.contains(player) || ManifestationRuntime.isManagedTransfer(player)) return true;
        if (ManifestationRuntime.isActive(player) && !isSpiritWorld(player.level()) && isSpiritWorld(target)) {
            ManifestationRuntime.prepareExternalReturn(player);
            return true;
        }
        if (isSpiritWorld(player.level()) && !isSpiritWorld(target) && isDreaming(player)
            && !ManifestationRuntime.isActive(player)) {
            beginExternalExit(player);
            return true;
        }
        if (!isSpiritWorld(target) || isSpiritWorld(player.level()) || isDreaming(player) || player.isRemoved()) {
            return true;
        }
        return beginExternalTransfer(player).entered();
    }

    static EntryResult beginExternalTransfer(final ServerPlayer player) {
        return enterInternal(player, false, false, Optional.empty(), true);
    }

    static void beginExternalExit(final ServerPlayer player) {
        if (PENDING_EXITS.add(player)) prepareReturnInventory(player);
    }

    private static void prepareReturnInventory(final ServerPlayer player) {
        final List<ItemStackWithSlot> inventory = SpiritWorldState.settledSnapshot(player);
        final int selectedSlot = player.getInventory().getSelectedSlot();
        if (!SpiritWorldState.stageReturn(player, inventory, selectedSlot)) return;
        // Filter before native teleport: another command must never see mined resources in the waking world.
        SpiritWorldState.restore(player.getInventory(), SpiritWorldRules.exports(inventory,
            stack -> stack.is(WarlockeryTags.Items.SPIRIT_WORLD_EXPORTS)), selectedSlot);
    }

    public static void finishExternalTransfer(final ServerPlayer player, final boolean succeeded) {
        if (ManifestationRuntime.finishExternalReturn(player, succeeded)) return;
        if (PENDING_EXITS.remove(player)) {
            if (!succeeded || isSpiritWorld(player.level(), player)) {
                SpiritWorldState.recoverCanceledReturn(player);
            } else if (!wake(player, SpiritWorldRules.WakeCause.SESSION_RECOVERY)) {
                // Keep the filtered inventory while a temporarily unavailable source prevents final restoration.
                PENDING_EXITS.add(player);
            }
            return;
        }
        final EntryTransaction transaction = PENDING_ENTRIES.remove(player);
        if (transaction == null) return;
        if (!succeeded || !isSpiritWorld(player.level())) {
            SpiritWorldState.read(player).ifPresent(session -> removeBody(transaction.source(), session));
            removePortal(transaction.destination(), transaction.portal());
            SpiritWorldState.rollbackBoundary(player, transaction.inventory(), stack -> stack.is(WarlockeryTags.Items.SPIRIT_WORLD_CARRY_IN), transaction.selectedSlot());
            SpiritWorldState.clear(player);
            player.containerMenu.broadcastChanges();
            return;
        }
        SpiritWorldState.Session session = SpiritWorldState.read(player).orElseThrow();
        // Native PRE events need not expose the destination pose. Keep a usable gate beside the
        // final landing. If the requested column is unsafe, the prepared landing is still available.
        final var arrival = DreamLanding.near(player.level(), player.blockPosition(), player)
            .orElse(transaction.arrival());
        Vec3 point = arrival;
        if (session.portal().distSqr(BlockPos.containing(arrival)) > 64.0) {
            final var moved = placeReturnPortal(player.level(), BlockPos.containing(arrival), player);
            if (moved.isPresent()) {
                removePortal(transaction.destination(), transaction.portal());
                session = new SpiritWorldState.Session(session.nightmare(), session.demonicNightmare(),
                    session.sourceDimension(), session.sourceX(), session.sourceY(), session.sourceZ(),
                    session.sourceYaw(), session.sourcePitch(), session.body(), moved.get(),
                    session.originalInventory(), session.selectedSlot());
                SpiritWorldState.begin(player, session);
            } else {
                point = transaction.arrival();
            }
        }
        player.teleportTo(point.x(), point.y(), point.z());
        finishEntry(player, session.nightmare(), session.demonicNightmare());
    }

    /** Native loaders without a teleport RETURN event recover a canceled pending transfer on the next player tick. */
    public static void recoverPendingTransfer(final ServerPlayer player) {
        if (ManifestationRuntime.finishExternalReturn(player, isSpiritWorld(player.level()))) return;
        if (PENDING_EXITS.contains(player)) {
            finishExternalTransfer(player, !isSpiritWorld(player.level(), player));
            return;
        }
        if (PENDING_ENTRIES.containsKey(player)) {
            finishExternalTransfer(player, isSpiritWorld(player.level()));
            return;
        }
        // A disconnect can leave the persisted transaction without its original ServerPlayer.
        if (!SpiritWorldState.active(player)) return;
        if (SpiritWorldState.entering(player)) {
            SpiritWorldState.read(player).ifPresent(session -> {
                if (isSpiritWorld(player.level(), player)) {
                    finishEntry(player, session.nightmare(), session.demonicNightmare());
                } else {
                    SpiritWorldState.rollbackBoundary(player, session.originalInventory(), stack -> false, session.selectedSlot());
                    removeBody(player.level(), session);
                    removePortal(destination(player), session.portal());
                    SpiritWorldState.clear(player);
                }
            });
        } else if (isSpiritWorld(player.level(), player)) {
            SpiritWorldState.recoverCanceledReturn(player);
        }
    }

    public static boolean wake(final ServerPlayer player, final SpiritWorldRules.WakeCause cause) {
        final boolean first = INTERNAL_WAKES.add(player);
        try {
            return wakeInternal(player, cause);
        } finally {
            if (first) INTERNAL_WAKES.remove(player);
        }
    }

    private static boolean wakeInternal(final ServerPlayer player, final SpiritWorldRules.WakeCause cause) {
        if (ManifestationRuntime.isActive(player)
            && !ManifestationRuntime.returnToSpiritWorld(player, ManifestationRuntime.ReturnCause.PORTAL)) {
            return false;
        }
        final Optional<SpiritWorldState.Session> stored = SpiritWorldState.read(player);
        if (stored.isEmpty()) {
            return false;
        }
        final SpiritWorldState.Session session = stored.orElseThrow();
        final ServerLevel source = player.level().getServer().getLevel(ResourceKey.create(
            Registries.DIMENSION,
            session.sourceDimension()
        ));
        if (source == null) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.spirit_world.wake.source_unavailable"));
            return false;
        }
        final var arrival = DreamLanding.near(source,
            BlockPos.containing(session.sourceX(), session.sourceY(), session.sourceZ()), player);
        if (arrival.isEmpty()) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.spirit_world.wake.blocked"));
            return false;
        }
        final Vec3 point = arrival.orElseThrow();
        final ServerLevel dreamLevel = destination(player);
        prepareReturnInventory(player);
        final boolean teleported = player.teleportTo(
            source,
            point.x(),
            point.y(),
            point.z(),
            Set.of(),
            session.sourceYaw(),
            session.sourcePitch(),
            true
        );
        if (!teleported) {
            if (isSpiritWorld(player.level(), player)) SpiritWorldState.recoverCanceledReturn(player);
            player.sendOverlayMessage(Component.translatable("message.warlockery.spirit_world.wake.blocked"));
            return false;
        }
        removeBody(source, session);
        removePortal(dreamLevel, session.portal());
        // Observe what actually arrived: a transfer hook may have consumed part of an export.
        final List<ItemStackWithSlot> arrived = SpiritWorldRules.exports(SpiritWorldState.settledSnapshot(player),
            stack -> stack.is(WarlockeryTags.Items.SPIRIT_WORLD_EXPORTS));
        SpiritWorldState.restore(player.getInventory(), session.originalInventory(), session.selectedSlot());
        arrived.forEach(entry -> addOrDrop(player, entry.stack()));
        SpiritWorldState.finishReturn(player);
        PENDING_NIGHTMARES.remove(player);
        SpiritManifestationState.finishDream(player);
        GAME_TEST_DESTINATIONS.remove(player);
        player.removeEffect(MobEffects.DARKNESS);
        player.removeEffect(MobEffects.BLINDNESS);
        player.removeEffect(MobEffects.NAUSEA);
        player.removeEffect(MobEffects.HUNGER);
        player.removeEffect(MobEffects.SLOWNESS);
        player.setHealth(Math.max(1.0F, player.getHealth()));
        player.setDeltaMovement(Vec3.ZERO);
        player.containerMenu.broadcastChanges();
        player.sendSystemMessage(Component.translatable("message.warlockery.spirit_world.wake." + cause.id()));
        return true;
    }

    public static boolean isDreaming(final net.minecraft.world.entity.player.Player player) {
        return SpiritWorldState.active(player);
    }

    public static boolean isNightmare(final ServerPlayer player) {
        return SpiritWorldState.read(player).map(SpiritWorldState.Session::nightmare).orElse(false);
    }

    public static boolean isDemonicNightmare(final ServerPlayer player) {
        return SpiritWorldState.read(player).map(SpiritWorldState.Session::demonicNightmare).orElse(false);
    }

    public static boolean isSpiritWorld(final Level level) {
        return level.dimension().equals(SPIRIT_WORLD);
    }

    public static boolean isSpiritWorld(final Level level, final Player player) {
        return isSpiritWorld(level)
            || player instanceof ServerPlayer serverPlayer
                && SpiritWorldState.active(serverPlayer)
                && GAME_TEST_DESTINATIONS.get(serverPlayer) == level;
    }

    static void useGameTestDestination(final ServerPlayer player) {
        if (!(player.level().getServer() instanceof GameTestServer)) {
            throw new IllegalStateException("GameTest Spirit World destinations require a GameTest server");
        }
        GAME_TEST_DESTINATIONS.put(player, player.level());
    }

    private static ServerLevel destination(final ServerPlayer player) {
        final ServerLevel testDestination = GAME_TEST_DESTINATIONS.get(player);
        return testDestination != null ? testDestination : player.level().getServer().getLevel(SPIRIT_WORLD);
    }

    public static boolean wakeIfBodyMissing(final ServerPlayer player) {
        return SpiritWorldState.active(player)
            && !bodyPresent(player)
            && wake(player, SpiritWorldRules.WakeCause.BODY_DESTROYED);
    }

    public static boolean isSleepingBody(final Entity entity) {
        return entity.getPersistentData().contains(BODY_DREAMER);
    }

    public static Optional<UUID> bodyDreamer(final Entity entity) {
        return DataParsing.uuid(entity.getPersistentData().getStringOr(BODY_DREAMER, ""));
    }

    private static EntryResult enterInternal(
        final ServerPlayer player,
        final boolean forcedNightmare,
        final boolean sleepingBrew
    ) {
        return enterInternal(player, forcedNightmare, sleepingBrew, Optional.empty());
    }

    private static EntryResult enterInternal(
        final ServerPlayer player,
        final boolean forcedNightmare,
        final boolean sleepingBrew,
        final Optional<Vec3> requestedArrival
    ) {
        return enterInternal(player, forcedNightmare, sleepingBrew, requestedArrival, false);
    }

    private static EntryResult enterInternal(
        final ServerPlayer player,
        final boolean forcedNightmare,
        final boolean sleepingBrew,
        final Optional<Vec3> requestedArrival,
        final boolean prepareOnly
    ) {
        return enterInternal(player, forcedNightmare, sleepingBrew, requestedArrival, prepareOnly, false);
    }

    public static EntryResult enterFromFixedBrew(final ServerPlayer player) {
        return enterInternal(player, false, true, Optional.empty(), false, true);
    }

    private static EntryResult enterInternal(
        final ServerPlayer player,
        final boolean forcedNightmare,
        final boolean sleepingBrew,
        final Optional<Vec3> requestedArrival,
        final boolean prepareOnly,
        final boolean fixedBrew
    ) {
        final ServerLevel source = player.level();
        final ServerLevel destination = destination(player);
        final SpiritWorldRules.EntryDiagnostic diagnostic = SpiritWorldRules.diagnoseEntry(
            true,
            SpiritWorldState.active(player),
            isSpiritWorld(source),
            destination != null && SpiritWorldState.canResume(player)
        );
        if (!diagnostic.ready()) {
            player.sendOverlayMessage(Component.translatable(
                "message.warlockery.spirit_world.entry." + diagnostic.id()
            ));
            return new EntryResult(diagnostic, false);
        }
        final DreamInfluence influence = dreamInfluence(source, player.blockPosition(), fixedBrew);
        final boolean nightmare;
        final boolean demonicNightmare;
        if (fixedBrew) {
            final var environment = influence.environment();
            final double risk = 0.35 * Math.min(2, environment.demonHeart()) + 0.1 * Math.min(3, environment.fire());
            final double chance = environment.nightmareWeaver()
                ? Math.clamp(0.498 + risk - 0.1 * Math.min(3, environment.flowingSpirit())
                    - 0.1 * Math.min(2, environment.wispyCotton()), 0.0, 1.0)
                : 0.998;
            nightmare = chance >= 1.0 || chance > 0.0 && player.getRandom().nextDouble() < chance;
            demonicNightmare = nightmare && environment.nightmareWeaver() && environment.flowingSpirit() > 0
                && environment.demonHeart() > 0 && player.getRandom().nextDouble() < risk;
        } else {
            final double chance = SpiritWorldRules.nightmareChance(forcedNightmare, influence.environment());
            demonicNightmare = SpiritWorldRules.entersNightmare(
                SpiritWorldRules.demonicNightmareChance(SpiritWorldRules.demonicNightmareEligible(
                    sleepingBrew,
                    influence.environment().nightmareWeaver(),
                    influence.environment().flowingSpirit() > 0,
                    influence.environment().demonHeart() > 0
                )),
                player.getRandom().nextDouble()
            );
            nightmare = demonicNightmare
                || SpiritWorldRules.entersNightmare(chance, player.getRandom().nextDouble());
        }
        final BlockPos preferred = requestedArrival.map(BlockPos::containing).orElseGet(player::blockPosition);
        final var landing = DreamLanding.near(destination, preferred, player);
        final var gate = landing.flatMap(point -> placeReturnPortal(destination, BlockPos.containing(point), player));
        if (gate.isEmpty()) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.spirit_world.entry.destination_unavailable"));
            return new EntryResult(SpiritWorldRules.EntryDiagnostic.DESTINATION_UNAVAILABLE, nightmare);
        }
        final Vec3 arrivalPosition = landing.orElseThrow();
        final BlockPos portal = gate.orElseThrow();
        final Optional<Mannequin> body = spawnBody(source, player);
        if (body.isEmpty()) {
            removePortal(destination, portal);
            player.sendOverlayMessage(Component.translatable("message.warlockery.spirit_world.entry.body_failed"));
            return new EntryResult(SpiritWorldRules.EntryDiagnostic.DESTINATION_UNAVAILABLE, nightmare);
        }
        retainBodyChunk(source, player.blockPosition());
        final List<ItemStackWithSlot> completeInventory = SpiritWorldState.settledSnapshot(player);
        final List<ItemStackWithSlot> carriedIntoDream = SpiritWorldRules.exports(
            completeInventory,
            stack -> stack.is(WarlockeryTags.Items.SPIRIT_WORLD_CARRY_IN)
        );
        final List<ItemStackWithSlot> originalInventory = completeInventory.stream()
            .filter(entry -> !entry.stack().is(WarlockeryTags.Items.SPIRIT_WORLD_CARRY_IN))
            .toList();
        final int selectedSlot = player.getInventory().getSelectedSlot();
        final SpiritWorldState.Session session = new SpiritWorldState.Session(
            nightmare,
            demonicNightmare,
            source.dimension().identifier(),
            player.getX(),
            player.getY(),
            player.getZ(),
            player.getYRot(),
            player.getXRot(),
            body.map(Entity::getUUID).orElse(null),
            portal,
            originalInventory,
            selectedSlot
        );
        SpiritWorldState.begin(player, session);
        player.getInventory().clearContent();
        carriedIntoDream.stream()
            .filter(entry -> entry.isValidInContainer(player.getInventory().getContainerSize()))
            .forEach(entry -> player.getInventory().setItem(entry.slot(), entry.stack().copy()));
        player.getInventory().setChanged();
        if (prepareOnly) {
            PENDING_ENTRIES.put(player, new EntryTransaction(source, destination, completeInventory,
                selectedSlot, portal, arrivalPosition));
            return new EntryResult(SpiritWorldRules.EntryDiagnostic.READY, nightmare);
        }
        final boolean teleported = player.teleportTo(
            destination,
            arrivalPosition.x,
            arrivalPosition.y,
            arrivalPosition.z,
            Set.of(),
            player.getYRot(),
            player.getXRot(),
            true
        );
        if (!teleported) {
            SpiritWorldState.rollbackBoundary(player, completeInventory, stack -> stack.is(WarlockeryTags.Items.SPIRIT_WORLD_CARRY_IN), selectedSlot);
            SpiritWorldState.clear(player);
            body.ifPresent(Entity::discard);
            removePortal(destination, portal);
            player.sendOverlayMessage(Component.translatable("message.warlockery.spirit_world.entry.teleport_failed"));
            return new EntryResult(SpiritWorldRules.EntryDiagnostic.DESTINATION_UNAVAILABLE, nightmare);
        }
        finishEntry(player, nightmare, demonicNightmare);
        return new EntryResult(SpiritWorldRules.EntryDiagnostic.READY, nightmare);
    }

    private static void finishEntry(final ServerPlayer player, final boolean nightmare, final boolean demonicNightmare) {
        player.setDeltaMovement(Vec3.ZERO);
        SpiritWorldState.resumeDream(player);
        BrewMarkerState.remove(player, BrewMarkerKind.SLEEPING);
        if (nightmare) {
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, true, false, true));
            spawnNightmare(player.level(), player);
        } else {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, true, false, true));
        }
        if (demonicNightmare) {
            player.sendSystemMessage(Component.translatable("message.warlockery.spirit_world.entry.demonic_nightmare"));
        }
        player.sendSystemMessage(Component.translatable(
            nightmare
                ? "message.warlockery.spirit_world.entry.nightmare"
                : "message.warlockery.spirit_world.entry.dream"
        ));
    }

    private record EntryTransaction(ServerLevel source, ServerLevel destination,
        List<ItemStackWithSlot> inventory, int selectedSlot, BlockPos portal, Vec3 arrival) { }

    private static void tickLevel(final LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && isSpiritWorld(level)) {
            configureClock(level);
            DreamSites.tick(level);
            // Resolve an arrival as soon as both entity sections can be queried, even if the
            // player is still acknowledging the world change and has no living tick yet.
            if (!PENDING_NIGHTMARES.isEmpty()) {
                for (final ServerPlayer player : level.players()) {
                    if (PENDING_NIGHTMARES.contains(player) && player.isAlive() && isNightmare(player)) {
                        spawnNightmare(level, player);
                    }
                }
            }
        }
    }

    private static void tickPlayer(final PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        recoverPendingTransfer(player);
        if (!SpiritWorldState.active(player)) return;
        if (ManifestationRuntime.isActive(player)) {
            if (player.tickCount % BODY_CHECK_INTERVAL == 0) {
                wakeIfBodyMissing(player);
            }
            return;
        }
        if (!isSpiritWorld(player.level(), player)) {
            wake(player, SpiritWorldRules.WakeCause.SESSION_RECOVERY);
            return;
        }
        if (player.tickCount % BODY_CHECK_INTERVAL == 0 && wakeIfBodyMissing(player)) {
            return;
        }
        if (isNightmare(player)) {
            if (player.tickCount % 40 == 0) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, true, false, true));
            }
            if (player.tickCount % NIGHTMARE_CHECK_INTERVAL == 0) {
                if (isDemonicNightmare(player)) demonicEvent(player.level(), player);
                spawnNightmare(player.level(), player);
            }
        }
        tickNaturalSources(player);
    }

    private static void handleDamage(final LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
            || !SpiritWorldState.active(player)
            || !SpiritWorldRules.fatalDreamDamage(player.getHealth(), event.getNewDamage())) {
            return;
        }
        if (!com.kadamitas.warlockery.entity.CreatureCombat.isNullifyingHunterShot(event)
            && com.kadamitas.warlockery.item.DollItem.tryLethalGuard(
                player, event.getSource(), event.getNewDamage())) {
            event.setNewDamage(0.0F);
            return;
        }
        event.setNewDamage(0.0F);
        player.setHealth(Math.max(1.0F, player.getHealth()));
        player.level().getServer().execute(() -> {
            if (ManifestationRuntime.isActive(player)) {
                ManifestationRuntime.returnToSpiritWorld(player, ManifestationRuntime.ReturnCause.FATAL_DAMAGE);
            } else {
                wake(player, SpiritWorldRules.WakeCause.FATAL_DAMAGE);
            }
        });
    }

    private static long sleepingBrewMarker(final ServerPlayer player) {
        return BrewMarkerState.data(player, BrewMarkerKind.SLEEPING)
            .map(marker -> marker.getLongOr("expiration", 0L))
            .orElse(0L);
    }

    private static Optional<Mannequin> spawnBody(final ServerLevel level, final ServerPlayer player) {
        final Mannequin body = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.EVENT);
        if (body == null) return Optional.empty();
        final CompoundTag appearance = new CompoundTag();
        appearance.putBoolean("immovable", true);
        appearance.putBoolean("hide_description", true);
        appearance.putString("pose", "sleeping");
        body.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), appearance));
        body.setPos(player.getBlockX() + 0.5, player.getY(), player.getBlockZ() + 0.5);
        body.setYRot(player.getYRot());
        body.setYBodyRot(player.getYRot());
        body.setYHeadRot(player.getYRot());
        body.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
        body.setPose(Pose.SLEEPING);
        body.setHealth(player.getHealth());
        body.setNoGravity(true);
        body.setCustomName(Component.translatable("entity.warlockery.sleeping_body", player.getDisplayName()));
        body.setCustomNameVisible(true);
        body.getPersistentData().putString(BODY_DREAMER, player.getStringUUID());
        return level.addFreshEntity(body) ? Optional.of(body) : Optional.empty();
    }

    private static BlockPos safeSurface(final ServerLevel level, final BlockPos origin) {
        final int x = Math.clamp(origin.getX(), -29_999_900, 29_999_900);
        final int z = Math.clamp(origin.getZ(), -29_999_900, 29_999_900);
        final int y = Math.clamp(
            level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z),
            level.getMinY() + 2,
            level.getMaxY() - 3
        );
        return new BlockPos(x, y, z);
    }

    private static Optional<BlockPos> placeReturnPortal(
        final ServerLevel level, final BlockPos arrival, final ServerPlayer player
    ) {
        final BlockState gate = ModBlocks.ALL.get("spiritportal").get().defaultBlockState();
        // Keep the single wake gate reachable in a cave. Never overwrite a wall, a plant or another gate.
        for (final BlockPos candidate : BlockPos.withinManhattan(arrival, 10)) {
            if (Math.abs(candidate.getY() - arrival.getY()) > 2) continue;
            final int dx = candidate.getX() - arrival.getX();
            final int dz = candidate.getZ() - arrival.getZ();
            if ((dx == 0 && dz == 0) || dx * dx + dz * dz > 36 || !level.hasChunkAt(candidate)) continue;
            if (!DreamLanding.open(level, candidate)) continue;
            final BlockPos pos = candidate.immutable();
            if (MagicBlockProtection.mayReplace(level, pos, player) && level.isEmptyBlock(pos)
                && level.setBlockAndUpdate(pos, gate)) return Optional.of(pos);
        }
        return Optional.empty();
    }

    private static DreamInfluence dreamInfluence(
        final ServerLevel level,
        final BlockPos center,
        final boolean fixedBrew
    ) {
        boolean nightmareWeaver = false;
        int flowingSpirit = 0;
        int wispyCotton = 0;
        int demonHeart = 0;
        int fire = 0;
        for (final BlockPos pos : BlockPos.betweenClosed(
            center.offset(-INFLUENCE_RADIUS, -INFLUENCE_RADIUS, -INFLUENCE_RADIUS),
            center.offset(INFLUENCE_RADIUS, INFLUENCE_RADIUS, INFLUENCE_RADIUS)
        )) {
            if (!level.isLoaded(pos) || !fixedBrew && pos.distSqr(center) > INFLUENCE_RADIUS * INFLUENCE_RADIUS) {
                continue;
            }
            final BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof DreamWeaverBlock) {
                if (state.getValue(DreamWeaverBlock.MODE) == DreamWeaverMode.NIGHTMARES) {
                    nightmareWeaver = true;
                }
                continue;
            }
            if (state.is(ModBlocks.ALL.get("spiritflowing").get()) && (!fixedBrew || state.getFluidState().isSource())) {
                flowingSpirit++;
            }
            if (state.is(ModBlocks.ALL.get("somniancotton").get())) {
                wispyCotton++;
            }
            if (state.is(ModBlocks.ALL.get("demonheart").get())) {
                demonHeart++;
            }
            if (state.is(BlockTags.FIRE)) {
                fire++;
            }
        }
        return new DreamInfluence(new SpiritWorldRules.NightmareEnvironment(
            nightmareWeaver,
            flowingSpirit,
            wispyCotton,
            demonHeart,
            fire
        ));
    }

    private static ChunkPos retainBodyChunk(final ServerLevel source, final BlockPos position) {
        final ChunkPos chunk = new ChunkPos(position.getX() >> 4, position.getZ() >> 4);
        source.getChunkSource().addTicketWithRadius(ModChunkTickets.SLEEPING_BODY.get(), chunk, 2);
        source.getChunkAt(position);
        return chunk;
    }

    private static boolean bodyPresent(final ServerPlayer player) {
        return SpiritWorldState.read(player).map(session -> {
            if (session.body() == null) return true;
            final ServerLevel source = player.level().getServer().getLevel(ResourceKey.create(
                Registries.DIMENSION,
                session.sourceDimension()
            ));
            if (source == null) {
                return true;
            }
            final ChunkPos bodyChunk = retainBodyChunk(source, BlockPos.containing(session.sourceX(), session.sourceY(), session.sourceZ()));
            if (!source.isPositionTickingWithEntitiesLoaded(bodyChunk.pack())) {
                return true;
            }
            final Entity body = source.getEntity(session.body());
            return body != null && body.isAlive() && isSleepingBody(body);
        }).orElse(false);
    }

    /** Return only equipment actually offered to the body; the player's inventory escrow is never read here. */
    public static void releaseBodyEquipment(final Entity body) {
        takeBodyEquipment(body).forEach(item -> body.level().addFreshEntity(item));
    }

    private static List<net.minecraft.world.entity.item.ItemEntity> takeBodyEquipment(final Entity entity) {
        if (!(entity instanceof Mannequin body) || !isSleepingBody(body)
            || !(body.level() instanceof ServerLevel level)) return List.of();
        final List<net.minecraft.world.entity.item.ItemEntity> drops = new java.util.ArrayList<>();
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            final ItemStack stack = body.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            final ItemStack offered = stack.copy();
            body.setItemSlot(slot, ItemStack.EMPTY);
            drops.add(new net.minecraft.world.entity.item.ItemEntity(level, body.getX(), body.getY(), body.getZ(), offered));
        }
        return drops;
    }

    private static void removeBody(final ServerLevel source, final SpiritWorldState.Session session) {
        if (session.body() == null) return;
        source.getChunkAt(BlockPos.containing(session.sourceX(), session.sourceY(), session.sourceZ()));
        final Entity body = source.getEntity(session.body());
        if (body != null && isSleepingBody(body)) {
            releaseBodyEquipment(body);
            body.discard();
        }
    }

    private static void removePortal(final ServerLevel level, final BlockPos portal) {
        if (level == null) {
            return;
        }
        final Block portalBlock = ModBlocks.ALL.get("spiritportal").get();
        final BlockState state = level.getBlockState(portal);
        if (state.is(portalBlock) && !SpiritPortalBlock.framed(state)) {
            level.destroyBlock(portal, false);
        }
    }

    public static void nightmareKilled(final Entity victim, final net.minecraft.world.damagesource.DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer player && isSpiritWorld(victim.level(), player)
            && hunts(victim, player)) {
            SpiritWorldState.data(player).putLong(SpiritWorldState.NIGHTMARE_KILL, System.currentTimeMillis());
        }
    }

    private static boolean hunts(final Entity mob, final ServerPlayer player) {
        return mob.typeHolder().is(WarlockeryTags.EntityTypes.NIGHTMARES)
            && player.getStringUUID().equals(SpiritWorldState.data(mob).getStringOr(NIGHTMARE_VICTIM, ""));
    }

    static boolean nearbyNightmare(final ServerPlayer player) {
        return BoundedEntityQuery.any(player.level(), Mob.class, AABB.ofSize(player.position(), 36, 36, 36),
            mob -> mob.isAlive() && hunts(mob, player));
    }

    static void spawnNightmare(final ServerLevel level, final ServerPlayer player) {
        // Teleportation can place the dreamer before the destination entity sections become visible.
        // Querying them too early lets a quick second visit create another hunter in the same place.
        final BlockPos column = spawnColumn(level, player, 2);
        if (!level.isPositionTickingWithEntitiesLoaded(ChunkPos.pack(player.blockPosition()))
            || !level.isPositionTickingWithEntitiesLoaded(ChunkPos.pack(column))) {
            PENDING_NIGHTMARES.add(player);
            return;
        }
        PENDING_NIGHTMARES.remove(player);
        final long lastKill = SpiritWorldState.data(player).getLongOr(SpiritWorldState.NIGHTMARE_KILL, 0L);
        if (System.currentTimeMillis() - lastKill <= NIGHTMARE_RESPITE_MS || nearbyNightmare(player)) return;
        final Entity created = ModEntities.ALL.get("nightmare").get().create(level, EntitySpawnReason.EVENT);
        if (!(created instanceof SpectralSteedEntity nightmare)) return;
        final BlockPos spawn = spawnSpace(level, column);
        if (spawn == null) return;
        SpiritWorldState.data(nightmare).putString(NIGHTMARE_VICTIM, player.getStringUUID());
        BrewNightmare.haunt(nightmare, player);
        nightmare.snapTo(spawn.getX() + 0.5, spawn.getY() + 0.05, spawn.getZ() + 0.5);
        if (!level.noCollision(nightmare)) {
            nightmare.discard();
            return;
        }
        nightmare.setPersistenceRequired();
        level.addFreshEntity(nightmare);
    }

    private static void addOrDrop(final ServerPlayer player, final ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        player.getInventory().add(stack);
        if (!stack.isEmpty()) player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
    }

    private static void configureClock(final ServerLevel level) {
        final MinecraftServer server = level.getServer();
        final Holder<WorldClock> clock = level.registryAccess()
            .lookupOrThrow(Registries.WORLD_CLOCK)
            .getOrThrow(SPIRIT_CLOCK);
        synchronized (CONFIGURED_CLOCKS) {
            if (CONFIGURED_CLOCKS.add(server)) {
                level.clockManager().setPaused(clock, true);
            }
        }
        final boolean anyNightmare = server.getPlayerList().getPlayers().stream()
            .filter(SpiritWorldRuntime::isDreaming)
            .anyMatch(SpiritWorldRuntime::isNightmare);
        final long desired = SpiritWorldRules.dreamClockTime(anyNightmare);
        if (level.clockManager().getInstance(clock).totalTicks() != desired) {
            level.clockManager().setTotalTicks(clock, desired);
        }
    }

    private static void tickNaturalSources(final ServerPlayer player) {
        final int offset = player.getUUID().hashCode();
        final long gameTime = player.level().getGameTime();
        if (SpiritWorldRules.naturalSourceScheduled(gameTime, offset, SPIRIT_INTERVAL)) {
            spawnNaturalSpirit(player.level(), player);
        }
    }

    private static void spawnNaturalSpirit(final ServerLevel level, final ServerPlayer player) {
        final var type = ModEntities.ALL.get("spirit").get();
        final int present = BoundedEntityQuery.collect(
            level, Mob.class, new AABB(player.blockPosition()).inflate(48.0), mob -> mob.getType() == type, SPIRIT_CAP
        ).size();
        if (!SpiritWorldRules.belowNaturalSourceCap(present, SPIRIT_CAP)
            || level.getRandom().nextDouble() >= 0.4) {
            return;
        }
        final Entity created = type.create(level, EntitySpawnReason.NATURAL);
        if (!(created instanceof Mob spirit)) {
            return;
        }
        final int x = player.blockPosition().getX() + level.getRandom().nextInt(33) - 16;
        final int z = player.blockPosition().getZ() + level.getRandom().nextInt(33) - 16;
        final BlockPos spawn = safeSurface(level, new BlockPos(x, player.blockPosition().getY(), z));
        spirit.snapTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
        if (level.noCollision(spirit)) {
            level.addFreshEntity(spirit);
        } else {
            spirit.discard();
        }
    }

    private static BlockPos spawnColumn(final ServerLevel level, final ServerPlayer player, final int minimum) {
        // Each axis independently selects one of the nine offsets used for a dream pursuer.
        final int x = level.getRandom().nextInt(9) - 4;
        final int z = level.getRandom().nextInt(9) - 4;
        return player.blockPosition().offset(x <= 0 ? x - minimum : x + minimum, 0,
            z <= 0 ? z - minimum : z + minimum);
    }

    private static @org.jspecify.annotations.Nullable BlockPos spawnSpace(final ServerLevel level, final BlockPos column) {
        BlockPos floor = column;
        while (!level.isEmptyBlock(floor) && floor.getY() < column.getY() + 8) floor = floor.above();
        while (level.isEmptyBlock(floor) && floor.getY() > level.getMinY()) floor = floor.below();
        return !level.isEmptyBlock(floor) && level.isEmptyBlock(floor.above()) && level.isEmptyBlock(floor.above(2))
            ? floor.above() : null;
    }

    private static void demonicEvent(final ServerLevel level, final ServerPlayer player) {
        final double roll = level.getRandom().nextDouble();
        if (roll < 0.65) {
            final double x = player.getX() - 2.0 + level.getRandom().nextInt(5);
            final double y = player.getY() + 15.0;
            final double z = player.getZ() - 2.0 + level.getRandom().nextInt(5);
            final Vec3 downward = new Vec3(0.0, -0.1, 0.0);
            if (roll < 0.50) {
                level.addFreshEntity(new SmallFireball(level, x, y, z, downward));
            } else {
                final LargeFireball fireball = new LargeFireball(EntityTypes.FIREBALL, level);
                fireball.setPos(x, y, z);
                fireball.setDeltaMovement(downward);
                level.addFreshEntity(fireball);
            }
        } else if (roll < 0.75) {
            final var type = ModEntities.ALL.get("demon").get();
            final var hostiles = BoundedEntityQuery.collect(level, Mob.class, AABB.ofSize(player.position(), 36, 36, 36),
                mob -> mob.isAlive() && (mob.getType() == type
                    || mob.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER), 10);
            if (hostiles.size() >= 10 || hostiles.stream().filter(mob -> mob.getType() == type).count() >= 2) return;
            final BlockPos column = spawnColumn(level, player, 4);
            if (!level.isPositionTickingWithEntitiesLoaded(ChunkPos.pack(column))) return;
            final BlockPos spawn = spawnSpace(level, column);
            if (spawn == null || !(type.create(level, EntitySpawnReason.EVENT) instanceof Mob demon)) return;
            demon.snapTo(spawn.getX() + 0.5, spawn.getY() + 0.05, spawn.getZ() + 0.5);
            if (level.noCollision(demon)) level.addFreshEntity(demon);
        }
    }

    public record EntryResult(SpiritWorldRules.EntryDiagnostic diagnostic, boolean nightmare) {
        public boolean entered() {
            return diagnostic.ready();
        }
    }

    private record DreamInfluence(SpiritWorldRules.NightmareEnvironment environment) {
    }
}
