package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** One pass keeps a shared harvest counter and consumes dropped stacks across the whole planting circle. */
final class BrewCultivation {
    private static final List<Block> FLOWERS = List.of(
        Blocks.DANDELION, Blocks.POPPY, Blocks.BLUE_ORCHID, Blocks.ALLIUM, Blocks.AZURE_BLUET,
        Blocks.RED_TULIP, Blocks.ORANGE_TULIP, Blocks.WHITE_TULIP, Blocks.PINK_TULIP, Blocks.OXEYE_DAISY
    );

    private final BrewImpact context;
    private final ServerLevel level;
    private final BlockPos origin;
    private final BrewBehavior action;
    private final int strength;
    private final ItemStack tool;
    private final List<ItemEntity> seeds;
    private int changed;

    BrewCultivation(final BrewImpact context, final BlockPos origin, final BrewBehavior action) {
        this.context = context;
        this.level = context.level();
        this.origin = origin;
        this.action = action;
        this.strength = context.strength();
        this.tool = switch (action) {
            case HARVEST_CROPS -> harvestTool(strength - 1);
            case FELL_LOGS, PRUNE_LEAVES -> harvestTool(strength);
            default -> ItemStack.EMPTY;
        };
        this.seeds = action == BrewBehavior.PLANT_DROPS ? gatherSeeds() : List.of();
    }

    int apply() {
        if (action == BrewBehavior.FELL_LOGS || action == BrewBehavior.PRUNE_LEAVES) {
            final boolean fell = action == BrewBehavior.FELL_LOGS;
            final int radius = fell ? Math.max(1, context.blockRadius()) : Math.max(0, context.blockRadius() - 1);
            BrewArea.sphere(origin, radius).forEach(pos -> {
                if (canEdit(pos)) {
                    final BlockState state = level.getBlockState(pos);
                    if (fell ? state.is(BlockTags.LOGS) : prunable(state)) {
                        harvest(pos, state);
                    }
                }
            });
        } else if (action != BrewBehavior.PLANT_DROPS || !seeds.isEmpty()) {
            BrewArea.circle(origin, context.blockRadius() + strength).forEachOrdered(this::column);
        }
        return changed;
    }

    private void column(final BlockPos center) {
        if (action == BrewBehavior.PLANT_DROPS) {
            plant(center);
            return;
        }
        final boolean grow = action == BrewBehavior.GROW || action == BrewBehavior.GROW_SAPLING;
        for (int step = -1; step <= 1; step++) {
            final BlockPos pos = center.above(grow ? -step : step);
            if (!canEdit(pos)) {
                continue;
            }
            final BlockState state = level.getBlockState(pos);
            switch (action) {
                case GROW_FLOWERS -> flowers(pos, state);
                case GROW -> {
                    if (state.getBlock() instanceof BonemealableBlock || plantable(state.getBlock())) {
                        fertilize(pos);
                        return;
                    }
                }
                case GROW_SAPLING -> {
                    if (state.getBlock() instanceof SaplingBlock) {
                        if (MagicBlockProtection.mayReplace(level, pos, context.owner()) && BrewPlantRuntime.forceToMaturity(level, pos)) {
                            changed++;
                        }
                        return;
                    }
                }
                case HARVEST_CROPS -> {
                    if (state.getBlock() instanceof VegetationBlock || state.is(BlockTags.CROPS)) {
                        harvest(pos, state);
                    }
                }
                case TILL_SOIL -> till(pos, state);
                default -> throw new IllegalArgumentException("Unexpected cultivation action " + action);
            }
        }
    }

    private boolean canEdit(final BlockPos pos) {
        return BrewGrowthActions.canEdit(level, pos, context.owner());
    }

    private static boolean prunable(final BlockState state) {
        return state.is(BlockTags.LEAVES) || state.getBlock() instanceof VineBlock
            || state.canBeReplaced() && state.getBlock() instanceof VegetationBlock;
    }

    private void flowers(final BlockPos pos, final BlockState state) {
        if (state.canBeReplaced() && state.getFluidState().isEmpty()
            && Blocks.DANDELION.defaultBlockState().canSurvive(level, pos)
            && level.getRandom().nextInt(Math.max(1, 8 - strength)) == 0) {
            final Block flower = FLOWERS.get(level.getRandom().nextInt(FLOWERS.size()));
            if (MagicBlockProtection.mayReplace(level, pos, context.owner()) && level.setBlockAndUpdate(pos, flower.defaultBlockState())) {
                changed++;
            }
        }
    }

    private void fertilize(final BlockPos pos) {
        for (int dose = 0; dose <= strength; dose++) {
            final BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof BonemealableBlock growable)
                || !growable.isValidBonemealTarget(level, pos, state, BonemealSource.INTERACTION)) {
                break;
            }
            if (growable.isBonemealSuccess(level, level.getRandom(), pos, state, BonemealSource.INTERACTION)
                && MagicBlockProtection.mayReplace(level, pos, context.owner())) {
                growable.performBonemeal(level, level.getRandom(), pos, state, BonemealSource.INTERACTION);
                changed++;
            }
        }
    }

    private ItemStack harvestTool(final int fortune) {
        if (fortune < 1) {
            return ItemStack.EMPTY;
        }
        final ItemStack stack = new ItemStack(action == BrewBehavior.FELL_LOGS ? Items.IRON_AXE : Items.IRON_HOE);
        stack.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), fortune);
        return stack;
    }

    private void harvest(final BlockPos pos, final BlockState state) {
        if (MagicBlockProtection.mayReplace(level, pos, context.owner()) && level.removeBlock(pos, false)) {
            Block.dropResources(state, level, pos, null, context.owner(), tool);
            changed++;
            if (action == BrewBehavior.HARVEST_CROPS && level.getRandom().nextInt(changed) == 0) {
                level.levelEvent(2001, pos, Block.getId(state));
            }
        }
    }

    private void till(final BlockPos pos, final BlockState state) {
        final boolean soil = state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT)
            || strength >= 1 && state.is(BlockTags.SAND)
            || strength >= 2 && state.is(Blocks.NETHERRACK)
            || strength >= 3 && state.is(Blocks.SOUL_SAND);
        if (soil && level.isEmptyBlock(pos.above()) && MagicBlockProtection.mayReplace(level, pos, context.owner())
            && level.setBlockAndUpdate(pos, Blocks.FARMLAND.defaultBlockState())) {
            changed++;
            if (level.getRandom().nextInt(changed) == 0) {
                final var sound = state.getSounds(level, pos, context.owner());
                sound.placeSound().ifPresent(event -> level.playSound(null, pos, event.value(), net.minecraft.sounds.SoundSource.BLOCKS,
                    (sound.volume() + 1.0F) * 0.5F, sound.pitch() * 0.8F));
            }
        }
    }

    private static boolean plantable(final Block block) {
        return block instanceof VegetationBlock || block instanceof SugarCaneBlock
            || block instanceof BambooStalkBlock || block instanceof CactusBlock;
    }

    private List<ItemEntity> gatherSeeds() {
        final double radius = context.blockRadius() + strength;
        final Vec3 center = Vec3.atLowerCornerOf(origin);
        final AABB area = AABB.ofSize(center, radius * 2.0, radius * 2.0, radius * 2.0);
        return new ArrayList<>(level.getEntitiesOfClass(ItemEntity.class, area, drop ->
            drop.isAlive() && drop.distanceToSqr(center) <= radius * radius
                && drop.getItem().getItem() instanceof BlockItem item && plantable(item.getBlock())));
    }

    private void plant(final BlockPos center) {
        while (!seeds.isEmpty() && (!seeds.getLast().isAlive() || seeds.getLast().getItem().isEmpty())) {
            seeds.removeLast();
        }
        if (seeds.isEmpty()) {
            return;
        }
        final ItemEntity drop = seeds.getLast();
        final ItemStack stack = drop.getItem();
        final BlockItem item = (BlockItem) stack.getItem();
        for (int y = -2; y <= 2; y++) {
            final BlockPos ground = center.above(y);
            if (!canEdit(ground.above()) || !level.isEmptyBlock(ground.above())) {
                continue;
            }
            final BlockState soil = level.getBlockState(ground);
            if (!soil.isFaceSturdy(level, ground, Direction.UP) && !soil.is(Blocks.FARMLAND)) {
                continue;
            }
            final BlockHitResult hit = new BlockHitResult(Vec3.atBottomCenterOf(ground.above()), Direction.UP, ground, false);
            // Place a detached seed through normal block-item placement, then consume exactly
            // one world item even for a caster with infinite materials.
            final BlockPlaceContext placement = new BlockPlaceContext(level,
                context.owner() instanceof Player player ? player : null, InteractionHand.MAIN_HAND,
                stack.copyWithCount(1), hit);
            if (MagicBlockProtection.mayReplace(level, ground.above(), context.owner()) && item.place(placement).consumesAction()) {
                changed++;
                if (stack.getCount() == 1) {
                    seeds.removeLast();
                    drop.discard();
                } else {
                    drop.setItem(stack.copyWithCount(stack.getCount() - 1));
                }
                break;
            }
        }
    }
}
