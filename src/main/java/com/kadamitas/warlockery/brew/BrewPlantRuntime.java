package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class BrewPlantRuntime {
    static final int MAX_FORCED_GROWTH_STEPS = 32;

    private static final List<Direction> WALL_FACES = List.of(
        Direction.NORTH,
        Direction.SOUTH,
        Direction.EAST,
        Direction.WEST
    );

    private BrewPlantRuntime() {
    }

    static ImpactResult grow(final BrewImpact context) {
        final int changed = context.changeBlocks((pos, state) -> forceToMaturity(context.level(), pos));
        return ImpactResult.blocks(changed);
    }

    static boolean forceToMaturity(final ServerLevel level, final BlockPos pos) {
        boolean changed = false;
        for (int step = 0; step < MAX_FORCED_GROWTH_STEPS; step++) {
            final BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof BonemealableBlock growable)
                || !growable.isValidBonemealTarget(level, pos, state, BonemealSource.INTERACTION)) {
                break;
            }
            growable.performBonemeal(level, level.getRandom(), pos, state, BonemealSource.INTERACTION);
            changed |= !level.getBlockState(pos).equals(state);
        }
        return changed;
    }

    static ImpactResult harvestCrops(final BrewImpact context) {
        final int changed = context.changeBlocks((pos, state) -> {
            final boolean crop = state.is(BlockTags.CROPS);
            if (!crop) {
                return false;
            }
            final Optional<IntegerProperty> age = ageProperty(state);
            final boolean mature = age.map(property -> {
                final List<Integer> values = property.getPossibleValues();
                return state.getValue(property).equals(values.getLast());
            }).orElse(true);
            if (!BrewRules.shouldHarvest(crop, age.isPresent(), mature)) {
                return false;
            }
            if (age.isEmpty()) {
                return context.level().destroyBlock(pos, true, context.owner(), BrewImpact.MAX_CONNECTED_BLOCKS);
            }
            final IntegerProperty property = age.orElseThrow();
            final List<Integer> values = property.getPossibleValues();
            Block.dropResources(
                state,
                context.level(),
                pos,
                context.level().getBlockEntity(pos),
                context.owner(),
                ItemStack.EMPTY
            );
            return context.level().setBlockAndUpdate(pos, state.setValue(property, values.getFirst()));
        });
        return ImpactResult.blocks(changed);
    }

    private static Optional<IntegerProperty> ageProperty(final BlockState state) {
        return state.getProperties().stream()
            .filter(IntegerProperty.class::isInstance)
            .map(IntegerProperty.class::cast)
            .filter(property -> property.getName().equals("age"))
            .findFirst();
    }

    static ImpactResult tillSoil(final BrewImpact context) {
        final int changed = context.changeBlocks((pos, state) ->
            BrewRules.shouldTill(state.is(BlockTags.DIRT) || state.is(Blocks.GRASS_BLOCK),
                context.level().isEmptyBlock(pos.above()))
                && context.level().setBlockAndUpdate(pos, Blocks.FARMLAND.defaultBlockState())
        );
        return ImpactResult.blocks(changed);
    }

    static ImpactResult plantDrops(final BrewImpact context) {
        final AABB area = AABB.ofSize(
            context.center(), context.radius() * 2.0, context.radius(), context.radius() * 2.0
        );
        final BlockPos center = context.blockCenter();
        final List<ItemEntity> drops = context.level().getEntitiesOfClass(
            ItemEntity.class,
            area,
            item -> item.isAlive()
                && item.getItem().getItem() instanceof BlockItem blockItem
                && isPlantBlock(blockItem.getBlock())
        );
        int planted = 0;
        for (ItemEntity drop : drops) {
            final BlockItem blockItem = (BlockItem) drop.getItem().getItem();
            final BlockState plant = blockItem.getBlock().defaultBlockState();
            final Optional<BlockPos> ground = BrewArea.sphere(center, context.blockRadius())
                .filter(pos -> context.level().getBlockState(pos.above()).canBeReplaced())
                .filter(pos -> plant.canSurvive(context.level(), pos.above()))
                .min(Comparator.comparingDouble(pos -> pos.distSqr(drop.blockPosition())));
            if (ground.isEmpty()) {
                continue;
            }
            final BlockPos position = ground.orElseThrow().above();
            if (!context.level().setBlockAndUpdate(position, plant)) {
                continue;
            }
            drop.getItem().shrink(1);
            if (drop.getItem().isEmpty()) {
                drop.discard();
            }
            planted++;
        }
        return new ImpactResult(planted, planted, 0);
    }

    private static boolean isPlantBlock(final Block block) {
        return block instanceof VegetationBlock
            || block instanceof BambooStalkBlock
            || block instanceof CactusBlock
            || block instanceof SugarCaneBlock;
    }

    static ImpactResult fellLogs(final BrewImpact context) {
        final BlockPos center = context.blockCenter();
        final Optional<BlockPos> origin = BrewArea.sphere(center, context.blockRadius())
            .filter(pos -> context.level().getBlockState(pos).is(BlockTags.LOGS))
            .min(Comparator.comparingDouble(pos -> pos.distSqr(center)));
        if (origin.isEmpty()) {
            return ImpactResult.ZERO;
        }
        final int limit = Math.clamp((int) (64 * context.potency()), 16, BrewImpact.MAX_CONNECTED_BLOCKS);
        final List<BlockPos> logs = BrewArea.connected(
            origin.orElseThrow(), limit, pos -> context.level().getBlockState(pos).is(BlockTags.LOGS)
        );
        final int changed = (int) logs.stream().filter(pos -> context.level().destroyBlock(
            pos, true, context.owner(), BrewImpact.MAX_CONNECTED_BLOCKS
        )).count();
        return ImpactResult.blocks(changed);
    }

    static ImpactResult pruneLeaves(final BrewImpact context) {
        final int changed = context.changeBlocks((pos, state) ->
            state.is(BlockTags.LEAVES)
                && context.level().destroyBlock(pos, true, context.owner(), BrewImpact.MAX_CONNECTED_BLOCKS)
        );
        return ImpactResult.blocks(changed);
    }

    static ImpactResult waste(final BrewImpact context) {
        final List<LivingEntity> affected = context.targets().stream()
            .filter(entity -> entity instanceof Player || entity instanceof Enemy)
            .toList();
        affected.forEach(entity -> {
            if (entity instanceof Player) {
                entity.addEffect(new MobEffectInstance(MobEffects.HUNGER, 1_200, 1));
            } else {
                entity.addEffect(new MobEffectInstance(MobEffects.WITHER, 600, 1));
            }
        });
        return ImpactResult.entities(affected.size()).plus(pruneLeaves(context));
    }

    static ImpactResult blight(final BrewImpact context) {
        final int entities = (int) context.targets().stream()
            .filter(entity -> entity.typeHolder().is(WarlockeryTags.EntityTypes.BLIGHT_VICTIMS))
            .peek(entity -> {
                entity.addEffect(new MobEffectInstance(MobEffects.WITHER, 300, 0));
                entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600, 1));
            })
            .count();
        final int blocks = context.changeBlocks((pos, state) -> {
            if (state.is(WarlockeryTags.Blocks.BLIGHT_VEGETATION)) {
                return context.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
            if (state.is(WarlockeryTags.Blocks.BLIGHT_SOILS)) {
                return context.level().setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
            }
            return false;
        });
        return new ImpactResult(entities, blocks, 0);
    }

    static ImpactResult placeLilies(final BrewImpact context) {
        final int blocks = context.changeBlocks((pos, state) -> {
            final BlockPos above = pos.above();
            final BlockState lily = Blocks.LILY_PAD.defaultBlockState();
            if (!BrewRules.shouldPlaceLily(
                state.getFluidState().is(FluidTags.WATER),
                state.getFluidState().isSource(),
                context.level().getBlockState(above).canBeReplaced(),
                lily.canSurvive(context.level(), above)
            )) {
                return false;
            }
            return context.level().setBlockAndUpdate(above, lily);
        });
        return ImpactResult.blocks(blocks);
    }

    static ImpactResult sproutBranches(final BrewImpact context) {
        final BlockState branch = BuiltInRegistries.BLOCK.getRandomElementOf(
            BrewCompatibilityTags.SPROUTING_BRANCHES,
            context.level().getRandom()
        ).map(holder -> holder.value().defaultBlockState()).orElseGet(() ->
            ModBlocks.ALL.get("hex_log").get().defaultBlockState()
        );
        final Vec3 look = context.owner() instanceof LivingEntity owner
            ? owner.getLookAngle() : new Vec3(1.0, 0.0, 0.0);
        final int dx = Math.abs(look.x) >= Math.abs(look.z) ? (look.x < 0.0 ? -1 : 1) : 0;
        final int dz = dx == 0 ? (look.z < 0.0 ? -1 : 1) : 0;
        final BlockPos center = context.blockCenter();
        final List<BlockPos> path = IntStream.range(0, 16)
            .mapToObj(step -> center.offset(dx * step, step / 4, dz * step))
            .filter(context.level()::isLoaded)
            .filter(pos -> context.level().getBlockEntity(pos) == null)
            .filter(pos -> context.level().getBlockState(pos).canBeReplaced())
            .toList();
        final int branches = (int) path.stream()
            .filter(pos -> context.level().setBlockAndUpdate(pos, branch))
            .count();
        final BlockState leaves = ModBlocks.ALL.get("hex_leaves").get().defaultBlockState()
            .setValue(LeavesBlock.PERSISTENT, true);
        final int foliage = (int) IntStream.range(0, path.size())
            .filter(index -> index % 4 == 3 || index == path.size() - 1)
            .mapToObj(path::get)
            .flatMap(pos -> Direction.Plane.HORIZONTAL.stream().map(pos::relative))
            .distinct()
            .filter(pos -> context.level().getBlockState(pos).canBeReplaced())
            .filter(pos -> context.level().setBlockAndUpdate(pos, leaves))
            .count();
        return ImpactResult.blocks(branches + foliage);
    }

    static ImpactResult placeThorns(final BrewImpact context) {
        final BlockPos center = context.blockCenter();
        final boolean hasToad = hasOwnedFamiliar(context, "toad");
        final int cactusHeight = hasToad ? 4 : 3;
        int changed = 0;
        final List<BlockPos> supports = BrewArea.sphere(center, context.blockRadius())
            .filter(pos -> context.level().getBlockState(pos).is(WarlockeryTags.Blocks.BREW_THORN_SUPPORTS))
            .sorted(Comparator.comparingDouble(pos -> pos.distSqr(center)))
            .limit(32)
            .toList();
        for (BlockPos support : supports) {
            if (context.level().getBlockState(support).is(BlockTags.SAND)) {
                for (int height = 1; height <= cactusHeight; height++) {
                    final BlockPos pos = support.above(height);
                    final BlockState cactus = Blocks.CACTUS.defaultBlockState();
                    if (!context.level().getBlockState(pos).canBeReplaced()
                        || !cactus.canSurvive(context.level(), pos) || !MagicBlockProtection.mayReplace(context.level(), pos, context.owner())) {
                        break;
                    }
                    changed += context.level().setBlockAndUpdate(pos, cactus) ? 1 : 0;
                }
                continue;
            }
            changed += placeBerry(context, support.above()) ? 1 : 0;
        }
        final List<LivingEntity> trapped = context.targets().stream()
            .filter(context::canAffectOwner)
            .toList();
        for (LivingEntity entity : trapped) {
            entity.addEffect(new MobEffectInstance(
                MobEffects.SLOWNESS,
                hasToad ? 200 : 120,
                4
            ));
            final BlockPos feet = entity.blockPosition();
            for (BlockPos offset : thornCageOffsets(hasToad)) {
                changed += placeBerry(context, feet.offset(offset)) ? 1 : 0;
            }
            changed += placeBerry(context, feet) ? 1 : 0;
        }
        return new ImpactResult(trapped.size(), changed, 0);
    }

    private static boolean placeBerry(final BrewImpact context, final BlockPos pos) {
        final ServerLevel level = context.level();
        final BlockState berry = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(BlockStateProperties.AGE_3, 3);
        return level.getBlockState(pos).canBeReplaced()
            && berry.canSurvive(level, pos) && MagicBlockProtection.mayReplace(level, pos, context.owner())
            && level.setBlockAndUpdate(pos, berry);
    }

    static ImpactResult placeVines(final BrewImpact context) {
        final BlockPos center = context.blockCenter();
        final boolean hasToad = hasOwnedFamiliar(context, "toad");
        final int radius = Math.clamp(context.blockRadius() + (hasToad ? 2 : 1), 1, 12);
        final List<BlockPos> candidates = BrewArea.sphere(center, radius)
            .filter(pos -> context.level().getBlockState(pos).canBeReplaced()
                || context.level().getBlockState(pos).is(BlockTags.LEAVES))
            .sorted(Comparator.comparingDouble(pos -> pos.distSqr(center)))
            .limit(256)
            .toList();
        final Set<BlockPos> candidateSet = Set.copyOf(candidates);
        final Set<BlockPos> placed = new HashSet<>();
        int changed = 0;
        for (BlockPos seed : candidates.stream().filter(pos -> pos.distSqr(center) <= 4.0).limit(8).toList()) {
            final Optional<BlockState> vine = vineFor(context.level(), seed);
            if (vine.isPresent() && MagicBlockProtection.mayReplace(context.level(), seed, context.owner())
                && context.level().setBlockAndUpdate(seed, vine.orElseThrow())) {
                placed.add(seed);
                changed++;
            }
        }
        for (int pass = 0; pass < radius * 2 && changed < 128; pass++) {
            final Set<BlockPos> additions = new HashSet<>();
            for (BlockPos source : List.copyOf(placed)) {
                final BlockState sourceState = context.level().getBlockState(source);
                for (Direction wallFace : vineFaces(sourceState)) {
                    for (BlockPos offset : vineTraversalOffsets(wallFace, hasToad)) {
                        final BlockPos target = source.offset(offset);
                        if (!candidateSet.contains(target) || placed.contains(target) || additions.contains(target)) {
                            continue;
                        }
                        final Optional<BlockState> vine = vineFor(context.level(), target);
                        if (vine.isPresent() && MagicBlockProtection.mayReplace(context.level(), target, context.owner())
                            && context.level().setBlockAndUpdate(target, vine.orElseThrow())) {
                            additions.add(target);
                            changed++;
                        }
                    }
                }
            }
            if (additions.isEmpty()) {
                break;
            }
            placed.addAll(additions);
        }
        return ImpactResult.blocks(changed);
    }

    private static List<Direction> vineFaces(final BlockState state) {
        if (!state.is(Blocks.VINE)) {
            return List.of();
        }
        return WALL_FACES.stream()
            .filter(direction -> state.getValue(VineBlock.getPropertyForFace(direction)))
            .toList();
    }

    private static Optional<BlockState> vineFor(final ServerLevel level, final BlockPos position) {
        for (Direction direction : WALL_FACES) {
            if (VineBlock.isAcceptableNeighbour(level, position.relative(direction), direction)) {
                return Optional.of(Blocks.VINE.defaultBlockState()
                    .setValue(VineBlock.getPropertyForFace(direction), true));
            }
        }
        final BlockState above = level.getBlockState(position.above());
        if (!above.is(Blocks.VINE)) {
            return Optional.empty();
        }
        BlockState hanging = Blocks.VINE.defaultBlockState();
        boolean connected = false;
        for (Direction direction : WALL_FACES) {
            if (above.getValue(VineBlock.getPropertyForFace(direction))) {
                hanging = hanging.setValue(VineBlock.getPropertyForFace(direction), true);
                connected = true;
            }
        }
        return connected && hanging.canSurvive(level, position) ? Optional.of(hanging) : Optional.empty();
    }

    private static boolean hasOwnedFamiliar(final BrewImpact context, final String id) {
        if (!(context.owner() instanceof LivingEntity owner)) {
            return false;
        }
        return !context.level().getEntities(
            ModEntities.ALL.get(id).get(),
            new AABB(owner.blockPosition()).inflate(16.0),
            familiar -> familiar.isAlive() && CreatureBehaviorState.isOwnedBy(familiar, owner.getUUID())
        ).isEmpty();
    }

    private static List<BlockPos> vineTraversalOffsets(
        final Direction wallFace,
        final boolean hasToadFamiliar
    ) {
        if (!wallFace.getAxis().isHorizontal()) {
            throw new IllegalArgumentException("Vines require a horizontal wall face");
        }
        final Direction lateral = wallFace.getAxis() == Direction.Axis.X ? Direction.NORTH : Direction.EAST;
        final int reach = hasToadFamiliar ? 2 : 1;
        return Stream.concat(
            Stream.of(BlockPos.ZERO.above(), BlockPos.ZERO.below()),
            java.util.stream.IntStream.rangeClosed(1, reach)
                .boxed()
                .flatMap(distance -> Stream.of(
                    BlockPos.ZERO.relative(lateral, distance),
                    BlockPos.ZERO.relative(lateral.getOpposite(), distance),
                    BlockPos.ZERO.above().relative(wallFace, distance),
                    BlockPos.ZERO.above().relative(wallFace.getOpposite(), distance),
                    BlockPos.ZERO.below().relative(wallFace, distance),
                    BlockPos.ZERO.below().relative(wallFace.getOpposite(), distance)
                ))
        ).distinct().toList();
    }

    private static List<BlockPos> thornCageOffsets(final boolean hasToadFamiliar) {
        final int height = hasToadFamiliar ? 2 : 1;
        return java.util.stream.IntStream.range(0, height)
            .boxed()
            .flatMap(y -> WALL_FACES.stream().map(direction -> BlockPos.ZERO.relative(direction).above(y)))
            .toList();
    }
}
