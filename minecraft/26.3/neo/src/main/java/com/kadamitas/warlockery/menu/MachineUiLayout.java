package com.kadamitas.warlockery.menu;

import java.util.List;
import java.util.Map;

public record MachineUiLayout(String kind, List<SlotPosition> slots) {
    private static final SlotPosition HIDDEN = new SlotPosition(-1_000, -1_000, SlotRole.UNUSED, false);

    // Keep the storage order, including the unused slots before the player inventory.
    private static final Map<String, MachineUiLayout> LAYOUTS = Map.ofEntries(
        entry(
            "alchemical_oven",
            at(12, 29, SlotRole.MATERIAL), at(32, 29, SlotRole.MATERIAL),
            at(12, 49, SlotRole.MATERIAL), at(32, 49, SlotRole.JAR),
            at(80, 79, SlotRole.FUEL),
            at(128, 39, SlotRole.PRIMARY_OUTPUT), at(148, 39, SlotRole.FUME_OUTPUT),
            at(128, 59, SlotRole.OUTPUT), at(148, 59, SlotRole.OUTPUT)
        ),
        entry(
            "distillery",
            at(12, 26, SlotRole.MATERIAL), at(12, 46, SlotRole.MATERIAL), at(12, 73, SlotRole.JAR),
            at(92, 77, SlotRole.OUTPUT), at(111, 77, SlotRole.OUTPUT),
            at(130, 77, SlotRole.OUTPUT), at(149, 77, SlotRole.OUTPUT),
            HIDDEN, HIDDEN
        ),
        entry(
            "kettle",
            at(8, 39, SlotRole.INGREDIENT), at(26, 29, SlotRole.INGREDIENT), at(44, 39, SlotRole.INGREDIENT),
            at(8, 59, SlotRole.INGREDIENT), at(26, 69, SlotRole.INGREDIENT), at(44, 59, SlotRole.INGREDIENT),
            at(142, 25, SlotRole.OUTPUT), at(142, 48, SlotRole.OUTPUT), at(142, 71, SlotRole.OUTPUT)
        ),
        entry(
            "cauldron",
            at(9, 29, SlotRole.INGREDIENT), at(31, 29, SlotRole.INGREDIENT), at(53, 29, SlotRole.INGREDIENT),
            at(9, 53, SlotRole.INGREDIENT), at(31, 53, SlotRole.INGREDIENT), at(53, 53, SlotRole.INGREDIENT),
            at(144, 25, SlotRole.OUTPUT), at(144, 49, SlotRole.OUTPUT), at(144, 73, SlotRole.OUTPUT)
        ),
        entry(
            "silvervat",
            at(11, 25, SlotRole.REFINING_INPUT), at(30, 25, SlotRole.REFINING_INPUT),
            at(11, 46, SlotRole.REFINING_INPUT), at(30, 46, SlotRole.REFINING_INPUT),
            at(11, 67, SlotRole.REFINING_INPUT), at(30, 67, SlotRole.REFINING_INPUT),
            at(107, 76, SlotRole.OUTPUT), at(127, 76, SlotRole.OUTPUT), at(147, 76, SlotRole.OUTPUT)
        ),
        entry(
            "spinningwheel",
            at(13, 47, SlotRole.FIBRE), at(10, 77, SlotRole.MODIFIER),
            at(30, 77, SlotRole.MODIFIER), at(50, 77, SlotRole.MODIFIER),
            at(144, 45, SlotRole.PRIMARY_OUTPUT),
            HIDDEN, HIDDEN, HIDDEN, HIDDEN
        ),
        entry(
            "brazier",
            at(17, 31, SlotRole.OFFERING), at(80, 25, SlotRole.OFFERING),
            at(143, 31, SlotRole.OFFERING), at(80, 78, SlotRole.ASH_OUTPUT),
            HIDDEN, HIDDEN, HIDDEN, HIDDEN, HIDDEN
        )
    );

    public MachineUiLayout {
        slots = List.copyOf(slots);
        if (kind.isBlank() || slots.size() != 9) {
            throw new IllegalArgumentException("Invalid machine UI layout");
        }
    }

    public static MachineUiLayout forKind(final String kind) {
        return LAYOUTS.getOrDefault(kind, LAYOUTS.get("cauldron"));
    }

    public int width() {
        return 176;
    }

    public int height() {
        return 220;
    }

    public int inventoryX() {
        return 8;
    }

    public int inventoryY() {
        return height() - 82;
    }

    public int statusY() {
        return 103;
    }

    private static Map.Entry<String, MachineUiLayout> entry(final String kind, final SlotPosition... slots) {
        return Map.entry(kind, new MachineUiLayout(kind, List.of(slots)));
    }

    private static SlotPosition at(final int x, final int y, final SlotRole role) {
        return new SlotPosition(x, y, role, true);
    }

    public enum SlotRole {
        MATERIAL,
        INGREDIENT,
        REFINING_INPUT,
        FIBRE,
        MODIFIER,
        OFFERING,
        JAR,
        FUEL,
        PRIMARY_OUTPUT,
        FUME_OUTPUT,
        ASH_OUTPUT,
        OUTPUT,
        UNUSED
    }

    public record SlotPosition(int x, int y, SlotRole role, boolean visible) {
    }
}
