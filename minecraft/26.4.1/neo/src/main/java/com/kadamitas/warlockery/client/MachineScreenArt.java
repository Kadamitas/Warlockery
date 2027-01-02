package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.crafting.MachineStatus;
import com.kadamitas.warlockery.crafting.PowerMode;
import com.kadamitas.warlockery.menu.MachineMenu;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class MachineScreenArt {
    private static final Identifier INVENTORY = Identifier.withDefaultNamespace("textures/gui/container/furnace.png");
    private static final Identifier JAR = sprite("empty_jar");
    private static final Identifier FUEL = sprite("empty_fuel");
    private static final Identifier FIBRE = sprite("empty_fibre");
    private static final Identifier POWER = sprite("power");
    private static final Identifier WATER = sprite("water");
    private static final Identifier PROGRESS_TRACK = sprite("progress_track");
    private static final int INVENTORY_HEIGHT = 96;
    private static final int FRAMES = 4;

    private final Identifier background;
    private final Identifier working;
    private final Identifier progress;
    private final Readouts readouts;
    private final int accent;

    MachineScreenArt(final String kind) {
        background = sprite(kind);
        working = sprite(kind + "_working");
        progress = sprite(kind + "_progress");
        accent = switch (kind) {
            case "alchemical_oven" -> 0xFFFFAE61;
            case "kettle" -> 0xFFC9FC7C;
            case "cauldron" -> 0xFFC7B3FF;
            case "spinningwheel" -> 0xFFFFD18A;
            case "silvervat" -> 0xFFBEE5FF;
            case "brazier" -> 0xFF91FACD;
            default -> 0xFF82F3DD;
        };
        readouts = switch (kind) {
            case "distillery" -> new Readouts(37, 82, false);
            case "kettle" -> new Readouts(70, 78, true);
            case "cauldron" -> new Readouts(11, 78, true);
            case "spinningwheel" -> new Readouts(110, 82, false);
            case "brazier" -> new Readouts(10, 82, false);
            default -> Readouts.NONE;
        };
    }

    static Identifier sprite(final String name) {
        return Identifier.fromNamespaceAndPath("warlockery", "machine/" + name);
    }

    static void panel(
        final GuiGraphicsExtractor graphics, final Identifier top, final int x, final int y, final int height
    ) {
        final int topHeight = height - INVENTORY_HEIGHT;
        graphics.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, top, x, y, 176, topHeight);
        // Keep the resource pack's player inventory, hotbar and bottom edge together.
        graphics.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, INVENTORY, x, y + topHeight, 0, 70, 176, INVENTORY_HEIGHT, 256, 256);
    }

    void machine(
        final GuiGraphicsExtractor graphics, final MachineMenu menu, final int x, final int y, final int ticks
    ) {
        final var layout = menu.layout();
        panel(graphics, background, x, y, layout.height());
        if (menu.status() == MachineStatus.PROCESSING) {
            final int height = layout.height() - INVENTORY_HEIGHT;
            final int frame = ticks / 4 % FRAMES;
            graphics.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, working, layout.width(), height * FRAMES,
                0, frame * height, x, y, layout.width(), height);
        }
        for (int i = 0; i < layout.slots().size(); i++) {
            final var slot = layout.slots().get(i);
            final Identifier hint = switch (slot.role()) {
                case JAR -> JAR;
                case FUEL -> FUEL;
                case FIBRE -> FIBRE;
                default -> null;
            };
            if (hint != null && !menu.getSlot(i).hasItem()) {
                graphics.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, hint, x + slot.x(), y + slot.y(), 16, 16);
            }
        }
    }

    void progress(final GuiGraphicsExtractor graphics, final int y, final int percent) {
        // The label and the 100-pixel fill both use the same snapshot.
        graphics.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, PROGRESS_TRACK, 30, y, 116, 7);
        if (percent > 0) {
            graphics.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, progress, 100, 3, 0, 0, 38, y + 2, percent, 3);
        }
    }

    int accent() {
        return accent;
    }

    void resources(final GuiGraphicsExtractor graphics, final Font font, final MachineMenu menu) {
        final int x = readouts.x();
        if (readouts.water()) {
            graphics.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, WATER, x, readouts.y(), 7, 7);
            graphics.text(font, menu.fluidAmount() + " mB", x + 10, readouts.y(), 0xFF9CD9FF, true);
        }
        if (readouts != Readouts.NONE) {
            final int y = readouts.powerY();
            graphics.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, POWER, x, y, 7, 7);
            final int available = menu.availableAltarPower();
            final int color = available < menu.requiredAltarPower() ? 0xFFFF9487 : 0xFFE1B8FF;
            final String value = Integer.toString(available);
            final float scale = Math.min(1.0F, 40.0F / font.width(value));
            graphics.pose().pushMatrix();
            graphics.pose().translate(x + 10, y);
            graphics.pose().scale(scale, scale);
            graphics.text(font, value, 0, 0, color, true);
            graphics.pose().popMatrix();
        }
    }

    Component resourceTooltip(final MachineMenu menu, final int x, final int y) {
        if (x >= readouts.x() && x < readouts.x() + 50) {
            if (readouts.water() && y >= readouts.y() && y < readouts.y() + 9) {
                final int capacity = "cauldron".equals(menu.kind())
                    ? com.kadamitas.warlockery.brew.custom.CustomBrewBottling.CAPACITY : 4_000;
                return Component.translatable("block.minecraft.water").append(" " + menu.fluidAmount() + " / " + capacity + " mB");
            }
            if (readouts != Readouts.NONE && y >= readouts.powerY() && y < readouts.powerY() + 9) {
                final var power = Component.translatable("screen.warlockery.machine.power_available", menu.availableAltarPower());
                if (menu.powerMode() == PowerMode.NONE || menu.totalAltarPower() == 0) {
                    return power;
                }
                return power.append("\n").append(Component.translatable("screen.warlockery.machine.power_cost", menu.totalAltarPower()))
                    .append("\n").append(Component.translatable("screen.warlockery.machine.power_minimum", menu.requiredAltarPower()));
            }
        }
        return Component.empty();
    }

    private record Readouts(int x, int y, boolean water) {
        static final Readouts NONE = new Readouts(0, 0, false);

        int powerY() {
            return water ? y + 10 : y;
        }
    }

    static void centered(
        final GuiGraphicsExtractor graphics, final Font font, final Component text, final int y,
        final int color, final int maxWidth
    ) {
        final int width = font.width(text);
        final float scale = width > maxWidth ? (float) maxWidth / width : 1.0F;
        graphics.pose().pushMatrix();
        graphics.pose().translate(88 - Math.round(width * scale / 2), y + Math.round((1 - scale) * 4));
        graphics.pose().scale(scale, scale);
        graphics.text(font, text, 0, 0, color, true);
        graphics.pose().popMatrix();
    }
}
