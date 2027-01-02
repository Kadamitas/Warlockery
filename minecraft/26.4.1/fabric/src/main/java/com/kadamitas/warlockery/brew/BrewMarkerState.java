package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.brew.custom.CustomBrewCloudRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewDelivery;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.network.ModNetwork;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

public final class BrewMarkerState {
    private static final String ACTIVE_MARKERS = "WarlockeryBrewMarkers";
    private static final String EXPIRATION = "expiration";
    private static final String ABSORBED_MAGIC = "absorbed_magic";
    private static final String SAVED_ITEMS = "saved_items";
    private static final String SAVED_EFFECTS = "saved_effects";
    private static final String STRENGTH = "strength";
    private static final String ORIGIN = "origin";
    private static final String COLOR = "color";
    // Tint stores the old dye damage value as its amplifier. Modern dye IDs run in reverse order.
    private static final int[] TINT_COLORS = {
        0x111111, 0xBE3030, 0x577A22, 0x4D2B15, 0x224BAF, 0x8230B2, 0x3C8EB0, 0xAFAFBD,
        0x767676, 0xEDA7CB, 0x83D41C, 0xE7E72A, 0xB9D6FF, 0xDB7AD5, 0xE69E34, 0xFFFFFF
    };

    private BrewMarkerState() {
    }

    public static void poisonToad(final LivingEntity toad, final int duration, final int strength) {
        toad.addTag(BrewAdvancedStatus.POISON_TOAD);
        apply(toad, BrewMarkerKind.POISON_TOAD, duration, strength);
    }

    public static CompoundTag apply(final LivingEntity target, final BrewMarkerKind kind) {
        return apply(target, kind, kind.defaultDuration());
    }

    public static CompoundTag apply(
        final LivingEntity target,
        final BrewMarkerKind kind,
        final int durationTicks
    ) {
        final CompoundTag marker = marker(target, kind, true).orElseThrow();
        final long expiration = target.level().getGameTime() + Math.max(1, durationTicks);
        marker.putLong(EXPIRATION, Math.max(expiration, marker.getLongOr(EXPIRATION, 0L)));
        return marker;
    }

    public static int strength(final LivingEntity target, final BrewMarkerKind kind) {
        return data(target, kind).map(marker -> marker.getIntOr(STRENGTH, 0)).orElse(0);
    }

    public static CompoundTag apply(
        final LivingEntity target, final BrewMarkerKind kind, final int durationTicks, final int strength
    ) {
        final int amplifier = Math.max(0, strength);
        final int remaining = remainingTicks(target, kind);
        if (remaining > 0) {
            final int current = strength(target, kind);
            if (amplifier < current) {
                return data(target, kind).orElseThrow();
            }
            if (amplifier > current) {
                remove(target, kind);
            }
        }
        final CompoundTag marker = apply(target, kind, durationTicks);
        marker.putInt(STRENGTH, amplifier);
        if (kind == BrewMarkerKind.SICKNESS) BrewAdvancedStatus.updateDisease(target);
        return marker;
    }

    static CompoundTag apply(final LivingEntity target, final BrewMarkerKind kind, final BrewImpact context) {
        if (context.directSource() instanceof AreaEffectCloud cloud
            && CustomBrewCloudRuntime.isDelivery(cloud, CustomBrewDelivery.GAS)
            && isActive(target, BrewMarkerKind.BREW_GAS_IMMUNITY) && BrewDispelRuntime.harmful(kind)) {
            return new CompoundTag();
        }
        final int duration = switch (kind) {
            case TINT_SKIN -> kind.defaultDuration();
            case INSANITY, SICKNESS, SINK, HEAT, WAKING_NIGHTMARE -> context.taglock()
                ? kind.defaultDuration() * 10_001 : context.duration(target, kind.defaultDuration());
            default -> context.duration(target, kind.defaultDuration());
        };
        if (duration <= 0) {
            return new CompoundTag();
        }
        if (kind != BrewMarkerKind.TINT_SKIN) {
            return apply(target, kind, duration, context.strength());
        }
        final int rgb = context.color() & 0xFFFFFF;
        final int index = tintIndex(rgb);
        final int strength = index >= 0 ? index : context.strength();
        final CompoundTag marker = apply(target, kind, duration, strength);
        if (marker.getIntOr(STRENGTH, 0) == strength) {
            setTint(target, marker, index >= 0 ? TINT_COLORS[index] : rgb);
        }
        return marker;
    }

    private static int tintIndex(final int rgb) {
        for (DyeColor dye : DyeColor.values()) {
            final int index = 15 - dye.getId();
            if ((net.minecraft.util.CommonColors.TEXTURE_TINT_COLORS.pick(dye) & 0xFFFFFF) == rgb || TINT_COLORS[index] == rgb) {
                return index;
            }
        }
        return -1;
    }

    private static void setTint(final LivingEntity target, final CompoundTag marker, final int rgb) {
        if (marker.getIntOr(COLOR, -1) != rgb) {
            marker.putInt(COLOR, rgb);
            ModNetwork.broadcastBrewTint(target, rgb, remainingTicks(target, BrewMarkerKind.TINT_SKIN));
        }
    }

    static void strengthenDebuff(final LivingEntity target, final BrewMarkerKind kind) {
        // The marker is the sole persistent copy. Keep expiry, origin and live effect data intact.
        data(target, kind).ifPresent(marker -> {
            final int amplifier = Math.min(255, marker.getIntOr(STRENGTH, 0) + 1);
            marker.putInt(STRENGTH, amplifier);
            if (kind == BrewMarkerKind.TINT_SKIN && tintIndex(marker.getIntOr(COLOR, -1)) >= 0) {
                setTint(target, marker, TINT_COLORS[Math.min(amplifier, TINT_COLORS.length - 1)]);
            }
        });
    }

    static boolean hasMarkers(final LivingEntity target) {
        return root(target, false).isPresent();
    }

    public static boolean isActive(final LivingEntity target, final BrewMarkerKind kind) {
        return remainingTicks(target, kind) > 0;
    }

    public static int remainingTicks(final LivingEntity target, final BrewMarkerKind kind) {
        final CompoundTag value = marker(target, kind, false).orElse(null);
        if (value == null) {
            return 0;
        }
        final long now = target.level().getGameTime();
        final long expiration = value.getLongOr(EXPIRATION, 0L);
        return expiration > now ? (int) Math.min(Integer.MAX_VALUE, expiration - now) : 0;
    }

    public static List<BrewMarkerKind> active(final LivingEntity target) {
        return Arrays.stream(BrewMarkerKind.values())
            .filter(kind -> isActive(target, kind))
            .toList();
    }

    /** Prune expired entries and report whether the entity still has brew markers. */
    static boolean removeExpired(final LivingEntity target) {
        final CompoundTag markers = root(target, false).orElse(null);
        if (markers == null || markers.isEmpty()) {
            return false;
        }
        final long now = target.level().getGameTime();
        EnumSet<BrewMarkerKind> expired = null;
        for (var entry : markers.entrySet()) {
            if (entry.getValue() instanceof CompoundTag marker) {
                final long expiration = marker.getLongOr(EXPIRATION, 0L);
                if (expiration > 0L && expiration <= now) {
                    if (expired == null) expired = EnumSet.noneOf(BrewMarkerKind.class);
                    BrewMarkerKind.find(entry.getKey()).ifPresent(expired::add);
                }
            }
        }
        if (expired != null) {
            expired.forEach(kind -> remove(target, kind));
        }
        return !markers.isEmpty();
    }

    public static void remove(final LivingEntity target, final BrewMarkerKind kind) {
        root(target, false).ifPresent(active -> {
            if (kind == BrewMarkerKind.TINT_SKIN && active.contains(kind.id())) {
                ModNetwork.broadcastBrewTint(target, 0, 0);
            }
            active.remove(kind.id());
            if (kind == BrewMarkerKind.SICKNESS) BrewAdvancedStatus.updateDisease(target);
            if (active.isEmpty()) {
                WarlockeryEntityData.get(target).remove(ACTIVE_MARKERS);
            }
        });
    }

    public static int absorbedMagic(final LivingEntity target) {
        return marker(target, BrewMarkerKind.ABSORB_MAGIC, false)
            .map(value -> value.getIntOr(ABSORBED_MAGIC, 0))
            .orElse(0);
    }

    public static int addAbsorbedMagic(final LivingEntity target, final float preventedDamage) {
        final CompoundTag marker = marker(target, BrewMarkerKind.ABSORB_MAGIC, false).orElseThrow();
        final int gained = Math.max(1, (int) Math.ceil(Math.max(0.0F, preventedDamage) * 5.0F));
        final int amount = Math.clamp(marker.getIntOr(ABSORBED_MAGIC, 0) + gained, 0, 100);
        marker.putInt(ABSORBED_MAGIC, amount);
        return amount;
    }

    public static int consumeAbsorbedMagic(final LivingEntity target, final int requested) {
        final Optional<CompoundTag> marker = marker(target, BrewMarkerKind.ABSORB_MAGIC, false);
        if (marker.isEmpty() || requested <= 0) {
            return 0;
        }
        final int available = marker.orElseThrow().getIntOr(ABSORBED_MAGIC, 0);
        final int consumed = Math.min(available, requested);
        marker.orElseThrow().putInt(ABSORBED_MAGIC, available - consumed);
        return consumed;
    }

    public static void setOrigin(final LivingEntity target, final BrewMarkerKind kind, final BlockPos origin) {
        apply(target, kind).putLong(ORIGIN, origin.asLong());
    }

    public static Optional<BlockPos> origin(final LivingEntity target, final BrewMarkerKind kind) {
        return marker(target, kind, false)
            .filter(value -> value.contains(ORIGIN))
            .map(value -> BlockPos.of(value.getLongOr(ORIGIN, BlockPos.ZERO.asLong())));
    }

    public static void setColor(final LivingEntity target, final BrewMarkerKind kind, final int color) {
        apply(target, kind).putInt(COLOR, color & 0xFFFFFF);
    }

    public static int color(final LivingEntity target, final BrewMarkerKind kind, final int fallback) {
        return marker(target, kind, false)
            .filter(value -> value.contains(COLOR))
            .map(value -> value.getIntOr(COLOR, fallback) & 0xFFFFFF)
            .orElse(fallback & 0xFFFFFF);
    }

    public static void storeItems(final LivingEntity target, final List<ItemStack> items) {
        final CompoundTag marker = data(target, BrewMarkerKind.KEEP_INVENTORY).orElseThrow();
        marker.store(
            SAVED_ITEMS,
            ItemStack.OPTIONAL_CODEC.listOf(),
            target.registryAccess().createSerializationContext(NbtOps.INSTANCE),
            List.copyOf(items)
        );
    }

    public static List<ItemStack> savedItems(final LivingEntity target) {
        return marker(target, BrewMarkerKind.KEEP_INVENTORY, false)
            .flatMap(marker -> marker.read(
                SAVED_ITEMS,
                ItemStack.OPTIONAL_CODEC.listOf(),
                target.registryAccess().createSerializationContext(NbtOps.INSTANCE)
            ))
            .orElse(List.of());
    }

    public static void storeEffects(final LivingEntity target, final List<MobEffectInstance> effects) {
        final CompoundTag marker = data(target, BrewMarkerKind.KEEP_EFFECTS).orElseThrow();
        marker.store(
            SAVED_EFFECTS,
            MobEffectInstance.CODEC.listOf(),
            target.registryAccess().createSerializationContext(NbtOps.INSTANCE),
            effects.stream().map(MobEffectInstance::new).toList()
        );
    }

    public static List<MobEffectInstance> savedEffects(final LivingEntity target) {
        return marker(target, BrewMarkerKind.KEEP_EFFECTS, false)
            .flatMap(marker -> marker.read(
                SAVED_EFFECTS,
                MobEffectInstance.CODEC.listOf(),
                target.registryAccess().createSerializationContext(NbtOps.INSTANCE)
            ))
            .orElse(List.of());
    }

    public static boolean preventsWolfShift(final LivingEntity entity, final int level) {
        return isActive(entity, BrewMarkerKind.WEREWOLF_LOCK)
            && level <= Math.max(1, 3 * strength(entity, BrewMarkerKind.WEREWOLF_LOCK));
    }

    public static boolean inhibitsTeleport(final LivingEntity entity, final int minimumStrength) {
        return isActive(entity, BrewMarkerKind.ENDER_INHIBITION)
            && strength(entity, BrewMarkerKind.ENDER_INHIBITION) >= minimumStrength;
    }

    public static Optional<CompoundTag> data(final LivingEntity target, final BrewMarkerKind kind) {
        return marker(target, kind, false);
    }

    public static void copyActive(final LivingEntity source, final LivingEntity target) {
        active(source).forEach(kind -> marker(source, kind, false).ifPresent(sourceMarker -> {
            final CompoundTag copied = sourceMarker.copy();
            copied.putLong(EXPIRATION, target.level().getGameTime() + remainingTicks(source, kind));
            root(target, true).orElseThrow().put(kind.id(), copied);
        }));
    }

    static void copyAfterDeath(final LivingEntity source, final LivingEntity target) {
        final int limit = isActive(source, BrewMarkerKind.KEEP_EFFECTS) ? strength(source, BrewMarkerKind.KEEP_EFFECTS) : -1;
        for (BrewMarkerKind kind : active(source)) {
            if (kind == BrewMarkerKind.POISON_TOAD || !BrewDispelRuntime.permanent(kind)
                && (BrewDispelRuntime.harmful(kind) || strength(source, kind) > limit)) {
                continue;
            }
            final CompoundTag copied = data(source, kind).orElseThrow().copy();
            copied.remove(SAVED_ITEMS);
            copied.remove(SAVED_EFFECTS);
            copied.putLong(EXPIRATION, target.level().getGameTime() + remainingTicks(source, kind));
            root(target, true).orElseThrow().put(kind.id(), copied);
        }
    }

    private static Optional<CompoundTag> marker(
        final LivingEntity target,
        final BrewMarkerKind kind,
        final boolean create
    ) {
        final Optional<CompoundTag> active = root(target, create);
        if (active.isEmpty()) {
            return Optional.empty();
        }
        final Optional<CompoundTag> existing = active.orElseThrow().getCompound(kind.id());
        if (existing.isPresent() || !create) {
            return existing;
        }
        final CompoundTag marker = new CompoundTag();
        active.orElseThrow().put(kind.id(), marker);
        return Optional.of(marker);
    }

    private static Optional<CompoundTag> root(final LivingEntity target, final boolean create) {
        final CompoundTag data = create ? WarlockeryEntityData.get(target) : WarlockeryEntityData.getIfPresent(target);
        if (data == null) {
            return Optional.empty();
        }
        final Optional<CompoundTag> existing = data.getCompound(ACTIVE_MARKERS);
        if (existing.isPresent() || !create) {
            return existing;
        }
        final CompoundTag active = new CompoundTag();
        data.put(ACTIVE_MARKERS, active);
        return Optional.of(active);
    }
}
