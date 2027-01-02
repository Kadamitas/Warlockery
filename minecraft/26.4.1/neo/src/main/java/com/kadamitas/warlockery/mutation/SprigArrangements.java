package com.kadamitas.warlockery.mutation;

import com.kadamitas.warlockery.block.BrambleBlock;
import com.kadamitas.warlockery.block.GrassperBlock;
import com.kadamitas.warlockery.block.LeechChestMemory;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.trap.CritterSnareBlock;
import com.kadamitas.warlockery.block.trap.CritterSnarePayload;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Local Sprig arrangements. Only the four sides and four corners of the selected centre are ingredients. */
public final class SprigArrangements {
    private enum Kind {
        LEECH_CHEST, GRASSPERS, BLOOD_POPPIES, SNARES, ENDER_BRAMBLE, WILD_BRAMBLE, STORM_SIMIAN, LOUSE
    }

    private SprigArrangements() {}

    public static InteractionResult tryUse(final UseOnContext context, final BlockPos center) {
        final Level world = context.getLevel();
        final Player player = context.getPlayer();
        if (player == null || player.isSpectator() || !world.hasChunksAt(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            return InteractionResult.PASS;
        }
        final List<BlockPos> sides = List.of(center.north(), center.east(), center.south(), center.west());
        final Kind kind = identify(world, center, sides);
        if (kind == null) return InteractionResult.PASS;
        if (!(world instanceof ServerLevel level)) return InteractionResult.SUCCESS;

        final Plan plan = new Plan(level, center, player);
        if (!plan.prepare(kind, sides) || !plan.commit()) return InteractionResult.FAIL;
        if (!player.hasInfiniteMaterials()) {
            context.getItemInHand().hurtAndBreak(1, player, context.getHand().asEquipmentSlot());
        }
        level.sendParticles(ParticleTypes.ITEM_SLIME, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
            16, 1.0, 0.5, 1.0, 0.05);
        return InteractionResult.SUCCESS;
    }

    private static @Nullable Kind identify(final Level level, final BlockPos center, final List<BlockPos> sides) {
        final BlockState root = level.getBlockState(center);
        if (root.is(Blocks.TRAPPED_CHEST)) {
            return sides.stream().allMatch(pos -> level.getBlockState(pos).is(Blocks.VINE) && water(level, pos.below()))
                ? Kind.LEECH_CHEST : null;
        }
        if (root.is(Blocks.CHEST)) {
            return water(level, center.below()) && sides.stream().allMatch(pos -> level.getBlockState(pos).is(Blocks.SHORT_GRASS))
                ? Kind.GRASSPERS : null;
        }
        if (root.is(block("leechchest"))) {
            return water(level, center.below()) && sides.stream().allMatch(pos -> level.getBlockState(pos).is(Blocks.POPPY))
                ? Kind.BLOOD_POPPIES : null;
        }
        if (root.is(Blocks.SUGAR_CANE) || root.is(Blocks.CACTUS)) {
            if (!sides.stream().allMatch(pos -> level.getBlockState(pos).is(block("spanishmoss")) && water(level, pos.below()))) {
                return null;
            }
            return root.is(Blocks.CACTUS) ? Kind.WILD_BRAMBLE : Kind.ENDER_BRAMBLE;
        }
        if (root.getBlock() instanceof CritterSnareBlock && root.getValue(CritterSnareBlock.PAYLOAD) == CritterSnarePayload.SILVERFISH) {
            return sides.stream().filter(pos -> level.getBlockState(pos).is(Blocks.LILY_PAD)).count() >= 2
                && sides.stream().anyMatch(pos -> water(level, pos.below()))
                ? Kind.LOUSE : null;
        }
        if (root.is(AdvancedMutationTags.Blocks.COBWEBS) && water(level, center.below())) {
            if (sides.stream().allMatch(pos -> level.getBlockState(pos).is(block("alder_sapling")))) return Kind.SNARES;
            if (sides.stream().map(level::getBlockState).allMatch(state ->
                    state.is(Blocks.COCOA) && state.getValue(CocoaBlock.AGE) == CocoaBlock.MAX_AGE)) return Kind.STORM_SIMIAN;
        }
        return null;
    }

    private static Block block(final String id) {
        return ModBlocks.ALL.get(id).get();
    }

    private static boolean water(final Level level, final BlockPos pos) {
        return level.getFluidState(pos).is(AdvancedMutationTags.Fluids.MUTATION_WATER);
    }

    static boolean eligibleHost(final Mob mob, final Player player) {
        return mob.isAlive() && !mob.isPassenger() && !mob.isVehicle() && !EntityPresence.isBoundFamiliar(mob)
            && (!(mob instanceof TamableAnimal pet) || !pet.isTame() || pet.isOwnedBy(player));
    }

    private record Change(BlockState before, BlockState after) {}

    private static final class Plan {
        private final ServerLevel level;
        private final BlockPos center;
        private final Player player;
        private final Map<BlockPos, Change> changes = new LinkedHashMap<>();
        private final Map<BlockPos, ItemStack> corners = new LinkedHashMap<>();
        private final List<Mob> hosts = new ArrayList<>(2);
        private @Nullable String summoned;
        private boolean leechChest;

        Plan(final ServerLevel level, final BlockPos center, final Player player) {
            this.level = level;
            this.center = center;
            this.player = player;
        }

        private void replace(final BlockPos pos, final BlockState result) {
            changes.put(pos, new Change(level.getBlockState(pos), result));
        }

        private boolean prepare(final Kind kind, final List<BlockPos> sides) {
            final BlockState air = Blocks.AIR.defaultBlockState();
            switch (kind) {
                case LEECH_CHEST -> {
                    if (!emptyChest()) return false;
                    leechChest = true;
                    replace(center, block("leechchest").defaultBlockState());
                    sides.forEach(pos -> replace(pos, air));
                }
                case GRASSPERS, BLOOD_POPPIES, SNARES -> {
                    if (kind == Kind.GRASSPERS && !emptyChest()) return false;
                    if (kind == Kind.BLOOD_POPPIES && !LeechChestMemory.get(level).samples(center).isEmpty()) return false;
                    if (kind == Kind.SNARES && !host(mob -> mob.getType() == EntityTypes.ZOMBIE)) return false;
                    replace(center, air);
                    final BlockState plant = block(kind == Kind.GRASSPERS ? "grassper"
                        : kind == Kind.BLOOD_POPPIES ? "bloodrose" : "crittersnare").defaultBlockState();
                    for (final BlockPos pos : sides) {
                        if (!plant.canSurvive(level, pos)) return false;
                        replace(pos, plant);
                    }
                }
                case ENDER_BRAMBLE, WILD_BRAMBLE -> {
                    if (!loadCorners()) return false;
                    final boolean wild = kind == Kind.WILD_BRAMBLE;
                    if (wild ? count(stack -> stack.is(Items.BONE_MEAL)) != 2 || count(stack -> stack.is(Items.BLAZE_POWDER)) != 2
                            : count(stack -> stack.is(Items.ENDER_PEARL)) != 4) return false;
                    final Block stem = wild ? Blocks.CACTUS : Blocks.SUGAR_CANE;
                    final BlockState bramble = block("bramble").defaultBlockState().setValue(BrambleBlock.WILD, wild);
                    int height = 1;
                    while (height < (wild ? 5 : 16) && level.getBlockState(center.above(height)).is(stem)) height++;
                    // Replace the whole column from the top so a neighbour update cannot uproot the next stem.
                    for (int offset = height - 1; offset >= 0; offset--) replace(center.above(offset), bramble);
                    sides.forEach(pos -> replace(pos, air));
                }
                case LOUSE, STORM_SIMIAN -> {
                    if (!loadCorners() || count(AdvancedMutationResolver::isChargedAttunedStone) != 1) return false;
                    if (kind == Kind.LOUSE) {
                        if (count(stack -> stack.is(ModItems.ALL.get("ingredient_verdant_catalyst").get())) != 2
                            || count(stack -> stack.is(ModItems.ALL.get("ingredient_dog_tongue").get())) != 1) return false;
                        summoned = "parasytic_louse";
                        // The other two sides are optional. Never erase unrelated blocks beside a snare.
                        sides.stream().filter(pos -> level.getBlockState(pos).is(Blocks.LILY_PAD)).forEach(pos -> replace(pos, air));
                    } else {
                        if (count(stack -> stack.is(AdvancedMutationTags.Items.MUTANDIS_EXTREMIS)) != 2
                            || count(stack -> stack.is(Items.POPPY)) != 1
                            || !host(mob -> mob.getType() == ModEntities.ALL.get("owl").get())
                            || !host(mob -> mob.getType() == EntityTypes.WOLF)) return false;
                        summoned = "storm_simian";
                        sides.forEach(pos -> replace(pos, air));
                    }
                    replace(center, air);
                }
            }
            return true;
        }

        private boolean emptyChest() {
            return level.getBlockState(center).getValue(ChestBlock.TYPE) == ChestType.SINGLE
                && level.getBlockEntity(center) instanceof ChestBlockEntity chest
                && chest.getLootTable() == null && !chest.isLocked() && chest.isEmpty();
        }

        private boolean host(final Predicate<Mob> accepts) {
            final Vec3 origin = Vec3.atCenterOf(center);
            final var match = level.getEntitiesOfClass(Mob.class, new AABB(center).inflate(1.0),
                    mob -> accepts.test(mob) && eligibleHost(mob, player))
                .stream().min(Comparator.comparingDouble(mob -> mob.distanceToSqr(origin)));
            match.ifPresent(hosts::add);
            return match.isPresent();
        }

        private boolean loadCorners() {
            for (final Direction side : Direction.Plane.HORIZONTAL) {
                final BlockPos corner = center.relative(side).relative(side.getClockWise());
                if (!(level.getBlockState(corner).getBlock() instanceof GrassperBlock)) return false;
                final var stack = GrassperBlock.storedItem(level, corner);
                if (stack.isEmpty()) return false;
                corners.put(corner, stack.orElseThrow());
            }
            return true;
        }

        private long count(final Predicate<ItemStack> accepts) {
            return corners.values().stream().filter(accepts).count();
        }

        private boolean allowed() {
            for (final var entry : changes.entrySet()) {
                final BlockPos pos = entry.getKey();
                // Only the explicitly verified empty chest can be replaced despite its block entity.
                if (pos.equals(center) && entry.getValue().before().hasBlockEntity()) {
                    if (!MagicBlockProtection.mayUse(level, pos, player)) return false;
                } else if (!MagicBlockProtection.mayReplace(level, pos, player)) return false;
            }
            for (final BlockPos pos : corners.keySet()) {
                if (!MagicBlockProtection.mayUse(level, pos, player)) return false;
            }
            for (final Mob host : hosts) {
                if (!MagicBlockProtection.mayUse(level, host.blockPosition(), player)) return false;
            }
            return intact();
        }

        // A claim or entity-spawn listener may itself have changed the world. Check again before consuming anything.
        private boolean intact() {
            for (final var entry : changes.entrySet()) {
                if (level.getBlockState(entry.getKey()) != entry.getValue().before()) return false;
            }
            final BlockState state = level.getBlockState(center);
            if ((state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST)) && !emptyChest()) return false;
            if (state.is(block("leechchest")) && !LeechChestMemory.get(level).samples(center).isEmpty()) return false;
            for (final var entry : corners.entrySet()) {
                if (!(level.getBlockState(entry.getKey()).getBlock() instanceof GrassperBlock)
                    || !ItemStack.matches(GrassperBlock.storedItem(level, entry.getKey()).orElse(ItemStack.EMPTY), entry.getValue())) {
                    return false;
                }
            }
            return hosts.stream().allMatch(mob -> eligibleHost(mob, player));
        }

        private boolean commit() {
            if (!allowed()) return false;
            Mob creature = null;
            if (summoned != null) {
                if (!(ModEntities.ALL.get(summoned).get().create(level, EntitySpawnReason.EVENT) instanceof Mob mob)) return false;
                mob.snapTo(Vec3.atBottomCenterOf(center));
                mob.setPersistenceRequired();
                if (!level.addFreshEntity(mob)) return false;
                if (!intact()) {
                    mob.discard();
                    return false;
                }
                creature = mob;
            }
            final int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            final List<BlockPos> written = new ArrayList<>();
            for (final var entry : changes.entrySet()) {
                final BlockPos pos = entry.getKey();
                if (level.getBlockState(pos) != entry.getValue().before() || !level.setBlock(pos, entry.getValue().after(), flags)) {
                    if (creature != null) creature.discard();
                    for (BlockPos done : written.reversed()) {
                        final Change edit = changes.get(done);
                        if (level.getBlockState(done) == edit.after()) level.setBlock(done, edit.before(), flags);
                    }
                    return false;
                }
                written.add(pos);
            }
            if (leechChest) LeechChestMemory.get(level).clear(center);
            corners.keySet().forEach(pos -> GrassperBlock.takeStoredItem(level, pos));
            hosts.forEach(Mob::discard);
            for (final var entry : changes.entrySet()) {
                level.updateNeighborsAt(entry.getKey(), entry.getValue().before().getBlock());
                entry.getValue().after().updateNeighbourShapes(level, entry.getKey(), Block.UPDATE_ALL);
            }
            return true;
        }
    }
}
