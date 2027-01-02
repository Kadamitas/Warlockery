package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.item.AbyssalBanishment;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/** An occupied cache skips that refill. Time advances only while the container ticks. */
public final class RefillingChestBlockEntity extends ChestBlockEntity {
    private static final int INTERVAL = 72_000;
    private long elapsed;

    public RefillingChestBlockEntity(final BlockPos pos, final BlockState state) {
        super(ModBlockEntities.REFILLING_CHEST.get(), pos, state);
    }

    public static void serverTick(final Level world, final BlockPos pos, final BlockState state,
                                  final RefillingChestBlockEntity chest) {
        if (!(world instanceof ServerLevel level) || !level.dimension().equals(AbyssalBanishment.DIMENSION)) return;
        if (++chest.elapsed == 1 || chest.elapsed % INTERVAL == 0) {
            if (chest.getLootTable() == null && chest.isEmpty()) stock(level, chest);
        }
        level.blockEntityChanged(pos);
    }

    /** Use the server's dungeon loot table, including any data pack replacements. */
    public static void stock(final ServerLevel level, final ChestBlockEntity chest) {
        chest.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
        chest.setLootTableSeed(level.getRandom().nextLong());
        chest.unpackLootTable(null);
        final var filled = new ArrayList<Integer>();
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (!chest.getItem(i).isEmpty()) filled.add(i);
        }
        final int count = 2 + level.getRandom().nextInt(4);
        while (filled.size() > count) {
            chest.removeItemNoUpdate(filled.remove(level.getRandom().nextInt(filled.size())));
        }
        chest.setChanged();
    }

    @Override
    protected void loadAdditional(final ValueInput input) {
        super.loadAdditional(input);
        elapsed = input.getLongOr("AbyssTicks", 0);
    }

    @Override
    protected void saveAdditional(final ValueOutput output) {
        super.saveAdditional(output);
        output.putLong("AbyssTicks", elapsed);
    }
}
