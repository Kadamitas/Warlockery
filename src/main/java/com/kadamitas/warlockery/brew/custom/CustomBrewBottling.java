package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntPredicate;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/** Personal practice survives death. A cauldron works in batches, but each bottle trains separately. */
public final class CustomBrewBottling extends SavedData {
    private static final int[] BOTTLES = {1, 2, 3, 4, 5, 6, 8, 10, 15, 30};
    private static final int[] TRAINING_COST = {2, 4, 6, 8};
    public static final int CAPACITY = 3_000;
    private static final SavedDataType<CustomBrewBottling> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "bottling_skill"),
        () -> new CustomBrewBottling(Map.of()),
        Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.intRange(0, 100))
            .xmap(CustomBrewBottling::new, data -> Map.copyOf(data.skills)),
        DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final Map<UUID, Integer> skills;

    private CustomBrewBottling(final Map<UUID, Integer> skills) {
        this.skills = new HashMap<>(skills);
    }

    private static CustomBrewBottling practice(final ServerPlayer player) {
        return player.level().getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public static int skill(final ServerPlayer player) {
        return practice(player).skills.getOrDefault(player.getUUID(), 0);
    }

    /** A smaller remainder may be usable by a more practiced brewer. */
    public static CustomBrewCauldronState checkLiquid(final @Nullable ServerPlayer brewer,
                                                     final CustomBrewCauldronState state, final int liquid) {
        if (liquid >= CAPACITY || !state.ready()) return state;
        final int measure = brewer == null ? CAPACITY : practice(brewer).draw(brewer, state, 1, CAPACITY).used();
        if (liquid >= measure) return state;
        return new CustomBrewCauldronState(true, state.selectedEffects(), state.acceptedInputs(),
            CustomBrewFailure.MISSING_WATER, Integer.toString(measure - liquid), state.capacity(), state.capacityCost(),
            state.availablePower(), state.requiredPower(), state.formula(), 0);
    }

    /** Each bottle pays its own liquid and altar cost. Only consumed bottles grant practice. */
    public static int fill(final @Nullable ServerPlayer brewer, final CustomBrewCauldronState state,
                           final int liquid, final ItemStack bottles, final ItemStack output,
                           final IntPredicate consumePower) {
        if (!state.ready() || output.isEmpty() || bottles.isEmpty()) return 0;
        final int available = state.requiredPower() == 0 ? bottles.getCount()
            : Math.min(bottles.getCount(), state.availablePower() / state.requiredPower());
        if (available < 1) return 0;
        final CustomBrewBottling data = brewer == null ? null : practice(brewer);
        final Draw draw = data == null ? new Draw(1, 0, CAPACITY) : data.draw(brewer, state, available, liquid);
        if (draw.filled() == 0 || draw.used() > liquid || !consumePower.test(draw.filled() * state.requiredPower())) {
            return 0;
        }
        final int count = Math.max(output.getCount(), draw.filled());
        if (count > output.getMaxStackSize()) output.set(DataComponents.MAX_STACK_SIZE, 32);
        output.setCount(count);
        bottles.shrink(draw.filled());
        if (data != null && draw.skill() != data.skills.getOrDefault(brewer.getUUID(), 0)) {
            data.skills.put(brewer.getUUID(), draw.skill());
            data.setDirty();
        }
        return draw.used();
    }

    private record Draw(int filled, int skill, int used) { }

    private Draw draw(final ServerPlayer player, final CustomBrewCauldronState state, final int available, final int liquid) {
        int skill = skills.getOrDefault(player.getUUID(), 0);
        final int gear = garb(player);
        final int expertise = BrewMarkerState.isActive(player, BrewMarkerKind.BREW_MASTERY)
            ? 1 + BrewMarkerState.strength(player, BrewMarkerKind.BREW_MASTERY) : 0;
        final boolean toad = expertise >= 3 && gear >= 2
            && EntityPresence.hasActiveFamiliar(player, ModEntities.ALL.get("toad").get());
        final int penalty = 2 * (int) state.acceptedInputs().stream().filter("warlockery:capacity_diamond"::equals).count();
        int remaining = liquid;
        int filled = 0;
        while (filled < available) {
            final int tier = Math.max(0, yieldTier(skill, gear, expertise, toad) - penalty);
            final int measure = CAPACITY / BOTTLES[tier];
            if (remaining < measure) {
                break;
            }
            remaining -= measure;
            filled++;
            if (skill < 100 && state.capacityCost() <= state.capacity()
                && state.capacityCost() >= TRAINING_COST[skill / 30]) {
                skill++;
            }
        }
        return new Draw(filled, skill, liquid - remaining);
    }

    private static int garb(final ServerPlayer player) {
        final ItemStack hat = player.getItemBySlot(EquipmentSlot.HEAD);
        final ItemStack robe = player.getItemBySlot(EquipmentSlot.CHEST);
        final int head = hat.is(ModItems.ALL.get("hedge_crones_hat").get()) ? 2
            : hat.is(ModItems.ALL.get("warlockhat").get()) ? 1 : 0;
        return head + (robe.is(ModItems.ALL.get("warlockrobe").get())
            || robe.is(ModItems.ALL.get("necromancerrobe").get()) ? 1 : 0);
    }

    private static int yieldTier(final int skill, final int gear, final int expertise, final boolean toad) {
        if (skill < 30) return 0;
        if (skill < 60) return gear > 0 || expertise > 0 ? 2 : 1;
        if (gear < 2) return expertise > 0 ? 4 : 2 + gear;
        if (expertise < 3) return 4 + expertise;
        return !toad ? 7 : gear >= 3 ? 9 : 8;
    }
}
