package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.client.ManualArticleCatalog.Pictogram;
import com.kadamitas.warlockery.crafting.MachineProfile;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.item.manual.ManualProfile;
import com.kadamitas.warlockery.menu.MachineUiLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

import static com.kadamitas.warlockery.client.ManualCanvas.clamp;
import static com.kadamitas.warlockery.client.ManualCanvas.lerp;

/** Workshop illustrations use the same recipes, representative tag members and slot positions as the reader and menus. */
final class ManualBrewingMotion {
    private static final String MACHINE = "machine_recipe_";
    private static final String BREW = "brew_entry_";
    private static final int INK = 0x241E2C, GOLD = 0xE6AB55, LIGHT = 0xFFE6A0, MINT = 0x80F7DB;
    private static final Pictogram JAR = new Pictogram("warlockery:ingredient_clay_jar", 1);

    private ManualBrewingMotion() {}

    static ManualMotion find(ManualProfile book, String section) {
        if (section.startsWith(MACHINE)) return recipe(book, section.substring(MACHINE.length()));
        if (section.startsWith(BREW)) return recipe(book, "kettle_brew_" + section.substring(BREW.length()));
        return switch (section) {
            case "onboarding_altar" -> altar();
            case "onboarding_oven" -> recipe(book, "oven_fume_breath_of_the_goddess");
            case "onboarding_distillery" -> recipe(book, "distill_magic");
            case "power" -> switch (book.titleKey()) {
                case "circles", "distilling" -> altar();
                default -> null;
            };
            case "first_project" -> switch (book.titleKey()) {
                case "codex" -> ManualMotion.scene("brew_space brew_paste brew_light brew_boil brew_fuel brew_pop brew_burn",
                    ManualBrewingMotion::combustion);
                case "distilling" -> altar();
                case "fumes" -> recipe(book, "oven_fume_breath_of_the_goddess");
                default -> null;
            };
            default -> switch (book.titleKey()) {
                case "codex" -> switch (section) {
                    case "machines" ->
                        ManualMotion.scene("brew_space brew_paste brew_light brew_boil", ManualBrewingMotion::combustion);
                    case "kettle" -> recipe(book, "kettle_brew_fire_resistance");
                    case "custom_brews" -> ManualMotion.scene("brew_boil brew_pot_slots brew_pop brew_burn",
                        ManualBrewingMotion::fuelInSlots);
                    case "capacity", "power_duration", "bottling", "diagnostics" -> bottle(false);
                    case "delivery" -> bottle(true);
                    default -> null;
                };
                case "distilling" -> switch (section) {
                    case "inputs", "outputs" -> recipe(book, "distill_vitriol");
                    case "spinningwheel" -> recipe(book, "spin_golden_thread");
                    case "silvervat" -> recipe(book, "silver_vat_silver_dust");
                    default -> null;
                };
                case "fumes" -> switch (section) {
                    case "oven", "saplings", "jars" -> recipe(book, "oven_fume_breath_of_the_goddess");
                    default -> null;
                };
                case "conjuration" -> section.equals("brazier") ? recipe(book, "brazier_summon_spectre") : null;
                default -> null;
            };
        };
    }

    private enum Phase { POWER, HEAT, FILL, JAR, FUEL, IGNITE, WAIT, TAKE }

    private record Cue(Phase phase, Component caption) {
        Cue(Phase phase, String key) {
            this(phase, Component.translatable(key));
        }
    }

    private static ManualMotion recipe(ManualProfile book, String id) {
        var data = ManualArticleCatalog.machineData(id);
        String kind = data.get("machine").getAsString();
        MachineProfile profile = MachineProfiles.forRecipeType(kind).orElseThrow();
        List<Pictogram> inputs = ManualArticleCatalog.article(book, MACHINE + id).pictograms();
        var outputs = new ArrayList<Pictogram>();
        for (var element : data.getAsJsonArray("outputs")) {
            var item = element.getAsJsonObject();
            outputs.add(new Pictogram(item.get("item").getAsString(), item.has("count") ? item.get("count").getAsInt() : 1));
        }
        var batch = new Batch(profile, MachineUiLayout.forKind(kind), inputs, List.copyOf(outputs));
        var cues = new ArrayList<Cue>();
        if (data.has("altar_power") && data.get("altar_power").getAsInt() > 0) {
            cues.add(new Cue(Phase.POWER, "manual.warlockery.motion.brew_power"));
        }
        if (kind.equals("cauldron") || kind.equals("kettle")) {
            cues.add(new Cue(Phase.HEAT, kind.equals("kettle") ? "manual.warlockery.motion.brew_kettle" : "manual.warlockery.motion.brew_boil"));
        }
        cues.add(new Cue(Phase.FILL, switch (kind) {
            case "kettle" -> "manual.warlockery.motion.brew_kettle_slots";
            case "cauldron" -> "manual.warlockery.motion.brew_pot_slots";
            case "distillery" -> "manual.warlockery.motion.brew_distill";
            case "spinningwheel" -> "manual.warlockery.motion.brew_wheel";
            case "silvervat" -> "manual.warlockery.motion.brew_vat";
            default -> "manual.warlockery.lesson." + kind;
        }));
        if (batch.fume()) cues.add(new Cue(Phase.JAR, "manual.warlockery.motion.brew_jar"));
        if (profile.hasFuelSlot()) cues.add(new Cue(Phase.FUEL, "manual.warlockery.machine_recipe.requires_fuel"));
        if (kind.equals("brazier")) cues.add(new Cue(Phase.IGNITE, "manual.warlockery.machine_recipe.ignite"));
        cues.add(new Cue(Phase.WAIT, Component.translatable("manual.warlockery.machine_recipe.processing_time",
            ManualArticleCatalog.decimal(data.get("processing_time").getAsInt() / 20F))));
        // Removing the ash would extinguish the Brazier.
        if (!kind.equals("brazier")) cues.add(new Cue(Phase.TAKE, batch.fume() ? "manual.warlockery.motion.brew_chance" : "manual.warlockery.motion.brew_get"));
        return new ManualMotion(cues.stream().map(Cue::caption).toList(),
            (c, step, t) -> batch.draw(c, cues.get(step).phase(), t));
    }

    private record Batch(MachineProfile profile, MachineUiLayout layout, List<Pictogram> inputs, List<Pictogram> outputs) {
        boolean fume() {
            return profile.recipeType().equals("alchemical_oven") && outputs.size() > 1;
        }

        void draw(ManualCanvas c, Phase phase, float t) {
            String kind = profile.recipeType();
            switch (phase) {
                case POWER -> {
                    c.warlock(25, 73, true, clamp(t * 3));
                    c.item("altar", 63, 54, 41);
                    c.item(profile.displayBlock(), 139, 55, 38);
                    stream(c, 71, 44, 129, 46, t);
                }
                case HEAT -> {
                    if (kind.equals("cauldron")) combustion(c, 3, t);
                    else {
                        c.warlock(54, 73, true, 1);
                        c.item("minecraft:campfire", 100, 65, 24);
                        flame(c, 100, 63, t);
                        c.item("kettle", 100, 41, 32);
                        pour(c, 100, 28, t);
                    }
                }
                case IGNITE -> brazier(c, true, t);
                case WAIT -> {
                    if (kind.equals("brazier")) brazier(c, false, t);
                    else menu(c, phase, t);
                }
                default -> menu(c, phase, t);
            }
        }

        void menu(ManualCanvas c, Phase phase, float t) {
            String kind = profile.recipeType();
            boolean waiting = phase == Phase.WAIT;
            boolean done = phase == Phase.TAKE;
            table(c, layout);
            int cx = kind.equals("distillery") ? 84 : kind.equals("cauldron") ? 110 : 96;
            int cy = switch (kind) {
                case "spinningwheel" -> 46;
                case "brazier" -> 43;
                default -> 35;
            };
            if (kind.equals("silvervat") || kind.equals("kettle")) c.item("minecraft:campfire", cx, cy + 19, 18);
            if (kind.equals("cauldron") || kind.equals("kettle") || kind.equals("silvervat") || profile.hasFuelSlot()) {
                if (!profile.hasFuelSlot() || waiting || phase == Phase.FUEL && t > .6F) flame(c, cx, cy + 21, t);
            }
            c.item(profile.displayBlock(), cx, cy, 30);
            if (waiting) {
                if (kind.equals("spinningwheel")) wheel(c, cx, cy, t);
                if (kind.equals("kettle") || kind.equals("cauldron")) bubbles(c, cx, 23, t);
                if (kind.equals("distillery")) {
                    c.line(cx + 12, 29, 112, 29, GOLD);
                    c.line(112, 29, 112, 43, GOLD);
                    c.disk(112, 46 + (int) (t * 42) % 14, 2, MINT);
                }
                bar(c, 96, 85, t);
            }
            if (!done) {
                for (int i = 0; i < inputs.size(); i++) {
                    Pictogram item = inputs.get(i);
                    int slot = item.itemId().equals(JAR.itemId()) && profile.hasDedicatedInputSlot()
                        ? profile.dedicatedInputSlot() : i;
                    float progress = phase == Phase.FILL ? portion(t, i, inputs.size()) : 1;
                    slide(c, layout, slot, item, progress);
                }
                if (fume() && phase != Phase.FILL) slide(c, layout, profile.dedicatedInputSlot(), JAR, phase == Phase.JAR ? t : 1);
                if (profile.hasFuelSlot() && (phase == Phase.FUEL || waiting)) {
                    slide(c, layout, profile.fuelSlot(), new Pictogram("minecraft:coal", 1), phase == Phase.FUEL ? t : 1);
                }
            } else {
                for (int i = 0; i < outputs.size(); i++) {
                    int slot = profile.outputStart() + i;
                    var pos = layout.slots().get(slot);
                    int x = pos.x() + 16, y = pos.y() - 7;
                    float p = clamp(t * 2.4F - i * .3F);
                    if (p <= 0) continue;
                    c.box(x - 9, y - 9, 18, 18, MINT);
                    put(c, outputs.get(i), lerp(cx, x, p), lerp(cy, y, p));
                    if (p == 1) c.spark(x + 7, y - 7, LIGHT);
                }
            }
        }
    }

    private static void table(ManualCanvas c, MachineUiLayout layout) {
        c.rect(5, 5, 182, 86, INK);
        c.box(5, 5, 182, 86, GOLD);
        c.box(7, 7, 178, 82, 0x714433);
        for (var position : layout.slots()) {
            if (!position.visible()) continue;
            int x = position.x() + 7, y = position.y() - 16;
            c.rect(x, y, 18, 18, 0x403640);
            c.box(x, y, 18, 18, 0xAB8665);
            c.rect(x + 1, y + 1, 16, 1, INK);
        }
    }

    // One trip per slot. Leave each stack in view once it lands.
    private static void slide(ManualCanvas c, MachineUiLayout layout, int slot, Pictogram item, float progress) {
        if (progress <= 0) return;
        var pos = layout.slots().get(slot);
        int x = pos.x() + 16, y = pos.y() - 7;
        float p = clamp(progress * 1.4F);
        if (progress < 1) {
            c.box(x - 9, y - 9, 18, 18, LIGHT);
            c.arrow(x + 24, y, x + 11, y, GOLD);
        }
        put(c, item, lerp(x + 31, x, p), y - (int) (6 * Math.sin(p * Math.PI)));
    }

    private static void put(ManualCanvas c, Pictogram item, int x, int y) {
        c.item(item.potion().isEmpty() ? item.itemId() : ManualCanvas.potionIcon(item.potion()), x, y);
        if (item.count() > 1) {
            c.rect(x + 1, y, 8, 9, INK);
            c.label(Component.literal(Integer.toString(item.count())), x + 5, y, 8, LIGHT);
        }
    }


    private static ManualMotion altar() {
        return ManualMotion.scene("brew_altar brew_garden brew_hand", (c, step, t) -> {
            c.warlock(159, 73, false, step == 1 ? 0 : clamp(3 * t));
            for (int i = 0; i < 6; i++) {
                int x = 78 + i % 3 * 22, y = 43 + i / 3 * 19;
                float p = step == 0 ? portion(t, i, 6) : 1;
                if (p < 1) c.box(x - 10, y - 10, 20, 20, p > 0 ? LIGHT : GOLD);
                if (p > 0) c.item("altar", lerp(142, x, p), lerp(28, y, p), 24);
            }
            if (step == 0) return;
            String[] plants = {"minecraft:oak_sapling", "minecraft:poppy", "minecraft:dandelion"};
            for (int i = 0; i < plants.length; i++) {
                int height = lerp(0, i == 0 ? 26 : 16, step == 1 ? portion(t, i, 3) : 1);
                if (height > 0) c.item(plants[i], 16 + i * 18, 73 - height / 2, height);
            }
            if (step == 2) {
                stream(c, 35, 53, 96, 39, t);
                c.arrow(145, 52, 130, 52, LIGHT);
                bar(c, 98, 20, .08F + .82F * t);
            }
        });
    }

    private static void combustion(ManualCanvas c, int step, float t) {
        if (step == 6) {
            c.warlock(45, 73, true, 1);
            c.item("minecraft:furnace", 123, 54, 41);
            c.travel("brew_combustion", 61, 52, 123, 62, clamp(t * 1.65F));
            if (t > .58F) flame(c, 123, 66, t);
            return;
        }
        c.warlock(47, 73, true, 1);
        c.item("minecraft:netherrack", 100, 63, 22);
        c.item(step == 0 || step == 1 && t < .5F ? "minecraft:cauldron" : "cauldron", 100, 19, 26);
        if (step < 2) c.box(90, 31, 20, 20, LIGHT);
        if (step > 2 || step == 2 && t > .5F) flame(c, 100, 52, t);
        if (step >= 4) bubbles(c, 100, 13, t);
        switch (step) {
            case 0 -> {
                c.arrow(136, 41, 114, 41, LIGHT);
                c.box(90, 31, 20, 20, (int) (t * 4) % 2 == 0 ? MINT : GOLD);
            }
            case 1 -> {
                if (t < .55F) c.item("ingredient_annointing_paste", lerp(62, 91, t * 1.8F), lerp(52, 20, t * 1.8F));
                else c.particles(100, 33, (t - .55F) * 2, 0xEA9DFF);
            }
            case 2 -> c.item("minecraft:flint_and_steel", lerp(62, 86, clamp(t * 2)), 48);
            case 3 -> {
                float pours = Math.min(2.99F, t * 4);
                if (t < .75F) pour(c, 100, 15, pours % 1);
                else bubbles(c, 100, 13, t);
                for (int i = 0; i < 3; i++) {
                    c.item(i < (int) (t * 4) ? "minecraft:bucket" : "minecraft:water_bucket", 135 + i * 17, 63);
                }
            }
            case 4 -> {
                boolean first = t < .5F;
                float p = portion(t, first ? 0 : 1, 2);
                c.item(first ? "ingredient_mandrake_root" : "minecraft:charcoal", lerp(62, 100, p), lerp(52, 12, p));
                if (p > .85F) c.spark(100, 12, LIGHT);
            }
            case 5 -> {
                c.particles(100, 33, t, MINT);
                float p = clamp((t - .15F) * 1.5F);
                c.item("brew_combustion", lerp(100, 62, p), lerp(13, 52, p));
            }
            default -> throw new IllegalArgumentException("Unknown brewing step " + step);
        }
    }

    private static void fuelInSlots(ManualCanvas c, int step, float t) {
        if (step != 1) {
            combustion(c, step == 0 ? 3 : step + 3, t);
            return;
        }
        var layout = MachineUiLayout.forKind("cauldron");
        table(c, layout);
        c.item("cauldron", 111, 43, 32);
        flame(c, 111, 69, t);
        slide(c, layout, 0, new Pictogram("warlockery:ingredient_mandrake_root", 1), portion(t, 0, 2));
        slide(c, layout, 1, new Pictogram("minecraft:charcoal", 1), portion(t, 1, 2));
    }

    private static ManualMotion bottle(boolean oak) {
        // Custom Brew is the stack's display name. The delivery method selects the actual bottle.
        String bottle = oak ? BrewFactory.itemId(BrewKind.BOTTLING) : "minecraft:potion";
        List<Pictogram> inputs = oak
            ? List.of(new Pictogram("minecraft:nether_wart", 1), new Pictogram("minecraft:gunpowder", 1),
                new Pictogram("minecraft:oak_sapling", 1))
            : List.of(new Pictogram("minecraft:nether_wart", 1), new Pictogram("warlockery:brew_regeneration", 1));
        var layout = MachineUiLayout.forKind("cauldron");
        return ManualMotion.scene("brew_boil brew_pot_slots brew_glass brew_get" + (oak ? " brew_oak" : ""), (c, step, t) -> {
            if (step == 0) {
                combustion(c, 3, t);
            } else if (step == 4) {
                c.warlock(39, 73, true, 1);
                c.item("minecraft:dirt", 126, 73, 20);
                if (t <= .5F) c.travel(bottle, 54, 52, 126, 62, t * 2);
                else {
                    int size = lerp(0, 33, clamp((t - .5F) * 3));
                    c.rect(122, 64 - size, 8, size, 0x885433);
                    c.disk(126, 63 - size, size / 2, 0x447333);
                    c.disk(116, 65 - size, size / 3, 0x679C42);
                    c.disk(136, 65 - size, size / 3, 0x5C8A3E);
                    c.particles(126, 62, (t - .5F) * 2, MINT);
                }
            } else {
                table(c, layout);
                c.item("cauldron", 111, 43, 32);
                flame(c, 111, 69, t);
                bubbles(c, 111, 30, t);
                if (step == 3) {
                    c.travel(bottle, 111, 43, 160, 18, clamp(t * 2));
                    if (t >= .5F) c.box(151, 9, 18, 18, MINT);
                } else {
                    for (int i = 0; i < inputs.size(); i++) {
                        slide(c, layout, i, inputs.get(i), step == 1 ? portion(t, i, inputs.size()) : 1);
                    }
                    if (step == 2) slide(c, layout, inputs.size(), new Pictogram("minecraft:glass_bottle", 1), t);
                }
            }
        });
    }

    private static void brazier(ManualCanvas c, boolean ignite, float t) {
        c.warlock(52, 73, true, ignite ? 1 : 0);
        c.item("brazier", 97, 57, 36);
        if (ignite) c.item("minecraft:flint_and_steel", lerp(68, 88, clamp(t * 2)), 44);
        if (!ignite || t > .5F) {
            flame(c, 97, 47, t);
            c.particles(97, 33, t, 0xEDA9FF);
        }
        if (!ignite) {
            for (int i = 0; i < 5; i++) {
                float p = (t + i * .2F) % 1;
                c.disk(97 + (int) (Math.sin(8 * p) * 7), lerp(36, 9, p), 2 + i / 2, 0xB596B9);
            }
            bar(c, 96, 84, t);
        }
    }

    private static void pour(ManualCanvas c, int x, int y, float t) {
        int bucket = lerp(x - 35, x - 15, clamp(t * 2));
        c.item(t < .9F ? "minecraft:water_bucket" : "minecraft:bucket", bucket, y - 4);
        if (t > .3F && t < .9F) {
            c.line(bucket + 6, y - 2, x, y + 1, 0x91DCFF);
            c.line(bucket + 6, y - 1, x, y + 2, 0x59ABD9);
        }
    }

    private static void bubbles(ManualCanvas c, int x, int y, float t) {
        for (int i = 0; i < 4; i++) {
            float p = (t * 2 + i * .25F) % 1;
            c.ring(x - 7 + i * 5, y - (int) (p * 9), 1 + i % 2, MINT);
        }
    }

    private static void wheel(ManualCanvas c, int x, int y, float t) {
        c.ring(x, y, 12, GOLD);
        for (int i = 0; i < 6; i++) {
            double a = Math.PI * 2 * (t + i / 6F);
            c.line(x, y, x + (int) (Math.cos(a) * 12), y + (int) (Math.sin(a) * 12), GOLD);
        }
        c.disk(x, y, 2, LIGHT);
    }

    private static void flame(ManualCanvas c, int x, int y, float t) {
        for (int i = -3; i <= 3; i++) {
            int h = (int) (12 - Math.abs(i) * 2 + 3 * Math.sin(21 * t + i * 5));
            c.rect(x + i * 2, y - h, 2, h, 0xF06429);
            c.rect(x + i * 2, y - h / 2, 2, h / 2, 0xFFCC49);
        }
        c.spark(x - 3, y - 13 - (int) (t * 5), LIGHT);
    }

    private static void stream(ManualCanvas c, int x0, int y0, int x1, int y1, float t) {
        for (int i = 0; i < 6; i++) {
            float p = (t + i / 6F) % 1;
            int y = lerp(y0, y1, p) - (int) (18 * Math.sin(p * Math.PI));
            c.spark(lerp(x0, x1, p), y, i % 2 == 0 ? MINT : LIGHT);
        }
    }

    private static void bar(ManualCanvas c, int x, int y, float t) {
        c.rect(x - 26, y - 3, 52, 6, INK);
        c.box(x - 26, y - 3, 52, 6, GOLD);
        c.rect(x - 24, y - 1, (int) (48 * t), 2, MINT);
    }

    private static float portion(float t, int index, int count) {
        return clamp(t * count - index);
    }
}
