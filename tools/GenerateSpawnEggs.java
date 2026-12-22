import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import javax.imageio.ImageIO;

/** Original item sprites. All coordinates are in a 16 by 16 inventory slot. */
public final class GenerateSpawnEggs {
    // Shell relief. Each row is centred. A digit indexes the local material's shadow to glint ramp.
    static final String[] LARGE = { "3222", "355442", "35665441", "36676543", "3578865441", "3677654431",
            "357765544321", "356655444321", "355554444332", "355444443321", "244443333211", "2344433321",
            "12333321", "111100" };
    static final String[] NORMAL = { "3222", "365441", "35666541", "36776541", "3688754431", "3577654431",
            "356655444321", "355554443321", "254444443321", "244444433211", "2344333321", "13333221", "111100" };
    static final String[] SMALL = { "3222", "366541", "36775441", "36876541", "3577654431", "3565544431",
            "3554444331", "2444443321", "23443321", "123321", "1110" };
    static final String[] TINY = { "3222", "365441", "36876541", "36765441", "3565544431",
            "3554444331", "2444433321", "23443321", "123321", "1110" };

    record Ramp(int shadow, int midtone, int light) {
        int color(int tone) {
            int a = tone < 4 ? shadow : midtone;
            int b = tone < 4 ? midtone : light;
            int t = tone < 4 ? tone : tone - 4;
            int rgb = 0xff000000;
            for (int shift : new int[]{0, 8, 16}) {
                int v = ((a >> shift & 255) * (4-t) + (b >> shift & 255) * t) / 4;
                rgb |= v << shift;
            }
            return rgb;
        }
    }
    static final Ramp INK = new Ramp(0x080812,0x242336,0x655f77);
    static final Ramp BONE = new Ramp(0x574538,0xdad0ac,0xfffceb);
    static final Ramp SNOW = new Ramp(0x514961,0xd0d1dc,0xffffff);
    static final Ramp MOON = new Ramp(0x443d70,0xa4b2db,0xf9ffff);
    static final Ramp EMBER = new Ramp(0x621521,0xe24a18,0xffec69);
    static final Ramp HORN = new Ramp(0x20121a,0x683d2c,0xc48048);
    static final Ramp RUBY = new Ramp(0x390f20,0xa72532,0xff7c63);
    static final Ramp GOLD = new Ramp(0x6d3311,0xeda531,0xfff396);
    static final Ramp BRASS = new Ramp(0x472314,0xb56b31,0xffd77e);
    static final Ramp TEAL = new Ramp(0x0e2737,0x227e83,0x83efe1);
    static final Ramp ICE = new Ramp(0x115071,0x5bdded,0xf0ffff);
    static final Ramp STEEL = new Ramp(0x151b29,0x5d7284,0xe2f3fa);
    static final Ramp WOOD = new Ramp(0x2f1916,0x895736,0xe7ad6d);
    static final Ramp LEAF = new Ramp(0x1b2c17,0x5e8d31,0xd6e668);
    static final Ramp AMETHYST = new Ramp(0x210d32,0x703c86,0xe789ff);
    static final Ramp DUSK = new Ramp(0x100a21,0x362446,0x9473b3);
    static final Ramp WOLF = new Ramp(0x453c3b,0xb4b0ad,0xf8f5ef);
    static final Ramp BIB = new Ramp(0x776862,0xe1dcd7,0xfffcf7);
    static final Ramp MUZZLE = new Ramp(0x725347,0xd5b79f,0xffecd4);
    static final Ramp NAVY = new Ramp(0x070f23,0x153556,0x358398);
    static final Ramp BIRD = new Ramp(0x060d15,0x1c2832,0x546879);
    static final Ramp CREAM = new Ramp(0x795d46,0xf6e1b3,0xffffed);
    static final Ramp SKIN = new Ramp(0x642e26,0xd39673,0xffe0b5);
    static final Ramp ROOT = new Ramp(0x321a13,0x9a5730,0xffc56e);
    static final Ramp VOID = new Ramp(0x0b0a1e,0x231f3b,0x5d5595);

    static final Map<String, Egg> eggs = new TreeMap<>();
    static final class Egg {
        final BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        final int[][] tone = new int[16][16];
        Egg(String id, Ramp shell, String[] shape) {
            if (eggs.put(id, this) != null) throw new IllegalArgumentException(id);
            int y = shape == LARGE ? 1 : shape == NORMAL ? 2 : shape == SMALL ? 3 : 4;
            for (String row : shape) {
                int x = (16-row.length())/2;
                for (char ch : row.toCharArray()) {
                    tone[y][x] = ch - '0';
                    icon.setRGB(x++,y,shell.color(ch-'0'));
                }
                y++;
            }
        }
        // Paint part of the shell with a second material, retaining its curved relief.
        Egg patch(Ramp color, int x, int y, String... rows) {
            for (String row : rows) {
                for (int n=0;n<row.length();n++) {
                    if (row.charAt(n)!='.' && icon.getRGB(x+n,y)!=0)
                        icon.setRGB(x+n,y,color.color(tone[y][x+n]));
                }
                y++;
            }
            return this;
        }
        Egg band(Ramp color, int top, int bottom) {
            for(int y=top;y<=bottom;y++)patch(color,0,y,"################");
            return this;
        }
        // Independent relief for ears, horns, brims, manes and other details.
        Egg draw(int x, int y, Ramp paint, String... rows) {
            return stroke(false,x,y,paint,rows);
        }
        Egg pair(int x, int y, Ramp paint, String... rows) {
            return stroke(true,x,y,paint,rows);
        }
        Egg stroke(boolean pair, int x, int y, Ramp paint, String... rows) {
            for (String row:rows) {
                for (int n=0;n<row.length();n++) {
                    int k = row.charAt(n)-'0';
                    if (k<0) continue;
                    icon.setRGB(x+n,y,paint.color(k));
                    if(pair)icon.setRGB(15-x-n,y,paint.color(Math.max(k-1,0)));
                }
                y++;
            }
            return this;
        }
    }
    static Egg egg(String id, Ramp shell) { return new Egg(id,shell,NORMAL); }
    static Egg small(String id, Ramp shell) { return new Egg(id,shell,SMALL); }
    static Egg tiny(String id, Ramp shell) { return new Egg(id,shell,TINY); }
    static Egg large(String id, Ramp shell) { return new Egg(id,shell,LARGE); }

    /** Run from the project root. --output selects an alternate asset root for items, models and textures. */
    public static void main(String[] args) throws IOException {
        Path assets = Path.of("src/main/resources/assets/warlockery");
        Path output = assets;
        boolean check = false;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--check")) {
                check = true;
            } else if (args[i].equals("--output") && i + 1 < args.length
                    && !args[i + 1].isBlank() && !args[i + 1].startsWith("--")) {
                output = Path.of(args[++i]);
            } else {
                throw new IllegalArgumentException("Usage: java tools/GenerateSpawnEggs.java [--check] [--output <asset-root>]");
            }
        }

        drawEggs();
        var labels = java.util.regex.Pattern.compile("\"item\\.warlockery\\.([a-z0-9_]+)_spawn_egg\"\\s*:")
            .matcher(Files.readString(assets.resolve("lang/en_us.json")));
        var ids = new java.util.TreeSet<String>();
        while (labels.find()) ids.add(labels.group(1));
        if (!ids.equals(eggs.keySet())) {
            throw new IllegalStateException("Expected spawn egg designs matching the item IDs in lang/en_us.json");
        }

        int changed = 0;
        for (var entry : eggs.entrySet()) {
            String id = entry.getKey() + "_spawn_egg";
            var png = new java.io.ByteArrayOutputStream();
            if (!ImageIO.write(entry.getValue().icon, "png", png)) throw new IOException("PNG writer unavailable");
            changed += sync(output.resolve("textures/item/" + id + ".png"), png.toByteArray(), check);
            changed += syncJson(output.resolve("items/" + id + ".json"), """
                {
                  "model": {
                    "type": "minecraft:model",
                    "model": "warlockery:item/%s"
                  }
                }
                """.formatted(id), check);
            changed += syncJson(output.resolve("models/item/" + id + ".json"), """
                {
                  "parent": "minecraft:item/generated",
                  "textures": {
                    "layer0": "warlockery:item/%s"
                  }
                }
                """.formatted(id), check);
        }
        if (check && changed != 0) throw new IOException(changed + " spawn egg files are missing or out of date");
        System.out.printf("%d spawn eggs, %d files updated.%n", eggs.size(), changed);
    }

    // Older definitions vary in indentation, line endings and UTF-8 byte order marks.
    private static java.util.List<String> tokens(String json) {
        return java.util.regex.Pattern.compile("\"[^\"]*\"|\\S").matcher(json.replace("\uFEFF", ""))
            .results().map(m -> m.group()).toList();
    }

    private static int syncJson(Path file, String json, boolean check) throws IOException {
        if (Files.isRegularFile(file) && tokens(Files.readString(file)).equals(tokens(json))) return 0;
        return sync(file, json.getBytes(java.nio.charset.StandardCharsets.UTF_8), check);
    }

    private static int sync(Path file, byte[] contents, boolean check) throws IOException {
        if (Files.isRegularFile(file) && java.util.Arrays.equals(Files.readAllBytes(file), contents)) return 0;
        if (check) {
            System.err.println("Missing or outdated " + file);
        } else {
            Files.createDirectories(file.getParent());
            Files.write(file, contents);
        }
        return 1;
    }

    static Egg penguin(String name) {
        return egg(name,BIRD)
            .patch(CREAM,3,5,".##....##.",".###..###.","##########","##########","##########",".########.","..######..","...####...")
            .draw(5,9,GOLD,".6544.","687653",".2321.");
    }
    static Egg wolf(String name) {
        Egg wolf = egg(name,WOLF);
        if (name.equals("feral_lycan")) {
            wolf.pair(0,4,WOLF,"231","35441",".3333","..21").pair(2,5,HORN,"23");
        } else {
            wolf.pair(2,1,WOLF,"21","363","3542","2433","14","1")
                .pair(3,3,new Ramp(0x351f2a,0x9e6667,0xedb39c),"3","52");
        }
        return wolf
            .patch(BIB,2,7,"..##....##..",".##......##.","###......###",".##########.","..########..","...######...")
            .draw(5,9,MUZZLE,".4443.","466543","255432",".2221.")
            .draw(6,9,BIRD,"2321",".00.");
    }
    static Egg ghast(String id,Ramp hood,Ramp inside) {
        return egg(id,hood).patch(inside,3,5,"....##....","..######..",".########.",".########.",".########.","..######..");
    }
    static void drawEggs() {

        // Penguin guild. Shared cream cheek patches and beak, different trades.
        penguin("goblin")
            .pair(1,2,GOLD,"22","3752",".3643","..21")
            .draw(4,4,INK,"45445443","22222221")
            .draw(6,3,GOLD,".42.","5863","3652",".11.");
        penguin("hobgoblin")
            .band(RUBY,1,5).band(RUBY,12,14)
            .draw(2,4,RUBY,"..46755","357565544432","2221.....211")
            .draw(9,11,GOLD,"543","513","321");
        penguin("stonebroker")
            .band(TEAL,1,5).band(TEAL,12,14)
            .draw(2,4,TEAL,".46766655432","36555443321",".2111111")
            .draw(10,1,CREAM,"...3","..68",".573","331")
            .draw(3,6,GOLD,".65.","6..4","5..3",".32.");
        penguin("forgewarden").band(STEEL,1,6)
            .draw(2,4,STEEL,"356776555432","244444333321","11........10")
            .draw(6,4,EMBER,"4774",".33.")
            .band(STEEL,12,14).draw(6,12,EMBER,"4432","7654");

        // Wolves share fur and muzzle materials.
        wolf("werewolf")
            .pair(1,8,WOLF,".4","34","255","14","1")
            .pair(5,11,BONE,"6","3");
        wolf("feral_lycan")
            .draw(5,11,BIRD,"011110",".2321.")
            .pair(5,11,BONE,"7","4")
            .band(BIB,12,14);
        wolf("lycan_villager").band(new Ramp(0x29161b,0x754d3c,0xba8665),11,14)
            .draw(6,11,MUZZLE,"3552",".42.")
            .draw(9,12,ICE,"55","42");
        egg("hellhound",new Ramp(0x0e0810,0x35202b,0x69444b))
            .pair(2,1,HORN,"2.","34","156",".251","..12")
            .pair(2,1,EMBER,"6","54")
            .draw(6,4,EMBER,"..5.","3672",".43.")
            .draw(5,9,INK,".4433.","255432",".0000.")
            .pair(5,11,BONE,"7","3");
        egg("werewolf_hunter",SKIN).band(new Ramp(0x241314,0x523329,0xae7348),1,5)
            .band(TEAL,11,14)
            .draw(1,5,HORN,"..5766554432..","45555544333332","12222222222110")
            .draw(5,3,HORN,"332221","111111")
            .draw(9,4,BONE,"54")
            .draw(3,10,RUBY,"..66554432","245544332","..3221",".121");

        // Sorcerers, witches and the dead.
        egg("banshee",MOON)
            .patch(new Ramp(0x6e507d,0xf0dcf0,0xffffff),4,5,"....#...","...###..","..#####.",".#######","########",".######.","..####..")
            .band(TEAL,12,14)
            .pair(2,6,MOON,".75","364","474","464","253",".64",".35","..2")
            .draw(4,3,MOON,"...875","..7763",".8762","7652","543")
            .draw(10,4,TEAL,".6.","682",".3.")
            .draw(7,12,ICE,"75").draw(5,9,ICE,"4...4");
        egg("hedge_crone",new Ramp(0x120c22,0x30223b,0x766083))
            .patch(BONE,3,6,"..######..",".########.",".########.",".########.","..######..","...####...","....##....")
            .band(RUBY,4,5).band(RUBY,12,14)
            .draw(5,0,DUSK,".22...",".451..","36653.",".....2")
            .draw(1,6,VOID,"24555544433221","11111111111110")
            .draw(5,8,SNOW,"..332.","655443","576653",".5654.",".45.3.","..2..")
            .draw(4,4,GOLD,"31....13",".44..34.","...34")
            .draw(7,4,RUBY,"85","43");
        egg("circle_mage",new Ramp(0x321e49,0x744691,0xe8a2f8))
            .band(SKIN,7,11).band(DUSK,12,14)
            .draw(4,0,AMETHYST,".223",".3652","..3642","...21")
            .draw(3,4,VOID,".36444432.",".11111111.")
            .draw(1,6,AMETHYST,"13566655544321","12222222221110")
            .draw(2,6,GOLD,"367655544432")
            .draw(9,3,GOLD,"5","6");
        egg("blood_thrall",new Ramp(0x2d2330,0x94877e,0xe7dac7))
            .band(new Ramp(0x240f20,0x622034,0xa64252),10,14)
            .draw(4,6,new Ramp(0x23161c,0x50423e,0xbba493),"34333222","11....10")
            .draw(6,7,WOOD,".65.",".53.",".43.",".32.","..1.")
            .pair(5,10,BONE,"7","5").pair(3,9,RUBY,".3","42","2");
        egg("corpse",new Ramp(0x282833,0x90917c,0xdad7b8)).band(new Ramp(0x2c171e,0x5a3640,0xa05a59),11,14)
            .patch(RUBY,8,2,"###","###",".##",".#")
            .draw(8,4,INK,"..1",".12",".2","21")
            .draw(5,10,BONE,"464534","3.4.3")
            .draw(4,12,HORN,"34322211");
        ghast("death",new Ramp(0x080718,0x1e192b,0x514365),BONE)
            .draw(4,9,INK,".2....1.","..1..1..","...11...")
            .draw(7,12,ICE,"53","21");
        egg("vampire",new Ramp(0x34445d,0x9eafbc,0xe7f8f9))
            .band(NAVY,1,5)
            .draw(6,5,NAVY,"4332",".22.")
            .pair(0,5,TEAL,".5","654","2453",".232","..12")
            .pair(1,9,GOLD,".4")
            .band(NAVY,11,14).pair(5,10,SNOW,"8","6")
            .draw(7,12,TEAL,"65","42");
        egg("nami",new Ramp(0x052030,0x07607b,0x35c2ca))
            .patch(new Ramp(0x96565a,0xf0c7a7,0xffeacc),4,5,"....#...","...###..","..#####.","..#####.",".#######",".######.","..####..")
            .band(INK,12,14)
            .pair(2,7,TEAL,".4","24","24",".34",".23","..2")
            .draw(6,11,ICE,".66.","3432",".32.");
        egg("glass_doppelganger",new Ramp(0x163047,0x478398,0xb6f6ff))
            .band(new Ramp(0x17132b,0x574266,0x9a77a0),1,5)
            .band(TEAL,12,14)
            .draw(4,3,ICE,"...7","..7",".75","74","4")
            .draw(9,8,ICE,"..4",".5","4");

        // The infernal creatures share warm horns. Their spread and the source of light vary.
        large("abyssal_regent",DUSK).band(AMETHYST,10,12).band(GOLD,13,13)
            .pair(1,5,AMETHYST,"1","452","256","1245",".225","..13")
            .pair(3,1,GOLD,"2...","55..",".65.",".463","..32")
            .draw(6,0,GOLD,".33.",".65.",".86.","4663","6644","3322")
            .draw(7,5,RUBY,"64").draw(6,10,GOLD,".65.","5732",".32.");
        egg("demon",new Ramp(0x41101d,0xa23226,0xff7947))
            .pair(2,0,HORN,"43","55","361",".35","..32")
            .pair(2,0,BRASS,"52")
            .pair(1,7,RUBY,"..2.",".54.","331.","10..")
            .pair(6,10,BONE,"5","3");
        tiny("imp",new Ramp(0x731019,0xe1452e,0xffab58))
            .pair(3,1,BONE,"4","53","364",".341")
            .pair(1,6,RUBY,"244","453",".43","..1").pair(5,10,BONE,"5","2");
        large("emberhorn_archfiend",new Ramp(0x1f1016,0x6d2226,0xd64936))
            .pair(0,2,HORN,".2","263","2663",".24432","..221")
            .pair(1,0,EMBER,"5.","64","572","254")
            .pair(5,1,EMBER,"4","53","342")
            .band(INK,10,11)
            .draw(5,9,GOLD,"..76..",".4444.","..43..");
        egg("naamah",new Ramp(0x173f4d,0x4da2a3,0xb0efe4))
            .band(NAVY,2,6).band(NAVY,11,14)
            .pair(0,0,TEAL,"..7",".64","35..6","243.4",".3533","..123")
            .pair(0,6,TEAL,"..6",".55","23",".1")
            .pair(3,4,GOLD,"54","4554")
            .draw(5,4,GOLD,"..55..","665543","..43")
            .draw(7,2,BONE,"76","54").draw(7,5,ICE,"65")
            .draw(6,11,TEAL,".65.","4532",".21.");
        large("ironbound_sentinel",STEEL).band(new Ramp(0x162538,0x355276,0x748eb7),11,14)
            .draw(3,6,BIRD,"4333333332","1111111111")
            .draw(5,7,ICE,"65..64")
            .draw(7,5,SNOW,"75","63","51")
            .draw(5,9,BRASS,".6544.","576542","254332",".2111.")
            .draw(7,11,GOLD,"65","43");

        // Forest and garden.
        large("ent",WOOD)
            .band(LEAF,1,5)
            .pair(1,4,LEAF,"..66",".563","3433","12.2")
            .draw(5,3,LEAF,".87","663","43")
            .draw(9,0,WOOD,"..4","253","53","3")
            .pair(4,8,HORN,"4.",".3","33","3.","2.");
        large("bramble_colossus",new Ramp(0x281916,0x654133,0xb47546))
            .band(new Ramp(0x172214,0x435d23,0x8db13f),4,7)
            .pair(0,3,WOOD,"3","65","354",".242","..221")
            .pair(0,3,CREAM,"5","34")
            .draw(4,1,ROOT,"..5553","2477552","3566543","2454432")
            .draw(4,1,LEAF,".31","..3","..42","..23")
            .draw(10,0,WOOD,"23","46","25","13")
            .pair(5,11,BONE,"6","5","1");
        egg("thorned_pursuer",new Ramp(0x250e14,0x5d2a25,0xb55538))
            .pair(2,0,HORN,".3.",".4.","34.",".35","..34","...32")
            .pair(1,7,LEAF,".4","253",".43","..23")
            .band(LEAF,10,11)
            .draw(6,10,RUBY,".42.","5732","2421",".10.");
        small("mandrake",ROOT)
            .draw(2,2,LEAF,".22........2","3564......53",".6543....653","..2453.2531.","...2234431..")
            .draw(6,0,LEAF,"..4.",".663","4573","3572",".54.",".32.")
            .draw(5,9,HORN,"..32..",".43...","3.31.3","..2..2");
        small("dreamroot",WOOD)
            .band(LEAF,4,7)
            .draw(3,1,new Ramp(0x5c366f,0xb476d1,0xffd5ff),".4......3.","465.55.653","3687765741",".36676431.","..234533..")
            .draw(6,4,GOLD,".85.","4532")
            .pair(3,6,LEAF,".64","56","32","1");
        small("toad",new Ramp(0x283314,0x648632,0xadc94b))
            .patch(CREAM,3,8,"..........",".########.","##########",".########.","..######..","...####...")
            .pair(3,3,LEAF,"233.","5752","3521")
            .pair(4,4,GOLD,"65")
            .draw(3,8,new Ramp(0x18250f,0x486323,0x829b4c),"2355443321",".11111110.");
        small("parasytic_louse",new Ramp(0x252014,0x696142,0xd2b679))
            .pair(2,5,new Ramp(0x231d13,0x535034,0xa6a45e),"..14",".342","142.","13..","132","..2")
            .pair(4,2,HORN,"2","35",".3",".23")
            .pair(4,2,LEAF,"7","5")
            .draw(5,8,new Ramp(0x291f15,0x776b3b,0xe9da8c),"365443","333222")
            .pair(5,11,BONE,"4");

        // Illusions. Light glints follow the edge of each decoy.
        egg("illusion_zombie",new Ramp(0x102c30,0x4a7a55,0x92cfa5))
            .band(new Ramp(0x143945,0x2697a3,0x7be5e4),11,13).band(VOID,14,14)
            .patch(new Ramp(0x142c33,0x345948,0x7fb49a),3,4,"..###..##","###.####",".#....##")
            .draw(4,4,ICE,"..5",".6","4")
            .draw(10,9,TEAL,".6","5");
        egg("illusion_creeper",new Ramp(0x082b31,0x188454,0x73db95))
            .patch(TEAL,3,3,"....##","...###.","...#..##","..#....#","##....##","##.....##",".#.....#")
            .draw(5,7,new Ramp(0x05212b,0x084c46,0x347b66),"....","..11..",".2221.","012210","01..10","0....0")
            .draw(4,4,ICE,"..5",".6","4");
        small("illusion_spider",new Ramp(0x080d17,0x262943,0x686e8d))
            .pair(0,6,VOID,"..22",".352",".32.","23..","2...","1...")
            .pair(1,10,VOID,".22","34.","2..","1..")
            .pair(0,11,ICE,"5").pair(5,9,ICE,"56")
            .draw(5,5,ICE,".5","4");

        // Familiars, steeds and beasts.
        small("familiar_cat",new Ramp(0x0f0b17,0x2c2135,0x71506c))
            .pair(2,1,INK,"11","252","2652","3632","13")
            .pair(3,3,new Ramp(0x602e45,0xb77679,0xd9989e),"31","2")
            .band(BONE,9,11).band(BRASS,12,12)
            .draw(7,9,HORN,"42").draw(7,12,GOLD,"76","42");
        small("spectral_familiar",new Ramp(0x15283f,0x2e8594,0x8df6fe))
            .pair(2,0,TEAL,"3","55","464",".451",".153","..2")
            .pair(2,0,ICE,"7","54")
            .draw(6,4,ICE,".65.","7875",".53.")
            .draw(6,9,TEAL,"6775",".31.")
            .band(ICE,11,12);
        tiny("hex_bat",new Ramp(0x190f23,0x4b2c53,0xbe65b1))
            .pair(2,2,DUSK,"11","242","365","2541","13")
            .pair(3,4,AMETHYST,"42","4")
            .pair(0,7,DUSK,"..24",".354","2321","121","1")
            .pair(6,10,SNOW,"5");
        small("owl",new Ramp(0x331c15,0x764b2f,0xd69455))
            .patch(CREAM,3,5,"..##..##..",".########.","##########","##########",".########.",".########.","..######..","...####...")
            .pair(3,2,WOOD,"3","42","364","2452",".134")
            .draw(6,8,BRASS,".55.","3662",".42.",".21.")
            .pair(5,11,BONE,"1");
        egg("nightmare",new Ramp(0x100d21,0x28233e,0x65538c))
            .pair(3,1,VOID,"2","43","342","253")
            .draw(6,0,new Ramp(0x3a2054,0x9763d5,0xe9bdff),".41.",".65.","684.","5642",".53.",".42.")
            .draw(5,9,VOID,".3532.","255431","242121",".2110.")
            .pair(5,10,AMETHYST,"4");
        egg("pale_steed",new Ramp(0x385465,0xb7d2d4,0xffffff))
            .pair(3,1,SNOW,"3","65","46","25")
            .draw(7,2,STEEL,"532","43","3")
            .pair(4,7,STEEL,"22","32",".2")
            .draw(5,9,SNOW,".5532.","366542","255432",".2221.")
            .pair(6,10,STEEL,"1");
        small("storm_simian",WOOD).band(new Ramp(0x152331,0x334c65,0x6683a8),3,6)
            .pair(1,6,WOOD,".22","364","453","232",".1")
            .draw(6,0,ICE,"..5.",".66.","5784",".452",".32.")
            .draw(5,9,ROOT,".5554.","487564","255431")
            .band(ICE,12,12);

        // Hooded shades and magical constructs.
        ghast("echo_shade",new Ramp(0x0b1723,0x235060,0x669797),new Ramp(0x417175,0xc1dfdb,0xf1ffff))
            .pair(2,7,TEAL,".4","35","3","24",".2")
            .draw(6,7,INK,"2..2","1..1").band(TEAL,11,11);
        small("lost_soul",new Ramp(0x2b233f,0x756794,0xd8c8fd))
            .patch(VOID,4,6,".######.","########","########",".######.")
            .draw(6,7,MOON,"6..6","4..4")
            .draw(5,11,MOON,"..77..",".4674.","..34..")
            .draw(7,10,GOLD,"53")
            .draw(3,10,MOON,"5","3");
        ghast("spectre",new Ramp(0x140c24,0x492657,0xae6cc3),INK)
            .draw(5,0,DUSK,".22","363","3321","..2")
            .pair(2,8,AMETHYST,"2","54",".35","..13")
            .draw(6,7,AMETHYST,"8..8")
            .draw(6,11,AMETHYST,".43.","5252",".31.");
        ghast("spirit",new Ramp(0x195560,0x62c7c2,0xf5ffe9),TEAL)
            .pair(3,1,ICE,"4","65",".43")
            .pair(5,6,SNOW,"5","4","4","3")
            .draw(6,10,CREAM,".53.","5663",".32.");
        small("poltergeist",new Ramp(0x154333,0x5ac184,0xc7ffc3))
            .draw(6,0,new Ramp(0x234738,0x46a767,0xb8ffc0),"..4",".56","4651","32")
            .pair(4,7,new Ramp(0x05262b,0x23704c,0x9df698),"32",".22","..31")
            .draw(6,10,TEAL,"3212","..1.");
        large("eldritch_watcher",new Ramp(0x0c312f,0x28796d,0x8bdfab))
            .pair(0,3,TEAL,"2","35",".252","..24")
            .pair(1,4,GOLD,"5","31")
            .draw(3,6,GOLD,"..666543..",".78765553.","3766554432",".5654433..","..34332...")
            .draw(6,6,BIRD,".21.","3221","2110","2110",".01.")
            .draw(6,6,CREAM,"65");
        small("umbral_sigil",new Ramp(0x1d1432,0x423463,0x9376b7))
            .pair(2,3,AMETHYST,"32","442","..2")
            .pair(2,8,TEAL,"44","55")
            .draw(4,5,INK,"...32...","..3552..",".353232.","25322131",".331122.","..2111..","...10...")
            .draw(6,7,ICE,".66.","5873",".43.");
    }
}
