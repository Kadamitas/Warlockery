package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.world.VillageDistrictData.District;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import org.jspecify.annotations.Nullable;

import static com.kadamitas.warlockery.world.VillageShops.face;

/** A stone village church with a street-facing bell tower and a resident cleric. */
final class VillageChurch {
    private final VillageShops plot;
    private final VillageStyle style;
    private final Direction front;
    private final Direction right;

    private VillageChurch(ServerLevel level, VillageLots.Site site, VillageStyle style) {
        this.style = style;
        front = site.front();
        right = front.getCounterClockWise();
        plot = new VillageShops(level, site.center(), front, style);
    }

    static @Nullable BlockPos existing(StructureStart start) {
        // The original temple is still the village's church if a player repurposed its interior.
        for (var piece : start.getPieces()) {
            if (!(piece instanceof PoolElementStructurePiece pool)
                || !(pool.getElement() instanceof SinglePoolElement element)) continue;
            String path;
            try {
                path = element.getTemplateLocation().getPath();
            } catch (RuntimeException inlineTemplate) {
                continue;
            }
            String name = path.substring(path.lastIndexOf('/') + 1);
            if (name.contains("temple") || name.contains("church") || name.contains("cleric")) {
                return piece.getBoundingBox().getCenter();
            }
        }
        return null;
    }

    static @Nullable BlockPos place(ServerLevel level, StructureStart start, BlockPos center,
                                    VillageStyle style, @Nullable District previous) {
        BlockPos temple = existing(start);
        if (temple != null) return temple;
        var site = VillageLots.prepareSite(level, start, center, style, previous);
        if (site == null) return null;
        var church = new VillageChurch(level, site, style);
        church.nave();
        church.tower();
        church.furnish();
        return site.center();
    }

    private void nave() {
        plot.line(-3, -1, -3, 3, -1, 3, style.wall());
        plot.line(0, -1, -2, 0, -1, 4, style.trim());
        for (int side : new int[] {-1, 1}) {
            int edge = 3 * side;
            plot.line(edge, 0, -3, edge, 3, 3, style.wall());
            plot.line(-3, 0, edge, 3, 3, edge, style.wall());
        }
        BlockState glass = switch (style) {
            case BADLANDS, DESERT, SAVANNA -> Blocks.STAINED_GLASS_PANE.cyan().defaultBlockState();
            case TAIGA, SNOW -> Blocks.STAINED_GLASS_PANE.yellow().defaultBlockState();
            default -> Blocks.STAINED_GLASS_PANE.blue().defaultBlockState();
        };
        for (int side : new int[] {-1, 1}) {
            int edge = 3 * side;
            for (int end : new int[] {-3, 3}) {
                plot.line(edge, 0, end, edge, 3, end, style.trim());
                plot.line(4 * side, 0, end, 4 * side, 2, end, style.trim());
                plot.put(4 * side, 3, end, face(style.stairs(), side < 0 ? right : right.getOpposite()));
            }
            for (int z : new int[] {-2, 0, 2}) {
                plot.line(edge, 1, z, edge, 2, z, glass);
                plot.put(edge, 3, z, style.accent());
            }
            plot.line(side * 2, 1, 3, side * 2, 2, 3, glass);
            plot.line(side, 0, 4, side, 2, 4, style.trim());
            plot.put(side, 2, -3, Blocks.STAINED_GLASS.yellow());
        }
        plot.line(0, 1, -3, 0, 3, -3, Blocks.STAINED_GLASS.yellow().defaultBlockState());
        plot.put(0, 2, -3, Blocks.GLOWSTONE);
        plot.line(-1, 3, 4, 1, 3, 4, style.trim());
        plot.put(0, 2, 4, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        BlockState door = face(style.door(), front.getOpposite());
        plot.put(0, 0, 3, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        plot.put(0, 1, 3, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
    }

    private void tower() {
        // The gallery floor spans the nave. The shaft opens onto it just inside the railing.
        plot.line(-3, 4, -3, 3, 4, 3, style.trim());
        plot.line(-2, 5, -3, 2, 5, -2, style.roof());
        plot.line(-3, 4, -4, 3, 4, -4, face(style.stairs(), front));
        for (int side : new int[] {-1, 1}) {
            Direction rise = side < 0 ? right : right.getOpposite();
            plot.line(side * 4, 4, -3, side * 4, 4, 3, face(style.stairs(), rise));
            plot.line(side * 3, 5, -3, side * 3, 5, 3, face(style.stairs(), rise));
            plot.line(side * 2, 5, -1, side * 2, 5, 3, style.wall());
            plot.line(-2, 5, 1 + side * 2, 2, 5, 1 + side * 2, style.wall());
            for (int z : new int[] {-1, 3}) {
                plot.line(side * 2, 5, z, side * 2, 7, z, style.trim());
                plot.put(side * 2, 9, z, style.trim());
            }
        }
        plot.line(-2, 8, -1, 2, 8, 3, style.wall());
        plot.line(-1, 9, 0, 1, 9, 2, style.slab());
        plot.put(0, 7, 1, face(Blocks.BELL.defaultBlockState(), front)
            .setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING));
        plot.line(-1, 0, 2, -1, 4, 2, face(Blocks.LADDER.defaultBlockState(), front.getOpposite()));
    }

    private void furnish() {
        for (int side : new int[] {-1, 1}) {
            plot.put(side, 0, -2, style.trim());
            plot.put(side, 1, -2, Blocks.LANTERN);
            plot.put(side, 0, -1, face(style.stairs(), front));
            plot.put(side, 0, 1, face(style.stairs(), front));
        }
        plot.put(2, 0, -2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON, 3));
        plot.put(0, 0, -2, Blocks.BREWING_STAND);
        plot.bed(-2, 0, -2, Blocks.BED.purple());
        if (!plot.shopkeeper(VillagerProfession.CLERIC, plot.at(0, 0, -2), plot.at(-2, 0, -2))) {
            Warlockery.LOGGER.warn("Could not move a cleric into the church at {}", plot.at(0, 0, 0));
        }
    }
}
