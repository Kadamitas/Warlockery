package com.kadamitas.warlockery.network;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.compat.viewer.RecipeViewerCatalogSync;
import com.kadamitas.warlockery.item.FlyingBroomItem;
import com.kadamitas.warlockery.ritual.RitualManager;
import com.kadamitas.warlockery.ritual.RitualRequirementText;
import com.kadamitas.warlockery.ritual.RitualSessionData;
import com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private static final int MAX_RITUALS = 128;
    private static final int MAX_REQUIREMENTS = 32;
    private static final int MAX_STRING = 256;
    private static java.util.function.BiConsumer<Object, RecipeViewerCatalogPayload> clientCatalogHandler = (connection, payload) -> { };
    private static Consumer<OpenRitualScreenPayload> clientScreenHandler = payload -> {
    };
    private static Consumer<DollActivationPayload> clientDollHandler = payload -> {
    };
    private static Consumer<SupernaturalSnapshotPayload> clientSupernaturalHandler = payload -> {
    };
    private static Consumer<BrewTintPayload> clientTintHandler = payload -> { };
    private static Consumer<PlayerWolfVisualPayload> clientPlayerWolfVisualHandler = payload -> {
    };

    private ModNetwork() {
    }

    public static void init(final IEventBus modBus) {
        modBus.addListener(ModNetwork::registerPayloads);
    }

    public static void registerClientPayloadHandlers(final RegisterClientPayloadHandlersEvent event) {
        event.register(RecipeViewerCatalogPayload.TYPE,
            (payload, context) -> clientCatalogHandler.accept(context.connection(), payload));
        event.register(OpenRitualScreenPayload.TYPE, ModNetwork::handleOpenScreen);
        event.register(DollActivationPayload.TYPE, ModNetwork::handleDollActivation);
        event.register(SupernaturalSnapshotPayload.TYPE, ModNetwork::handleSupernaturalSnapshot);
        event.register(PlayerWolfVisualPayload.TYPE, ModNetwork::handlePlayerWolfVisual);
        event.register(BrewTintPayload.TYPE, (payload, context) -> clientTintHandler.accept(payload));
    }

    private static void registerPayloads(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar("11");
        registrar.playToClient(RecipeViewerCatalogPayload.TYPE, RecipeViewerCatalogPayload.STREAM_CODEC);
        registrar.playToClient(OpenRitualScreenPayload.TYPE, OpenRitualScreenPayload.STREAM_CODEC);
        registrar.playToClient(DollActivationPayload.TYPE, DollActivationPayload.STREAM_CODEC);
        registrar.playToClient(SupernaturalSnapshotPayload.TYPE, SupernaturalSnapshotPayload.STREAM_CODEC);
        registrar.playToClient(PlayerWolfVisualPayload.TYPE, PlayerWolfVisualPayload.STREAM_CODEC);
        registrar.playToClient(BrewTintPayload.TYPE, BrewTintPayload.STREAM_CODEC);
        registrar.playToServer(RitualActionPayload.TYPE, RitualActionPayload.STREAM_CODEC, ModNetwork::handleRitualAction);
        registrar.playToServer(
            SupernaturalActionPayload.TYPE,
            SupernaturalActionPayload.STREAM_CODEC,
            ModNetwork::handleSupernaturalAction
        );
        registrar.playToServer(
            BroomControlPayload.TYPE,
            BroomControlPayload.STREAM_CODEC,
            ModNetwork::handleBroomControl
        );
    }

    public static void queueRecipeViewerCatalog(
        final net.minecraft.server.MinecraftServer server, final List<ServerPlayer> players
    ) {
        final List<ServerPlayer> recipients = List.copyOf(players);
        server.execute(() -> sendRecipeViewerCatalog(recipients));
    }

    public static void sendRecipeViewerCatalog(final List<ServerPlayer> players) {
        if (players.isEmpty()) return;
        final List<RecipeViewerCatalogPayload> packets;
        try {
            packets = RecipeViewerCatalogSync.serverPackets();
        } catch (RuntimeException exception) {
            Warlockery.LOGGER.error("Unable to synchronize recipe viewer catalog", exception);
            return;
        }
        for (ServerPlayer player : players) {
            if (player.connection == null) continue;
            for (RecipeViewerCatalogPayload payload : packets) {
                if (player.connection.hasChannel(RecipeViewerCatalogPayload.TYPE)) PacketDistributor.sendToPlayer(player, payload);
            }
        }
    }

    public static void openRitualScreen(final ServerPlayer player, final BlockPos center) {
        if (player.distanceToSqr(Vec3.atCenterOf(center)) > 64.0 || !player.level().isLoaded(center)
            || !RitualManager.isCircleCenter(player.level(), center)
            || !com.kadamitas.warlockery.item.RitualBookAccess.require(player)) return;
        sendOptions(player, center, true);
    }

    public static void refreshCompletedRitual(
        final ServerLevel level, final BlockPos center, final ServerPlayer player
    ) {
        if (player == null || player.connection == null || !player.connection.isAcceptingMessages()
            || !player.connection.hasChannel(OpenRitualScreenPayload.TYPE)) {
            return;
        }
        // Travel can move the caster out of refresh range or into another dimension. Read the original circle.
        PacketDistributor.sendToPlayer(player,
            new OpenRitualScreenPayload(center, RitualManager.INSTANCE.options(level, center, player), false));
    }

    public static void setClientCatalogHandler(
        final java.util.function.BiConsumer<Object, RecipeViewerCatalogPayload> handler
    ) {
        clientCatalogHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void setClientScreenHandler(final Consumer<OpenRitualScreenPayload> handler) {
        clientScreenHandler = handler;
    }

    public static void setClientDollHandler(final Consumer<DollActivationPayload> handler) {
        clientDollHandler = handler;
    }

    public static void setClientSupernaturalHandler(final Consumer<SupernaturalSnapshotPayload> handler) {
        clientSupernaturalHandler = handler;
    }

    public static void setClientTintHandler(final Consumer<BrewTintPayload> handler) {
        clientTintHandler = handler;
    }

    public static void setClientPlayerWolfVisualHandler(final Consumer<PlayerWolfVisualPayload> handler) {
        clientPlayerWolfVisualHandler = Objects.requireNonNull(handler, "handler");
    }

    public static void notifyDollActivation(
        final ServerPlayer player,
        final String dollKind,
        final int displayTicks
    ) {
        if (player.connection == null || !player.connection.hasChannel(DollActivationPayload.TYPE)) {
            return;
        }
        PacketDistributor.sendToPlayer(
            player,
            new DollActivationPayload(dollKind, Math.clamp(displayTicks, 1, 20 * 10))
        );
    }

    public static void sendSupernaturalSnapshot(
        final ServerPlayer player,
        final SupernaturalSnapshot snapshot
    ) {
        if (player.connection == null || !player.connection.hasChannel(SupernaturalSnapshotPayload.TYPE)) {
            return;
        }
        PacketDistributor.sendToPlayer(player, new SupernaturalSnapshotPayload(snapshot));
    }

    public static void broadcastBrewTint(final LivingEntity target, final int rgb, final int ticks) {
        if (target.level().isClientSide() || target instanceof ServerPlayer player && player.connection == null) {
            return;
        }
        final BrewTintPayload payload = new BrewTintPayload(target.getId(), rgb, ticks);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(target, payload);
    }

    public static void broadcastPlayerWolfVisual(final ServerPlayer player, final PlayerWolfVisualPayload payload) {
        if (!supportsPlayerWolfVisual(player)) {
            return;
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            player,
            payload
        );
    }

    public static void sendPlayerWolfVisual(
        final ServerPlayer recipient,
        final PlayerWolfVisualPayload payload
    ) {
        if (supportsPlayerWolfVisual(recipient)) {
            PacketDistributor.sendToPlayer(recipient, payload);
        }
    }

    public static void clearPlayerWolfVisual(final ServerPlayer player) {
        if (!supportsPlayerWolfVisual(player)) {
            return;
        }
        PacketDistributor.sendToPlayersTrackingEntity(
            player,
            new PlayerWolfVisualPayload(player.getUUID(), WerewolfShape.HUMAN)
        );
    }

    public static void requestSupernaturalAction(final SupernaturalAction action) {
        ClientPacketDistributor.sendToServer(new SupernaturalActionPayload(action));
    }

    public static void requestBroomControl(
        final int strafe,
        final int forward,
        final boolean ascend,
        final boolean gliding
    ) {
        ClientPacketDistributor.sendToServer(
            new BroomControlPayload(
                (byte) Math.clamp(strafe, -1, 1),
                (byte) Math.clamp(forward, -1, 1),
                ascend,
                gliding
            )
        );
    }

    public static void requestRefresh(final BlockPos center) {
        ClientPacketDistributor.sendToServer(new RitualActionPayload(center, "", false, false));
    }

    public static void requestSelection(final BlockPos center, final String ritualId) {
        ClientPacketDistributor.sendToServer(new RitualActionPayload(center, ritualId, false, false));
    }

    public static void requestActivation(final BlockPos center, final String ritualId) {
        ClientPacketDistributor.sendToServer(new RitualActionPayload(center, ritualId, true, false));
    }

    public static void requestCancellation(final BlockPos center) {
        ClientPacketDistributor.sendToServer(new RitualActionPayload(center, "", false, true));
    }

    private static void sendOptions(final ServerPlayer player, final BlockPos center, final boolean mayOpen) {
        if (!(player.level() instanceof ServerLevel level)
            || player.connection == null
            || !player.connection.hasChannel(OpenRitualScreenPayload.TYPE)) {
            return;
        }
        PacketDistributor.sendToPlayer(
            player,
            new OpenRitualScreenPayload(center, RitualManager.INSTANCE.options(level, center, player), mayOpen)
        );
    }

    private static void handleOpenScreen(
        final OpenRitualScreenPayload payload,
        final IPayloadContext context
    ) {
        clientScreenHandler.accept(payload);
    }

    private static void handleDollActivation(
        final DollActivationPayload payload,
        final IPayloadContext context
    ) {
        clientDollHandler.accept(payload);
    }

    private static void handleSupernaturalSnapshot(
        final SupernaturalSnapshotPayload payload,
        final IPayloadContext context
    ) {
        clientSupernaturalHandler.accept(payload);
    }

    private static void handlePlayerWolfVisual(
        final PlayerWolfVisualPayload payload,
        final IPayloadContext context
    ) {
        clientPlayerWolfVisualHandler.accept(payload);
    }

    private static void handleSupernaturalAction(
        final SupernaturalActionPayload payload,
        final IPayloadContext context
    ) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        switch (payload.action()) {
            case CYCLE -> SupernaturalProgressionRuntime.cyclePower(player);
            case ACTIVATE -> SupernaturalProgressionRuntime.activateSelectedPower(player);
        }
    }

    private static void handleBroomControl(
        final BroomControlPayload payload,
        final IPayloadContext context
    ) {
        if (context.player() instanceof ServerPlayer player) {
            FlyingBroomItem.setControls(
                player,
                new com.kadamitas.warlockery.item.FlyingBroomRules.ControlInput(
                    Math.clamp(payload.strafe(), -1, 1),
                    Math.clamp(payload.forward(), -1, 1),
                    payload.ascend()
                ),
                payload.gliding()
            );
        }
    }

    private static void handleRitualAction(
        final RitualActionPayload payload,
        final IPayloadContext context
    ) {
        if (!(context.player() instanceof ServerPlayer player)
            || !(player.level() instanceof ServerLevel level)
            || player.distanceToSqr(Vec3.atCenterOf(payload.center())) > 64.0
            || !level.isLoaded(payload.center())
            || !RitualManager.isCircleCenter(level, payload.center())) {
            return;
        }
        if (!com.kadamitas.warlockery.item.RitualBookAccess.require(player)) return;
        if (!payload.ritualId().isEmpty() && !payload.cancel()) {
            final Identifier selected = Identifier.tryParse(payload.ritualId());
            if (selected == null || RitualManager.INSTANCE.option(level, payload.center(), player, selected).isEmpty()) return;
            if (level.getBlockEntity(payload.center()) instanceof com.kadamitas.warlockery.block.entity.CircleHeartBlockEntity heart) {
                heart.select(player, selected.toString());
            }
        }
        if (payload.cancel()
            && RitualSessionData.get(level).cancel(level, payload.center(), player.getUUID())) {
            player.sendSystemMessage(Component.translatable("message.warlockery.ritual.stopped"));
        }
        if (payload.activate()) {
            final Identifier ritualId = Identifier.tryParse(payload.ritualId());
            // Activation already knows which requirements refused it. Naming them here is what the player was
            // previously sent to read off the screen for themselves.
            final List<RitualManager.RequirementStatus> unmet = ritualId == null
                ? List.of()
                : RitualManager.INSTANCE.activate(level, payload.center(), player, ritualId);
            if (ritualId == null || !unmet.isEmpty()) {
                player.sendSystemMessage(RitualRequirementText.notice(
                    unmet,
                    "message.warlockery.ritual.failed_requirements",
                    "message.warlockery.ritual.failed_detailed"
                ));
            }
        }
        sendOptions(player, payload.center(), false);
    }

    public record OpenRitualScreenPayload(
        BlockPos center,
        List<RitualManager.RitualOption> options,
        boolean mayOpen
    ) implements CustomPacketPayload {
        public static final Type<OpenRitualScreenPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "open_ritual_screen")
        );
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenRitualScreenPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public OpenRitualScreenPayload decode(final RegistryFriendlyByteBuf input) {
                    final BlockPos center = input.readBlockPos();
                    final int count = readBoundedSize(input, MAX_RITUALS, "ritual options");
                    final List<RitualManager.RitualOption> options = IntStream.range(0, count)
                        .mapToObj(_ -> readOption(input))
                        .toList();
                    return new OpenRitualScreenPayload(center, options, input.readBoolean());
                }

                @Override
                public void encode(final RegistryFriendlyByteBuf output, final OpenRitualScreenPayload value) {
                    output.writeBlockPos(value.center());
                    final List<RitualManager.RitualOption> options = value.options().stream().limit(MAX_RITUALS).toList();
                    output.writeVarInt(options.size());
                    options.forEach(option -> writeOption(output, option));
                    output.writeBoolean(value.mayOpen());
                }
            };

        public OpenRitualScreenPayload {
            options = List.copyOf(options);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record RitualActionPayload(
        BlockPos center,
        String ritualId,
        boolean activate,
        boolean cancel
    ) implements CustomPacketPayload {
        public static final Type<RitualActionPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "ritual_action")
        );
        public static final StreamCodec<RegistryFriendlyByteBuf, RitualActionPayload> STREAM_CODEC =
            StreamCodec.of(
                (output, value) -> {
                    output.writeBlockPos(value.center());
                    output.writeUtf(value.ritualId(), MAX_STRING);
                    output.writeBoolean(value.activate());
                    output.writeBoolean(value.cancel());
                },
                input -> new RitualActionPayload(
                    input.readBlockPos(),
                    input.readUtf(MAX_STRING),
                    input.readBoolean(),
                    input.readBoolean()
                )
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record DollActivationPayload(String dollKind, int displayTicks) implements CustomPacketPayload {
        public static final Type<DollActivationPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "doll_activation")
        );
        public static final StreamCodec<RegistryFriendlyByteBuf, DollActivationPayload> STREAM_CODEC =
            StreamCodec.of(
                (output, value) -> {
                    output.writeUtf(value.dollKind(), MAX_STRING);
                    output.writeVarInt(value.displayTicks());
                },
                input -> new DollActivationPayload(
                    input.readUtf(MAX_STRING),
                    Math.clamp(input.readVarInt(), 1, 20 * 10)
                )
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public enum SupernaturalAction {
        CYCLE,
        ACTIVATE
    }

    public record SupernaturalActionPayload(SupernaturalAction action) implements CustomPacketPayload {
        public static final Type<SupernaturalActionPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "supernatural_action")
        );
        public static final StreamCodec<RegistryFriendlyByteBuf, SupernaturalActionPayload> STREAM_CODEC =
            StreamCodec.of(
                (output, value) -> output.writeByte(value.action().ordinal()),
                input -> new SupernaturalActionPayload(actionAt(input.readUnsignedByte()))
            );

        private static SupernaturalAction actionAt(final int ordinal) {
            return ordinal >= 0 && ordinal < SupernaturalAction.values().length
                ? SupernaturalAction.values()[ordinal]
                : SupernaturalAction.CYCLE;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record BroomControlPayload(
        byte strafe,
        byte forward,
        boolean ascend,
        boolean gliding
    ) implements CustomPacketPayload {
        public static final Type<BroomControlPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "broom_control")
        );
        public static final StreamCodec<RegistryFriendlyByteBuf, BroomControlPayload> STREAM_CODEC =
            StreamCodec.of(
                (output, value) -> {
                    output.writeByte(value.strafe());
                    output.writeByte(value.forward());
                    output.writeBoolean(value.ascend());
                    output.writeBoolean(value.gliding());
                },
                input -> new BroomControlPayload(
                    input.readByte(),
                    input.readByte(),
                    input.readBoolean(),
                    input.readBoolean()
                )
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SupernaturalSnapshot(
        String identity,
        int level,
        int resource,
        int maxResource,
        String selectedPower,
        String shape,
        String questTitle,
        String questProgress,
        int selectedPowerCharges,
        int powerCooldownTicks,
        String magicPath,
        int magicResource,
        int magicMaxResource,
        boolean sanguine,
        int preyTargetEntityId
    ) {
        public SupernaturalSnapshot(
            final String identity,
            final int level,
            final int resource,
            final int maxResource,
            final String selectedPower,
            final String shape,
            final String questTitle,
            final String questProgress
        ) {
            this(identity, level, resource, maxResource, selectedPower, shape, questTitle, questProgress,
                -1, 0, "", 0, 0, false, -1);
        }

        public SupernaturalSnapshot(
            final String identity, final int level, final int resource, final int maxResource,
            final String selectedPower, final String shape, final String questTitle, final String questProgress,
            final int selectedPowerCharges, final int powerCooldownTicks, final String magicPath,
            final int magicResource, final int magicMaxResource
        ) {
            this(identity, level, resource, maxResource, selectedPower, shape, questTitle, questProgress,
                selectedPowerCharges, powerCooldownTicks, magicPath, magicResource, magicMaxResource, false, -1);
        }

        public SupernaturalSnapshot {
            identity = safe(identity);
            level = Math.clamp(level, 0, 10);
            maxResource = Math.max(0, maxResource);
            resource = Math.clamp(resource, 0, maxResource);
            selectedPower = safe(selectedPower);
            shape = safe(shape);
            questTitle = safe(questTitle);
            questProgress = safe(questProgress);
            selectedPowerCharges = Math.max(-1, selectedPowerCharges);
            powerCooldownTicks = Math.max(0, powerCooldownTicks);
            magicPath = safe(magicPath);
            magicMaxResource = Math.max(0, magicMaxResource);
            magicResource = Math.clamp(magicResource, 0, magicMaxResource);
            preyTargetEntityId = Math.max(-1, preyTargetEntityId);
        }

        public boolean active() {
            return !identity.isBlank()
                && !"none".equalsIgnoreCase(identity)
                && !identity.endsWith(".none");
        }

        public float resourceFraction() {
            return maxResource == 0 ? 0.0F : (float) resource / maxResource;
        }

        public boolean magicActive() {
            return !magicPath.isBlank() && magicMaxResource > 0;
        }

        public float magicResourceFraction() {
            return magicMaxResource == 0 ? 0.0F : (float) magicResource / magicMaxResource;
        }

        private static String safe(final String value) {
            return value == null ? "" : value;
        }
    }

    public record SupernaturalSnapshotPayload(SupernaturalSnapshot snapshot) implements CustomPacketPayload {
        public static final Type<SupernaturalSnapshotPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "supernatural_snapshot")
        );
        public static final StreamCodec<RegistryFriendlyByteBuf, SupernaturalSnapshotPayload> STREAM_CODEC =
            StreamCodec.of(
                (output, value) -> writeSnapshot(output, value.snapshot()),
                input -> new SupernaturalSnapshotPayload(readSnapshot(input))
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record BrewTintPayload(int entityId, int rgb, int ticks) implements CustomPacketPayload {
        public static final Type<BrewTintPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "brew_tint")
        );
        public static final StreamCodec<RegistryFriendlyByteBuf, BrewTintPayload> STREAM_CODEC =
            StreamCodec.of(
                (output, value) -> {
                    output.writeVarInt(value.entityId());
                    output.writeInt(value.rgb());
                    output.writeVarInt(value.ticks());
                },
                input -> new BrewTintPayload(input.readVarInt(), input.readInt(), input.readVarInt())
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record PlayerWolfVisualPayload(
        UUID playerId,
        WerewolfShape shape,
        ResourceKey<WolfVariant> wolfVariant
    ) implements CustomPacketPayload {
        public static final Type<PlayerWolfVisualPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "player_wolf_visual")
        );
        public static final StreamCodec<RegistryFriendlyByteBuf, PlayerWolfVisualPayload> STREAM_CODEC =
            StreamCodec.of(
                (output, value) -> {
                    output.writeUUID(value.playerId());
                    output.writeVarInt(value.shape().ordinal());
                    if (value.shape() != WerewolfShape.HUMAN) {
                        output.writeResourceKey(value.wolfVariant());
                    }
                },
                input -> {
                    final UUID playerId = input.readUUID();
                    final WerewolfShape shape = shapeAt(input.readVarInt());
                    return shape == WerewolfShape.HUMAN
                        ? new PlayerWolfVisualPayload(playerId, shape)
                        : new PlayerWolfVisualPayload(playerId, shape, input.readResourceKey(Registries.WOLF_VARIANT));
                }
            );

        public PlayerWolfVisualPayload(final UUID playerId, final WerewolfShape shape) {
            this(playerId, shape, WolfVariants.DEFAULT);
        }

        public PlayerWolfVisualPayload {
            Objects.requireNonNull(playerId, "playerId");
            Objects.requireNonNull(shape, "shape");
            wolfVariant = shape == WerewolfShape.HUMAN
                ? WolfVariants.DEFAULT
                : Objects.requireNonNull(wolfVariant, "wolfVariant");
        }

        private static WerewolfShape shapeAt(final int ordinal) {
            return ordinal >= 0 && ordinal < WerewolfShape.values().length
                ? WerewolfShape.values()[ordinal]
                : WerewolfShape.HUMAN;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static RitualManager.RitualOption readOption(final RegistryFriendlyByteBuf input) {
        final String id = input.readUtf(MAX_STRING);
        final String title = input.readUtf(MAX_STRING);
        final String description = input.readUtf(MAX_STRING);
        final int power = input.readVarInt();
        final int altarPower = input.readVarInt();
        final int castingTime = input.readVarInt();
        final int size = readBoundedSize(input, MAX_REQUIREMENTS, "ritual requirements");
        final List<RitualManager.RequirementStatus> requirements = IntStream.range(0, size)
            .mapToObj(_ -> new RitualManager.RequirementStatus(
                input.readUtf(MAX_STRING),
                input.readUtf(MAX_STRING),
                input.readVarInt(),
                input.readVarInt(),
                input.readBoolean()
            ))
            .toList();
        return new RitualManager.RitualOption(
            id, title, description, power, altarPower, castingTime, requirements, input.readBoolean()
        );
    }

    private static void writeOption(final RegistryFriendlyByteBuf output, final RitualManager.RitualOption option) {
        output.writeUtf(option.id(), MAX_STRING);
        output.writeUtf(option.title(), MAX_STRING);
        output.writeUtf(option.description(), MAX_STRING);
        output.writeVarInt(option.power());
        output.writeVarInt(option.altarPower());
        output.writeVarInt(option.castingTime());
        final List<RitualManager.RequirementStatus> requirements = option.requirements().stream()
            .limit(MAX_REQUIREMENTS)
            .toList();
        output.writeVarInt(requirements.size());
        requirements.forEach(requirement -> {
            output.writeUtf(requirement.category(), MAX_STRING);
            output.writeUtf(requirement.label(), MAX_STRING);
            output.writeVarInt(requirement.required());
            output.writeVarInt(requirement.present());
            output.writeBoolean(requirement.met());
        });
        output.writeBoolean(option.ready());
    }

    private static int readBoundedSize(
        final RegistryFriendlyByteBuf input,
        final int maximum,
        final String field
    ) {
        final int size = input.readVarInt();
        if (size < 0 || size > maximum) {
            throw new IllegalArgumentException("Invalid " + field + " count: " + size);
        }
        return size;
    }

    private static boolean supportsPlayerWolfVisual(final ServerPlayer player) {
        return player.connection != null && player.connection.hasChannel(PlayerWolfVisualPayload.TYPE);
    }

    private static SupernaturalSnapshot readSnapshot(final RegistryFriendlyByteBuf input) {
        return new SupernaturalSnapshot(
            input.readUtf(MAX_STRING),
            input.readVarInt(),
            input.readVarInt(),
            input.readVarInt(),
            input.readUtf(MAX_STRING),
            input.readUtf(MAX_STRING),
            input.readUtf(MAX_STRING),
            input.readUtf(MAX_STRING),
            input.readVarInt(),
            input.readVarInt(),
            input.readUtf(MAX_STRING),
            input.readVarInt(),
            input.readVarInt(),
            input.readBoolean(),
            input.readVarInt()
        );
    }

    private static void writeSnapshot(
        final RegistryFriendlyByteBuf output,
        final SupernaturalSnapshot snapshot
    ) {
        output.writeUtf(snapshot.identity(), MAX_STRING);
        output.writeVarInt(snapshot.level());
        output.writeVarInt(snapshot.resource());
        output.writeVarInt(snapshot.maxResource());
        output.writeUtf(snapshot.selectedPower(), MAX_STRING);
        output.writeUtf(snapshot.shape(), MAX_STRING);
        output.writeUtf(snapshot.questTitle(), MAX_STRING);
        output.writeUtf(snapshot.questProgress(), MAX_STRING);
        output.writeVarInt(snapshot.selectedPowerCharges());
        output.writeVarInt(snapshot.powerCooldownTicks());
        output.writeUtf(snapshot.magicPath(), MAX_STRING);
        output.writeVarInt(snapshot.magicResource());
        output.writeVarInt(snapshot.magicMaxResource());
        output.writeBoolean(snapshot.sanguine());
        output.writeVarInt(snapshot.preyTargetEntityId());
    }
}
