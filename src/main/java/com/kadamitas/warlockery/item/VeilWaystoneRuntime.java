package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.StatueBlock;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class VeilWaystoneRuntime {
    private static final String READY_AT = "WarlockeryVeilWaystoneReadyAt";
    private static final String USED = "WarlockeryVeilWaystoneUsed";
    private static final String WAITING_FOR_POWER = "WarlockeryVeilWaystoneWaiting";
    private static final int[] RING_HEIGHTS = {0, -1, 1};

    private VeilWaystoneRuntime() {
    }

    public static void tick(final ItemEntity entity, final WaystoneItem.Kind kind) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        final CompoundTag data = WarlockeryEntityData.get(entity);
        if (data.getBooleanOr(USED, false)) {
            return;
        }
        final Optional<BlockPos> center = ringCenter(level, entity.blockPosition(), kind);
        if (center.isEmpty()) {
            data.remove(WAITING_FOR_POWER);
            data.remove(READY_AT);
            return;
        }
        final long gameTime = level.getGameTime();
        if (!data.contains(READY_AT)) {
            data.putLong(READY_AT, gameTime + VeilWaystoneRules.ATTUNEMENT_TICKS);
            return;
        }
        if (gameTime < data.getLongOr(READY_AT, Long.MAX_VALUE)) {
            return;
        }
        if (kind == WaystoneItem.Kind.BASE) {
            bind(level, center.orElseThrow(), entity);
        } else {
            transpose(level, center.orElseThrow(), entity);
        }
    }

    static boolean attempted(final ItemEntity entity) {
        return WarlockeryEntityData.get(entity).getBooleanOr(USED, false);
    }

    static Optional<BlockPos> ringCenter(
        final ServerLevel level,
        final BlockPos itemPosition,
        final WaystoneItem.Kind kind
    ) {
        final var chalk = ModBlocks.ALL.get("circleglyph_veil").get();
        for (final int dy : RING_HEIGHTS) {
            final BlockPos position = itemPosition.offset(0, dy, 0);
            if (kind == WaystoneItem.Kind.BASE) {
                if (TinyChalkRing.matches(level, position, chalk)) return Optional.of(position);
                continue;
            }
            // Any of the nine interior blocks can hold the stone. Every such row has a
            // western mark one to three blocks away, so stray drops only check three blocks.
            for (int west = 1; west <= 3; west++) {
                final BlockPos edge = position.west(west);
                if (!level.hasChunkAt(edge) || !level.getBlockState(edge).is(chalk)) continue;
                for (int dz = -1; dz <= 1; dz++) {
                    final BlockPos center = edge.offset(2, 0, dz);
                    if (isExactRing(level, center, VeilWaystoneRules.transpositionRingSet(),
                            VeilWaystoneRules.transpositionSquare())) return Optional.of(center);
                }
            }
        }
        return Optional.empty();
    }

    static boolean isExactRing(
        final ServerLevel level,
        final BlockPos center,
        final Set<BlockPos> expected,
        final Set<BlockPos> occupiedSquare
    ) {
        return occupiedSquare.stream().allMatch(offset -> {
            final BlockPos mark = center.offset(offset);
            if (!level.hasChunkAt(mark)) return false;
            final BlockState state = level.getBlockState(mark);
            if (expected.contains(offset)) {
                return state.is(ModBlocks.ALL.get("circleglyph_veil").get());
            }
            return !(state.getBlock() instanceof ConnectedGlyphBlock);
        });
    }

    private static void bind(final ServerLevel level, final BlockPos center, final ItemEntity trigger) {
        final List<ItemEntity> waystones = centerItems(level, center).stream()
            .filter(item -> item.getItem().is(ModItems.ALL.get("ingredient_waystone").get()))
            .toList();
        if (waystones.isEmpty()) {
            markUsed(List.of(trigger));
            notifyPlayer(level, trigger, Component.translatable("message.warlockery.veil_waystone.invalid_offering")
                .withStyle(ChatFormatting.RED));
            return;
        }
        final Optional<LivingEntity> target = nearestLiving(level, center);
        final VeilWaystoneRules.BindingMode mode = VeilWaystoneRules.bindingMode(waystones.size(), target.isPresent());
        final int power = VeilWaystoneRules.requiredPower(mode);
        final var altar = power > 0 ? AltarPowerNetwork.best(level, center).orElse(null) : null;
        if (power > 0 && (altar == null || !altar.consumePower(power))) {
            final var data = WarlockeryEntityData.get(trigger);
            if (!data.getBooleanOr(WAITING_FOR_POWER, false)) {
                notifyPlayer(level, trigger, Component.translatable(
                    "message.warlockery.veil_waystone.missing_power", power
                ).withStyle(ChatFormatting.RED));
                fizzle(level, center);
            }
            // A charging altar may become ready while the original offering is still here.
            for (final ItemEntity stone : waystones) {
                final var waiting = WarlockeryEntityData.get(stone);
                waiting.putBoolean(WAITING_FOR_POWER, true);
                waiting.putLong(READY_AT, level.getGameTime() + VeilWaystoneRules.ATTUNEMENT_TICKS);
            }
            return;
        }
        final var selected = splitOfferings(level, waystones,
            mode == VeilWaystoneRules.BindingMode.CREATURE ? 1 : VeilWaystoneRules.MAX_POSITION_WAYSTONES);
        if (selected.isEmpty()) {
            if (altar != null) altar.receivePower(power);
            return;
        }
        if (mode == VeilWaystoneRules.BindingMode.CREATURE) {
            bindCreature(selected.getFirst(), target.orElseThrow());
            notifyPlayer(level, trigger, Component.translatable(
                "message.warlockery.veil_waystone.bound_creature",
                target.orElseThrow().getDisplayName()
            ).withStyle(ChatFormatting.GREEN));
        } else {
            selected.forEach(item -> bindPosition(item, level, center));
            notifyPlayer(level, trigger, Component.translatable(
                "message.warlockery.veil_waystone.bound_position",
                selected.size()
            ).withStyle(ChatFormatting.GREEN));
        }
        TinyChalkRing.spend(level, center, ModBlocks.ALL.get("circleglyph_veil").get());
        flourish(level, center);
    }

    // Bound stones are individual items. Leave the unused portion of a mixed offering intact.
    private static List<ItemEntity> splitOfferings(final ServerLevel level, final List<ItemEntity> offerings, final int limit) {
        final var result = new java.util.ArrayList<ItemEntity>();
        for (final var item : offerings) {
            if (result.size() == limit) break;
            while (item.getItem().getCount() > 1 && result.size() < limit) {
                final var single = new ItemEntity(level, item.getX(), item.getY(), item.getZ(), item.getItem().copyWithCount(1));
                single.setDeltaMovement(item.getDeltaMovement());
                if (!level.addFreshEntity(single)) break;
                item.setItem(item.getItem().copyWithCount(item.getItem().getCount() - 1));
                result.add(single);
            }
            if (item.getItem().getCount() == 1 && result.size() < limit) result.add(item);
        }
        markUsed(result);
        return result;
    }

    private static void bindPosition(final ItemEntity entity, final ServerLevel level, final BlockPos center) {
        final ItemStack bound = entity.getItem().transmuteCopy(
            ModItems.ALL.get("ingredient_waystone_bound").get(),
            entity.getItem().getCount()
        );
        WaystoneState.write(bound, level.dimension().identifier(), center);
        bound.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable(
            "tooltip.warlockery.waystone.position",
            level.dimension().identifier().toString(),
            center.getX(),
            center.getY(),
            center.getZ()
        ))));
        entity.setItem(bound);
    }

    private static void bindCreature(final ItemEntity entity, final LivingEntity target) {
        final ItemStack bound = entity.getItem().transmuteCopy(
            ModItems.ALL.get("ingredient_waystone_creature_bound").get(),
            1
        );
        WaystoneItem.bindCreature(bound, target);
        entity.setItem(bound);
    }

    private static void transpose(final ServerLevel level, final BlockPos center, final ItemEntity trigger) {
        markUsed(List.of(trigger));
        final boolean blooded = trigger.getItem().is(ModItems.ALL.get("ingredient_waystone_creature_bound").get());
        final LivingEntity target = blooded ? SympatheticBinding.read(trigger.getItem())
            .flatMap(binding -> binding.resolve(level.getServer()))
            .filter(entity -> entity.isAlive() && !entity.isRemoved() && !entity.isSpectator()).orElse(null) : null;
        final WaystoneState.Location location = blooded ? null : WaystoneState.read(trigger.getItem()).orElse(null);
        if (location == null && target == null) {
            fail(level, center, trigger, "missing_destination");
            return;
        }
        final var dimension = target != null ? target.level().dimension().identifier() : location.dimension();
        if (!WaystoneTravel.allowsCrossing(level.dimension().identifier(), dimension)) {
            fail(level, center, trigger, "same_realm_only");
            return;
        }
        final ServerLevel destination = level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        final BlockPos anchor = target != null ? target.blockPosition() : location.position();
        if (destination == null || !destination.isInWorldBounds(anchor)
                || !destination.getWorldBorder().isWithinBounds(anchor)) {
            fail(level, center, trigger, "missing_destination");
            return;
        }
        if (target == null) destination.getChunkAt(anchor);
        if (hasInhibitor(level, center) || hasInhibitor(destination, anchor)) {
            fail(level, center, trigger, "inhibited");
            return;
        }
        final var landing = safeLanding(destination, anchor);
        if (landing.isEmpty()) {
            fail(level, center, trigger, "unsafe_destination");
            return;
        }
        final Vec3 ground = Vec3.atBottomCenterOf(landing.orElseThrow());
        final Vec3 arrival = target != null ? target.position() : ground;
        final var recipient = recipient(level, trigger);
        int moved = 0;
        for (final Entity entity : nearbyTravellers(level, center)) {
            if (entity == trigger || entity == target) continue;
            if (WaystoneTravel.move(entity, destination, arrival)
                    || !ground.equals(arrival) && WaystoneTravel.move(entity, destination, ground)) moved++;
        }
        if (moved == 0) {
            fail(level, center, trigger, "unsafe_destination");
            return;
        }
        final var message = Component.translatable("message.warlockery.veil_waystone.travelled", moved)
            .withStyle(ChatFormatting.GREEN);
        recipient.ifPresent(player -> player.sendSystemMessage(message));
        // An energized ring preserves its focus. Spend nothing until a traveller actually crosses.
        if (AltarPowerNetwork.consume(level, center, VeilWaystoneRules.TELEPORT_POWER)) {
            WaystoneTravel.move(trigger, destination, ground);
        } else if (trigger.getItem().getCount() > 1) {
            trigger.setItem(trigger.getItem().copyWithCount(trigger.getItem().getCount() - 1));
        } else {
            trigger.discard();
        }
        flourish(level, center);
        flourish(destination, landing.orElseThrow());
    }

    private static void fail(
        final ServerLevel level,
        final BlockPos center,
        final ItemEntity trigger,
        final String reason
    ) {
        notifyPlayer(level, trigger, Component.translatable(
            "message.warlockery.veil_waystone." + reason
        ).withStyle(ChatFormatting.RED));
        fizzle(level, center);
    }

    private static List<ItemEntity> centerItems(final ServerLevel level, final BlockPos center) {
        return level.getEntitiesOfClass(
            ItemEntity.class,
            new AABB(center).inflate(0.48D, 0.9D, 0.48D),
            ItemEntity::isAlive
        );
    }

    private static Optional<LivingEntity> nearestLiving(final ServerLevel level, final BlockPos center) {
        return level.getEntitiesOfClass(
            LivingEntity.class,
            new AABB(center).inflate(1.5D),
            entity -> entity.isAlive() && !entity.isSpectator()
                && (entity instanceof net.minecraft.world.entity.player.Player || entity instanceof net.minecraft.world.entity.Mob)
                && entity.distanceToSqr(center.getX() + 0.5, entity.getY(), center.getZ() + 0.5) <= 4.0
        ).stream().min(Comparator.comparing((LivingEntity entity) -> !(entity instanceof net.minecraft.world.entity.player.Player))
            .thenComparingDouble(entity -> entity.distanceToSqr(
            center.getX() + 0.5D,
            entity.getY(),
            center.getZ() + 0.5D
        )));
    }

    private static List<Entity> nearbyTravellers(final ServerLevel level, final BlockPos center) {
        final AABB interior = new AABB(center).inflate(3.5D);
        return level.getEntities(
            (Entity) null,
            interior,
            entity -> entity.isAlive() && !entity.isSpectator()
                && entity.distanceToSqr(center.getX() + 0.5, entity.getY(), center.getZ() + 0.5) <= 16.0
                && (entity instanceof ItemEntity || entity instanceof LivingEntity living
                    && !com.kadamitas.warlockery.brew.BrewMarkerState.inhibitsTeleport(living, 1))
        );
    }

    private static Optional<BlockPos> safeLanding(final ServerLevel level, final BlockPos origin) {
        return java.util.stream.IntStream.rangeClosed(0, 2)
            .boxed()
            .flatMap(radius -> BlockPos.betweenClosedStream(
                origin.offset(-radius, -2, -radius),
                origin.offset(radius, 2, radius)
            ))
            .map(BlockPos::immutable)
            .filter(position -> level.isInWorldBounds(position) && level.getWorldBorder().isWithinBounds(position)
                && level.hasChunkAt(position) && level.isEmptyBlock(position))
            .filter(position -> level.isEmptyBlock(position.above()))
            .filter(position -> level.getBlockState(position.below()).isFaceSturdy(
                level,
                position.below(),
                Direction.UP
            ))
            .findFirst();
    }

    private static boolean hasInhibitor(final ServerLevel level, final BlockPos center) {
        return BlockPos.betweenClosedStream(
            center.offset(-VeilWaystoneRules.INHIBITOR_RADIUS, -VeilWaystoneRules.INHIBITOR_RADIUS,
                -VeilWaystoneRules.INHIBITOR_RADIUS),
            center.offset(VeilWaystoneRules.INHIBITOR_RADIUS, VeilWaystoneRules.INHIBITOR_RADIUS,
                VeilWaystoneRules.INHIBITOR_RADIUS)
        ).filter(level::hasChunkAt).map(level::getBlockState).anyMatch(state -> state.is(WarlockeryTags.Blocks.RITUAL_INHIBITORS)
            && (!(state.getBlock() instanceof StatueBlock statue) || statue.occludes(state)));
    }

    private static void markUsed(final List<ItemEntity> items) {
        items.forEach(item -> {
            WarlockeryEntityData.get(item).remove(WAITING_FOR_POWER);
            WarlockeryEntityData.get(item).putBoolean(USED, true);
            WarlockeryEntityData.get(item).remove(READY_AT);
        });
    }

    private static void notifyPlayer(final ServerLevel level, final ItemEntity entity, final Component message) {
        recipient(level, entity).ifPresent(player -> player.sendSystemMessage(message));
    }

    private static Optional<ServerPlayer> recipient(final ServerLevel level, final ItemEntity entity) {
        final Entity owner = entity.getOwner();
        final ServerPlayer recipient = owner instanceof ServerPlayer player
            && player.distanceToSqr(entity) <= VeilWaystoneRules.MESSAGE_RANGE * VeilWaystoneRules.MESSAGE_RANGE
            ? player
            : level.getNearestPlayer(
                entity.getX(),
                entity.getY(),
                entity.getZ(),
                VeilWaystoneRules.MESSAGE_RANGE,
                candidate -> candidate instanceof ServerPlayer
            ) instanceof ServerPlayer nearby ? nearby : null;
        return Optional.ofNullable(recipient);
    }

    private static void flourish(final ServerLevel level, final BlockPos center) {
        level.sendParticles(
            ParticleTypes.PORTAL,
            center.getX() + 0.5D,
            center.getY() + 0.4D,
            center.getZ() + 0.5D,
            32,
            1.1D,
            0.35D,
            1.1D,
            0.08D
        );
    }

    private static void fizzle(final ServerLevel level, final BlockPos center) {
        level.sendParticles(
            ParticleTypes.SMOKE,
            center.getX() + 0.5D,
            center.getY() + 0.35D,
            center.getZ() + 0.5D,
            12,
            0.55D,
            0.15D,
            0.55D,
            0.01D
        );
    }
}
