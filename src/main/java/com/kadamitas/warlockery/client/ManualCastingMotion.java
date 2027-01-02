package com.kadamitas.warlockery.client;

import static com.kadamitas.warlockery.client.ManualCanvas.clamp;
import static com.kadamitas.warlockery.client.ManualCanvas.lerp;

import com.kadamitas.warlockery.client.ManualArticleCatalog.Pictogram;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.magic.BranchGestures;
import com.kadamitas.warlockery.magic.SymbolSpell;
import com.kadamitas.warlockery.ritual.ChalkCircleLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;

/** Draws lessons from the same ring offsets, offerings and camera strokes as the spells. */
final class ManualCastingMotion {
    private static final int INK = 0x17242E;
    private static final int GOLD = 0xFFD36E;
    private static final int MINT = 0x82EACC;
    private static final int IVORY = 0xFFF0D2;
    private static final int CX = 144, CY = 48;

    private static final ManualOfferings OFFERINGS = new ManualOfferings(40, 52, CX, CY, 68, 63);

    private ManualCastingMotion() {}

    static ManualMotion find(ManualProfile book, String section) {
        if (section.startsWith("rite_")) return ritual(section.substring(5));
        if (section.startsWith("sign_")) return branch(SymbolSpell.find(section.substring(5)).orElseThrow());
        return switch (section) {
            case "first_project" -> switch (book.titleKey()) {
                case "circles" -> ritual("cook_food");
                case "infusions" -> ritual("infuse_seer_stone");
                case "symbology" -> diviner(false);
                case "conjuration" -> guard(false);
                default -> null;
            };
            case "chalk" -> chalk(false);
            case "golden_chalk" -> chalk(true);
            case "onboarding_cast" -> ritual("cook_food");
            case "ritual_ui" -> ritual("cook_food", true);
            case "summoning" -> book.titleKey().equals("conjuration") ? ritual("bind_familiar") : null;
            case "earth_guard_doll" -> guard(false);
            case "paths", "death_guard_doll" -> guard(true);
            case "divinerwater", "divinerlava" -> diviner(section.equals("divinerlava"));
            case "mysticbranch", "mysticbranch_signs" -> branch(SymbolSpell.WARLOCKLIGHT);
            case "focus", "arcane_focus" -> ManualMotion.scene("cast.path cast.hide cast.appear", ManualCastingMotion::focus);
            default -> null;
        };
    }

    private enum Phase { GUARD, HEART, RING, GOLD, OFFER, CAT, BOOK, CHECK, STEAK, BOND, SEER }

    private record Rite(String title, int power, ChalkCircleLayout.Size size, List<ManualChalkRing> rings,
                        List<Pictogram> offerings) {
        int spacing() { return 82 / size.diameter(); }
    }

    private static ManualMotion chalk(boolean golden) {
        var rings = golden
            ? List.of(new ChalkCircleLayout.Ring("circleglyphgolden", ChalkCircleLayout.Size.SMALL))
            : ChalkCircleLayout.rings(ManualArticleCatalog.CHALK_EXAMPLE);
        var paths = rings.stream().map(ManualChalkRing::from).toList();
        var heart = new Rite("block.warlockery.circle", 0, rings.getFirst().size(), paths.subList(0, 1), List.of());
        var stages = new ArrayList<Rite>();
        for (int i = 0; i < rings.size(); i++) {
            String title = golden ? "block.warlockery.circleglyphgolden" : "item.warlockery." + paths.get(i).chalk();
            stages.add(new Rite(title, 0, rings.get(i).size(), paths.subList(0, i + 1), List.of()));
        }
        String steps = "cast.heart" + (golden ? " cast.gold" : " cast.ring".repeat(stages.size()));
        return ManualMotion.scene(steps, (c, step, t) -> {
            if (step == 0) circle(c, heart, Phase.HEART, t);
            else traceRing(c, stages.get(step - 1), step - 1, t);
        });
    }

    private static ManualMotion ritual(String id) {
        return ritual(id, false);
    }

    private static ManualMotion ritual(String id, boolean checklistOnly) {
        var data = ManualArticleCatalog.resource("/data/warlockery/ritual/" + id + ".json");
        var glyphs = new LinkedHashMap<String, Integer>();
        if (data.has("glyphs")) data.getAsJsonObject("glyphs").entrySet()
            .forEach(entry -> glyphs.put(entry.getKey(), entry.getValue().getAsInt()));
        // Circle binding and recoloring act on an existing ring of the player's own choosing.
        if (glyphs.isEmpty()) return null;
        var offerings = new ArrayList<Pictogram>();
        if (data.has("requirements")) offerings.addAll(ManualArticleCatalog.pictograms(
            data.getAsJsonObject("requirements").getAsJsonArray("ingredients")));
        String action = data.get("action").getAsString();
        if (action.equals("cook")) offerings.add(new Pictogram("minecraft:beef", 1));
        var rings = ChalkCircleLayout.rings(glyphs);
        var rite = new Rite(data.get("title").getAsString(), data.has("power") ? data.get("power").getAsInt() : 0,
            rings.getLast().size(), rings.stream().map(ManualChalkRing::from).toList(), offerings);

        if (checklistOnly) {
            var steps = List.of(Phase.OFFER, Phase.BOOK, Phase.CHECK);
            return ManualMotion.scene("cast.offer cast.book cast.check", (c, step, t) -> circle(c, rite, steps.get(step), t))
                .withMinimumTicks(0, offerings.size() * ManualOfferings.TICKS_PER_STACK);
        }

        var phases = new ArrayList<Phase>();
        if (action.equals("infuse_path")) phases.add(Phase.GUARD);
        phases.add(Phase.HEART);
        // Never connect the end of one ring to the start of another, even for the same chalk.
        int drawing = phases.size();
        for (var ring : rings) {
            phases.add(ring.glyph().equals("circleglyphgolden") ? Phase.GOLD : Phase.RING);
        }
        if (!offerings.isEmpty()) phases.add(Phase.OFFER);
        if (id.equals("bind_familiar")) phases.add(Phase.CAT);
        phases.add(Phase.BOOK);
        phases.add(Phase.CHECK);
        if (action.equals("cook")) phases.add(Phase.STEAK);
        if (id.equals("bind_familiar")) phases.add(Phase.BOND);
        if (id.equals("infuse_seer_stone")) phases.add(Phase.SEER);
        var keys = phases.stream().map(p -> "cast." + p.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(" "));
        return ManualMotion.scene(keys, (c, step, t) -> {
            var phase = phases.get(step);
            if (phase == Phase.RING || phase == Phase.GOLD) {
                traceRing(c, rite, step - drawing, t);
            } else {
                circle(c, rite, phase, t);
            }
        }).withMinimumTicks(phases.indexOf(Phase.OFFER), offerings.size() * ManualOfferings.TICKS_PER_STACK);
    }

    private static void title(ManualCanvas c, Rite rite) {
        plate(c, 5, 5, 89, 18);
        c.label(Component.translatable(rite.title), 49, 10, 83, IVORY);
    }

    private static void traceRing(ManualCanvas c, Rite rite, int index, float t) {
        var ring = rite.rings.get(index);
        int shown = ring.drawn(t);
        title(c, rite);
        c.warlock(24, 73, true, 1);
        board(c, rite, true, index, shown);
        c.label(Component.literal(shown + " / " + ring.marks().size()), 68, 63, 42, ring.color());
        ring.drawChalk(c, 40, 52, CX, CY, rite.spacing(), t);
    }

    private static void circle(ManualCanvas c, Rite rite, Phase phase, float t) {
        if (phase == Phase.GUARD) {
            bindDoll(c, "death_guard_doll", t);
            return;
        }
        title(c, rite);
        c.warlock(24, 73, true, phase == Phase.HEART ? clamp(t * 3) : 1);
        board(c, rite, phase != Phase.HEART || t >= .58F, phase == Phase.HEART ? 0 : rite.rings.size(), 0);
        switch (phase) {
            case HEART -> {
                c.travel("chalkheart", 40, 52, CX + 5, CY - 5, clamp(t * 1.7F));
                if (t > .6F) c.particles(CX, CY, (t - .6F) * 2.5F, GOLD);
            }
            case OFFER -> OFFERINGS.draw(c, rite.offerings, t, true);
            case CAT, BOND -> {
                if (phase == Phase.CAT) OFFERINGS.draw(c, rite.offerings, 1, false);
                cat(c, phase == Phase.BOND, t);
            }
            case BOOK -> {
                if (t < .65F) OFFERINGS.draw(c, rite.offerings, 1, false);
                c.travel("ingredient_book_circle_magic", 40, 52, CX + 5, CY - 5, clamp(t * 1.5F));
                if (t > .65F) c.ring(CX, CY, 4 + Math.round((t - .65F) * 50), GOLD);
            }
            case CHECK -> {
                plate(c, 5, 26, 89, 65);
                if (rite.power > 0) {
                    c.item("altar", 16, 38);
                    c.label(Component.literal(Integer.toString(rite.power)), 57, 33, 60, IVORY);
                } else {
                    c.item("ingredient_book_circle_magic", 49, 38);
                }
                button(c, 48, "screen.warlockery.manual.perform_ritual", t < .5F);
                button(c, 69, "screen.warlockery.ritual.begin", t >= .5F);
            }
            case STEAK, SEER -> {
                c.particles(CX, CY, t, GOLD);
                c.travel(phase == Phase.STEAK ? "minecraft:cooked_beef" : "ingredient_seer_stone",
                    CX, CY, 40, 52, clamp(1.8F * t - .35F));
                if (phase == Phase.SEER && t > .75F) c.particles(40, 52, (t - .75F) * 4, MINT);
            }
            default -> {}
        }
    }

    private static void board(ManualCanvas c, Rite rite, boolean heart, int completedRings, int drawn) {
        int s = rite.spacing(), radius = rite.size.radius();
        plate(c, 99, 3, 91, 91);
        for (int j = -radius; j <= radius; j++) {
            for (int i = -radius; i <= radius; i++) {
                c.rect(CX + i * s - s / 2, CY + j * s - s / 2, s - 1, s - 1, 0x313C46);
            }
        }
        if (heart) {
            c.disk(CX, CY, 3, GOLD);
            c.disk(CX, CY, 1, 0x974117);
        }
        for (int i = 0; i < rite.rings.size(); i++) {
            var ring = rite.rings.get(i);
            for (int j = 0; j < ring.marks().size(); j++) {
                var mark = ring.marks().get(j);
                int x = CX + mark.getX() * s, y = CY + mark.getZ() * s;
                boolean filled = i < completedRings || (i == completedRings && j < drawn);
                c.box(x - s / 2 + 1, y - s / 2 + 1, s - 3, s - 3, filled ? ring.color() : 0x586574);
                if (filled && s >= 7) c.line(x - 2, y + 1, x + 1, y - 2, ring.color());
            }
        }
    }

    private static void button(ManualCanvas c, int y, String key, boolean active) {
        c.rect(9, y, 81, 17, active ? 0x773042 : 0xEDD5A5);
        c.box(9, y, 81, 17, GOLD);
        c.label(Component.translatable(key), 49, y + 4, 76, active ? IVORY : INK);
    }

    private static void plate(ManualCanvas c, int x, int y, int w, int h) {
        c.rect(x, y, w, h, INK);
        c.box(x, y, w, h, 0xB7894B);
    }

    private static void cat(ManualCanvas c, boolean bound, float t) {
        int x = bound ? 62 : lerp(82, 62, clamp(t * 1.5F));
        int y = 72 - (!bound && t < .65F ? (int) Math.abs(Math.sin(t * 14) * 2) : 0);
        c.rect(x - 9, y - 10, 17, 7, 0xD77A39);
        c.rect(x - 8, y - 15, 8, 8, 0xF4A963);
        c.rect(x - 8, y - 17, 2, 3, 0xEC9358);
        c.rect(x - 2, y - 17, 2, 3, 0xEC9358);
        c.rect(x - 8, y - 12, 2, 2, INK);
        c.rect(x - 8, y - 7, 8, 2, 0xD73540);
        c.rect(x - 6, y - 4, 3, 5, IVORY);
        c.rect(x + 4, y - 4, 3, 5, IVORY);
        c.line(x + 7, y - 8, x + 12, y - 15 + (int) (Math.sin(t * Math.PI * 2) * 3), 0xF4A963);
        if (!bound && t < .52F) {
            c.line(39, 53, x - 7, y - 6, 0xDFA36A);
            c.item("minecraft:lead", 39, 53, 13);
        } else if (bound) {
            for (int h = 0; h < 3; h++) {
                int cx = x + 10 * h - 11, cy = y - 18 - (int) (20 * ((t + h * .33F) % 1));
                c.disk(cx - 2, cy, 2, 0xED5256);
                c.disk(cx + 2, cy, 2, 0xED5256);
                for (int row = 0; row < 4; row++) c.rect(cx - 3 + row, cy + row + 1, 7 - 2 * row, 1, 0xED5256);
            }
        }
    }

    /** Every vertex is one seven-degree camera stroke. Reversals and repeated letters matter. */
    private static ManualMotion branch(SymbolSpell spell) {
        String word = BranchGestures.patterns().entrySet().stream()
            .filter(entry -> entry.getValue().spell() == spell && entry.getValue().rank() == 1)
            .map(java.util.Map.Entry::getKey).findFirst().orElseThrow();
        int[] x = new int[word.length() + 1], y = new int[word.length() + 1];
        int minX = 0, minY = 0, maxX = 0, maxY = 0;
        for (int i = 0; i < word.length(); i++) {
            char letter = word.charAt(i);
            x[i + 1] = x[i] + (letter == 'R' ? 1 : letter == 'L' ? -1 : 0);
            y[i + 1] = y[i] + (letter == 'D' ? 1 : letter == 'U' ? -1 : 0);
            minX = Math.min(minX, x[i + 1]);
            maxX = Math.max(maxX, x[i + 1]);
            minY = Math.min(minY, y[i + 1]);
            maxY = Math.max(maxY, y[i + 1]);
        }
        int unit = Math.min(17, Math.min(110 / Math.max(1, maxX - minX), 44 / Math.max(1, maxY - minY)));
        for (int i = 0; i < x.length; i++) {
            x[i] = 120 + unit * (2 * x[i] - minX - maxX) / 2;
            y[i] = 44 + unit * (2 * y[i] - minY - maxY) / 2;
        }
        boolean light = spell == SymbolSpell.WARLOCKLIGHT;
        return ManualMotion.scene("cast.hold cast.draw " + (light ? "cast.light" : "cast.release"), (c, step, t) -> {
            float aim = step == 0 ? clamp(t * 2) : step == 2 ? 1 - clamp(t * 3 - 2) : 1;
            c.warlock(21, 73, true, aim);
            c.item("mysticbranch", 35, 61 - Math.round(aim * 14), 20);
            if (step == 2 && light) {
                globe(c, t);
            } else {
                float progress = step == 0 ? 0 : step == 1 ? clamp(1.12F * t) : 1;
                trace(c, word, x, y, progress);
                if (step == 2) c.particles(40, 46, t, MINT);
            }
            c.label(Component.translatable(spell.translationKey()), 120, 6, 125,
                step == 2 || (step == 1 && t >= .9F) ? 0x8DFF95 : IVORY);
        });
    }

    private static void trace(ManualCanvas c, String word, int[] x, int[] y, float progress) {
        int n = word.length();
        int index = Math.min(n - 1, (int) (progress * n));
        float part = progress * n - index;
        plate(c, 52, 3, 136, 71);
        for (int i = 0; i < n; i++) {
            c.line(x[i], y[i], x[i + 1], y[i + 1], 0x506775);
            c.disk(x[i + 1], y[i + 1], 1, 0x93A8AA);
        }
        for (int i = 0; i < index; i++) c.line(x[i], y[i], x[i + 1], y[i + 1], MINT);
        int tipX = lerp(x[index], x[index + 1], part), tipY = lerp(y[index], y[index + 1], part);
        c.line(x[index], y[index], tipX, tipY, GOLD);
        c.disk(x[0], y[0], 2, GOLD);
        c.ring(tipX, tipY, 4, progress == 1 ? MINT : GOLD);
        c.spark(tipX, tipY, IVORY);
        int gap = Math.min(20, 182 / n);
        for (int i = 0; i < n; i++) {
            int cx = 96 + (2 * i + 1 - n) * gap / 2;
            int color = i < index || progress == 1 ? MINT : i == index ? GOLD : 0xB8B6AD;
            c.rect(cx - gap / 2, 77, gap - 1, 16, i == index && progress < 1 ? 0x773042 : INK);
            c.box(cx - gap / 2, 77, gap - 1, 16, color);
            c.label(Component.literal(word.substring(i, i + 1)), cx, 81, gap - 3, color);
        }
    }

    private static void globe(ManualCanvas c, float t) {
        for (int x = 143; x <= 179; x += 18) {
            for (int y = 28; y <= 64; y += 18) {
                c.item("minecraft:stone_bricks", x, y, 22);
            }
        }
        int head = lerp(40, 131, clamp(t * 1.8F));
        c.spark(head, 45, GOLD);
        if (t > .55F) {
            c.disk(131, 45, 11, 0x78FFD656);
            c.disk(131, 45, 6, GOLD);
            c.disk(131, 45, 4, IVORY);
            c.particles(131, 45, (t - .55F) * 2.2F, GOLD);
        }
    }

    private static void focus(ManualCanvas c, int step, float t) {
        int x = 89;
        plate(c, 57, 4, 75, 17);
        c.label(Component.translatable("magic_path.warlockery.light"), 94, 8, 68, GOLD);
        boolean hidden = (step == 1 && t >= .78F) || (step == 2 && t < .22F);
        if (!hidden) c.warlock(x, 73, true, 1);
        else c.ring(x, 53, 18, 0x72FFEBA1);
        if (step != 2 || t < .22F) c.arrow(119, 43, 151, 26, MINT);
        c.item("arcane_focus", 106, step == 2 ? lerp(49, 57, t) : 49, 20);
        if (step > 0) {
            c.particles(x, 71, t, GOLD);
            c.particles(x - 8, 55, t, IVORY);
        }
        if (step == 1) {
            c.box(61, 81, 70, 6, GOLD);
            c.rect(62, 82, Math.round(clamp(t / .78F) * 68), 4, MINT);
        }
    }

    private static ManualMotion diviner(boolean lava) {
        return ManualMotion.scene("cast.divine cast.depth cast.read", (c, step, t) -> {
            int liquid = lava ? 0xFB7438 : 0x3189D5;
            // Depth zero is the clicked block. The source is in the fourth row.
            for (int row = 0; row < 4; row++) {
                for (int col = 0; col < 16; col++) {
                    int x = col * 12, y = 48 + row * 12;
                    int rock = row == 0 ? 0x704936 : 0x575969;
                    boolean pool = row == 3 && col >= 7 && col <= 12;
                    c.rect(x, y, 12, 12, pool ? liquid : rock);
                    if (row == 0) c.rect(x, y, 12, 3, 0x779044);
                    if (!pool) c.box(x, y, 12, 12, 0x380E1325);
                    c.rect(x + (row + col * 3) % 7, y + (col + row * 5) % 8 + 3, 4, 2, 0x35FFFFFF);
                }
            }
            c.warlock(58, 48, true, 1);
            c.item(lava ? "divinerlava" : "divinerwater", 74, 30, 18);
            c.arrow(85, 33, 102, 46, MINT);
            int depth = step == 0 ? 0 : step == 1 ? Math.min(3, (int) (t * 4)) : 3;
            for (int i = 0; i <= depth; i++) {
                c.box(96, 48 + 12 * i, 12, 12, i == depth ? GOLD : MINT);
                c.label(Component.literal(Integer.toString(i)), 102, 50 + i * 12, 10, IVORY);
            }
            if (step == 2) {
                plate(c, 21, 62, 150, 16);
                c.label(Component.translatable("message.warlockery.diviner.found",
                    Component.translatable(lava ? "block.minecraft.lava" : "block.minecraft.water"), 3), 96, 66, 144, IVORY);
                c.particles(102, 48, t, MINT);
            }
        });
    }

    private static ManualMotion guard(boolean death) {
        String doll = death ? "death_guard_doll" : "earth_guard_doll";
        return ManualMotion.scene((death ? "cast.guard" : "cast.stone") + " cast.bind cast.keep", (c, step, t) -> {
            if (step == 0) {
                if (death) {
                    // A personal infusion puts every participant in danger.
                    c.warlock(52, 73, true, 1);
                    int y = lerp(5, 29, clamp(2 * t));
                    c.line(50, 0, 58, y / 2, 0xC882FF);
                    c.line(58, y / 2, 52, y, 0xC882FF);
                    c.spark(52, y, IVORY);
                    if (t > .5F) c.particles(52, 29, (t - .5F) * 2, GOLD);
                    c.ring(52, 53, lerp(21, 25, t), MINT);
                } else {
                    c.rect(0, 46, 54, 50, 0x353144);
                    c.rect(0, 46, 54, 4, 0x8EA264);
                    for (int i = 0; i < 4; i++) c.rect(0, 52 + i * 12, 51 - i * 2, 8, 0x544B56);
                    float drop = clamp((t - .28F) * 2.1F);
                    int x = lerp(40, 82, clamp(t * 1.6F));
                    int feet = lerp(46, 73, drop * drop);
                    c.warlock(x, feet, true, clamp(t * 3));
                    if (drop > .5F) {
                        c.ring(x, feet - 19, 22, MINT);
                        c.particles(x, feet - 3, (drop - .5F) * 2, GOLD);
                    }
                }
                plate(c, 119, 18, 56, 56);
                c.item(doll, 147, 46, 33);
                c.spark(163, 31, GOLD);
            } else if (step == 1) {
                bindDoll(c, doll, t);
            } else {
                c.warlock(50, 73, true, 0);
                plate(c, 90, 20, 87, 56);
                c.label(Component.translatable("item.warlockery." + doll), 133, 26, 81, IVORY);
                for (int i = 0; i < 3; i++) c.box(98 + i * 24, 43, 23, 23, GOLD);
                c.travel(doll, 65, 59, 109, 54, clamp(t * 2));
                if (t > .5F) c.particles(109, 56, (t - .5F) * 2, MINT);
            }
        });
    }

    private static void bindDoll(ManualCanvas c, String doll, float t) {
        c.warlock(81, 73, true, clamp(t * 3));
        c.item(doll, 98, lerp(62, 50, clamp(t * 3)), 21);
        c.arrow(107, 39, 128, 17, MINT);
        if (t > .33F) {
            c.ring(98, 50, 11 + Math.round(8 * t), GOLD);
            c.particles(98, 50, (t - .33F) * 1.5F, IVORY);
        }
    }
}
