package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import com.kadamitas.warlockery.fabric.event.PlayerCloneContext;

public final class MagicPathState {
    private static final List<MagicPath> PATHS = List.of(MagicPath.values());
    private static final String ROOT = "WarlockeryMagicPaths";
    private static final String PERMANENT = "permanent";
    private static final String EXPIRATION = "expiration";
    private static final String RESERVE = "reserve";
    private static final String FORTUNE_TELLER = "fortune_teller";
    private static final String RITUAL = "ritual_infusion";
    private static final int RITUAL_CAPACITY = 200;
    private static final String SELECTED = "selected";
    private static final String BEAST_CHARGES = "beast_charges";
    private static final String BEAST_SPECIES = "beast_species";
    private static final String LAST_POWER = "last_power";
    private static final String RECALL_DIMENSION = "recall_dimension";
    private static final String RECALL_POSITION = "recall_position";

    private MagicPathState() {
    }

    /** Only the previous circle infusion is displaced. Timed gifts and learned powers remain. */
    public static void infuse(final Player player, final MagicPath path) {
        final CompoundTag paths = root(WarlockeryEntityData.get(player), true).orElseThrow();
        for (final MagicPath previous : PATHS) {
            if (previous == path) continue;
            paths.getCompound(previous.id()).ifPresent(state -> {
                if (state.getBooleanOr(RITUAL, false)) {
                    state.remove(RITUAL);
                    state.putInt(RESERVE, reserve(state, previous));
                    if (!isActive(state, player.level().getGameTime())) paths.remove(previous.id());
                }
            });
        }
        final CompoundTag state = pathState(WarlockeryEntityData.get(player), path, true).orElseThrow();
        state.putBoolean(RITUAL, true);
        state.putInt(RESERVE, RITUAL_CAPACITY);
        paths.putString(SELECTED, path.id());
        paths.remove(LAST_POWER);
        paths.remove(BEAST_CHARGES);
        paths.remove(BEAST_SPECIES);
    }

    public static int maximumReserve(final Player player, final MagicPath path) {
        return pathState(WarlockeryEntityData.get(player), path, false)
            .map(state -> maximumReserve(state, path)).orElse(path.maximumReserve());
    }

    private static int maximumReserve(final CompoundTag state, final MagicPath path) {
        return state.getBooleanOr(RITUAL, false) ? RITUAL_CAPACITY : path.maximumReserve();
    }

    public static void grantPermanent(final Player player, final MagicPath path) {
        final CompoundTag state = pathState(WarlockeryEntityData.get(player), path, true).orElseThrow();
        state.putBoolean(PERMANENT, true);
        state.putInt(RESERVE, maximumReserve(state, path));
        root(WarlockeryEntityData.get(player), true).orElseThrow().putString(SELECTED, path.id());
    }

    public static void grantTimed(final Player player, final MagicPath path, final int durationTicks) {
        final CompoundTag state = pathState(WarlockeryEntityData.get(player), path, true).orElseThrow();
        final long expiration = player.level().getGameTime() + Math.max(1, durationTicks);
        state.putLong(EXPIRATION, Math.max(expiration, state.getLongOr(EXPIRATION, 0L)));
        if (!state.contains(RESERVE)) {
            state.putInt(RESERVE, maximumReserve(state, path));
        }
    }

    public static boolean has(final Player player, final MagicPath path) {
        return has(WarlockeryEntityData.get(player), path, player.level().getGameTime());
    }

    public static boolean has(final CompoundTag data, final MagicPath path, final long gameTime) {
        return isActive(pathState(data, path, false).orElse(null), gameTime);
    }

    private static boolean isActive(final @Nullable CompoundTag state, final long gameTime) {
        return state != null && (state.getBooleanOr(PERMANENT, false) || state.getBooleanOr(RITUAL, false)
            || state.getLongOr(EXPIRATION, 0L) > gameTime);
    }

    public static int reserve(final Player player, final MagicPath path) {
        return pathState(WarlockeryEntityData.get(player), path, false).map(state -> reserve(state, path)).orElse(0);
    }

    private static int reserve(final CompoundTag state, final MagicPath path) {
        return Math.clamp(state.getIntOr(RESERVE, 0), 0, maximumReserve(state, path));
    }

    public static boolean spend(final Player player, final MagicPath path, final int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Reserve cost must be nonnegative");
        }
        final CompoundTag state = pathState(WarlockeryEntityData.get(player), path, false).orElse(null);
        if (!isActive(state, player.level().getGameTime())) {
            return false;
        }
        final int current = reserve(state, path);
        if (current < amount) {
            return false;
        }
        state.putInt(RESERVE, current - amount);
        return true;
    }

    public static int recharge(final Player player, final MagicPath path, final int amount) {
        final CompoundTag state = pathState(WarlockeryEntityData.get(player), path, true).orElseThrow();
        final int next = MagicPathRules.adjustedReserve(reserve(state, path), amount, maximumReserve(state, path));
        state.putInt(RESERVE, next);
        return next;
    }

    public static List<MagicPath> active(final Player player) {
        final CompoundTag paths = root(WarlockeryEntityData.get(player), false).orElse(null);
        if (paths == null) {
            return List.of();
        }
        final long now = player.level().getGameTime();
        return PATHS.stream().filter(path -> isActive(paths.getCompound(path.id()).orElse(null), now)).toList();
    }

    public static Optional<MagicPath> selected(final Player player) {
        final CompoundTag paths = root(WarlockeryEntityData.get(player), false).orElse(null);
        if (paths == null) {
            return Optional.empty();
        }
        final long now = player.level().getGameTime();
        final String selected = paths.getStringOr(SELECTED, "");
        final var choice = MagicPath.find(selected);
        if (choice.isPresent() && isActive(paths.getCompound(selected).orElse(null), now)) {
            return choice;
        }
        for (final MagicPath path : PATHS) {
            if (isActive(paths.getCompound(path.id()).orElse(null), now)) {
                return Optional.of(path);
            }
        }
        return Optional.empty();
    }

    public static Optional<MagicPath> cycle(final Player player) {
        final List<MagicPath> active = active(player);
        if (active.isEmpty()) {
            return Optional.empty();
        }
        final MagicPath current = selected(player).orElse(active.getFirst());
        final MagicPath next = active.get((active.indexOf(current) + 1) % active.size());
        root(WarlockeryEntityData.get(player), true).orElseThrow().putString(SELECTED, next.id());
        return Optional.of(next);
    }

    public static boolean canTellFortunes(final Player player) {
        return root(WarlockeryEntityData.get(player), false)
            .map(state -> state.getBooleanOr(FORTUNE_TELLER, false)).orElse(false);
    }

    public static void learnFortuneTelling(final Player player) {
        root(WarlockeryEntityData.get(player), true).orElseThrow().putBoolean(FORTUNE_TELLER, true);
    }

    public static InfernalPower lastPower(final Player player) {
        return root(WarlockeryEntityData.get(player), false)
            .flatMap(tag -> InfernalPower.find(tag.getStringOr(LAST_POWER, "")))
            .orElse(InfernalPower.NONE);
    }

    public static int beastCharges(final Player player) {
        return root(WarlockeryEntityData.get(player), false).map(tag -> {
            if (tag.contains(BEAST_CHARGES)) return Math.clamp(tag.getIntOr(BEAST_CHARGES, 0), 0, 20);
            // A pre-Tidal save recorded the gift alone. Honor one offering, never a default spell.
            return switch (lastPower(player)) {
                case NONE -> 0;
                case HEALING -> 1;
                default -> 10;
            };
        }).orElse(0);
    }

    static Optional<net.minecraft.network.chat.Component> offeringName(final Player player) {
        return root(WarlockeryEntityData.get(player), false)
            .map(tag -> net.minecraft.resources.Identifier.tryParse(tag.getStringOr(BEAST_SPECIES, "")))
            .flatMap(id -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id))
            .map(type -> type.getDescription());
    }

    static void sacrifice(final Player player, final InfernalPower power, final Identifier species, final int amount) {
        final CompoundTag data = root(WarlockeryEntityData.get(player), true).orElseThrow();
        // Two species can confer the same effect without sharing a charge pool.
        final int carried = lastPower(player) == power && species.toString().equals(data.getStringOr(BEAST_SPECIES, ""))
            ? beastCharges(player) : 0;
        data.putString(LAST_POWER, power.id());
        data.putString(BEAST_SPECIES, species.toString());
        data.putInt(BEAST_CHARGES, Math.min(20, carried + amount));
    }

    static void consumeBeastCharges(final Player player, final int amount) {
        if (!player.isCreative()) {
            root(WarlockeryEntityData.get(player), true).orElseThrow().putInt(BEAST_CHARGES, Math.max(0, beastCharges(player) - amount));
        }
    }

    public static void setRecall(final Player player, final Identifier dimension, final BlockPos position) {
        final CompoundTag root = root(WarlockeryEntityData.get(player), true).orElseThrow();
        root.putString(RECALL_DIMENSION, dimension.toString());
        root.putLong(RECALL_POSITION, position.asLong());
    }

    public static Optional<Recall> recall(final Player player) {
        return root(WarlockeryEntityData.get(player), false).flatMap(root -> {
            final Identifier dimension = Identifier.tryParse(root.getStringOr(RECALL_DIMENSION, ""));
            if (dimension == null || !root.contains(RECALL_POSITION)) {
                return Optional.empty();
            }
            return Optional.of(new Recall(dimension, BlockPos.of(root.getLongOr(RECALL_POSITION, BlockPos.ZERO.asLong()))));
        });
    }

    public static void copyAfterClone(final PlayerCloneContext event) {
        if (event.isWasDeath()) {
            // Soul knowledge belongs to the player and outlives temporary magic paths.
            root(WarlockeryEntityData.get(event.getOriginal()), false).ifPresent(previous -> {
                if (previous.getBooleanOr(FORTUNE_TELLER, false)) learnFortuneTelling(event.getEntity());
                for (SymbolSpell spell : SymbolSpell.VALUES) {
                    final String key = "soul_" + spell.id();
                    if (spell.soulIngredient().isPresent() && previous.getBooleanOr(key, false)) {
                        root(WarlockeryEntityData.get(event.getEntity()), true).orElseThrow().putBoolean(key, true);
                    }
                }
            });
            return;
        }
        WarlockeryEntityData.get(event.getOriginal()).getCompound(ROOT)
            .ifPresent(state -> WarlockeryEntityData.get(event.getEntity()).put(ROOT, state.copy()));
    }

    static Optional<CompoundTag> root(final CompoundTag data, final boolean create) {
        final Optional<CompoundTag> existing = data.getCompound(ROOT);
        if (existing.isPresent() || !create) {
            return existing;
        }
        final CompoundTag root = new CompoundTag();
        data.put(ROOT, root);
        return Optional.of(root);
    }

    static Optional<CompoundTag> pathState(final CompoundTag data, final MagicPath path, final boolean create) {
        final Optional<CompoundTag> root = root(data, create);
        if (root.isEmpty()) {
            return Optional.empty();
        }
        final Optional<CompoundTag> existing = root.orElseThrow().getCompound(path.id());
        if (existing.isPresent() || !create) {
            return existing;
        }
        final CompoundTag state = new CompoundTag();
        root.orElseThrow().put(path.id(), state);
        return Optional.of(state);
    }

    public record Recall(Identifier dimension, BlockPos position) {
    }
}
