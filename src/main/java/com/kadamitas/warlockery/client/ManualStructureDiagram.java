package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.client.ManualStructure.Cell;
import com.kadamitas.warlockery.client.ManualStructure.Part;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;

/** Projects each block face into the book. No client level or block renderer is needed. */
final class ManualStructureDiagram {
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();
    private static final String[] NORTH = {"↗", "↘", "↙", "↖"};
    private static final String[] PLAN_NORTH = {"↑", "→", "↓", "←"};
    private static final String WOOD = "warlockery:altar_wood";
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADE = 0xFFD6D1C7;
    private static final int DARK = 0xFFACA6A7;

    private final Matrix3x2f transform = new Matrix3x2f();
    private final ManualStructure structure;
    private final int step;
    private final int rotation;
    private final boolean flat;
    private final List<Cell> cells;
    private final int west, north, across, deep, base, height;

    ManualStructureDiagram(ManualStructure structure, int step, int rotation, boolean flat) {
        this.structure = structure;
        this.step = step;
        this.rotation = rotation;
        this.flat = flat;
        cells = structure.visible(step).stream().map(cell -> cell.turn(rotation))
            .sorted(Comparator.comparingInt(Cell::y).thenComparingInt(c -> c.x() + c.z())).toList();

        // Keep the footprint stable while adding pieces. Zoom into a smaller ring on its own page.
        int lowX = Integer.MAX_VALUE, lowZ = Integer.MAX_VALUE, lowY = Integer.MAX_VALUE;
        int highX = Integer.MIN_VALUE, highZ = Integer.MIN_VALUE, highY = Integer.MIN_VALUE;
        boolean zoom = structure == ManualStructure.CROWN || (structure == ManualStructure.CORNERS && step == 1);
        for (var original : structure.visible(zoom ? step : structure.steps.size())) {
            Cell cell = original.turn(rotation);
            int halfX = cell.part() == Part.STATUE && rotation % 2 == 0 ? 1 : 0;
            int halfZ = cell.part() == Part.STATUE && rotation % 2 == 1 ? 1 : 0;
            lowX = Math.min(lowX, cell.x() - halfX);
            highX = Math.max(highX, cell.x() + halfX);
            lowZ = Math.min(lowZ, cell.z() - halfZ);
            highZ = Math.max(highZ, cell.z() + halfZ);
            lowY = Math.min(lowY, cell.y());
            highY = Math.max(highY, cell.y() + (cell.part() == Part.STATUE ? 3 : 1));
        }
        west = lowX;
        north = lowZ;
        base = lowY;
        across = highX - lowX + 1;
        deep = highZ - lowZ + 1;
        height = highY - lowY;
    }

    void draw(GuiGraphicsExtractor g, Font font, Map<Part, ItemStack> icons,
              int x, int y, int w, int h, Part highlight) {
        var direction = Component.translatable("manual.warlockery.quarry_map.north")
            .append(" " + (flat ? PLAN_NORTH : NORTH)[rotation]);
        var compass = ManualTypography.readable(direction, ManualBinding.WINE);
        g.text(font, compass, x + w - font.width(compass), y, -1, false);
        String dimensions = switch (structure) {
            case CAULDRON -> "1 × 1 × 3";
            case CORNERS -> step == 1 ? "5 × 5" : "16 × 16";
            case QUARRY -> "7 × 7";
            case BREWING -> step == 2 ? "5 × 5" : "9 × 9";
            default -> across + " × " + deep;
        };
        g.text(font, ManualTypography.readable(Component.literal(dimensions), ManualBinding.WINE), x, y, -1, false);

        float width = flat ? across : across + deep;
        float depth = flat ? deep : width * .5F + height;
        float scale = Math.min((w - 4) / width, Math.max(1, h - 17) / depth);
        float cx = west + (across - 1) * .5F, cz = north + (deep - 1) * .5F;
        g.pose().pushMatrix();
        g.pose().translate(x + w * .5F, y + (h + 12) * .5F);
        g.pose().scale(scale, scale);
        g.pose().translate(flat ? -cx : cz - cx, flat ? -cz : base + (height - cx - cz) * .5F);
        grid(g);
        for (Cell cell : cells) {
            g.pose().pushMatrix();
            g.pose().translate(flat ? cell.x() : cell.x() - cell.z(),
                flat ? cell.z() : (cell.x() + cell.z()) * .5F - cell.y());
            drawBlock(g, cell, icons);
            if (highlight != null && cell.part() == highlight) {
                top(g, 0, 0, 1, 1, 1);
                g.outline(0, 0, 16, 16, 0xFFFFDF57);
                g.pose().popMatrix();
            }
            g.pose().popMatrix();
        }
        g.pose().popMatrix();
    }

    private void grid(GuiGraphicsExtractor g) {
        top(g, west + (across - 1) * .5F, north + (deep - 1) * .5F, base, 1, 1);
        int left = 8 - across * 8, back = 8 - deep * 8;
        int right = left + across * 16, front = back + deep * 16;
        g.fill(left, back, right, front, 0x20684927);
        for (int x = left; x < right; x += 16) g.fill(x, back, x + 1, front, 0x55755431);
        for (int z = back; z < front; z += 16) g.fill(left, z, right, z + 1, 0x55755431);
        g.fill(right - 1, back, right, front, 0x55755431);
        g.fill(left, front - 1, right, front, 0x55755431);
        g.pose().popMatrix();
    }

    private void drawBlock(GuiGraphicsExtractor g, Cell cell, Map<Part, ItemStack> icons) {
        switch (cell.part()) {
            case STONE -> altar(g, cell);
            case COPPER, GOLD, IRON, EMERALD, DIAMOND, NETHERRACK -> {
                String texture = cell.part().item;
                box(g, 0, 0, 0, 1, 1, 1, texture, texture, texture);
            }
            case POST -> {
                box(g, 0, 0, 0, .47F, 1, .47F, "oak_planks", "oak_planks", "oak_planks");
            }
            case STATUE -> statue(g, icons.get(Part.STATUE));
            case CHEST -> {
                if (!flat) {
                    plane(g, .92F, .46F, 0, .87F, -.92F, -.87F);
                    chestSide(g, SHADE, rotation == 0);
                    g.pose().popMatrix();
                    plane(g, .92F, -.46F, 0, .87F, 0, -.41F);
                    chestSide(g, DARK, rotation == 3);
                    g.pose().popMatrix();
                }
                top(g, 0, 0, .87F, .92F, .92F);
                turnFace(g, rotation);
                blit(g, "oak_planks", LIGHT);
                g.fill(0, 0, 16, 16, 0x88F08A16);
                g.outline(0, 0, 16, 16, 0xFF52341E);
                g.fill(6, 12, 10, 16, 0xFFFAE7C4);
                g.pose().popMatrix();
            }
            case FURNACE -> box(g, 0, 0, 0, 1, 1, 1, "furnace_top", "furnace_side", "furnace_front");
            case BARREL -> box(g, 0, 0, 0, 1, 1, 1, "barrel_top", "barrel_side", "barrel_side");
            case OVEN -> box(g, 0, 0, 0, 1, 1, 1, "warlockery:alchemical_oven_vent",
                "warlockery:alchemical_oven_metal", "warlockery:alchemical_oven");
            case FUNNEL -> {
                String copper = "warlockery:fumefunnel";
                box(g, 0, 0, 0, .43F, .58F, .43F, copper, copper, copper);
                box(g, 0, 0, .58F, .78F, .42F, .78F, "warlockery:alchemical_oven_vent", copper, copper);
            }
            case FLAME -> {
                if (flat) return; // The pot hides the entire fire from above.
                g.pose().pushMatrix();
                g.pose().translate(-.71F, -1.1F);
                g.pose().scale(1.42F / 16, 1.35F / 16);
                g.blit(RenderPipelines.GUI_TEXTURED, texture("fire_0"), 0, 0, 0, 0, 16, 16, 16, 512);
                g.pose().popMatrix();
            }
            case POT, PASTE, RUNED, WATER -> {
                String side = cell.part() == Part.POT ? "cauldron_side" : "warlockery:cauldron";
                box(g, 0, 0, 0, 1, 1, 1, "cauldron_top", side, side);
                top(g, 0, 0, 1, 1, 1);
                g.fill(2, 2, 14, 14, cell.part() == Part.WATER ? 0xFF388BDD : 0xFF272434);
                if (cell.part() != Part.POT) g.outline(1, 1, 14, 14, 0xFFD894EF);
                g.pose().popMatrix();
            }
            case PIT, GROUND, WHITE, BLUE, HEART -> {
                top(g, 0, 0, .01F, 1, 1);
                switch (cell.part()) {
                    case PIT -> g.fill(0, 0, 15, 15, 0xFF956446);
                    case GROUND -> g.fill(0, 0, 15, 15, 0xFFADB579);
                    default -> {
                        g.fill(0, 0, 15, 15, 0xFF39413D);
                        String color = cell.part() == Part.WHITE ? "ritual" : cell.part() == Part.BLUE ? "underdepth" : "golden";
                        blit(g, "warlockery:chalk_surface_" + color, LIGHT);
                    }
                }
                g.pose().popMatrix();
            }
        }
    }

    private static void chestSide(GuiGraphicsExtractor g, int tint, boolean front) {
        blit(g, "oak_planks", tint);
        g.fill(0, 0, 16, 16, 0x77D27610);
        g.outline(0, 0, 16, 16, 0xFF482A17);
        g.fill(0, 5, 16, 7, 0xFF432D16);
        if (front) {
            g.fill(6, 3, 10, 10, 0xFF442C19);
            g.fill(7, 4, 9, 9, 0xFFEEE5CD);
        }
    }

    private void altar(GuiGraphicsExtractor g, Cell cell) {
        Cell original = cell.turn((4 - rotation) % 4);
        boolean corner = original.x() != 0;
        if (!flat && corner) {
            float dx = original.x() * .36F, dz = original.z() == 0 ? -.36F : .36F;
            float x = switch (rotation) { case 1 -> -dz; case 2 -> -dx; case 3 -> dz; default -> dx; };
            float z = switch (rotation) { case 1 -> dx; case 2 -> -dz; case 3 -> -dx; default -> dz; };
            box(g, x, z, 0, .25F, .78F, .25F, WOOD, WOOD, WOOD);
        }
        String pattern = step == 1 ? "single" : corner ? "corner" : "heart";
        int turns = step == 1 ? rotation : altarTurns(original, rotation);
        box(g, 0, 0, .75F, 1, .25F, 1, "warlockery:altar_" + pattern, WOOD, WOOD, turns);
    }

    /** Match altar.json. The unrotated corner is north-west and the heart joins on its south edge. */
    static int altarTurns(Cell original, int rotation) {
        int facing = original.z() == 0 ? (original.x() > 0 ? 1 : 0) : (original.x() < 0 ? 3 : 2);
        return (facing + rotation) % 4;
    }

    private void statue(GuiGraphicsExtractor g, ItemStack icon) {
        float w = rotation % 2 == 0 ? 3 : 1, d = rotation % 2 == 1 ? 3 : 1;
        String stone = "polished_andesite";
        box(g, 0, 0, 0, w, .46F, d, stone, stone, stone);
        if (flat) {
            top(g, 0, 0, .46F, w, d);
            g.outline(0, 0, 16, 16, ManualBinding.INK);
            g.pose().popMatrix();
        }
        float size = flat ? 1 : 3.16F;
        g.pose().pushMatrix();
        g.pose().translate(-size / 2, flat ? -.5F : -3.23F);
        g.pose().scale(size / 16, size / 16);
        g.fakeItem(icon, 0, 0);
        g.pose().popMatrix();
    }

    // Unit cube with independent top, side and south-facing front textures.
    private void box(GuiGraphicsExtractor g, float x, float z, float base, float w, float h, float d,
                     String cap, String side, String front) {
        box(g, x, z, base, w, h, d, cap, side, front, rotation);
    }

    private void box(GuiGraphicsExtractor g, float x, float z, float base, float w, float h, float d,
                     String cap, String side, String front, int turns) {
        float y = base + h;
        if (!flat) {
            float left = x - z - (w + d) * .5F;
            float corner = (x + z) * .5F - y + (d - w) * .25F;
            plane(g, w, w * .5F, 0, h, left, corner);
            blit(g, rotation == 0 ? front : side, SHADE);
            g.pose().popMatrix();
            plane(g, d, -d * .5F, 0, h, left + w, corner + w * .5F);
            blit(g, rotation == 3 ? front : side, DARK);
            g.pose().popMatrix();
        }
        top(g, x, z, y, w, d);
        turnFace(g, turns);
        blit(g, cap, LIGHT);
        g.pose().popMatrix();
    }

    private static void turnFace(GuiGraphicsExtractor g, int turns) {
        if (turns == 0) return;
        g.pose().translate(8, 8);
        g.pose().rotate((float) (turns * Math.PI / 2));
        g.pose().translate(-8, -8);
    }

    private void top(GuiGraphicsExtractor g, float x, float z, float y, float w, float d) {
        float left = x - w * .5F;
        float back = z - d * .5F;
        if (flat) plane(g, w, 0, 0, d, left, back);
        else plane(g, w, w * .5F, -d, d * .5F, left - back, (left + back) * .5F - y);
    }

    private void plane(GuiGraphicsExtractor g, float ux, float uy, float vx, float vy, float x, float y) {
        g.pose().pushMatrix();
        g.pose().mul(transform.set(ux / 16, uy / 16, vx / 16, vy / 16, x, y));
    }

    private static void blit(GuiGraphicsExtractor g, String name, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture(name), 0, 0, 0, 0, 16, 16, 16, 16, color);
    }

    private static Identifier texture(String name) {
        return TEXTURES.computeIfAbsent(name, key -> Identifier.parse(key).withPrefix("textures/block/").withSuffix(".png"));
    }
}
