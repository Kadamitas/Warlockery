package com.kadamitas.warlockery.block.fetish;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.SympatheticVialItem;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;

/** A bound fetish has one watch list, independent of the spirit selected with the Focus. */
public final class FetishWatch extends SavedData {
    enum Mode {
        THREATS, STRANGERS, GUESTS, INTRUDERS, ANY_MISSING, ALL_MISSING, OFF;

        private static final Mode[] MODES = values();
        Mode next() {
            return MODES[(ordinal() + 1) % MODES.length];
        }
    }

    private record Watch(long position, Mode mode, List<String> individuals, List<String> kinds) {
        private static final Codec<Watch> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("pos").forGetter(Watch::position),
            Codec.intRange(0, Mode.MODES.length - 1).xmap(i -> Mode.MODES[i], Mode::ordinal)
                .fieldOf("mode").forGetter(Watch::mode),
            Codec.STRING.listOf().fieldOf("ids").forGetter(Watch::individuals),
            Codec.STRING.listOf().fieldOf("kinds").forGetter(Watch::kinds)
        ).apply(instance, Watch::new));

        private Watch(final long position) {
            this(position, Mode.THREATS, List.of(), List.of());
        }

        private boolean empty() { return individuals.isEmpty() && kinds.isEmpty(); }

        private Watch toggle(final SympatheticBinding binding, final boolean species) {
            final String key = species ? binding.targetType() : binding.targetId().toString();
            final var list = new ArrayList<>(species ? kinds : individuals);
            if (!list.remove(key)) list.add(key);
            return species ? new Watch(position, mode, individuals, List.copyOf(list))
                : new Watch(position, mode, List.copyOf(list), kinds);
        }
    }

    private static final Codec<FetishWatch> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Watch.CODEC.listOf().fieldOf("watches").forGetter(data -> List.copyOf(data.entries.values()))
    ).apply(instance, FetishWatch::new));
    private static final SavedDataType<FetishWatch> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "fetish_watches"), () -> new FetishWatch(List.of()),
        CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
    private final Map<Long, Watch> entries = new HashMap<>();

    private FetishWatch(final List<Watch> watches) {
        watches.forEach(watch -> entries.put(watch.position(), watch));
    }

    private static FetishWatch get(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    private void set(final Watch watch) {
        if (watch.empty() && watch.mode == Mode.THREATS) {
            if (entries.remove(watch.position) == null) return;
        } else if (watch.equals(entries.put(watch.position, watch))) return;
        setDirty();
    }

    static void copy(final ServerLevel source, final ServerLevel image, final BlockPos pos) {
        get(image).set(get(source).entries.getOrDefault(pos.asLong(), new Watch(pos.asLong())));
    }

    static void removed(final ServerLevel level, final BlockPos pos) {
        get(level).set(new Watch(pos.asLong()));
    }

    public static boolean isTool(final ItemStack stack) {
        return stack.is(ModItems.ALL.get("boline").get()) || stack.is(Items.WATER_BUCKET)
            || stack.getItem() instanceof SympatheticVialItem;
    }

    public static InteractionResult configure(final Level level, final BlockPos pos, final BlockState state,
        final Player player, final InteractionHand hand, final ItemStack stack) {
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        if (!MagicBlockProtection.mayUse(server, pos, player) || server.getBlockState(pos) != state) {
            return InteractionResult.FAIL;
        }
        final FetishWatch data = get(server);
        final Watch old = data.entries.getOrDefault(pos.asLong(), new Watch(pos.asLong()));
        final Watch next;
        if (stack.is(Items.WATER_BUCKET)) {
            if (old.empty()) return InteractionResult.PASS;
            next = new Watch(pos.asLong(), old.mode, List.of(), List.of());
            if (!player.hasInfiniteMaterials()) player.setItemInHand(hand, new ItemStack(Items.BUCKET));
        } else if (stack.getItem() instanceof SympatheticVialItem) {
            final var sample = SympatheticBinding.read(stack);
            if (sample.isEmpty()) return InteractionResult.FAIL;
            final var binding = sample.get();
            final boolean species = player.isSecondaryUseActive() && !binding.targetType().isBlank()
                && !binding.targetType().equals("minecraft:player");
            next = old.toggle(binding, species);
            if (!player.hasInfiniteMaterials()) stack.shrink(1);
        } else {
            next = new Watch(pos.asLong(), old.mode.next(), old.individuals, old.kinds);
        }
        data.set(next);
        FetishProjection.changed(level, pos, state, player);
        player.sendSystemMessage(Component.translatable("message.warlockery.fetish.watch",
            Component.translatable("message.warlockery.fetish.watch." + next.mode.name().toLowerCase(java.util.Locale.ROOT)),
            next.individuals.size(), next.kinds.size()));
        return InteractionResult.SUCCESS;
    }

    record Detection(boolean triggered, List<LivingEntity> targets) {
        private static final Detection NONE = new Detection(false, List.of());
    }

    static Detection detect(final ServerLevel level, final BlockPos pos, final AABB area, final FetishMode spirit) {
        final Watch watch = get(level).entries.getOrDefault(pos.asLong(), new Watch(pos.asLong()));
        if (watch.mode == Mode.OFF) return Detection.NONE;
        final boolean absence = watch.mode == Mode.ANY_MISSING || watch.mode == Mode.ALL_MISSING;
        final Set<String> seen = absence ? new HashSet<>() : Set.of();
        final List<LivingEntity> targets = new ArrayList<>();
        for (final LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area, FetishRuntime::eligible)) {
            final boolean player = entity instanceof Player;
            if (!player && (!(entity instanceof Mob mob) || EntityPresence.isBoundFamiliar(mob))) continue;
            final String id = entity.getStringUUID();
            final String kind = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
            final boolean individual = watch.individuals.contains(id);
            final boolean species = watch.kinds.contains(kind);
            if (absence) {
                if (individual) seen.add(id);
                if (species) seen.add(kind);
                continue;
            }
            final boolean known = individual || species;
            if (switch (watch.mode) {
                case STRANGERS -> player && !known;
                case GUESTS -> player && known;
                case INTRUDERS -> !known;
                case THREATS -> !known && (spirit == FetishMode.GHOST_WALKING ? player : FetishRuntime.isThreat(entity));
                default -> false;
            }) targets.add(entity);
        }
        final boolean triggered = switch (watch.mode) {
            case ANY_MISSING -> seen.size() < watch.individuals.size() + watch.kinds.size();
            case ALL_MISSING -> seen.isEmpty();
            default -> !targets.isEmpty();
        };
        return new Detection(triggered, targets);
    }
}
