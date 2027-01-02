package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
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
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> REGISTRY =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Warlockery.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AltarBlockEntity>> ALTAR = REGISTRY.register(
        "altar",
        () -> new BlockEntityType<>(AltarBlockEntity::new, Set.of(ModBlocks.ALTAR.get()))
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.kadamitas.warlockery.block.entity.CircleHeartBlockEntity>> CIRCLE_HEART = REGISTRY.register(
        "circle_heart",
        () -> new BlockEntityType<>(com.kadamitas.warlockery.block.entity.CircleHeartBlockEntity::new, Set.of(ModBlocks.ALL.get("circle").get()))
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MagicMachineBlockEntity>> MAGIC_MACHINE = REGISTRY.register(
        "magic_machine",
        () -> new BlockEntityType<>(
            MagicMachineBlockEntity::new,
            MachineProfiles.blockIds().stream()
                .map(id -> ModBlocks.ALL.get(id).get())
                .collect(java.util.stream.Collectors.toUnmodifiableSet())
        )
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BloodPoppyBlockEntity>> BLOOD_POPPY = REGISTRY.register(
        "blood_poppy",
        () -> new BlockEntityType<>(BloodPoppyBlockEntity::new, Set.of(ModBlocks.ALL.get("bloodrose").get()))
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WolfTrapBlockEntity>> WOLF_TRAP = REGISTRY.register(
        "wolf_trap",
        () -> new BlockEntityType<>(WolfTrapBlockEntity::new, Set.of(ModBlocks.ALL.get("wolftrap").get()))
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RelicBlockEntity>> RELIC = REGISTRY.register(
        "relic",
        () -> new BlockEntityType<>(
            RelicBlockEntity::new,
            ModBlocks.ALL.values().stream()
                .map(handle -> handle.get())
                .filter(AnimatedRelic.class::isInstance)
                .collect(java.util.stream.Collectors.toUnmodifiableSet())
        )
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DollShelfBlockEntity>> DOLL_SHELF = REGISTRY.register(
        "doll_shelf",
        () -> new BlockEntityType<>(DollShelfBlockEntity::new, Set.of(ModBlocks.ALL.get("doll_shelf").get()))
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoffinBlockEntity>> COFFIN = REGISTRY.register(
        "coffin",
        () -> new BlockEntityType<>(CoffinBlockEntity::new, Set.of(ModBlocks.ALL.get("coffinblock").get()))
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RefillingChestBlockEntity>> REFILLING_CHEST = REGISTRY.register(
        "refillingchest",
        () -> new BlockEntityType<>(RefillingChestBlockEntity::new, Set.of(ModBlocks.ALL.get("refillingchest").get()))
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SentinelBarrierBlockEntity>> SENTINEL_BARRIER = REGISTRY.register(
        "sentinel_barrier",
        () -> new BlockEntityType<>(SentinelBarrierBlockEntity::new, Set.of(ModBlocks.ALL.get("barrier").get()))
    );

    private ModBlockEntities() {
    }
}
