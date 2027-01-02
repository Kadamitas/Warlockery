package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.Warlockery;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;

/** The dispenser keeps the Endless Water bottle, spending durability only after a successful pour. */
public final class BrewDispensers implements DispenseBehavior {
    public static final ResourceKey<List<DispenseBehavior>> POUR = ResourceKey.create(
        Registries.DISPENSE_BEHAVIOR, Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "endless_water"));
    private static final MapCodec<BrewDispensers> CODEC = MapCodec.unit(new BrewDispensers());

    public static final DeferredRegister<MapCodec<? extends DispenseBehavior>> REGISTRY =
        DeferredRegister.create(Registries.DISPENSE_BEHAVIOR_TYPE, Warlockery.MOD_ID);

    static {
        REGISTRY.register(POUR.identifier().getPath(), () -> CODEC);
    }

    private BrewDispensers() {}

    @Override
    public MapCodec<BrewDispensers> codec() {
        return CODEC;
    }

    @Override
    public DispenseResult execute(final BlockSource source, final ItemStack bottle) {
        if (!(bottle.getItem() instanceof BrewItem brew) || brew.kind() != BrewKind.ENDLESS_WATER) {
            return DispenseResult.stoppingFailure();
        }
        final var level = source.level();
        final var pos = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
        if (!MagicBlockProtection.accessible(level, pos, null)) return DispenseResult.stoppingFailure();
        if (level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
            if (!machine.fillFromEndlessWater()) return DispenseResult.stoppingFailure();
        } else {
            final var state = level.getBlockState(pos);
            final boolean cauldron = state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON);
            if (!cauldron && (!state.canBeReplaced() || !state.getFluidState().isEmpty())) return DispenseResult.stoppingFailure();
            if (!MagicBlockProtection.mayReplace(level, pos, null)) return DispenseResult.stoppingFailure();
            final var fill = cauldron
                ? Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3)
                : Blocks.WATER.defaultBlockState();
            if (state == fill || !level.setBlockAndUpdate(pos, fill)) return DispenseResult.stoppingFailure();
        }
        bottle.hurtAndBreak(1, level, null, broken -> {});
        level.playSound(null, pos, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 1.0F, 1.0F);
        return DispenseResult.success(bottle);
    }
}
