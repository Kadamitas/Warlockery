package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkGesture;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkPreview;
import com.kadamitas.warlockery.world.GoblinEnclaveData;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;

final class GoblinConstruction {
    private static final List<BlockPos> HUT_OFFSETS = List.of(
        new BlockPos(7, 0, 0), new BlockPos(-7, 0, 0),
        new BlockPos(0, 0, 7), new BlockPos(0, 0, -7),
        new BlockPos(9, 0, 7), new BlockPos(-9, 0, -7)
    );

    private GoblinConstruction() {
    }

    static Optional<BlockPos> findHutSite(final GoblinEntity goblin, final ServerLevel level) {
        return HUT_OFFSETS.stream()
            .map(offset -> surface(goblin, level, goblin.blockPosition().offset(offset)))
            .flatMap(Optional::stream)
            .filter(position -> GoblinEnclaveRuntime.enclaveKey(goblin)
                .map(key -> GoblinEnclaveData.get(level).canSiteHut(key, position)).orElse(true))
            .filter(position -> clearHutFootprint(goblin, level, position))
            .findFirst();
    }

    static Optional<BlockPos> findTunnelEntrance(
        final GoblinEntity goblin,
        final ServerLevel level
    ) {
        return List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST).stream()
            .map(direction -> surface(goblin, level, goblin.blockPosition().relative(direction, 8)))
            .flatMap(Optional::stream)
            .map(BlockPos::below)
            .filter(position -> !humanVillagerNearby(level, position))
            .filter(position -> canExcavate(goblin, level, position))
            .findFirst();
    }

    static boolean clearHutFootprint(
        final GoblinEntity goblin,
        final ServerLevel level,
        final BlockPos center
    ) {
        if (!level.hasChunksAt(center.offset(-1, -1, -2), center.offset(1, 2, 2))) {
            return false;
        }
        int reads = 0;
        boolean clear = true;
        for (final BlockPos position : BlockPos.betweenClosed(
            center.offset(-1, 0, -2), center.offset(1, 2, 2)
        )) {
            if (position.getZ() == center.getZ() + 2 && position.getY() < center.getY() + 2) {
                continue;
            }
            reads++;
            clear &= level.getWorldBorder().isWithinBounds(position)
                && level.getBlockEntity(position) == null
                && level.getFluidState(position).isEmpty()
                && level.getBlockState(position).canBeReplaced();
        }
        for (final BlockPos position : BlockPos.betweenClosed(
            center.offset(-1, -1, -2), center.offset(1, -1, 1)
        )) {
            reads++;
            clear &= level.getFluidState(position).isEmpty()
                && level.getBlockState(position).isFaceSturdy(level, position, Direction.UP);
        }
        goblin.goblinCounters().chargedBlockReads += reads;
        return clear && !humanVillagerNearby(level, center)
            && !BoundedEntityQuery.any(level, LivingEntity.class, hutInterior(center),
                living -> living.isAlive() && !living.isSpectator());
    }

    static AABB hutInterior(final BlockPos center) {
        return new AABB(center.offset(-1, 0, -2)).expandTowards(2, 2, 3);
    }

    static List<BlockPlacement> hutPlacements(final BlockPos center, final HutMaterials chosen) {
        final List<BlockPlacement> placements = new ArrayList<>();
        for (int y = 0; y < 2; y++) {
            BlockPos.betweenClosedStream(center.offset(-1, y, -2), center.offset(1, y, 1))
                .filter(position -> Math.abs(position.getX() - center.getX()) == 1
                    || position.getZ() == center.getZ() - 2
                    || position.getZ() == center.getZ() + 1)
                .filter(position -> !(position.getX() == center.getX()
                    && position.getZ() == center.getZ() + 1))
                // Leave a high opening along each side and the back. The three sod
                // blocks form the ridge, freeing three planks for a sheltered entry.
                .filter(position -> position.getY() == center.getY()
                    || (position.getZ() != center.getZ() - 1 && position.getX() != center.getX()))
                .forEach(position -> placements.add(
                    new BlockPlacement(position.immutable(), chosen.dirt().defaultBlockState())
                ));
        }
        for (final BlockPos position : BlockPos.betweenClosed(center.offset(-1, 2, -2), center.offset(1, 2, 2))) {
            final boolean ridge = position.getX() == center.getX() && position.getZ() <= center.getZ();
            placements.add(new BlockPlacement(position.immutable(),
                (ridge ? chosen.dirt() : chosen.planks()).defaultBlockState()));
        }
        final BlockState foot = Blocks.BED.brown().defaultBlockState()
            .setValue(BedBlock.PART, BedPart.FOOT)
            .setValue(BedBlock.FACING, Direction.NORTH);
        placements.add(new BlockPlacement(center.immutable(), foot));
        placements.add(new BlockPlacement(center.north().immutable(),
            foot.setValue(BedBlock.PART, BedPart.HEAD)));
        return List.copyOf(placements);
    }

    static Optional<List<BlockPos>> tunnelBlocks(
        final GoblinEntity goblin,
        final ServerLevel level,
        final BlockPos start
    ) {
        final Direction direction = goblin.getDirection();
        final List<BlockPos> excavation = IntStream.range(0, 5)
            .mapToObj(step -> start.relative(direction, step).below(step / 2))
            .flatMap(base -> Stream.of(base, base.above()))
            .map(BlockPos::immutable)
            .toList();
        if (excavation.stream().anyMatch(position -> !canExcavate(goblin, level, position))) {
            return Optional.empty();
        }
        return Optional.of(excavation.stream()
            .filter(position -> !level.getBlockState(position).isAir())
            .toList());
    }

    private static boolean canExcavate(
        final GoblinEntity goblin,
        final ServerLevel level,
        final BlockPos position
    ) {
        if (!level.isLoaded(position)) {
            return false;
        }
        goblin.goblinCounters().chargedBlockReads++;
        final BlockState state = level.getBlockState(position);
        return level.getWorldBorder().isWithinBounds(position)
            && level.getBlockEntity(position) == null
            && level.getFluidState(position).isEmpty()
            && (state.isAir()
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.DIRT)
                || state.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.STONES)
                || state.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.COBBLESTONES)
                || state.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.GRAVELS))
            && state.getDestroySpeed(level, position) >= 0.0F;
    }

    static Optional<HutMaterials> hutMaterials(
        final GoblinEntity goblin,
        final ServerLevel level
    ) {
        final Optional<ItemStack> dirt = goblin.inventoryStacks()
            .filter(stack -> stack.is(ItemTags.DIRT))
            .filter(stack -> stack.getItem() instanceof BlockItem)
            .filter(stack -> goblin.countInventory(candidate -> candidate.is(stack.getItem()))
                >= GoblinEnclaveRules.HUT_DIRT_COST)
            .findFirst();
        final Optional<ItemStack> log = goblin.inventoryStacks()
            .filter(stack -> stack.is(net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags.NATURAL_LOGS)
                || stack.is(ItemTags.LOGS))
            .filter(stack -> goblin.countInventory(candidate -> candidate.is(stack.getItem()))
                >= GoblinEnclaveRules.HUT_LOG_COST)
            .findFirst();
        if (dirt.isEmpty() || log.isEmpty()) {
            return Optional.empty();
        }
        final Item dirtItem = dirt.orElseThrow().getItem();
        final ItemStack logStack = log.orElseThrow();
        final Optional<ItemStack> planks = plankRecipe(level, logStack);
        if (planks.isEmpty()
            || !(dirtItem instanceof BlockItem dirtBlock)
            || !(planks.orElseThrow().getItem() instanceof BlockItem plankBlock)) {
            return Optional.empty();
        }
        final Item logItem = logStack.getItem();
        if (!GoblinEnclaveRules.canAffordHut(
            goblin.countInventory(stack -> stack.is(dirtItem)),
            goblin.countInventory(stack -> stack.is(logItem)),
            0
        ) || planks.orElseThrow().getCount() * GoblinEnclaveRules.HUT_LOG_COST
            < GoblinEnclaveRules.HUT_MIN_PLANKS) {
            return Optional.empty();
        }
        return Optional.of(new HutMaterials(dirtItem, logItem, dirtBlock.getBlock(), plankBlock.getBlock()));
    }

    static Optional<ItemStack> plankRecipe(final ServerLevel level, final ItemStack log) {
        final CraftingInput input = CraftingInput.of(1, 1, List.of(log.copyWithCount(1)));
        return level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
            .map(recipe -> recipe.value().assemble(input))
            .filter(result -> !result.isEmpty() && result.is(ItemTags.PLANKS));
    }

    private static boolean humanVillagerNearby(final ServerLevel level, final BlockPos position) {
        return BoundedEntityQuery.any(
            level,
            Villager.class,
            new AABB(position).inflate(GoblinEnclaveRules.MEMBER_RADIUS, 8.0D,
                GoblinEnclaveRules.MEMBER_RADIUS),
            villager -> villager.getType() == EntityTypes.VILLAGER
        );
    }

    private static Optional<BlockPos> surface(
        final GoblinEntity goblin,
        final ServerLevel level,
        final BlockPos position
    ) {
        if (!level.isLoaded(position)) {
            return Optional.empty();
        }
        final int origin = goblin.blockPosition().getY();
        for (int y = origin + 4; y >= origin - 4; y--) {
            final BlockPos candidate = new BlockPos(position.getX(), y, position.getZ());
            if (!level.isLoaded(candidate)) {
                continue;
            }
            goblin.goblinCounters().chargedBlockReads++;
            if (level.getBlockState(candidate.below()).isFaceSturdy(level, candidate.below(), Direction.UP)
                && level.getBlockState(candidate).canBeReplaced()) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * A temporary, non-colliding view of the work. Until the bed is fitted, neither
     * the world nor the builder's inventory nor the enclave's housing count changes.
     */
    static final class HutBuild {
        // Two courses of wall, three roof sections, then the bed (both halves together).
        private static final int[] STARTS = {0, 5, 9, 12, 15, 20, 25, 30};
        final BlockPos center;
        final HutMaterials materials;
        final List<BlockPlacement> placements;
        private final List<WorkPreview> previews = new ArrayList<>();
        private int age;
        private long previousTick = Long.MIN_VALUE;

        HutBuild(final BlockPos center, final HutMaterials materials) {
            this.center = center;
            this.materials = materials;
            placements = hutPlacements(center, materials);
        }

        boolean atContact() {
            return age % GoblinEnclaveRules.HUT_STAGE_TICKS == GoblinEnclaveRules.HUT_STAGE_TICKS / 2;
        }

        boolean interrupted(final ServerLevel level) {
            return previousTick != Long.MIN_VALUE && level.getGameTime() > previousTick + 1;
        }

        /** True only on the last contact, when the real transaction is due. */
        boolean advance(final GoblinEntity builder, final ServerLevel level) {
            previousTick = level.getGameTime();
            final int step = age / GoblinEnclaveRules.HUT_STAGE_TICKS;
            final int from = STARTS[step];
            final boolean last = step == STARTS.length - 1;
            if (age % GoblinEnclaveRules.HUT_STAGE_TICKS == 0) {
                final WorkGesture gesture = last ? WorkGesture.FIT
                    : from < 15 ? WorkGesture.EARTH : WorkGesture.TIMBER;
                builder.showWork(gesture, placements.get(from).position());
            }
            if (atContact()) {
                if (last) {
                    return true;
                }
                for (int index = from; index < STARTS[step + 1]; index++) {
                    final BlockPlacement block = placements.get(index);
                    final WorkPreview preview = new WorkPreview(level, builder, block.position(), block.state(),
                        STARTS.length * GoblinEnclaveRules.HUT_STAGE_TICKS);
                    if (level.addFreshEntity(preview)) {
                        previews.add(preview);
                    }
                }
            }
            age++;
            return false;
        }

        void clear() {
            previews.forEach(WorkPreview::discard);
            previews.clear();
        }
    }

    record HutMaterials(Item dirtItem, Item logItem, Block dirt, Block planks) {
        void consume(final GoblinEntity goblin) {
            goblin.consumeInventory(stack -> stack.is(dirtItem), GoblinEnclaveRules.HUT_DIRT_COST);
            goblin.consumeInventory(stack -> stack.is(logItem), GoblinEnclaveRules.HUT_LOG_COST);
        }
    }

    record BlockPlacement(BlockPos position, BlockState state) {
    }
}
