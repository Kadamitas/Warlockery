package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** Encounters placed once when the surrounding landmark is built. */
final class LandmarkEncounters {
    private static final ResourceKey<LootTable> SHACK = ResourceKey.create(
        Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "chests/abandoned_shack")
    );

    private LandmarkEncounters() {
    }

    static void apothecary(ServerLevel level, BlockPos chest) {
        fill(level, chest, ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "chests/apothecary")));
    }

    static void coven(ServerLevel level, BlockPos center, Direction front) {
        for (int offset : new int[] {-1, 1}) {
            BlockPos stone = center.relative(front, offset).relative(front.getCounterClockWise(), offset);
            spawner(level, stone.below(), EntityTypes.WITCH);
            level.setBlockAndUpdate(stone, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        }
        BlockPos cache = center.below();
        level.setBlockAndUpdate(cache, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
        fill(level, cache, ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "chests/coven_dispenser")));
        if (level.getRandom().nextInt(10) != 0) resident(level, center.relative(front.getCounterClockWise(), 2).relative(front, -1));
    }

    static void wicker(ServerLevel level, BlockPos base) {
        // Repeated entries have separate chances. An empty or unknown selection defaults to a zombie.
        String[] mobs = WarlockeryConfig.wickerSpawnerMobs().split(",", -1);
        String selected = mobs[level.getRandom().nextInt(mobs.length)].trim().toLowerCase(Locale.ROOT);
        Identifier id = Identifier.tryParse(selected);
        EntityType<?> type = id == null ? EntityTypes.ZOMBIE : BuiltInRegistries.ENTITY_TYPE.getOptional(id)
            .filter(candidate -> candidate.canSummon() && candidate.canSerialize() && candidate.isEnabled(level.enabledFeatures()))
            .orElse(EntityTypes.ZOMBIE);
        spawner(level, base.below(), type);
    }

    static void shack(ServerLevel level, BlockPos center, Direction front) {
        Direction right = front.getCounterClockWise();
        BlockPos supplies = center.relative(right, -2).relative(front);
        level.setBlockAndUpdate(supplies, Blocks.CHEST.defaultBlockState());
        fill(level, supplies, SHACK);
        if (level.getRandom().nextInt(4) != 0) resident(level, center.relative(right));
    }

    private static void resident(ServerLevel level, BlockPos pos) {
        if (ModEntities.ALL.get("circle_mage").get().spawn(level, pos, EntitySpawnReason.STRUCTURE) instanceof Mob mage) {
            mage.setPersistenceRequired();
        }
    }

    private static void spawner(ServerLevel level, BlockPos pos, EntityType<?> type) {
        level.setBlockAndUpdate(pos, Blocks.SPAWNER.defaultBlockState());
        if (level.getBlockEntity(pos) instanceof SpawnerBlockEntity cage) {
            cage.setEntityId(type, level.getRandom());
            cage.setChanged();
        }
    }

    private static void fill(ServerLevel level, BlockPos pos, ResourceKey<LootTable> table) {
        if (!(level.getBlockEntity(pos) instanceof Container container)) return;
        LootParams params = new LootParams.Builder(level)
            .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
            .create(LootContextParamSets.CHEST);
        // Keep each draw in one random slot. Vanilla table filling would split stacks across the container.
        level.getServer().reloadableRegistries().getLootTable(table).getRandomItems(params, level.getRandom())
            .forEach(stack -> container.setItem(level.getRandom().nextInt(container.getContainerSize()), stack));
        container.setChanged();
    }
}
