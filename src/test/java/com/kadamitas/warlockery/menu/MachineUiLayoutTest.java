package com.kadamitas.warlockery.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kadamitas.warlockery.compat.viewer.MachineRecipeDiagram;
import com.kadamitas.warlockery.crafting.MachineProfile;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.menu.MachineUiLayout.SlotRole;
import org.junit.jupiter.api.Test;

final class MachineUiLayoutTest {
    @Test
    void keepsEveryMachineSlotOnItsStorageIndex() {
        for (final String block : MachineProfiles.blockIds()) {
            final MachineProfile profile = MachineProfiles.forBlock(block);
            final MachineUiLayout layout = MachineUiLayout.forKind(profile.recipeType());
            assertEquals(profile.recipeType(), layout.kind(), block);
            assertEquals(MachineProfile.INVENTORY_SIZE, layout.slots().size(), block);
            for (int i = 0; i < layout.slots().size(); i++) {
                final var slot = layout.slots().get(i);
                final String name = block + " slot " + i;
                assertEquals(i < profile.outputEnd(), slot.visible(), name);
                assertEquals(i == profile.fuelSlot(), slot.role() == SlotRole.FUEL, name);
                assertEquals(profile.isDedicatedInputSlot(i), slot.role() == SlotRole.JAR, name);
                final boolean output = switch (slot.role()) {
                    case PRIMARY_OUTPUT, OUTPUT, ASH_OUTPUT, FUME_OUTPUT -> true;
                    default -> false;
                };
                assertEquals(i >= profile.outputStart() && i < profile.outputEnd(), output, name);
                if (slot.visible()) {
                    final var card = MachineRecipeDiagram.slot(profile, i);
                    assertTrue(card.x() + 17 <= MachineRecipeDiagram.ARROW_X
                        || card.x() - 1 >= MachineRecipeDiagram.ARROW_X + 24, name);
                    assertTrue(card.y() + 17 <= MachineRecipeDiagram.DETAILS_Y, name);
                    if (profile.supportsFluids()) {
                        assertTrue(Math.abs(card.x() - MachineRecipeDiagram.FLUID_X) >= 18, name);
                    }
                }
            }
        }
    }

    @Test
    void keepsSlotsClearOfEachOtherAndTheRecipeControls() {
        for (final String block : MachineProfiles.blockIds()) {
            final var layout = MachineUiLayout.forKind(MachineProfiles.forBlock(block).recipeType());
            assertEquals(176, layout.width(), block);
            assertEquals(8, layout.inventoryX(), block);
            assertEquals(layout.height() - 82, layout.inventoryY(), block);
            assertTrue(layout.statusY() + 16 <= layout.inventoryY() - 14, block);
            for (final var slot : layout.slots()) {
                if (!slot.visible()) {
                    continue;
                }
                assertTrue(slot.x() >= 8 && slot.x() + 16 <= layout.width() - 8, block);
                assertTrue(slot.y() >= 24 && slot.y() + 17 <= layout.statusY(), block);
                for (final var other : layout.slots()) {
                    if (other != slot && other.visible()) {
                        assertTrue(Math.abs(other.x() - slot.x()) >= 18 || Math.abs(other.y() - slot.y()) >= 18, block);
                    }
                }
            }
        }
    }
}
