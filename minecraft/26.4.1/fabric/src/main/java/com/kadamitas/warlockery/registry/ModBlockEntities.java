package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.block.entity.CoffinBlockEntity;
import com.kadamitas.warlockery.block.entity.RefillingChestBlockEntity;
import com.kadamitas.warlockery.block.entity.SentinelBarrierBlockEntity;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.block.entity.BloodPoppyBlockEntity;
import com.kadamitas.warlockery.block.entity.WolfTrapBlockEntity;
import com.kadamitas.warlockery.block.AnimatedRelic;
import com.kadamitas.warlockery.block.entity.DollShelfBlockEntity;
import com.kadamitas.warlockery.block.entity.RelicBlockEntity;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {
    public static final RegistrationHandle<BlockEntityType<AltarBlockEntity>> ALTAR = RegistrationHandle.create(
        "altar",
        () -> new BlockEntityType<>(AltarBlockEntity::new, Set.of(ModBlocks.ALTAR.get()))
    );

    public static final RegistrationHandle<BlockEntityType<com.kadamitas.warlockery.block.entity.CircleHeartBlockEntity>> CIRCLE_HEART = RegistrationHandle.create(
        "circle_heart",
        () -> new BlockEntityType<>(com.kadamitas.warlockery.block.entity.CircleHeartBlockEntity::new, Set.of(ModBlocks.ALL.get("circle").get()))
    );

    public static final RegistrationHandle<BlockEntityType<MagicMachineBlockEntity>> MAGIC_MACHINE = RegistrationHandle.create(
        "magic_machine",
        () -> new BlockEntityType<>(
            MagicMachineBlockEntity::new,
            MachineProfiles.blockIds().stream()
                .map(id -> ModBlocks.ALL.get(id).get())
                .collect(java.util.stream.Collectors.toUnmodifiableSet())
        )
    );

    public static final RegistrationHandle<BlockEntityType<BloodPoppyBlockEntity>> BLOOD_POPPY = RegistrationHandle.create(
        "blood_poppy",
        () -> new BlockEntityType<>(BloodPoppyBlockEntity::new, Set.of(ModBlocks.ALL.get("bloodrose").get()))
    );

    public static final RegistrationHandle<BlockEntityType<WolfTrapBlockEntity>> WOLF_TRAP = RegistrationHandle.create(
        "wolf_trap",
        () -> new BlockEntityType<>(WolfTrapBlockEntity::new, Set.of(ModBlocks.ALL.get("wolftrap").get()))
    );

    public static final RegistrationHandle<BlockEntityType<RelicBlockEntity>> RELIC = RegistrationHandle.create(
        "relic",
        () -> new BlockEntityType<>(
            RelicBlockEntity::new,
            ModBlocks.ALL.values().stream()
                .map(handle -> handle.get())
                .filter(AnimatedRelic.class::isInstance)
                .collect(java.util.stream.Collectors.toUnmodifiableSet())
        )
    );

    public static final RegistrationHandle<BlockEntityType<DollShelfBlockEntity>> DOLL_SHELF = RegistrationHandle.create(
        "doll_shelf",
        () -> new BlockEntityType<>(DollShelfBlockEntity::new, Set.of(ModBlocks.ALL.get("doll_shelf").get()))
    );

    public static final RegistrationHandle<BlockEntityType<CoffinBlockEntity>> COFFIN = RegistrationHandle.create(
        "coffin",
        () -> new BlockEntityType<>(CoffinBlockEntity::new, Set.of(ModBlocks.ALL.get("coffinblock").get()))
    );

    public static final RegistrationHandle<BlockEntityType<RefillingChestBlockEntity>> REFILLING_CHEST = RegistrationHandle.create(
        "refillingchest",
        () -> new BlockEntityType<>(RefillingChestBlockEntity::new, Set.of(ModBlocks.ALL.get("refillingchest").get()))
    );

    public static final RegistrationHandle<BlockEntityType<SentinelBarrierBlockEntity>> SENTINEL_BARRIER = RegistrationHandle.create(
        "sentinel_barrier",
        () -> new BlockEntityType<>(SentinelBarrierBlockEntity::new, Set.of(ModBlocks.ALL.get("barrier").get()))
    );

    private ModBlockEntities() {
    }

    public static void register() {
        ALTAR.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
        COFFIN.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
        REFILLING_CHEST.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
        SENTINEL_BARRIER.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
        CIRCLE_HEART.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
        MAGIC_MACHINE.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
        BLOOD_POPPY.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
        WOLF_TRAP.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
        DOLL_SHELF.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
        RELIC.register(BuiltInRegistries.BLOCK_ENTITY_TYPE);
    }
}
