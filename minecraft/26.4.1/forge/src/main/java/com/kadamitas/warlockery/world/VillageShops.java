package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.ModVillagers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Furnished plots. Positive z faces the street, positive x is the visitor's right. */
final class VillageShops {
    enum Kind { APOTHECARY, BOOKSHOP, HUT, KEEP }

    private final ServerLevel level;
    private final BlockPos center;
    private final Direction front;
    private final Direction right;
    private final VillageStyle style;

    VillageShops(ServerLevel level, BlockPos center, Direction front, VillageStyle style) {
        this.level = level;
        this.center = center;
        this.front = front;
        this.right = front.getCounterClockWise();
        this.style = style;
    }

    static boolean build(ServerLevel level, BlockPos center, Direction front, Kind kind, VillageStyle style) {
        VillageShops plot = new VillageShops(level, center, front, style);
        return switch (kind) {
            case APOTHECARY -> plot.apothecary();
            case BOOKSHOP -> plot.bookshop();
            case HUT -> plot.hut();
            case KEEP -> plot.keep();
        };
    }

    BlockPos at(int x, int y, int z) {
        return center.relative(right, x).relative(front, z).above(y);
    }

    void put(int x, int y, int z, Block block) {
        put(x, y, z, block.defaultBlockState());
    }

    void put(int x, int y, int z, BlockState state) {
        BlockPos pos = at(x, y, z);
        if (state.hasProperty(BlockStateProperties.NORTH)) {
            state = Block.updateFromNeighbourShapes(state, level, pos);
        }
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    void line(int x, int y, int z, int endX, int endY, int endZ, BlockState state) {
        for (int dx = x; dx <= endX; dx++) {
            for (int dy = y; dy <= endY; dy++) {
                for (int dz = z; dz <= endZ; dz++) put(dx, dy, dz, state);
            }
        }
    }

    static BlockState face(BlockState state, Direction facing) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    private BlockState beam(Direction direction) {
        return style.log().setValue(BlockStateProperties.AXIS, direction.getAxis());
    }

    private void lantern(int x, int y, int z) {
        put(x, y, z, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
    }

    private void shell(int width, int back, int height, boolean stone) {
        for (int x = -width; x <= width; x++) {
            for (int z = -back; z <= 3; z++) {
                boolean side = Math.abs(x) == width;
                boolean end = z == -back || z == 3;
                if (!side && !end) continue;
                for (int y = 0; y < height; y++) {
                    if (x == 0 && z == 3 && y < 2) continue;
                    BlockState state = style.wall();
                    if (side && end) state = stone ? style.trim() : style.log();
                    else if (y == 0) state = style.trim();
                    else if (y == 3 || y == height - 1) state = beam(side ? front : right);
                    else if (!stone && end) state = style.planks();
                    put(x, y, z, state);
                }
            }
        }
        BlockState door = face(style.door(), front.getOpposite());
        put(0, 0, 3, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        put(0, 1, 3, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    /** A ridge running toward the street on the shop, across the street on the two-storey library. */
    private void gable(int eave, boolean across) {
        Direction slope = across ? front : right;
        for (int run = -4; run <= 4; run++) {
            int rise = Math.min(9, eave + 4 - Math.abs(run));
            BlockState top = run == 0 ? style.roof() :
                face(style.stairs(), run < 0 ? slope : slope.getOpposite());
            for (int along = -4; along <= 4; along++) {
                int x = across ? along : run;
                int z = across ? run : along;
                // Close the diagonal between stair courses and fasten the slope to the wall plate.
                if (rise > eave) put(x, rise - 1, z, style.planks());
                put(x, rise, z, top);
                if (Math.abs(along) == 3 && Math.abs(run) < 4) {
                    line(x, eave, z, x, rise - 1, z, run == 0 ? style.log() : style.planks());
                }
            }
        }
    }

    void bed(int x, int y, int z, Block bed) {
        BlockState state = face(bed.defaultBlockState(), front.getOpposite());
        put(x, y, z, state.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
        put(x, y, z + 1, state.setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
    }

    private void loft(int y, int radius) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x == 2 && z == -1) continue;
                put(x, y, z, radius == 2 ? style.planks() : style.trim());
            }
        }
        line(2, y - 3, -1, 2, y, -1, face(Blocks.LADDER.defaultBlockState(), right.getOpposite()));
    }

    private static ItemStack wares(String id, int count) {
        return new ItemStack(ModItems.ALL.get(id).get(), count);
    }

    private void stock(int x, int y, int z, Direction facing, ItemStack... wares) {
        put(x, y, z, face(Blocks.CHEST.defaultBlockState(), facing));
        if (level.getBlockEntity(at(x, y, z)) instanceof ChestBlockEntity chest) {
            for (int i = 0; i < wares.length; i++) chest.setItem((4 + i * 7) % 27, wares[i]);
        }
    }

    private void claim(Villager villager, MemoryModuleType<GlobalPos> memory, BlockPos pos) {
        level.getPoiManager().take(type -> true, (type, site) -> site.equals(pos), pos, 1)
            .ifPresent(site -> villager.getBrain().setMemory(memory, GlobalPos.of(level.dimension(), site)));
    }

    boolean shopkeeper(ResourceKey<VillagerProfession> profession, BlockPos job, BlockPos home) {
        Villager villager = EntityTypes.VILLAGER.spawn(level, center, EntitySpawnReason.STRUCTURE);
        if (villager == null) return false;
        VillagerData data = villager.getVillagerData().withProfession(level.registryAccess(), profession);
        if (profession.equals(ModVillagers.WARLOCK_KEY)) {
            // The resident apothecary has a complete catalogue. Recruited Warlocks still level normally.
            villager.setVillagerData(data.withLevel(VillagerData.MAX_VILLAGER_LEVEL));
            villager.setVillagerXp(VillagerData.getMinXpPerLevel(VillagerData.MAX_VILLAGER_LEVEL));
            villager.setOffers(apothecaryOffers());
        } else {
            villager.setVillagerData(data);
        }
        villager.setPersistenceRequired();
        villager.refreshBrain(level);
        claim(villager, MemoryModuleType.JOB_SITE, job);
        claim(villager, MemoryModuleType.HOME, home);
        return true;
    }

    private static MerchantOffers apothecaryOffers() {
        MerchantOffers offers = new MerchantOffers();
        // The original merchant merged ingredient subtypes and kept the least expensive one.
        offers.add(sell(1, wares("ingredient_bat_wool", 3)));
        offers.add(sell(5, wares("garlic", 1)));
        offers.add(sell(7, new ItemStack(Items.POPPY, 5)));
        offers.add(sell(8, new ItemStack(Items.SLIME_BALL)));
        offers.add(sell(3, new ItemStack(Items.CLAY_BALL, 5)));
        return offers;
    }

    private static MerchantOffer sell(int emeralds, ItemStack result) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), result, 7, 0, 0.0F);
    }

    private boolean apothecary() {
        shell(3, 3, 4, false);
        gable(4, false);
        line(-3, 3, 0, 3, 3, 0, beam(right));
        lantern(0, 2, 0);

        // A striped awning, potted herbs and a green cross set into the gable.
        for (int x = -3; x <= 3; x++) put(x, 3, 4, x % 2 == 0 ? Blocks.WOOL.green() : Blocks.WOOL.white());
        for (int sign : new int[] {-1, 1}) {
            line(3 * sign, 0, 4, 3 * sign, 2, 4, style.fence());
            lantern(sign, 2, 4);
            put(2 * sign, 0, 4, style.trim());
            put(2 * sign, 1, 4, sign < 0 ? Blocks.POTTED_FERN : Blocks.POTTED_AZURE_BLUET);
            line(2 * sign, 1, 3, 2 * sign, 2, 3, Blocks.STAINED_GLASS_PANE.lime().defaultBlockState());
            put(sign, 1, 3, style.log());
            put(sign, 2, 3, style.log());
            line(3 * sign, 1, 0, 3 * sign, 2, 1, Blocks.GLASS_PANE.defaultBlockState());
        }
        line(-1, 5, 3, 1, 5, 3, Blocks.DYED_TERRACOTTA.green().defaultBlockState());
        line(0, 4, 3, 0, 6, 3, Blocks.DYED_TERRACOTTA.green().defaultBlockState());
        put(0, 5, 3, Blocks.SHROOMLIGHT);
        put(0, 0, -2, ModBlocks.ALL.get("distilleryidle").get());
        put(-1, 0, -2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
        put(1, 0, -2, style.planks());
        put(1, 1, -2, Blocks.BREWING_STAND);
        bed(-2, 0, -2, Blocks.BED.green());
        line(-2, 0, 1, -1, 0, 1, style.planks());
        put(-2, 1, 1, Blocks.POTTED_RED_MUSHROOM);
        put(2, 0, -1, face(Blocks.CHEST.defaultBlockState(), right.getOpposite()));
        LandmarkEncounters.apothecary(level, at(2, 0, -1));
        var nami = ModEntities.NAMI.get().spawn(level, at(1, 0, 1), EntitySpawnReason.STRUCTURE);
        if (nami != null) nami.setPersistenceRequired();
        return shopkeeper(ModVillagers.WARLOCK_KEY, at(0, 0, -2), at(-2, 0, -2));
    }

    private boolean bookshop() {
        shell(3, 3, 6, false);
        gable(6, true);
        loft(3, 2);
        for (int sign : new int[] {-1, 1}) {
            line(3 * sign, 0, 4, 3 * sign, 3, 4, style.log());
            line(3 * sign, 1, 0, 3 * sign, 2, 1, Blocks.GLASS_PANE.defaultBlockState());
            line(3 * sign, 4, 0, 3 * sign, 5, 1, Blocks.STAINED_GLASS_PANE.yellow().defaultBlockState());
            put(3 * sign, 7, 0, Blocks.STAINED_GLASS.yellow());
            line(sign * 2, 1, 3, sign * 2, 2, 3, Blocks.GLASS_PANE.defaultBlockState());
            put(sign, 1, 3, Blocks.BOOKSHELF);
            put(sign, 2, 3, style.accent());
            line(sign * 2, 4, 3, sign * 2, 5, 3, style.log());
            lantern(sign, 2, 2);
        }
        line(-2, 3, 4, 2, 3, 4, beam(right));
        line(-2, 4, 4, 2, 4, 4, style.fence());
        line(-1, 4, 3, 1, 5, 3, Blocks.STAINED_GLASS_PANE.yellow().defaultBlockState());
        lantern(-2, 2, 4);
        lantern(2, 2, 4);
        line(-2, 0, -2, 2, 2, -2, Blocks.BOOKSHELF.defaultBlockState());
        put(0, 1, -2, face(Blocks.CHISELED_BOOKSHELF.defaultBlockState(), front));
        if (level.getBlockEntity(at(0, 1, -2)) instanceof ChiseledBookShelfBlockEntity display) {
            for (int slot : new int[] {0, 1, 3, 5}) display.setItem(slot, new ItemStack(Items.BOOK));
        }
        put(-1, 0, -1, face(Blocks.LECTERN.defaultBlockState(), front));
        bed(2, 0, 1, Blocks.BED.red());
        stock(-2, 0, 0, right, wares("vampirebook", 1), wares("ingredient_vbook_page", 2),
            wares("ingredient_book_circle_magic", 1), wares("ingredient_book_herbology", 1),
            wares("ingredient_book_wands", 1), wares("ingredient_book_infusions", 1), new ItemStack(Items.PAPER, 5),
            wares("ingredient_book_getting_started", 1), wares("ingredient_book_worlds", 1),
            wares("ingredient_book_villages", 1), wares("ingredient_book_creatures", 1),
            wares("ingredient_book_satchel", 1));

        // The ladder rises through the reading room floor, beside the back shelves.
        line(-2, 4, -2, 2, 5, -2, Blocks.BOOKSHELF.defaultBlockState());
        line(-2, 4, 1, -1, 4, 1, style.planks());
        put(-2, 5, 1, Blocks.POTTED_FERN);
        put(-1, 4, 0, face(style.stairs(), front.getOpposite()));
        line(-2, 7, 0, 2, 7, 0, beam(right));
        lantern(0, 6, 0);
        return shopkeeper(VillagerProfession.LIBRARIAN, at(-1, 0, -1), at(2, 0, 1));
    }

    private boolean hut() {
        shell(2, 2, 4, false);
        // A wide brim, a band of purple clay and a crooked tip above the hearth.
        for (int tier = 0; tier < 3; tier++) {
            int radius = 3 - tier;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius + 1; z++) {
                    boolean side = Math.abs(x) == radius;
                    boolean end = z == -radius || z == radius + 1;
                    if (!side && !end) continue;
                    Direction rise = side ? (x < 0 ? right : right.getOpposite()) : (z < 0 ? front : front.getOpposite());
                    BlockState roof = tier == 1 ? Blocks.DYED_TERRACOTTA.purple().defaultBlockState()
                        : side && end ? style.roof() : face(style.stairs(), rise);
                    if (tier == 2) put(x, 4, z, style.planks());
                    put(x, 3 + tier, z, roof);
                }
            }
        }
        line(0, 5, 0, 0, 5, 1, beam(front));
        line(0, 6, 0, 0, 7, 1, style.roof());
        put(-1, 7, 0, style.roof());
        put(-1, 8, 0, style.slab());
        put(-2, 7, 0, style.slab());
        put(0, 4, 3, Blocks.GLAZED_TERRACOTTA.yellow());
        line(2, 3, -1, 2, 6, -1, style.trim());
        put(2, 7, -1, Blocks.CAMPFIRE);
        for (int sign : new int[] {-1, 1}) {
            put(sign, 1, 3, Blocks.STAINED_GLASS_PANE.purple());
            put(sign * 2, 2, 0, Blocks.GLASS_PANE);
            line(2 * sign, 0, 4, 2 * sign, 2, 4, style.fence());
            put(sign, 3, 4, style.roof());
            lantern(sign, 2, 4);
            herbBed(sign, sign < 0 ? "belladonna" : "snowbell", sign < 0 ? "wolfsbane" : "mandrake");
        }
        line(-2, 3, 1, 2, 3, 1, beam(right));
        lantern(0, 2, 1);
        put(-1, 0, -1, Blocks.MAGMA_BLOCK);
        put(-1, 1, -1, ModBlocks.ALL.get("cauldron").get());
        put(1, 0, -1, ModBlocks.ALL.get("alchemical_oven").get());
        bed(-1, 0, 1, Blocks.BED.purple());
        stock(1, 0, 1, right.getOpposite(), wares("ingredient_book_oven", 1), wares("ingredient_clay_jar", 3),
            wares("seedsmandrake", 2), wares("ingredient_dog_tongue", 1), new ItemStack(Items.COAL, 4));
        if (ModEntities.ALL.get("circle_mage").get().spawn(level, center, EntitySpawnReason.STRUCTURE) instanceof Mob mage) {
            mage.setPersistenceRequired();
            return true;
        }
        return false;
    }

    private void herbBed(int sign, String first, String second) {
        int x = sign * 3;
        line(4 * sign, 0, -2, 4 * sign, 0, 2, style.trim());
        for (int z : new int[] {-1, 1}) {
            put(x, 0, 2 * z, style.trim());
            put(x, 0, z, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
            put(x, 1, z, ModBlocks.ALL.get(z < 0 ? first : second).get().defaultBlockState()
                .setValue(BlockStateProperties.AGE_7, z < 0 ? 6 : 4));
        }
        put(x, 0, 0, style.slab().setValue(BlockStateProperties.WATERLOGGED, true));
    }

    private boolean keep() {
        shell(3, 3, 6, true);
        loft(3, 2);
        loft(6, 4);
        for (int sign : new int[] {-1, 1}) {
            for (int corner : new int[] {-3, 3}) {
                line(4 * sign, 0, corner, 4 * sign, 5, corner, style.trim());
                line(corner, 0, 4 * sign, corner, 5, 4 * sign, style.trim());
            }
            line(sign, 0, 4, sign, 2, 4, style.trim());
            line(sign, 3, 4, sign, 4, 4, style.accent());
            put(2 * sign, 2, 4, face(Blocks.WALL_BANNER.blue().defaultBlockState(), front));
            line(3 * sign, 1, 1, 3 * sign, 2, 1, Blocks.IRON_BARS.defaultBlockState());
            put(3 * sign, 4, 1, Blocks.IRON_BARS);
            put(2 * sign, 4, 3, Blocks.IRON_BARS);
            put(2 * sign, 4, -3, Blocks.IRON_BARS);
            for (int i = -4; i <= 4; i++) {
                line(4 * sign, 7, i, 4 * sign, i % 2 == 0 ? 8 : 7, i, style.wall());
                line(i, 7, 4 * sign, i, i % 2 == 0 ? 8 : 7, 4 * sign, style.wall());
            }
            put(4 * sign, 9, 4, Blocks.LANTERN);
            put(4 * sign, 9, -4, Blocks.LANTERN);
        }
        put(0, 3, 4, style.trim());
        lantern(0, 2, 4);
        lantern(0, 2, 0);
        lantern(0, 5, 0);
        put(0, 0, -2, face(Blocks.GRINDSTONE.defaultBlockState(), front)
            .setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
        put(-2, 0, 0, face(Blocks.CHIPPED_ANVIL.defaultBlockState(), right));
        bed(-2, 0, -2, Blocks.BED.blue());
        stock(-2, 4, -2, front, new ItemStack(Items.GOLDEN_HELMET), new ItemStack(Items.GOLDEN_CHESTPLATE),
            new ItemStack(Items.GOLD_INGOT, 1 + level.getRandom().nextInt(4)), new ItemStack(Items.GOLD_NUGGET, 8),
            new ItemStack(Items.IRON_SWORD));
        // Keep the aisle and the smith's spawn clear between the two pairs of guards.
        for (int side : new int[] {-1, 1}) {
            SettlementFortificationRuntime.spawnLookout(level, at(side, 0, -1));
            SettlementFortificationRuntime.spawnLookout(level, at(side, 0, 1));
            SettlementFortificationRuntime.spawnLookout(level, at(side * 2, 7, 1));
        }
        return shopkeeper(VillagerProfession.WEAPONSMITH, at(0, 0, -2), at(-2, 0, -2));
    }
}
