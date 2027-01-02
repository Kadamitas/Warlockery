package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.item.manual.ManualProfile;
import net.minecraft.network.chat.Component;

import static com.kadamitas.warlockery.client.ManualCanvas.clamp;
import static com.kadamitas.warlockery.client.ManualCanvas.lerp;
import static com.kadamitas.warlockery.client.ManualMotion.scene;

/** Small, side-on field demonstrations. All movement comes from the viewer clock. */
final class ManualFieldMotion {
    private static final int GOLD = 0xFFD179;
    private static final int AQUA = 0x7FEAD2;
    private static final int INK = 0x1B1C32;
    private static final int WHITE = 0xFFF4D8;

    private ManualFieldMotion() {}

    static ManualMotion find(ManualProfile book, String section) {
        return switch (book.titleKey()) {
            case "start" -> switch (section) {
                case "first_project", "basics" -> gardenLesson();
                default -> null;
            };
            case "herbology" -> switch (section) {
                case "first_project", "plant_belladonna", "onboarding_seeds" -> gardenLesson();
                case "plant_mandrake", "safe_harvest" -> mandrakeLesson();
                default -> null;
            };
            case "worlds" -> switch (section) {
                case "first_project", "mirror_entry", "mirror_exit" ->
                    scene("field_place field_enter field_turn field_return", ManualFieldMotion::mirror);
                default -> null;
            };
            case "creatures" -> switch (section) {
                case "first_project", "mob_familiar_cat" ->
                    scene("field_fish field_tame field_bond", ManualFieldMotion::cat);
                case "couriers", "mob_owl" ->
                    scene("field_mark field_gift field_send", ManualFieldMotion::courier);
                case "mob_mandrake" -> mandrakeLesson();
                default -> null;
            };
            case "biomes", "biomes_extended" -> switch (section) {
                case "first_project", "overview", "biomenote", "biome_notes" -> {
                    boolean keepNote = section.equals("biomenote")
                        || section.equals("first_project") && book.titleKey().equals("biomes_extended");
                    yield scene(keepNote ? "field_note field_other field_ground field_compare"
                        : "field_ground field_green field_open",
                        (c, step, t) -> biome(c, step, t, book.id(), keepNote));
                }
                default -> null;
            };
            case "immortal" -> switch (section) {
                case "vampire_level_1", "vampire_level_2" ->
                    scene("field_prey field_feed field_blood", ManualFieldMotion::feeding);
                default -> null;
            };
            case "torn_page" -> section.equals("immortal_fragment")
                ? scene("field_page field_restore", ManualFieldMotion::restore) : null;
            default -> null;
        };
    }

    private static ManualMotion gardenLesson() {
        return scene("field_grass field_sow field_light field_pick", ManualFieldMotion::garden);
    }

    private static ManualMotion mandrakeLesson() {
        return scene("field_wall field_root field_hide", ManualFieldMotion::mandrake);
    }

    private static float portion(float t, float start, float end) {
        return clamp((t - start) / (end - start));
    }

    private static int hop(float t, int height) {
        return Math.round(height * 4 * t * (1 - t));
    }

    private static void garden(ManualCanvas c, int step, float t) {
        c.rect(140, 73, 52, 23, 0x235487);
        for (int i = 0; i < 6; ++i) {
            int x = 143 + (i * 17 + (int) (t * 6)) % 36;
            c.rect(x, 76 + i * 3, 9, 1, i % 2 == 0 ? AQUA : 0x438FA9);
        }
        c.warlock(67, 73, true, step == 2 ? 0 : 1);
        int soil = step > 1 || step == 1 && t > .35F ? 0x643B33 : 0x538851;
        c.rect(90, 73, 50, 8, soil);
        c.rect(90, 72, 50, 2, soil == 0x643B33 ? 0xAC6D3C : 0x91B856);
        if (step == 0) {
            if (t < .48F) {
                c.item("minecraft:short_grass", 101, 61, 26);
                c.arrow(82, 52, 93, 56, WHITE);
            } else {
                c.particles(101, 65, (t - .48F) * 2, 0x9CDA77);
                c.travel("seedsbelladonna", 101, 59, 83, 52, portion(t, .48F, .94F));
            }
            return;
        }
        if (step == 1) {
            if (t < .50F) {
                c.item("minecraft:iron_hoe", 97, 43 + lerp(0, 18, portion(t, .12F, .34F)), 23);
            } else {
                c.travel("seedsbelladonna", 83, 52, 108, 66, portion(t, .50F, .93F));
            }
            return;
        }
        c.item("minecraft:torch", 134, 61, 23);
        c.spark(134, 53 - (int) (t * 4), GOLD);
        if (step == 3 && t > .22F) {
            c.travel("ingredient_belladonna", 108, 48, 82, 53, portion(t, .22F, .74F));
            if (t > .58F) {
                c.arrow(93, 41, 107, 28, GOLD);
                c.item("ingredient_book_oven", 121, 22, 22);
            }
            return;
        }
        int age = step == 3 ? 4 : Math.min(4, (int) (t * 5));
        int top = 68 - 6 * age;
        c.rect(107, top, 3, 73 - top, 0x6BAC67);
        for (int i = 0; i <= age; ++i) {
            int side = i % 2 == 0 ? -1 : 1;
            int y = 68 - 5 * i;
            c.line(108, y, 108 + side * 9, y - 5, 0x84C65E);
            c.rect(105 + side * 7, y - 5, 6, 4, 0x3F9356);
        }
        if (age == 4) c.item("ingredient_belladonna", 108, top - 4, 22);
    }

    private static void mandrake(ManualCanvas c, int step, float t) {
        boolean awake = step == 2 || step == 1 && t > .56F;
        float retreat = step == 2 ? portion(t, 0, .62F) : 0;
        int x = lerp(100, 40, retreat);
        // The runner passes in front of the wall, then shelters on its far side.
        int rows = step == 0 ? Math.min(3, 1 + (int) (t * 4)) : 3;
        for (int i = 0; i < rows; ++i) c.item("minecraft:stone_bricks", 69, 63 - i * 16, 22);
        c.warlock(x, 73 + hop(retreat, 9), retreat == 0 || retreat == 1, step == 1 ? 1 : 0);
        if (!awake) {
            c.item("minecraft:fern", 127, 61, 25);
            if (step == 0) c.arrow(69, 9, 69, 19, WHITE);
            return;
        }
        float leap = step == 1 ? portion(t, .56F, 1) : 1;
        int y = 60 - hop(leap, 19);
        c.item("ingredient_mandrake_root", 127, y, 27);
        if (retreat < 1) {
            int r = step == 1 ? 26 : lerp(26, 10, retreat);
            for (int i = 0; i < 5; i++) {
                double angle = Math.PI * i / 4;
                c.spark(127 + (int) (Math.cos(angle) * r), y - (int) (Math.sin(angle) * r), GOLD);
            }
            if (step == 2) c.arrow(103, 23, 39, 23, GOLD);
        } else {
            int front = lerp(114, 80, portion(t, .62F, .90F));
            for (int i = 0; i < 3; ++i) c.line(116, 56, front, 46 + i * 10, 0xF6906F);
            c.spark(81, 56, WHITE);
            c.spark(40, 22, AQUA);
        }
    }

    private static void mirror(ManualCanvas c, int step, float t) {
        boolean inside = step >= 2 && !(step == 3 && t >= .82F);
        int x = inside ? 44 : 140;
        if (inside) {
            c.rect(0, 0, 192, 96, 0x302746);
            for (int i = 0; i < 10; ++i) {
                c.rect(20 * i, 0, 18, 73, 0x483755);
                c.rect(20 * i + 1, 7, 16, 65, 0x3A3052);
                c.line(20 * i, 73, 30 * i - 50, 95, 0x6F5787);
            }
            for (int i = 0; i < 3; ++i) c.rect(0, 73 + i * 8, 192, 1, 0x6F5787);
        }
        if (step == 0 && t < .5F) {
            c.item("mirrorblock", 86, 53, 21);
            c.box(x - 11, 29, 22, 22, AQUA);
            c.box(x - 11, 51, 22, 22, AQUA);
            c.warlock(61, 73, true, 1);
            c.arrow(100, 54, 122, 54, GOLD);
            return;
        }
        c.rect(x - 17, 20, 34, 53, INK);
        c.rect(x - 13, 15, 26, 6, 0xB7C8D4);
        c.rect(x - 8, 11, 16, 6, 0xB7C8D4);
        c.box(x - 15, 21, 30, 50, WHITE);
        c.rect(x - 13, 23, 26, 46, 0x748FC0);
        c.rect(x - 10, 26, 20, 40, 0x454973);
        c.line(x - 11, 45, x + 9, 25, 0xACDAF0);
        c.line(x - 10, 52, x + 11, 31, 0xACDAF0);
        c.spark(x, 14, AQUA);
        c.spark(x + 11, 25 + (int) (t * 40), WHITE);
        int player = switch (step) {
            case 0 -> 61;
            case 1 -> lerp(61, x, portion(t, .08F, .88F));
            case 2 -> 101;
            default -> inside ? lerp(101, x, portion(t, .08F, .77F)) : 99;
        };
        c.warlock(player, 73, step < 2 || step == 2 && t < .4F, 0);
        if (step == 1 && t < .6F) c.arrow(86, 20, 114, 20, GOLD);
        if (step == 2) c.arrow(109, 22, 69, 22, GOLD);
        if (Math.abs(player - x) < 14) c.particles(x, 57, t, AQUA);
    }

    private static void biome(ManualCanvas c, int step, float t, String book, boolean note) {
        boolean crossing = note && step == 1;
        boolean desert = note && (step > 1 || crossing && t > .5F);
        boolean marking = step == (note ? 2 : 0);
        int x = crossing ? lerp(49, 106, t) : desert ? 106 : 49;
        if (desert) {
            c.rect(0, 73, 192, 23, 0xCD9C68);
            c.rect(0, 73, 192, 3, 0xFFE09A);
            c.item("minecraft:cactus", 165, 61, 24);
        } else {
            c.item("minecraft:oak_sapling", 128, 60, 28);
            c.item("minecraft:oak_sapling", 152, 64, 21);
        }
        c.warlock(x, 73, true, 1, marking);
        String reading = note && step < 2 ? "biomenote" : book;
        if (crossing) {
            c.arrow(101, 20, 144, 20, GOLD);
            c.item("biomenote", 42, 19);
            return;
        }
        if (marking || note && step == 0) {
            int ground = x + 34;
            c.box(ground - 10, 73, 20, 18, GOLD);
            c.item(reading, x + 17, marking ? 59 : 53, 19);
            c.arrow(x + 23, 60, ground, 71, WHITE);
            if (t > .34F) {
                c.particles(ground, 69, portion(t, .34F, 1), AQUA);
                record(c, reading, desert, 99, 7);
            }
        } else if (note) {
            record(c, "biomenote", false, 51, 7);
            record(c, book, true, 140, 7);
            c.item(book, x + 18, 53, 18);
        } else {
            record(c, book, false, 107, 7);
            c.item(book, x + 18, 53, 18);
            if (step == 2) {
                c.arrow(76, 47, 92, 36, GOLD);
                int w = lerp(5, 29, portion(t, 0, .5F));
                c.rect(105 - w, 33, w * 2, 25, WHITE);
                c.rect(104, 33, 2, 25, 0xAE8450);
                for (int i = 0; i < 4; ++i) {
                    c.rect(108, 37 + i * 5, w - 4, 1, INK);
                    c.rect(106 - w, 37 + i * 5, w - 4, 1, INK);
                }
            }
        }
    }

    private static void record(ManualCanvas c, String id, boolean desert, int x, int y) {
        c.rect(x - 41, y, 82, 20, INK);
        c.box(x - 41, y, 82, 20, GOLD);
        c.item(id, x - 30, y + 10);
        c.label(Component.translatable(desert ? "biome.minecraft.desert" : "biome.minecraft.forest"),
            x + 9, y + 6, 57, 0x96E9AE);
    }

    private static void cat(ManualCanvas c, int step, float t) {
        c.warlock(65, 73, true, 1);
        int x = step == 0 ? lerp(153, 104, t) : 104;
        int y = 71 - (step == 0 ? (int) (Math.abs(Math.sin(t * 12)) * 2) : 0);
        int fur = 0xD98542;
        int stripe = 0x9D4A35;
        int tail = y - 22 + Math.round((float) Math.sin(t * Math.PI * 2) * 3);
        c.rect(x + 11, tail, 4, y - tail - 8, fur);
        c.rect(x + 11, tail, 4, 5, WHITE);
        c.rect(x - 9, y - 12, 21, 9, fur);
        c.rect(x - 5, y - 6, 12, 3, WHITE);
        for (int i = 0; i < 3; ++i) c.rect(x + 5 * i, y - 12, 2, 4, stripe);
        c.rect(x - 8, y - 5, 4, 7, fur);
        c.rect(x + 7, y - 5, 4, 7, fur);
        c.rect(x - 14, y - 22, 4, 5, fur);
        c.rect(x - 5, y - 22, 4, 5, fur);
        c.rect(x - 14, y - 19, 13, 11, fur);
        c.rect(x - 12, y - 16, 2, 3, INK);
        c.rect(x - 6, y - 16, 2, 3, INK);
        c.rect(x - 12, y - 12, 7, 4, WHITE);
        c.rect(x - 10, y - 13, 3, 2, stripe);
        if (step == 0) {
            c.item("minecraft:cod", 81, 52);
            c.item("minecraft:salmon", 75, 16, 17);
            c.item("minecraft:cod", 55, 16, 17);
        } else if (step == 1 && t < .48F) {
            c.travel("minecraft:cod", 81, 52, x - 10, y - 12, t * 2);
        } else {
            c.rect(x - 10, y - 9, 11, 2, 0xC02F3D);
            if (step == 1) {
                int rise = (int) ((t - .48F) * 37);
                heart(c, 99, 41 - rise);
                heart(c, 118, 36 - rise);
            } else {
                c.item("ingredient_book_circle_magic", 82, 52, 18);
                c.arrow(92, 40, 111, 26, GOLD);
                c.item("chalkheart", 125, 21, 20);
                c.particles(125, 32, t, GOLD);
            }
        }
    }

    private static void heart(ManualCanvas c, int x, int y) {
        c.rect(x - 4, y - 3, 3, 2, 0xFF555B);
        c.rect(x + 1, y - 3, 3, 2, 0xFF555B);
        for (int i = 0; i < 5; ++i) c.rect(x - 5 + i, y - 1 + i, 10 - i * 2, 1, 0xFF555B);
        c.rect(x - 3, y - 2, 1, 2, WHITE);
    }

    private static void courier(ManualCanvas c, int step, float t) {
        float flight = step == 2 ? portion(t, .2F, .93F) : 0;
        float path = flight <= .57F ? flight / .57F : (1 - flight) / .43F;
        int x = lerp(73, 153, path);
        int y = 59 - Math.round((float) Math.sin(flight * Math.PI) * 39);
        c.warlock(step == 0 ? 119 : 42, 73, true, 1);
        c.item("minecraft:stone_bricks", 153, 79, 20);
        c.box(143, 69, 20, 20, GOLD);
        if (step == 0) {
            c.item(t < .6F ? "ingredient_waystone" : "ingredient_waystone_bound", 136, 54, 18);
            c.arrow(144, 59, 153, 68, GOLD);
            if (t > .5F) c.particles(153, 65, t * 2 - 1, AQUA);
        } else {
            c.spark(153, 55, AQUA);
            if (step == 1) {
                c.travel("minecraft:feather", 57, 53, 73, 68, portion(t, .15F, .82F));
            } else {
                c.item("ingredient_waystone_bound", 58, 52, 19);
                if (flight < .57F) c.item("minecraft:feather", x, y + 10);
                else c.item("minecraft:feather", 153, lerp(31, 61, portion(flight, .57F, .82F)));
            }
        }
        int spread = flight > 0 && flight < 1 ? (int) (Math.sin(t * 32) * 8) : -6;
        for (int side : new int[]{-1, 1}) {
            for (int i = 0; i < 4; ++i) {
                c.rect(x + side * (8 + 3 * i) - 2, y - 5 - spread * i / 3,
                    4, 10 - i * 2, i % 2 == 0 ? 0xAC774C : 0xD39C60);
            }
        }
        c.rect(x - 7, y - 7, 14, 16, 0x976447);
        c.rect(x - 4, y + 1, 8, 7, 0xE9AE7A);
        c.rect(x - 9, y - 11, 18, 13, 0xBD8355);
        c.rect(x - 8, y - 9, 7, 8, WHITE);
        c.rect(x + 1, y - 9, 7, 8, WHITE);
        c.rect(x - 6, y - 7, 4, 5, INK);
        c.rect(x + 2, y - 7, 4, 5, INK);
        c.rect(x - 2, y - 2, 4, 3, GOLD);
    }

    private static void restore(ManualCanvas c, int step, float t) {
        c.warlock(53, 73, true, 1);
        c.rect(95, 35, 61, 32, INK);
        c.box(95, 35, 61, 32, GOLD);
        c.box(99, 39, 24, 24, 0xB0936B);
        c.box(128, 39, 24, 24, 0xB0936B);
        c.item("vampirebook", 140, 51, 21);
        if (step == 0) {
            c.travel("ingredient_vbook_page", 111, 51, 69, 52, portion(t, .15F, .74F));
        } else if (t < .63F) {
            c.travel("ingredient_vbook_page", 69, 52, 140, 51, t / .63F);
        } else {
            c.particles(140, 51, (t - .63F) / .37F, AQUA);
            c.spark(140, 39, AQUA);
            // A generic success mark avoids showing any locked lesson names.
            c.line(118, 17, 125, 24, 0x98F2A6);
            c.line(125, 24, 138, 11, 0x98F2A6);
        }
    }

    private static void feeding(ManualCanvas c, int step, float t) {
        int x = step == 0 ? lerp(39, 82, t) : 82;
        c.warlock(x, 73, true, step == 1 ? 1 : 0, step == 1);
        // The player and the animal have separate reserves. A single sip only fills a small part.
        c.rect(57, 13, 79, 10, INK);
        c.box(57, 13, 79, 10, GOLD);
        c.rect(59, 15, step == 2 ? 17 : 13, 6, 0xDD304F);
        c.rect(59, 15, step == 2 ? 17 : 13, 2, 0xFF6A68);
        c.rect(113, 49, 35, 17, 0xE39789);
        c.rect(113, 64, 7, 9, 0xBE7668);
        c.rect(138, 64, 7, 9, 0xBE7668);
        c.rect(103, 46, 19, 18, 0xFFAD9D);
        c.rect(104, 50, 3, 4, INK);
        c.rect(117, 50, 3, 4, INK);
        c.rect(106, 55, 11, 7, 0xCB6B70);
        c.rect(108, 57, 2, 3, INK);
        c.rect(113, 57, 2, 3, INK);
        if (step == 1) {
            c.box(101, 44, 23, 22, WHITE);
            int y = lerp(45, 18, t);
            int drop = lerp(112, 75, t);
            c.disk(drop, y, 3, 0xED335C);
            c.rect(drop - 1, y - 5, 2, 4, 0xED335C);
            c.rect(drop - 1, y - 1, 1, 2, WHITE);
        } else if (step == 2) {
            c.spark(76, 17, GOLD);
            c.particles(75, 18, t, 0xFA7076);
        }
    }
}
