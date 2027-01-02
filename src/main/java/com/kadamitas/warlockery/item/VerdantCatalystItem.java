package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class VerdantCatalystItem extends Item {
    private static final TagKey<Block> PLANTS = tag("verdant_plants");
    private static final TagKey<Block> CROPS = tag("verdant_crops");
    private static final TagKey<Block> POTS = tag("verdant_potted_plants");
    private final boolean prime;

    public VerdantCatalystItem(final Properties properties, final boolean prime) {
        super(properties);
        this.prime = prime;
    }

    private static TagKey<Block> tag(final String name) {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("warlockery", name));
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final var world = context.getLevel();
        final BlockPos pos = context.getClickedPos();
        final BlockState state = world.getBlockState(pos);
        final boolean spirit = SpiritWorldRuntime.isSpiritWorld(world);
        final boolean soil = prime && (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM)
            || wetDirt(world, pos));
        if (!soil && !canTransform(state, prime) && !(spirit && state.is(Blocks.NETHER_WART))) return InteractionResult.PASS;
        if (world instanceof ServerLevel level) {
            if (!MagicBlockProtection.mayReplace(level, pos, context.getPlayer())) return InteractionResult.FAIL;
            if (soil) {
                if (level.getRandom().nextBoolean()) transmuteSoil(level, pos, state, context);
            } else {
                final List<Block> options = choices(state, prime, spirit);
                if (options.isEmpty()) return InteractionResult.FAIL;
                final var output = options.get(level.getRandom().nextInt(options.size())).defaultBlockState();
                if (!level.setBlockAndUpdate(pos, inheritedGrowth(state, output, prime, spirit))) return InteractionResult.FAIL;
            }
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5,
                16, 0.3, 0.4, 0.3, 0.04);
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.0F);
            if (context.getPlayer() == null || !context.getPlayer().hasInfiniteMaterials()) context.getItemInHand().shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean wetDirt(final Level level, final BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.DIRT) && level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    private static void transmuteSoil(final ServerLevel level, final BlockPos pos, final BlockState state,
                                       final UseOnContext context) {
        if (!state.is(Blocks.DIRT)) {
            level.setBlockAndUpdate(pos, (state.is(Blocks.GRASS_BLOCK) ? Blocks.MYCELIUM : Blocks.GRASS_BLOCK).defaultBlockState());
            return;
        }
        level.setBlockAndUpdate(pos, Blocks.CLAY.defaultBlockState());
        for (final Direction direction : Direction.Plane.HORIZONTAL) {
            final BlockPos neighbor = pos.relative(direction);
            if (level.isLoaded(neighbor) && wetDirt(level, neighbor)
                && MagicBlockProtection.mayReplace(level, neighbor, context.getPlayer())) {
                level.setBlockAndUpdate(neighbor, Blocks.CLAY.defaultBlockState());
            }
        }
    }

    static boolean canTransform(final BlockState state, final boolean prime) {
        return state.is(PLANTS) || state.is(POTS) || state.is(BlockTags.FLOWERS)
            || state.is(BlockItemTags.SAPLINGS.block()) || state.is(BlockTags.LEAVES)
            || prime && (state.is(CROPS) || state.getBlock() instanceof CropBlock);
    }

    static List<Block> choices(final BlockState state, final boolean prime, final boolean spirit) {
        final List<Block> results = new ArrayList<>();
        final boolean potted = state.is(POTS);
        BuiltInRegistries.BLOCK.getTagOrEmpty(potted ? POTS : PLANTS).forEach(entry -> results.add(entry.value()));
        if (!potted && prime) BuiltInRegistries.BLOCK.getTagOrEmpty(CROPS).forEach(entry -> results.add(entry.value()));
        if (!potted && !prime && spirit) results.add(Blocks.NETHER_WART);
        results.removeIf(state::is);
        return results;
    }

    static BlockState inheritedGrowth(final BlockState source, final BlockState output, final boolean prime, final boolean spirit) {
        if (!prime && !(spirit && output.is(Blocks.NETHER_WART))) return output;
        int age = prime ? 0 : 3;
        for (var property : source.getProperties()) {
            if (property instanceof IntegerProperty index && index.getName().equals("age")) age = source.getValue(index);
        }
        for (var property : output.getProperties()) {
            if (property instanceof IntegerProperty index && index.getName().equals("age")) {
                final int cap = output.getBlock() instanceof CropBlock crop ? crop.getMaxAge()
                    : Math.min(7, index.getPossibleValues().getLast());
                return output.setValue(index, Math.min(age, cap));
            }
        }
        return output;
    }
}
