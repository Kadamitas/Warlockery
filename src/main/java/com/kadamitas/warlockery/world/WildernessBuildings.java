package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Local coordinates face the entrance. The surveyed ground is one block below the origin. */
record WildernessBuildings(ServerLevel level, BlockPos origin, Direction front) {
    private BlockPos at(int x, int y, int z) {
        return origin.relative(front.getCounterClockWise(), x).relative(front, z).above(y);
    }

    private void put(int x, int y, int z, Block block) {
        put(x, y, z, block.defaultBlockState());
    }

    private void put(int x, int y, int z, BlockState state) {
        level.setBlock(at(x, y, z), state, Block.UPDATE_CLIENTS);
    }

    void coven(boolean dry) {
        Block post = dry ? Blocks.SANDSTONE : Blocks.COBBLESTONE;
        Block lintel = dry ? Blocks.CUT_SANDSTONE : Blocks.CRACKED_STONE_BRICKS;
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            int a = Math.max(Math.abs(x), Math.abs(z)), b = Math.min(Math.abs(x), Math.abs(z));
            if (a == 1) put(x, 0, z, Blocks.CHISELED_STONE_BRICKS);
            if (a == 5 && b <= 1 || a == 4 && (b == 2 || b == 3)) {
                if (b == 1) put(x, 0, z, post);
                if (b == 3) put(x, 0, z, lintel);
                put(x, 1, z, b == 3 ? post : lintel);
            }
        }
        put(5, 0, 2, Blocks.COBWEB);
        put(-5, 1, 2, Blocks.COBWEB);
        LandmarkEncounters.coven(level, origin, front);
        put(0, 0, 0, Blocks.WATER);
    }

    void wicker(boolean dry) {
        for (int y = 0; y < 7; y++) {
            int arm = y >= 2 && y <= 4 ? 1 : 0;
            for (int x = -arm; x <= 1 + arm; x++) {
                Direction.Axis axis = y >= 5 || y == 2 && (x < 0 || x > 1)
                    ? front.getCounterClockWise().getAxis() : y == 4 ? Direction.Axis.Y : front.getAxis();
                put(x, y, 0, Blocks.HAY_BLOCK.defaultBlockState().setValue(BlockStateProperties.AXIS, axis));
            }
        }
        BlockState plant = (dry ? Blocks.DEAD_BUSH : Blocks.POPPY).defaultBlockState();
        for (int z : new int[]{-2, 0, 2}) {
            for (int x : new int[]{z == 0 ? -2 : -1, z == 0 ? 3 : 2}) {
                if (plant.canSurvive(level, at(x, 0, z))) put(x, 0, z, plant);
            }
        }
        LandmarkEncounters.wicker(level, origin);
    }

    void shack(boolean goblin) {
        Block wall = goblin ? Blocks.MUD_BRICKS : Blocks.OAK_PLANKS;
        for (int x = -3; x <= 3; x++) {
            for (int z = -2; z <= 2; z++) {
                boolean side = Math.abs(x) == 3;
                boolean end = Math.abs(z) == 2;
                put(x, -1, z, Blocks.COBBLESTONE);
                if (!side && !end) continue;
                for (int y = 0; y < 3; y++) {
                    Block material = side && end ? Blocks.SPRUCE_LOG : y == 0 ? Blocks.COBBLESTONE : wall;
                    if (y == 1 && (side && z == 0 || end && Math.abs(x) == 1)) material = Blocks.GLASS_PANE;
                    put(x, y, z, material);
                }
                if (side && !end) put(x, 3, z, Blocks.SPRUCE_LOG.defaultBlockState()
                    .setValue(BlockStateProperties.AXIS, front.getAxis()));
            }
            put(x, 4, 0, Blocks.SPRUCE_PLANKS);
            for (int z = 1; z <= 3; z++) {
                put(x, 5 - z, z, VillageShops.face(Blocks.SPRUCE_STAIRS.defaultBlockState(), front.getOpposite()));
                put(x, 5 - z, -z, VillageShops.face(Blocks.SPRUCE_STAIRS.defaultBlockState(), front));
            }
        }
        BlockState door = VillageShops.face(Blocks.OAK_DOOR.defaultBlockState(), front.getOpposite());
        put(1, 0, 2, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        put(1, 1, 2, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        put(-2, 0, -1, Blocks.BIRCH_PLANKS);
        put(-2, 1, -1, Blocks.TORCH);
        put(-2, 0, 0, VillageShops.face(Blocks.BIRCH_STAIRS.defaultBlockState(), front.getClockWise()));
        put(-1, 0, -1, VillageShops.face(Blocks.BIRCH_STAIRS.defaultBlockState(), front.getOpposite()));
        put(-1, 0, 0, Blocks.OAK_FENCE);
        put(-1, 1, 0, Blocks.OAK_PRESSURE_PLATE);
        if (goblin) {
            put(2, 0, -1, Blocks.CRAFTING_TABLE);
            if (ModEntities.ALL.get("goblin").get().spawn(level, origin, EntitySpawnReason.STRUCTURE) instanceof Mob mob) {
                mob.setPersistenceRequired();
            }
        } else {
            LandmarkEncounters.shack(level, origin, front);
        }
    }
}
