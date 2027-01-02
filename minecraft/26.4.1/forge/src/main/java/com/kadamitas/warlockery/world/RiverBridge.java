package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.world.VillageRiverPort.Channel;
import com.kadamitas.warlockery.world.VillageRiverPort.Site;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;

/** Twin gatehouses with one continuous three-block-wide route over the water. */
final class RiverBridge {
    private final ServerLevel level;
    private final VillageWallSurvey terrain;
    private final Site site;
    private final Channel river;
    private final RiverWorks plan;
    private final Random random;

    RiverBridge(ServerLevel level, VillageWallSurvey terrain, Site site) {
        this.level = level;
        this.terrain = terrain;
        this.site = site;
        river = site.river();
        plan = new RiverWorks(level, terrain, river);
        random = new Random(level.getSeed() ^ river.origin().asLong());
    }

    boolean build(Set<BlockPos> route) {
        for (int z = site.first(); z <= site.last(); z++) span(z);
        gatehouse(-3);
        gatehouse(river.span() + 2);
        if (!plan.build(route)) return false;
        RiverWharf.decorate(level, terrain, site, route);
        return true;
    }

    private Block stone() {
        return switch (random.nextInt(12)) {
            case 0 -> Blocks.MOSSY_STONE_BRICKS;
            case 1 -> Blocks.CRACKED_STONE_BRICKS;
            case 2 -> Blocks.ANDESITE;
            default -> Blocks.STONE_BRICKS;
        };
    }

    private int arch(int distance) {
        double fraction = Math.max(0, 1.0 - (2.0 * distance / (river.span() - 1)));
        int rise = site.deck() - river.water() - 4;
        return site.deck() - 1 - (int) Math.round(rise * fraction * fraction);
    }

    private void span(int z) {
        int bank = Math.min(z, river.span() - 1 - z);
        int floor = site.pavement(z);
        Direction uphill = z < river.span() / 2 ? river.across() : river.across().getOpposite();
        for (int x = -2; x <= 2; x++) {
            boolean edge = Math.abs(x) == 2;
            if (bank <= 0) {
                plan.footing(x, floor, z, edge ? stone() : Blocks.STONE_BRICKS);
            } else {
                int bottom = arch(bank);
                for (int y = bottom; y < floor; y++) {
                    plan.put(x, y, z, edge ? (y == bottom ? Blocks.CHISELED_STONE_BRICKS : stone()) : Blocks.STONE_BRICKS);
                }
                if (edge && bank == Math.max(2, river.span() / 3)) {
                    plan.put(x, bottom - 1, z, Blocks.IRON_CHAIN);
                    plan.lantern(x, bottom - 2, z, site.violet());
                } else if (arch(bank - 1) < bottom) {
                    plan.stair(x, bottom - 1, z, Blocks.POLISHED_DEEPSLATE_STAIRS, uphill.getOpposite(), true);
                }
            }
            if (bank > -3 || edge) plan.put(x, floor, z, Blocks.POLISHED_DEEPSLATE);
            else plan.stair(x, floor, z, Blocks.POLISHED_DEEPSLATE_STAIRS, uphill, false);
            plan.pillar(x, floor + 1, floor + 4, z, Blocks.AIR);
            if (edge) {
                boolean lamp = Math.floorMod(z - river.span() / 2, 4) == 0;
                plan.put(x, floor + 1, z, lamp ? Blocks.DEEPSLATE_BRICKS : Blocks.POLISHED_DEEPSLATE_SLAB);
                if (lamp) plan.put(x, floor + 2, z, Blocks.LANTERN);
            }
        }
    }

    private void gatehouse(int center) {
        int floor = site.deck();
        int gallery = floor + 5;
        int roof = gallery + 5;
        for (int x = -4; x <= 4; x++) {
            for (int dz = -4; dz <= 4; dz++) {
                int r = (int) Math.round(Math.hypot(x, dz));
                if (r > 4) continue;
                int z = center + dz;
                int walk = site.pavement(z);
                if (Math.abs(x) >= 2) {
                    plan.footing(x, walk, z, stone());
                    plan.put(x, walk, z, Blocks.POLISHED_DEEPSLATE);
                }
                // The full width of the road remains clear under the masonry lintel,
                // including the first descending steps on the landward side.
                boolean passage = Math.abs(x) <= 1;
                for (int y = walk + 1; y < roof; y++) {
                    Block block = Blocks.AIR;
                    if (y == gallery) block = r == 4 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.SPRUCE_PLANKS;
                    else if (r == 4 && (!passage || y > floor + 3)) {
                        boolean window = x == 0 || dz == 0 || Math.abs(x) == Math.abs(dz);
                        if (window && y > gallery + 1 && y < roof - 1) {
                            block = Math.abs(x) == Math.abs(dz) ? Blocks.OCHRE_FROGLIGHT : Blocks.GLASS;
                        }
                        else if (window && x != 0 && y >= walk + 2 && y <= walk + 3) block = Blocks.GLASS;
                        else if (y == roof - 1 || y == gallery - 1) block = Blocks.POLISHED_BLACKSTONE_BRICKS;
                        else if (Math.min(Math.abs(x), Math.abs(dz)) == 2) block = Blocks.DEEPSLATE_BRICKS;
                        else block = stone();
                    } else if (y > gallery && r == 3 && Math.abs(x) == 2 && Math.abs(dz) == 2) {
                        block = Blocks.DARK_OAK_LOG;
                    }
                    plan.put(x, y, z, block);
                }
            }
        }
        // The ladder is on a level landing beside the road. Fixed stone backing,
        // with an opening in the gallery and free space to step off at the top.
        for (int y = floor + 1; y <= gallery; y++) {
            plan.put(4, y, center, Blocks.DEEPSLATE_BRICKS);
            plan.put(3, y, center, Blocks.LADDER.defaultBlockState()
                .setValue(LadderBlock.FACING, river.across().getClockWise()));
        }
        plan.put(-3, floor + 1, center, Blocks.CRAFTING_TABLE);
        plan.lantern(-2, gallery - 1, center, false);
        plan.lantern(0, roof - 1, center, false);
        for (int side : new int[]{-1, 1}) {
            plan.put(0, gallery + 1, center + side * 3, Blocks.LANTERN);
            Direction outward = side == 1 ? river.across().getCounterClockWise() : river.across().getClockWise();
            for (int end : new int[]{-4, 4}) {
                plan.stair(side, floor + 3, center + end, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, outward, true);
            }
            // Light the stonework from recessed slit windows above the waterline.
            for (int i : new int[]{-1, 1}) {
                int wall = side * 4;
                plan.put(wall, floor - 5, center + i, Blocks.CHISELED_STONE_BRICKS);
                plan.put(wall, floor - 4, center + i, Blocks.OCHRE_FROGLIGHT);
                plan.put(wall, floor - 3, center + i, Blocks.STAINED_GLASS.yellow());
                plan.put(wall, floor - 2, center + i, Blocks.DEEPSLATE_BRICKS);
            }
            pennant(side, center);
        }
        spire(center, roof);
    }

    private void pennant(int side, int z) {
        int top = site.deck() + 5;
        plan.put(side * 5, top + 1, z, Blocks.CHISELED_DEEPSLATE);
        for (int i = -1; i <= 1; i++) {
            plan.put(side * 5, top, z + i, Blocks.POLISHED_BLACKSTONE_BRICKS);
            plan.put(side * 5, top - 1, z + i, site.violet() ? Blocks.WOOL.purple() : Blocks.WOOL.red());
            plan.put(side * 5, top - 2, z + i, i == 0 ? Blocks.WOOL.yellow() :
                (site.violet() ? Blocks.WOOL.purple() : Blocks.WOOL.red()));
        }
        plan.put(side * 5, top - 3, z, site.violet() ? Blocks.WOOL.purple() : Blocks.WOOL.red());
        plan.lantern(side * 5, top - 4, z, site.violet());
    }

    private void spire(int center, int roof) {
        for (int h = 0; h < 13; h++) {
            int radius = (int) Math.round(5.5 * Math.pow(1.0 - h / 13.0, 1.63));
            for (int x = -radius; x <= radius; x++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.hypot(x, dz) > radius + 0.4) continue;
                    boolean rib = h == 0 || h == 2 || x == 0 || dz == 0 || Math.abs(x) == Math.abs(dz);
                    Block tiles = site.violet() ? (random.nextInt(5) == 0 ? Blocks.CRIMSON_PLANKS
                        : Blocks.DYED_TERRACOTTA.purple()) : Blocks.WARPED_PLANKS;
                    plan.put(x, roof + h, center + dz, rib ? Blocks.POLISHED_BLACKSTONE_BRICKS : tiles);
                }
            }
        }
        int cap = roof + 13;
        plan.put(0, cap, center, Blocks.HONEYCOMB_BLOCK);
        plan.pillar(0, cap + 1, cap + 3, center, Blocks.DARK_OAK_FENCE);
        for (int i = 1; i <= 5; i++) {
            int top = cap + (i < 4 ? 3 : 2);
            plan.put(i, top, center, Blocks.WOOL.red());
            if (i != 4) plan.put(i, top - 1, center, Blocks.WOOL.orange());
        }
    }
}
