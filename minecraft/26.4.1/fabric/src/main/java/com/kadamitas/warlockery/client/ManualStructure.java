package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.brew.CauldronChalkCircles;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.ritual.ChalkCircleLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.kadamitas.warlockery.client.ManualStructure.Part.*;

/** Book diagrams use block coordinates. East is +x, up is +y and south is +z. */
enum ManualStructure {
    ALTAR("manual.warlockery.distilling.first_project.title",
        new Step("altar_row", row(0)), new Step("altar_finish", row(1))),
    CAULDRON("block.warlockery.cauldron",
        place("base", NETHERRACK, 0, 0, 0), place("pot", POT, 0, 2, 0), place("paste", PASTE, 0, 2, 0),
        place("fire", FLAME, 0, 1, 0), place("water", WATER, 0, 2, 0)),
    QUARRY("manual.warlockery.villages.quarry.title",
        place("statue", STATUE, 0, 0, 0), new Step("pit", pit()), place("chest", CHEST, -3, 0, 1)),
    SMELTER("manual.warlockery.villages.smelter.title",
        new Step("chest", List.of(new Cell(STATUE, 0, 0, 0), new Cell(CHEST, -3, 0, 1))),
        place("barrel", BARREL, -4, -1, 1), place("furnace", FURNACE, -4, 0, 1), place("fuel", CHEST, -4, 1, 1)),
    CORNERS("manual.warlockery.villages.pit_corners.title",
        rim(COPPER, 0), new Step("posts", List.of(new Cell(POST, -8, 0, -8), new Cell(POST, 7, 0, -8),
            new Cell(POST, -8, 0, 7), new Cell(POST, 7, 0, 7))), place("delivery", CHEST, -8, 0, -9)),
    CROWN("manual.warlockery.villages.rings.title",
        rim(COPPER, 0), rim(IRON, 1), rim(GOLD, 2), rim(EMERALD, 3), rim(DIAMOND, 4)),
    FUNNELS("manual.warlockery.fumes.funnels.title",
        place("oven", OVEN, 0, 0, 0), new Step("sides", List.of(new Cell(FUNNEL, -1, 0, 0),
            new Cell(FUNNEL, 1, 0, 0))), place("speed", FUNNEL, 0, 1, 0)),
    BREWING("manual.warlockery.codex.circle_brewing.title",
        place("center", RUNED, 0, 0, 0), brewRing(WHITE, CauldronChalkCircles.Size.SMALL),
        brewRing(BLUE, CauldronChalkCircles.Size.MEDIUM)),
    BINDING("manual.warlockery.entry.glyphs",
        place("heart", HEART, 0, 0, 0), ritualRing(WHITE)),
    BROILING("manual.warlockery.entry.glyphs",
        place("heart", HEART, 0, 0, 0), ritualRing(BLUE));

    record Step(String action, List<Cell> cells) {}

    enum Part {
        STONE("warlockery:altar"), STATUE("warlockery:statueofworship"),
        POT("minecraft:cauldron"), PASTE("warlockery:ingredient_annointing_paste"),
        RUNED("warlockery:cauldron"), FLAME("minecraft:flint_and_steel"),
        NETHERRACK("minecraft:netherrack"), WATER("minecraft:water_bucket"),
        COPPER("minecraft:copper_block"), IRON("minecraft:iron_block"), GOLD("minecraft:gold_block"),
        EMERALD("minecraft:emerald_block"), DIAMOND("minecraft:diamond_block"),
        CHEST("minecraft:chest"), POST("minecraft:oak_fence"), FURNACE("minecraft:furnace"),
        BARREL("minecraft:barrel"), OVEN("warlockery:alchemical_oven"), FUNNEL("warlockery:fumefunnel"),
        HEART("warlockery:chalkheart"), WHITE("warlockery:chalkritual"), BLUE("warlockery:chalkinfernal"),
        GROUND(""), PIT("");

        final String item;

        Part(String item) {
            this.item = item;
        }
    }

    record Cell(Part part, int x, int y, int z) {
        Cell turn(int rotation) {
            return switch (rotation) {
                case 1 -> new Cell(part, -z, y, x);
                case 2 -> new Cell(part, -x, y, -z);
                case 3 -> new Cell(part, z, y, -x);
                default -> this;
            };
        }
    }

    final String title;
    final List<Step> steps;

    ManualStructure(String title, Step... steps) {
        this.title = title;
        this.steps = List.of(steps);
    }

    static ManualStructure forPage(ManualProfile book, String section) {
        return switch (section) {
            case "first_project" -> switch (book.titleKey()) {
                case "codex" -> CAULDRON;
                case "distilling" -> ALTAR;
                case "circles" -> BROILING;
                case "infusions" -> BINDING;
                default -> null;
            };
            case "crafting_altar", "onboarding_altar", "power" -> ALTAR;
            case "machines", "crafting_ingredient_annointing_paste", "crafting_ingredient_annointing_paste_batch" -> CAULDRON;
            case "circle_brewing" -> BREWING;
            case "onboarding_cast" -> BROILING;
            case "oven", "funnels", "crafting_fume_funnel" -> FUNNELS;
            default -> "villages".equals(book.titleKey()) ? switch (section) {
                case "binding", "crafting_statue_of_hobgoblin_patron" -> BINDING;
                case "quarry", "assign_workers", "hauling" -> QUARRY;
                case "smelter" -> SMELTER;
                case "pit_corners" -> CORNERS;
                case "rings" -> CROWN;
                default -> null;
            } : null;
        };
    }

    /** Each chalk mark uses a charge. The two pot upgrades replace the previous state in place. */
    Map<Part, Integer> materials() {
        Map<Part, Integer> result = new LinkedHashMap<>();
        for (var stage : steps) for (var cell : stage.cells) {
            if (!cell.part.item.isEmpty()) {
                result.merge(cell.part, cell.part == WATER ? 3 : 1, Integer::sum);
            }
        }
        return result;
    }

    List<Cell> visible(int step) {
        List<Cell> cells = new ArrayList<>();
        for (var stage : steps.subList(0, step)) {
            for (var cell : stage.cells) {
                if (cell.part == PASTE || cell.part == WATER) {
                    cells.removeIf(old -> old.part == POT || old.part == PASTE);
                }
                cells.add(cell);
            }
        }
        return cells;
    }

    private static Step place(String action, Part part, int x, int y, int z) {
        return new Step(action, List.of(new Cell(part, x, y, z)));
    }

    private static List<Cell> row(int z) {
        return List.of(new Cell(STONE, -1, 0, z), new Cell(STONE, 0, 0, z), new Cell(STONE, 1, 0, z));
    }

    private static Step rim(Part part, int level) {
        List<Cell> cells = new ArrayList<>();
        int radius = 2 + level;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) == radius) {
                    cells.add(new Cell(part, x, level, z));
                }
            }
        }
        // One statue occupies three columns along the north side and faces into the opening.
        if (level == 0) cells.add(new Cell(STATUE, 0, 1, -2));
        return new Step(level == 0 ? "copper" : "rim", List.copyOf(cells));
    }

    private static List<Cell> pit() {
        List<Cell> cells = new ArrayList<>();
        for (int x = -3; x <= 3; x++) {
            if (x != -3) cells.add(new Cell(GROUND, x, 0, 1));
            for (int z = 2; z <= 8; z++) cells.add(new Cell(PIT, x, 0, z));
        }
        return List.copyOf(cells);
    }

    private static Step brewRing(Part chalk, CauldronChalkCircles.Size size) {
        return new Step("chalk", CauldronChalkCircles.offsets(size).stream()
            .map(offset -> new Cell(chalk, offset.x(), 0, offset.z())).toList());
    }

    private static Step ritualRing(Part chalk) {
        return new Step("chalk", ChalkCircleLayout.Size.SMALL.offsets().stream()
            .map(offset -> new Cell(chalk, offset.getX(), 0, offset.getZ())).toList());
    }
}
