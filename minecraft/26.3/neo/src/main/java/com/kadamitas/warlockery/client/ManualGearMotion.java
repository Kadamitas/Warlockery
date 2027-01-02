package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.ritual.ChalkCircleLayout;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import static com.kadamitas.warlockery.client.ManualCanvas.clamp;
import static com.kadamitas.warlockery.client.ManualCanvas.lerp;

/** Short, silent demonstrations shared by the equipment index and the original field lessons. */
final class ManualGearMotion {
    private static final int GOLD = 0xFFCF64;
    private static final int INK = 0x19162C;
    private static final int MANA = 0x6FF0FA;
    private static final int RUBY = 0xDC2548;
    private static final int EARTH = 0x452E35;
    private static final String STATUE = "statueofworship";
    private static final String COLLAR = "servitude_collar";
    private static final String STONE = "ingredient_waystone_bound";
    private static final String RING = "ingredient_door_keyring";
    private static final String KEY = "ingredient_door_key";
    private static final String GUARD = "water_guard_doll";
    private static final String ORE = "minecraft:raw_iron";
    private static final ManualOfferings BINDING = new ManualOfferings(58, 58, 100, 47, 168, 42);
    private static final ManualChalkRing BINDING_RING = ManualChalkRing.from(
        new ChalkCircleLayout.Ring("circleglyphritual", ChalkCircleLayout.Size.SMALL));

    private ManualGearMotion() {}

    static ManualMotion find(ManualProfile book, String section) {
        // Satchel entries share their section identifiers with the books that first teach them.
        return switch (section) {
            case "binding", "fetish_statue_worship" -> {
                var offerings = ManualArticleCatalog.statueOfferings();
                yield ManualMotion.scene("gear_circle gear_offer gear_bind gear_still",
                    (c, step, t) -> binding(c, step, t, offerings))
                    .withMinimumTicks(1, offerings.size() * ManualOfferings.TICKS_PER_STACK);
            }
            case "tree_farm" ->
                ManualMotion.scene("gear_plot gear_hob gear_axe gear_sapling", ManualGearMotion::forestry);
            case "replanting" -> ManualMotion.scene("gear_sapling", (c, step, t) -> forestry(c, 3, t));
            case "assign_workers" ->
                ManualMotion.scene("gear_collars gear_stand gear_pray gear_crouch gear_pick", ManualGearMotion::workers);
            case "quarry", "hauling" ->
                ManualMotion.scene("gear_crouch gear_pick gear_carry", ManualGearMotion::quarry);
            case "ruby_slippers" ->
                ManualMotion.scene("gear_wear gear_clear gear_home gear_drop gear_stone", ManualGearMotion::ruby);
            case "iceslippers" -> ManualMotion.scene("gear_lava gear_ice", ManualGearMotion::frost);
            case "seepingshoes" -> ManualMotion.scene("gear_poison gear_growth", ManualGearMotion::growth);
            case "doll", "water_guard_doll" ->
                ManualMotion.scene("gear_doll gear_self gear_guard", ManualGearMotion::guard);
            case "ingredient_door_keyring", "ingredient_door_key", "rowanwooddoor" ->
                ManualMotion.scene("gear_both gear_copy gear_open", ManualGearMotion::rowan);
            default -> null;
        };
    }

    private static float during(float t, float start, float duration) {
        return clamp((t - start) / duration);
    }

    private static float swell(float t) {
        return (float) Math.sin(Math.PI * clamp(t));
    }

    private static void badge(ManualCanvas c, String id) {
        c.rect(162, 5, 25, 25, INK);
        c.box(163, 6, 23, 23, GOLD);
        c.item(id, 174, 17, 18);
    }

    private static void binding(ManualCanvas c, int step, float t,
                                List<ManualArticleCatalog.Pictogram> offerings) {
        // Seven squares across, with each glyph in its real grid cell and the heart at the origin.
        int cx = BINDING.heartX(), cy = BINDING.heartY();
        c.disk(cx, cy, 46, 0x193238);
        c.ring(cx, cy, 46, 0x577957);
        for (int i = -3; i <= 3; i++) {
            for (int j = -3; j <= 3; j++) {
                if (i * i + j * j <= 12) c.rect(cx + i * 11 - 5, cy + j * 11 - 5, 10, 10, 0x234944);
            }
        }
        float heartTime = .22F;
        float ringTime = step == 0 ? during(t, heartTime, 1 - heartTime) : 1;
        int progress = BINDING_RING.drawn(ringTime);
        for (int i = 0; i < BINDING_RING.marks().size(); i++) {
            BlockPos pos = BINDING_RING.marks().get(i);
            int x = cx + 11 * pos.getX(), y = cy + 11 * pos.getZ();
            if (i >= progress) c.box(x - 2, y - 2, 5, 5, 0x678982);
            else {
                c.box(x - 3, y - 3, 7, 7, 0xFFF7DB);
                c.line(x + 1, y - 2, x - 1, y + 2, 0xFFF7DB);
            }
        }
        if (step != 0 || t >= heartTime) {
            c.disk(cx, cy, 4, GOLD);
            c.spark(cx, cy, 0xFFFCCA);
        }
        c.item("altar", 24, 31, 29);
        c.label(Component.literal("4000"), 24, 10, 43, GOLD);
        c.warlock(42, 79, true, step == 3 ? 0 : 1);
        if (step == 0) {
            if (t < heartTime) c.travel("chalkheart", 58, 58, cx + 5, cy - 5, t / heartTime);
            else BINDING_RING.drawChalk(c, 58, 58, cx, cy, 11, ringTime);
        }
        if (step == 1) BINDING.draw(c, offerings, t, true);
        else if (step == 2 || step == 3 && t < .58F) BINDING.draw(c, offerings, 1, false);
        if (step == 2) {
            c.item("ingredient_book_circle_magic", 165, 45, 29);
            c.arrow(148, 45, lerp(139, 105, during(t, 0, .52F)), 45, GOLD);
            if (t > .52F) c.particles(cx, cy, during(t, .52F, .48F), MANA);
        } else if (step == 3) {
            c.item("minecraft:clock", 166, 38, 23);
            c.label(Component.literal(Math.max(0, 6 - (int) (t * 10)) + " / 6"), 166, 56, 40, GOLD);
            c.particles(cx, cy + 10, t, GOLD);
            if (t < .58F) c.ring(cx, cy, lerp(38, 4, t / .58F), MANA);
            else c.travel(STATUE, cx, cy, 57, 60, during(t, .58F, .34F));
        }
    }

    /** A side view of the two penguin clans. Local x points toward the bill in either direction. */
    private record Penguin(ManualCanvas c, int x, int y, int side, boolean hob) {
        private static final int EDGE = 0x110F1A, CREAM = 0xFFF1CA, BRASS = 0xC5833F, HIDE = 0x714431;

        private void patch(int u, int v, int w, int h, int color) {
            c.rect(x + (side == 1 ? u : 1 - u - w), y + v, w, h, color);
        }

        private void stripe(int u, int v, int endU, int endV, int color) {
            c.line(x + side * u, y + v, x + side * endU, y + endV, color);
        }

        private int feathers() { return hob ? 0x2C2226 : 0x063632; }

        private void head(int lean) {
            // Hood and goggles on the caravan Hob, lamp and swept green crest on the miner.
            patch(-8, -13, 18, 13, EDGE);
            patch(-6, -16, 14, 15, EDGE);
            patch(-7, -13, 16, 13, feathers());
            patch(-1, -7, 10, 8, 0xD6BC8F);
            patch(1, -8, 8, 8, CREAM);
            patch(0, -10, 9, 4, feathers());
            if (hob) {
                patch(-8, -14, 8, 12, 0x54352F);
                patch(-5, -17, 10, 5, HIDE);
                patch(-6, -15, 15, 3, 0x956446);
                patch(-5, -16, 9, 1, 0xC9916D);
                stripe(-7, -7, -1, -13, 0xBB8350);
                patch(-1, -15, 6, 5, BRASS);
                patch(0, -14, 4, 3, 0x315784);
                patch(1, -14, 2, 2, MANA);
                patch(7, -15, 3, 4, BRASS);
                patch(8, -14, 2, 2, MANA);
            } else {
                patch(-6, -17, 13, 5, 0x6A4432);
                patch(-4, -18, 8, 3, 0x98643E);
                patch(-8, -14, 18, 3, 0x916341);
                patch(-6, -14, 14, 1, GOLD);
                patch(4, -19, 7, 7, EARTH);
                patch(5, -18, 5, 5, BRASS);
                patch(6, -17, 4, 3, 0x219ACC);
                patch(7, -17, 2, 2, 0xDEFFFF);
                for (int i = 0; i < 3; i++) {
                    stripe(-11 + i, -14 + i * 3, 4, -10, 0x516F33);
                    stripe(-10 + i, -13 + i * 3, 3, -9, 0x8EA944);
                }
            }
            if (lean < 2) {
                patch(3, -10, 5, 4, 0xFFFFDB);
                patch(5, -10, 3, 4, EDGE);
                patch(6, -10, 1, 1, 0xFFFFFF);
            } else {
                stripe(3, -9, 5, -8, EDGE);
                patch(5, -8, 3, 1, EDGE);
            }
            // The long, pointed bill pitches down as the head bows.
            for (int i = 0; i < 4; i++) {
                int v = -7 + (i * (lean + 1)) / 3;
                patch(8 + 2 * i, v - 1, 2, 7 - i, EDGE);
                patch(8 + 2 * i, v, 2, 5 - i, 0xE98316);
                patch(8 + 2 * i, v, 2, i < 2 ? 2 : 1, GOLD);
            }
        }

        private void pack() {
            if (hob) {
                patch(-15, -1, 10, 13, EDGE);
                patch(-14, 0, 8, 10, HIDE);
                patch(-14, 2, 7, 2, BRASS);
                patch(-12, 3, 2, 3, GOLD);
                c.disk(x - side * 11, y - 3, 5, EDGE);
                c.disk(x - side * 11, y - 3, 4, 0xD4AC71);
                c.ring(x - side * 11, y - 3, 2, HIDE);
                patch(-11, -3, 2, 1, HIDE);
                patch(-15, 7, 6, 6, BRASS);
                patch(-14, 8, 4, 4, 0xEB7023);
                patch(-13, 8, 2, 3, GOLD);
            } else {
                patch(-12, 6, 8, 8, EDGE);
                patch(-11, 7, 6, 6, HIDE);
                patch(-11, 9, 6, 1, BRASS);
                patch(-9, 6, 2, 3, 0x2798DF);
                patch(-10, 5, 2, 2, MANA);
                patch(-8, 9, 2, 2, GOLD);
            }
        }

        private void foot(int u, int v) {
            patch(u, v - 3, 8, 3, 0xAF531E);
            patch(u + 1, v - 3, 5, 2, 0xF49423);
            patch(u + 4, v - 3, 2, 1, GOLD);
            patch(u + 3, v - 1, 1, 1, EDGE);
            patch(u + 6, v - 1, 1, 1, EDGE);
        }

        private void draw(boolean collar, float bow, float walk, float reach) {
            int lean = Math.round(3 * bow);
            int stride = Math.round(2 * (float) Math.sin(walk * 8 * Math.PI));
            int base = 20 - lean;
            patch(-10, base - 1, 22, 2, 0x55101820);
            foot(-7 - stride - lean, base + Math.min(0, stride));
            foot(3 + stride - lean, base - Math.max(0, stride));
            patch(-9, -2, 19, base - 5, EDGE);
            patch(-10, 3, 21, base - 9, EDGE);
            patch(-7, 0, 15, base - 2, EDGE);
            patch(-9, 1, 18, base - 6, feathers());
            patch(-3, -1, 12, base - 3, hob ? 0xCCA97E : 0xB6AF62);
            patch(-1, 0, 11, base - 6, CREAM);
            patch(0, base - 6, 7, 1, 0xEDD599);
            for (int i = 0; i < 4; i++) stripe(-7, 8 + i, -14 + i, base - 4, feathers());
            for (int i = 0; i < 3; i++) stripe(-8, 10 + i, 8, i, i == 0 ? BRASS : HIDE);
            pack();
            new Penguin(c, x + side * lean, y, side, hob).head(lean);
            if (hob) {
                patch(-9, -1, 17, 4, 0x485629);
                patch(-7, -1, 12, 1, 0x9BAA5E);
                patch(5, 0, 2, 2, GOLD);
            }
            if (collar) {
                patch(-8, 0, 18, 4, 0x374559);
                patch(-7, 0, 16, 1, 0xB9D4DB);
                for (int i = -5; i < 9; i += 5) patch(i, 2, 1, 1, 0xF0FDFF);
                patch(4, 1, 5, 5, BRASS);
                patch(5, 1, 3, 4, GOLD);
                patch(6, 2, 1, 2, EDGE);
            }
            // A folded flipper stretches across the breast to the tool, ore, or opposite flipper.
            int tipX = lerp(-2 - stride, 11, reach), tipY = lerp(base - 5, 9 - lean, reach);
            for (int inset = 0; inset <= 1; inset++) {
                for (int i = 0; i <= 9; i++) {
                    int u = lerp(-6, tipX, i / 9F), v = lerp(5, tipY, i / 9F);
                    int r = (i < 6 ? 3 : 2) - inset;
                    patch(u - r, v - r, 2 * r + 1, 2 * r + 1, inset == 0 ? EDGE : feathers());
                }
            }
            stripe(-6, 3, tipX, tipY - 1, hob ? 0x856456 : 0x4D8881);
            if (reach > .85F) patch(9, tipY - 2, 3, 1, 0x94ACA6);
        }
    }

    private static void workers(ManualCanvas c, int step, float t) {
        c.item(STATUE, 101, 49, 49);
        boolean first = step > 1 || step == 1 && t > .67F;
        boolean second = step > 3 || step == 3 && t > .67F;
        float bow = step < 2 ? 0 : step == 2 ? during(t, 0, .32F) : 1;
        new Penguin(c, 48, 53 + Math.round(3 * bow), 1, true).draw(first, bow, 0, bow);
        new Penguin(c, 165, 53, -1, false).draw(second, 0, 0, step == 4 ? during(t, 0, .52F) : 0);
        if (step == 0 || step == 2) c.warlock(76, 73, true, step == 0 ? 1 : during(t, .36F, .24F));
        if (step == 0) {
            float p = t * 2 % 1;
            c.travel(COLLAR, 91, 53, 101, 40, during(p, 0, .68F));
            if (p > .62F) c.particles(101, 45, during(p, .62F, .38F), GOLD);
        } else if (step == 1) {
            c.warlock(15, 73, true, 1);
            if (!first) c.travel(COLLAR, 30, 53, 54, 55, t / .67F);
            else c.particles(54, 55, during(t, .67F, .33F), GOLD);
        } else {
            for (int i = 0; i < 4; i++) {
                float u = (t + i / 4F) % 1;
                c.spark(lerp(56, 102, u), lerp(33, 31, u) - Math.round(12 * swell(u)), MANA);
            }
            if (step == 2) {
                if (t > .56F) c.label(Component.literal("6/300"), 101, 9, 52, MANA);
            } else {
                c.warlock(131, 73, true, 1, step == 3);
                if (step == 3) {
                    c.arrow(131, 11, 131, 25 + Math.round(5 * swell(t)), GOLD);
                    if (!second) c.travel(COLLAR, 148, 57, 159, 55, t / .67F);
                    else c.particles(159, 55, during(t, .67F, .33F), GOLD);
                } else {
                    c.travel("minecraft:iron_pickaxe", 146, 53, 154, 59, during(t, 0, .63F));
                }
            }
        }
    }

    private static void treePlot(ManualCanvas c, float t) {
        // Overhead view. Column 0 is the row kept clear in front of the statue.
        c.rect(64, 4, 97, 88, 0x152E31);
        c.item(STATUE, 47, 47, 39);
        c.item("minecraft:chest", 22, 53, 24);
        for (int col = 0; col <= 7; col++) {
            for (int row = 0; row < 7; row++) {
                int x = 73 + col * 11, y = 14 + row * 11;
                c.rect(x - 5, y - 5, 10, 10, col == 0 ? 0x72604A : (row + col) % 2 == 0 ? 0x466C43 : 0x396448);
                if (col % 3 == 1 && row % 3 == 0) {
                    float grow = during(t, .2F + (col - 1) * .08F + row * .02F, .2F);
                    c.item("minecraft:oak_sapling", x, y, lerp(0, 12, grow));
                }
            }
        }
        c.box(78, 8, 79, 79, GOLD);
        c.arrow(54, 47, 66 + Math.round(8 * swell(t)), 47, GOLD);
        c.label(Component.literal("7 × 7"), 41, 76, 42, GOLD);
    }

    private static void forestry(ManualCanvas c, int step, float t) {
        if (step == 0) {
            treePlot(c, t);
            return;
        }
        c.item(STATUE, 48, 52, 45);
        c.item("minecraft:chest", 75, 63, 24);
        new Penguin(c, 18, 56, 1, false).draw(true, 1, 0, 1);
        float prayer = t * 2 % 1;
        c.spark(lerp(24, 48, prayer), 34 - Math.round(9 * swell(prayer)), MANA);

        if (step < 3) {
            c.warlock(99, 73, true, 1, step == 1);
            if (step == 1 || t < .77F) {
                for (int i = 0; i < 3; i++) c.item("minecraft:oak_log", 168, 66 - i * 13, 17);
                c.rect(149, 19, 38, 15, 0x294F39);
                c.rect(153, 10, 30, 19, 0x42773D);
                c.rect(159, 6, 18, 9, 0x639748);
                c.rect(152, 19, 13, 5, 0x7EAE58);
                c.rect(171, 14, 8, 4, 0xA8C965);
            }
        }
        if (step == 1) {
            new Penguin(c, 137, 53, -1, true).draw(t >= .66F, 0, 0, 0);
            c.arrow(99, 10, 99, 24 + Math.round(5 * swell(t)), GOLD);
            if (t < .66F) c.travel(COLLAR, 116, 57, 132, 55, t / .66F);
            else c.particles(132, 55, during(t, .66F, .34F), GOLD);
        } else if (step == 2) {
            float reach = during(t, .12F, .3F);
            new Penguin(c, 137, 53, 1, true).draw(true, 0, 0, reach);
            float swing = swell(during(t, .5F, .48F));
            c.travel("minecraft:iron_axe", 115, 52, 151 + Math.round(9 * swing),
                53 + Math.round(10 * swing), during(t, 0, .42F));
            if (t >= .77F) {
                c.particles(167, 60, during(t, .77F, .23F), GOLD);
                c.item("minecraft:oak_log", 168, 66, 16);
            }
        } else {
            float collect = during(t, 0, .36F);
            float plant = during(t, .53F, .4F);
            new Penguin(c, 137, 53, 1, true).draw(true, plant * .55F, 0, 1);
            if (collect < 1) c.travel("minecraft:oak_log", 168, 66, 75, 60, collect);
            if (t < .53F) c.travel("minecraft:oak_sapling", 75, 53, 150, 59, during(t, .34F, .19F));
            else c.travel("minecraft:oak_sapling", 150, 59, 168, 66, plant);
            if (plant > 0) c.particles(168, 66, plant, 0x9CEA7C);
        }
    }

    private static void pickaxe(ManualCanvas c, float swing) {
        double a = -1.12 + .96 * swell(swing);
        int hx = 158 + (int) Math.round(16 * Math.cos(a));
        int hy = 76 + (int) Math.round(16 * Math.sin(a));
        for (int i = 0; i < 3; i++) c.line(158, 75 + i, hx, hy + i - 1, i == 0 ? 0xE7AD60 : 0x965533);
        for (int i = -8; i <= 8; i++) {
            double r = i * i / 15.0;
            int px = hx - (int) Math.round(i * Math.sin(a) + r * Math.cos(a));
            int py = hy + (int) Math.round(i * Math.cos(a) - r * Math.sin(a));
            c.rect(px - 1, py - 1, 3, 3, 0x7290A5);
            c.rect(px, py, 2, 1, 0xF0FFFF);
        }
        c.rect(hx - 1, hy - 1, 3, 3, GOLD);
        if (swing > .38F && swing < .6F) c.spark(177, 67, GOLD);
    }

    private static void quarry(ManualCanvas c, int step, float t) {
        if (step == 0 || step == 1 && t < .4F) {
            workers(c, step + 3, step == 0 ? t : t / .4F);
            return;
        }
        // Side cut through the pit. Leave the visible stair intact throughout the ore delivery.
        c.rect(0, 45, 192, 51, 0x1F232E);
        for (int n = 0; n < 6; n++) {
            int x = n * 19 + 50, y = n * 7 + 45;
            c.rect(0, y, x, 7, 0x514653);
            c.rect(0, y, x, 2, n == 0 ? 0x8B9B52 : 0x7D7172);
        }
        c.rect(0, 87, 192, 9, 0x554856);
        c.rect(0, 87, 192, 2, 0x928078);
        c.item("minecraft:chest", 33, 35, 23);
        c.item(STATUE, 11, 30, 23);
        c.item("minecraft:iron_ore", 178, 77, 21);
        new Penguin(c, 147, 67, 1, false).draw(true, 0, 0, 1);
        pickaxe(c, step == 1 ? during(t, .4F, .53F) : 0);
        float walk = step == 1 ? 0 : during(t, .02F, .70F);
        int x = lerp(110, 54, walk);
        int feet = 45 + Math.max(0, (x - 31) / 19) * 7;
        float reach = step == 1 ? during(t, .66F, .24F) : 1 - during(t, .84F, .16F);
        new Penguin(c, x, feet - 20, -1, false).draw(true, 0, walk, reach);
        if (step == 1 && t > .66F) c.travel(ORE, 174, 69, x - 11, feet - 11, during(t, .66F, .32F));
        if (step == 2 && t < .9F) c.travel(ORE, x - 11, feet - 11, 33, 30, during(t, .72F, .18F));
        if (step == 2 && t >= .9F) c.particles(33, 34, during(t, .90F, .1F), GOLD);
    }

    private static void boots(ManualCanvas c, int x, int feet, int color) {
        for (int left : new int[]{x - 5, x + 1}) {
            c.rect(left, feet - 3, 5, 3, color);
            c.rect(left + 3, feet - 2, 3, 2, color);
            c.rect(left + 1, feet - 3, 2, 1, GOLD);
        }
    }

    private static void home(ManualCanvas c) {
        c.rect(114, 42, 68, 31, 0x482834);
        c.rect(118, 46, 60, 26, 0xA85D39);
        for (int i = 0; i < 5; i++) c.rect(118, 47 + i * 5, 60, 2, 0x8D462F);
        c.rect(157, 50, 16, 15, 0x572B2A);
        c.rect(158, 51, 14, 13, GOLD);
        c.rect(164, 51, 2, 13, 0xAC5936);
        c.rect(158, 56, 14, 2, 0xAC5936);
        for (int i = 0; i < 9; i++) {
            c.rect(108 + i * 4, 40 - 2 * i, 80 - 8 * i, 3, (i & 1) == 0 ? 0x783040 : 0xAB3E48);
        }
        c.item("minecraft:red_bed", 161, 63, 28);
    }

    private static void ruby(ManualCanvas c, int step, float t) {
        boolean marked = step >= 3;
        boolean chanting = step == 2 || step == 4;
        if (marked) {
            // The stone leads to the saved position. It never teleports the player to its drop site.
            c.item("minecraft:oak_sapling", 172, 57, 33);
            c.item("minecraft:poppy", 119, 66);
            for (int i = 0; i < 3; i++) {
                c.rect(128 + i * 4, 70 - i, 34 - i * 8, 1, GOLD);
            }
            c.particles(145, 69, t, GOLD);
        } else home(c);
        if (step == 0) {
            c.warlock(43, 73, true, 0);
            if (t < .7F) c.travel("ruby_slippers", 81, 42, 43, 71, t / .7F);
            else {
                boots(c, 43, 73, RUBY);
                c.particles(44, 72, during(t, .7F, .3F), RUBY);
            }
            return;
        }
        int arrival = marked ? 145 : 131;
        int x = chanting && t >= .68F ? arrival : 43;
        c.warlock(x, 73, true, step == 3 ? 1 : 0);
        boots(c, x, 73, RUBY);
        if (step == 1 && t < .75F) c.travel(STONE, 76, 66, 43, 51, during(t, .17F, .56F));
        if (step == 3) c.travel(STONE, 57, 53, 76, 66, during(t, .12F, .65F));
        if (!chanting) return;
        if (marked && t < .68F) c.item(STONE, 76, 66);
        c.rect(9, 5, 174, 17, 0xFFF0C8);
        c.box(9, 5, 174, 17, 0xB46B39);
        c.label(ManualMotion.text("gear_chant"), 96, 9, 168, INK);
        float cast = during(t, .33F, .62F);
        if (cast > 0) {
            c.particles(x, 68, cast, RUBY);
            c.ring(x, 55, lerp(3, 19, swell(cast)), GOLD);
            c.spark(lerp(43, arrival, cast), 58 - Math.round(23 * swell(cast)), MANA);
        }
    }

    private static void frost(ManualCanvas c, int step, float t) {
        int x = lerp(13, 175, t);
        boolean lava = step == 0;
        for (int i = 0; i < 16; i++) {
            int left = 12 * i;
            boolean frozen = left <= x + 6;
            int liquid = lava ? 0xE05524 : 0x196589;
            int rim = lava ? GOLD : MANA;
            int solid = lava ? 0x382645 : 0x96DDED;
            c.rect(left, 73, 12, 23, frozen ? solid : liquid);
            if (frozen) {
                int glint = lava ? 0x74528D : 0xF2FFFF;
                c.rect(left, 73, 12, 2, glint);
                c.line(left + 3, 82, left + 8, 77, glint);
                c.rect(left + 11, 75, 1, 10, lava ? INK : 0x438BA7);
            } else {
                int wave = (int) ((t * 3 + i * .51F) % 1 * 6);
                c.rect(left + wave, 74, 6, 2, rim);
                c.rect(left + 4, 79 + wave, 3, 1, rim);
            }
            // The footprint itself stays solid. Temporary frost is confined to the outer row.
            if (!lava) {
                c.rect(left, 86, 12, 10, Math.abs(left - x) < 34 ? 0xB7F5F6 : liquid);
                c.rect(left + 3, 90, 5, 1, MANA);
            }
        }
        c.warlock(x, 73, true, swell(t * 7 % 1));
        boots(c, x, 73, MANA);
        c.particles(x, 76, t * 4 % 1, MANA);
        badge(c, "iceslippers");
    }

    private static void growth(ManualCanvas c, int step, float t) {
        c.warlock(95, 73, true, 0);
        boots(c, 95, 73, 0xA9D858);
        badge(c, "seepingshoes");
        for (int i = 0; i < 6; i++) {
            float progress = during(t, 0, .85F);
            if (step == 0) {
                double a = (t * 2 + i / 6.0) * 2 * Math.PI;
                c.disk(95 + (int) (Math.sin(a) * 13), lerp(38 + 4 * i, 71, progress), 2, 0xB0D74C);
            }
            int x = i < 3 ? 22 + i * 21 : 128 + (i - 3) * 21;
            int h = step == 0 ? 7 : lerp(7, 26 + (i % 2) * 6, progress);
            c.rect(x - 1, 73 - h, 3, h, 0x90BC47);
            for (int n = 4; n < h - 2; n += 5) {
                int side = (n % 2 == 0) ? 1 : -1;
                c.line(x, 73 - n, x + 6 * side, 69 - n, 0xB1DA64);
                c.rect(x + 4 * side - 2, 69 - n, 5, 2, 0x79B241);
            }
            if (h > 22) c.item(i % 2 == 0 ? "minecraft:poppy" : "minecraft:dandelion", x, 70 - h, 13);
            if (step == 1) c.spark(lerp(95, x, progress), 71 - Math.round(10 * swell(progress)), GOLD);
        }
    }

    private static void guard(ManualCanvas c, int step, float t) {
        if (step == 0) {
            c.rect(0, 30, 192, 66, 0x1A5173);
            c.rect(0, 30, 192, 2, MANA);
            c.rect(0, 72, 192, 24, 0x17405C);
            c.warlock(65, lerp(65, 89, t), true, 1);
            for (int i = 0; i < 5; i++) {
                int x = 76 + (i % 2) * 5;
                c.ring(x, lerp(55, 32, (t + i / 5F) % 1F), 1 + i % 2, MANA);
                if (i < 5 - (int) (5 * t)) c.ring(38 + 10 * i, 17, 3, MANA);
            }
            badge(c, GUARD);
        } else if (step == 1) {
            c.warlock(78, 73, true, during(t, 0, .35F));
            c.item(GUARD, 99, lerp(58, 42, during(t, 0, .44F)), 21);
            if (t > .44F) {
                c.particles(90, 55, during(t, .44F, .56F), MANA);
                c.ring(89, 50, lerp(8, 25, during(t, .44F, .55F)), GOLD);
            }
        } else {
            c.rect(0, 32, 192, 64, 0x1A5173);
            c.rect(0, 64, 192, 32, 0x17405C);
            for (int i = 0; i < 20; i++) {
                c.rect(i * 10, 31 + Math.round(swell(t * 2 % 1) * (i % 3)), 10, 2, MANA);
            }
            int y = lerp(92, 49, during(t, .41F, .57F));
            c.warlock(95, y, true, 1);
            if (t > .22F) {
                c.ring(95, y - 20, 22, MANA);
                c.particles(91, y - 12, t, 0xBEF1FF);
            }
            for (int i = 0; i < 5; i++) {
                c.ring(32 + 9 * i, 21, 3, MANA);
                if (t > .22F + i * .045F) c.disk(32 + 9 * i, 21, 2, 0xBEF1FF);
            }
            badge(c, GUARD);
        }
    }

    private static void rowan(ManualCanvas c, int step, float t) {
        // The ring is the receiver. Only the key in the opposite hand is consumed.
        c.rect(120, 19, 50, 54, EARTH);
        c.rect(124, 23, 42, 50, INK);
        c.rect(118, 18, 54, 4, 0xBD7542);
        c.rect(118, 22, 54, 2, 0x81432D);
        int width = step == 2 ? lerp(42, 5, during(t, .04F, .47F)) : 42;
        c.rect(124, 24, width, 49, 0xA94D33);
        for (int i = 0; i < width; i += 6) c.rect(124 + i, 24, 1, 49, 0xDD8855);
        c.rect(124, 30, width, 3, 0x6A342E);
        c.rect(124, 61, width, 3, 0x6A342E);
        c.disk(124 + width - 4, 49, 2, GOLD);
        int x = step == 2 ? lerp(63, 146, during(t, .14F, .82F)) : 63;
        c.warlock(x, 73, true, 1);
        if (step < 2) {
            float merge = step == 0 ? 0 : during(t, .08F, .58F);
            if (merge < 1) c.travel(KEY, 40, 52, 83, 52, merge);
            c.item(RING, 83, 52, 18);
            if (merge == 0) c.spark(39, 43 - Math.round(swell(t) * 3), GOLD);
            if (merge == 1) c.particles(84, 56, during(t, .66F, .34F), GOLD);
        } else {
            badge(c, RING);
            c.spark(120 + width, 49, GOLD);
        }
    }
}
