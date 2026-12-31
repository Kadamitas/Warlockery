package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;

public final class BrewDispensers {
    private BrewDispensers() {}

    public static void register() {
        // Include old bottles already in saved worlds as well as the current brew IDs.
        for (final var entry : ModItems.ALL.values()) {
            if (!(entry.get() instanceof BrewItem brew)) continue;
            if (brew.kind() == BrewKind.ENDLESS_WATER) {
                DispenserBlock.registerBehavior(brew, BrewDispensers::pour);
            } else if (brew.kind().fuelBurnTime() == 0 && !FixedBrewRuntime.drink(brew.kind().id())) {
                DispenserBlock.registerProjectileBehavior(brew);
            }
        }
        DispenserBlock.registerProjectileBehavior(ModItems.ALL.get("sungrenade").get());
        DispenserBlock.registerProjectileBehavior(ModItems.ALL.get("replication_charge").get());
    }

    private static ItemStack pour(final BlockSource source, final ItemStack bottle) {
        final var level = source.level();
        final var pos = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
        if (!MagicBlockProtection.accessible(level, pos, null)) return bottle;
        if (level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
            if (!machine.fillFromEndlessWater()) return bottle;
        } else {
            final var state = level.getBlockState(pos);
            final boolean cauldron = state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON);
            if (!cauldron && (!state.canBeReplaced() || !state.getFluidState().isEmpty())) return bottle;
            if (!MagicBlockProtection.mayReplace(level, pos, null)) return bottle;
            final var fill = cauldron
                ? Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3)
                : Blocks.WATER.defaultBlockState();
            if (state == fill || !level.setBlockAndUpdate(pos, fill)) return bottle;
        }
        bottle.hurtAndBreak(1, level, null, broken -> {});
        level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 1.0F, 1.0F);
        return bottle;
    }
}
