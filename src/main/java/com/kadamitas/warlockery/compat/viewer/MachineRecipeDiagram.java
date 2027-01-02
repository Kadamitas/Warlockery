package com.kadamitas.warlockery.compat.viewer;

import com.kadamitas.warlockery.crafting.MachineProfile;

/** Compact recipe cards keep the input, fluid, arrow and result lanes separate from the machine artwork. */
public final class MachineRecipeDiagram {
    public static final int WIDTH = 176;
    public static final int ARROW_X = 101;
    public static final int ARROW_Y = 23;
    public static final int FLUID_X = 73;
    public static final int DETAILS_Y = 63;

    private MachineRecipeDiagram() {
    }

    public static Position slot(final MachineProfile profile, final int index) {
        if (index >= profile.outputStart()) {
            final int output = index - profile.outputStart();
            return switch (profile.outputSlots()) {
                case 1 -> new Position(142, 23);
                case 3 -> new Position(142, 5 + 18 * output);
                default -> new Position(132 + 18 * (output % 2), 14 + 18 * (output / 2));
            };
        }
        if (profile.fuelSlot() == index) {
            return new Position(74, 40);
        }
        if (profile.hasPrimaryInputSlot()) {
            return index == 0 ? new Position(12, 23) : new Position(42, 5 + 18 * (index - 1));
        }
        return switch (profile.inputSlots()) {
            case 3 -> new Position(28, 5 + 18 * index);
            case 4 -> new Position(18 + 18 * (index % 2), 14 + 18 * (index / 2));
            default -> new Position(10 + 18 * (index % 3), 14 + 18 * (index / 3));
        };
    }

    public record Position(int x, int y) {
    }
}
