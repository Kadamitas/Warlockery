package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.brew.BrewItem;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.brew.custom.CustomBrewDelivery;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

/** Each seal keeps its own position, including holes left when another bottle is removed. */
public final class ArchfiendsUrnState {
    private static final String STORED_BREWS = "WarlockeryStoredUrnBrews";
    private static final String SOCKETS = "WarlockeryUrnCapacity";
    public static final int CAPACITY = 4;

    private ArchfiendsUrnState() {
    }

    public static int capacity(final ItemStack urn) {
        if (!(urn.getItem() instanceof ArchfiendsUrnItem)) return 0;
        final var data = urn.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        // Both previous save formats had four places and no grade. Keep all of them accessible.
        final boolean legacy = urn.has(DataComponents.CONTAINER) || data.contains(STORED_BREWS);
        return Math.clamp(data.getIntOr(SOCKETS, legacy ? CAPACITY : 1), 1, CAPACITY);
    }

    public static ItemStack empty(final int capacity) {
        final var urn = new ItemStack(ModItems.ALL.get("archfiends_urn").get());
        if (capacity != 1) {
            setCapacity(urn, capacity);
        }
        return urn;
    }

    private static void setCapacity(final ItemStack urn, final int capacity) {
        if (capacity < 1 || capacity > CAPACITY) throw new IllegalArgumentException("Invalid urn capacity");
        CustomData.update(DataComponents.CUSTOM_DATA, urn, data -> {
            data.remove(STORED_BREWS);
            data.putInt(SOCKETS, capacity);
        });
    }

    public static boolean accepts(final ItemStack stack) {
        return stack.getItem() instanceof BrewItem && CustomBrewRuntime.read(stack)
            .filter(formula -> formula.delivery() != CustomBrewDelivery.DRINKABLE).isPresent();
    }

    public static List<ItemStack> read(final ItemStack urn) {
        final NonNullList<ItemStack> slots = NonNullList.withSize(capacity(urn), ItemStack.EMPTY);
        final ItemContainerContents stored = urn.get(DataComponents.CONTAINER);
        if (stored != null) {
            stored.copyInto(slots);
            return slots;
        }
        // Older Warlockery saves retained only the kind, with no formula or item components.
        final var legacy = urn.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
            .getListOrEmpty(STORED_BREWS);
        for (int index = 0; index < Math.min(slots.size(), legacy.size()); index++) {
            if (legacy.get(index) instanceof CompoundTag entry) {
                final int slot = index;
                BrewKind.find(entry.getStringOr("brew", "").strip())
                    .map(BrewFactory::itemId).map(ModItems.ALL::get)
                    .ifPresent(item -> slots.set(slot, new ItemStack(item.get())));
            }
        }
        return slots;
    }

    static void write(final ItemStack urn, final List<ItemStack> slots) {
        if (slots.size() != capacity(urn)) throw new IllegalArgumentException("Wrong urn slot count");
        // Record the grade before adding or clearing the container, including on migrated urns.
        setCapacity(urn, slots.size());
        if (slots.stream().allMatch(ItemStack::isEmpty)) {
            urn.remove(DataComponents.CONTAINER);
        } else {
            urn.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(slots));
        }
    }

    /** Keep the larger urn's seal assignments. The basic urn contributes the new socket. */
    static ItemStack combine(final ItemStack first, final ItemStack second) {
        final int a = capacity(first);
        final int b = capacity(second);
        if (Math.min(a, b) != 1 || Math.max(a, b) >= CAPACITY) return ItemStack.EMPTY;
        final ItemStack result = (a >= b ? first : second).copyWithCount(1);
        final var bottles = new ArrayList<>(read(result));
        bottles.add(read(a >= b ? second : first).getFirst());
        setCapacity(result, bottles.size());
        write(result, bottles);
        return result;
    }
}
