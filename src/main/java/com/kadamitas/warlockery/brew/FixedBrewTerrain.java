package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModFluids;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

final class FixedBrewTerrain {
    private static final List<Direction> SPREAD = List.of(Direction.EAST, Direction.WEST, Direction.SOUTH,
        Direction.NORTH, Direction.UP, Direction.DOWN);
    private static final Set<Item> EARTH_EQUIPMENT = Set.of(
        Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_PICKAXE, Items.IRON_SHOVEL, Items.IRON_HOE,
        Items.GOLDEN_SWORD, Items.GOLDEN_AXE, Items.GOLDEN_PICKAXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_HOE,
        Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS,
        Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS,
        Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS
    );

    private FixedBrewTerrain() {
    }

    // Fixed recipes use material solidity, including non-full blocks such as fences.
    @SuppressWarnings("deprecation")
    static boolean solid(final BlockState state) {
        return !state.is(Blocks.COBWEB) && !state.is(Blocks.BAMBOO_SAPLING) && state.isSolid();
    }

    static boolean allowed(final BrewImpact c, final BlockPos pos) {
        return MagicBlockProtection.mayReplace(c.level(), pos, c.owner());
    }

    static ImpactResult pour(final BrewImpact c, final String id) {
        final BlockPos destination = FixedBrewRuntime.placement(c);
        final BlockState fluid = (id.equals("hollow_tears") ? ModFluids.HOLLOW_TEARS_SOURCE : ModFluids.SPIRIT_SOURCE)
            .get().defaultFluidState().createLegacyBlock();
        return FixedBrewRuntime.accepted(place(c, destination, fluid));
    }

    static ImpactResult solidify(final BrewImpact c, final String id) {
        final BlockHitResult hit = FixedBrewRuntime.block(c);
        if (hit == null) {
            return ImpactResult.ZERO;
        }
        final BlockPos pos = hit.getBlockPos();
        final BlockPos origin = tears(c.level(), pos) ? pos : pos.relative(hit.getDirection());
        if (!tears(c.level(), origin)) {
            return ImpactResult.ZERO;
        }
        final Block replacement = switch (id) {
            case "solidify_dirt" -> Blocks.DIRT;
            case "solidify_stone" -> Blocks.STONE;
            case "solidify_sand" -> Blocks.SAND;
            case "solidify_sandstone" -> Blocks.SANDSTONE;
            default -> Blocks.AIR;
        };
        return FixedBrewRuntime.accepted(spread(c, origin, 64, replacement));
    }

    private static boolean tears(final ServerLevel level, final BlockPos pos) {
        final var fluid = level.getFluidState(pos);
        return fluid.is(ModFluids.HOLLOW_TEARS_SOURCE.get()) || fluid.is(ModFluids.FLOWING_HOLLOW_TEARS.get());
    }

    // Iterative depth-first traversal avoids overflowing the JVM stack for deep connected pools.
    // Only neighbors are processed initially. A connected neighbor can lead back to the origin.
    private static int spread(final BrewImpact c, final BlockPos origin, final int reach, final Block replacement) {
        final ServerLevel level = c.level();
        final ArrayDeque<Step> path = new ArrayDeque<>();
        path.push(new Step(origin, 0));
        int changed = 0;
        while (!path.isEmpty()) {
            final Step step = path.pop();
            if (step.index() == SPREAD.size()) {
                continue;
            }
            path.push(new Step(step.pos(), step.index() + 1));
            final BlockPos pos = step.pos().relative(SPREAD.get(step.index()));
            if (!level.isLoaded(pos) || !(replacement == Blocks.ICE
                ? level.getBlockState(pos).is(Blocks.WATER) : tears(level, pos))
                || !allowed(c, pos) || !level.setBlockAndUpdate(pos, replacement.defaultBlockState())) {
                continue;
            }
            changed++;
            if (replacement == Blocks.AIR && allowed(c, pos.below()) && level.removeBlock(pos.below(), false)) {
                changed++;
            }
            if (Math.abs(origin.getX() - pos.getX()) < reach && Math.abs(origin.getY() - pos.getY()) < reach
                && Math.abs(origin.getZ() - pos.getZ()) < reach) {
                path.push(new Step(pos, 0));
            }
        }
        return changed;
    }

    private record Step(BlockPos pos, int index) { }

    static ImpactResult freeze(final BrewImpact c) {
        final Entity victim = FixedBrewRuntime.victim(c);
        if (victim != null) {
            return encase(c, victim);
        }
        final BlockHitResult hit = FixedBrewRuntime.block(c);
        if (hit == null) {
            return ImpactResult.ZERO;
        }
        final BlockPos struck = hit.getBlockPos();
        if (SPREAD.stream().anyMatch(side -> c.level().getBlockState(struck.relative(side)).is(Blocks.WATER))) {
            return FixedBrewRuntime.accepted(spread(c, struck, 3, Blocks.ICE));
        }
        if (hit.getDirection() == Direction.DOWN) {
            return ImpactResult.ZERO;
        }
        final BlockPos center = hit.getDirection() == Direction.UP ? struck : struck.relative(hit.getDirection());
        final BlockPos base = solid(c.level().getBlockState(center)) ? center.above() : center;
        final double yaw = c.owner() == null ? 0 : Math.toRadians(c.owner().getYRot());
        int placed = 0;
        final int halfWidth = c.owner() == null ? 0 : 1;
        for (int column = -halfWidth; column <= halfWidth; column++) {
            final BlockPos foot = base.offset((int) Math.round(column * Math.cos(yaw)), 0,
                (int) Math.round(column * Math.sin(yaw)));
            for (int y = 0; y < 3; y++) {
                placed += place(c, foot.above(y), Blocks.ICE.defaultBlockState());
            }
        }
        return FixedBrewRuntime.accepted(placed);
    }

    private static ImpactResult encase(final BrewImpact c, final Entity victim) {
        final BlockPos base = BlockPos.containing(Math.round(victim.getX()), victim.getY(), Math.round(victim.getZ()));
        final var type = victim.getType();
        if (victim.typeHolder().is(WarlockeryTags.EntityTypes.DEMONS) || type == EntityTypes.BLAZE
            || type == EntityTypes.ENDER_DRAGON || type == EntityTypes.WITHER || type == EntityTypes.IRON_GOLEM
            || type == ModEntities.ALL.get("ent").get() || type == ModEntities.ALL.get("thorned_pursuer").get()) {
            return FixedBrewRuntime.accepted(place(c, base, Blocks.WATER.defaultBlockState()));
        }
        int placed = 0;
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-2, -1, -2), base.offset(1, 2, 1))) {
            final int x = pos.getX() - base.getX();
            final int z = pos.getZ() - base.getZ();
            if (x == -2 || z == -2 || x == 1 || z == 1 || pos.getY() == base.getY() + 2 || pos.equals(base.below())) {
                placed += place(c, pos, Blocks.ICE.defaultBlockState());
            }
        }
        if (victim instanceof Creeper creeper) {
            BrewExplosion.detonate(c.level(), creeper, c.owner(), creeper.position(),
                creeper.isPowered() ? 6.0F : 3.0F, Level.ExplosionInteraction.MOB);
            creeper.discard();
        }
        return FixedBrewRuntime.accepted(placed);
    }

    private static int place(final BrewImpact c, final BlockPos pos, final BlockState state) {
        return c.level().isLoaded(pos) && !solid(c.level().getBlockState(pos)) && allowed(c, pos)
            && c.level().setBlockAndUpdate(pos, state) ? 1 : 0;
    }

    static ImpactResult erode(final BrewImpact c) {
        final ServerLevel level = c.level();
        final Entity victim = FixedBrewRuntime.victim(c);
        if (victim instanceof LivingEntity target) {
            target.hurtServer(level, level.damageSources().indirectMagic(
                c.directSource() == null ? target : c.directSource(), c.owner()), FixedBrewRuntime.enhanced(c) ? 10 : 8);
            for (EquipmentSlot slot : List.of(EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                final ItemStack stack = target.getItemBySlot(slot);
                if (stack.isDamageableItem() && EARTH_EQUIPMENT.contains(stack.getItem())) {
                    stack.hurtAndBreak(100, target, slot);
                }
            }
            return ImpactResult.entities(1);
        }
        final BlockHitResult hit = FixedBrewRuntime.block(c);
        if (hit == null) {
            return ImpactResult.ZERO;
        }
        final BlockPos center = hit.getBlockPos();
        int obsidian = 0;
        int changed = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, -2, -2), center.offset(2, 2, 2))) {
            final int r = 2 - Math.abs(center.getY() - pos.getY());
            final int dx = Math.abs(center.getX() - pos.getX());
            final int dz = Math.abs(center.getZ() - pos.getZ());
            if (Math.max(dx, dz) > r || dx + dz > (r == 2 ? 3 : r)) {
                continue;
            }
            final BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !state.is(BlockTags.FIRE) && !state.is(Blocks.WATER) && !state.is(Blocks.LAVA)
                && allowed(c, pos) && level.removeBlock(pos, false)) {
                changed++;
                obsidian += state.is(Blocks.OBSIDIAN) ? 1 : 0;
            }
        }
        if (obsidian > 0) {
            level.addFreshEntity(new ItemEntity(level, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
                new ItemStack(Blocks.OBSIDIAN, obsidian)));
        }
        return FixedBrewRuntime.accepted(changed);
    }

    static ImpactResult substitute(final BrewImpact c) {
        final BlockHitResult hit = FixedBrewRuntime.block(c);
        if (hit == null || !BrewGrowthActions.canEdit(c.level(), hit.getBlockPos(), c.owner())) {
            return ImpactResult.ZERO;
        }
        final ServerLevel level = c.level();
        final int radius = FixedBrewRuntime.enhanced(c) ? 6 : 4;
        final List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class,
            AABB.ofSize(c.center(), radius * 2, radius * 2, radius * 2),
            item -> item.distanceToSqr(c.center()) <= radius * radius && !item.getItem().isEmpty()
                && item.getItem().getItem() instanceof BlockItem);
        if (items.isEmpty()) {
            return ImpactResult.ZERO;
        }
        final BlockPos origin = hit.getBlockPos();
        final Block material = level.getBlockState(origin).getBlock();
        int changed = 0;
        int index = 0;
        for (BlockPos candidate : BlockPos.spiralAround(origin, radius, Direction.EAST, Direction.SOUTH)) {
            if (index == items.size()) {
                break;
            }
            if (candidate.distSqr(origin) >= radius * radius) {
                continue;
            }
            final BlockPos pos = surface(level, candidate, material);
            if (pos == null || !allowed(c, pos)) {
                continue;
            }
            final ItemEntity offering = items.get(index);
            final ItemStack stack = offering.getItem().copy();
            final Block replacement = ((BlockItem) stack.getItem()).getBlock();
            if (level.setBlockAndUpdate(pos, replacement.defaultBlockState())) {
                changed++;
                stack.shrink(1);
                if (stack.isEmpty()) {
                    offering.discard();
                    index++;
                } else {
                    offering.setItem(stack);
                }
            }
        }
        for (int left = changed; left > 0; left -= 64) {
            level.addFreshEntity(new ItemEntity(level, origin.getX() + 0.5, origin.getY() + 1.5, origin.getZ() + 0.5,
                new ItemStack(material, Math.min(64, left))));
        }
        return FixedBrewRuntime.accepted(changed);
    }

    private static @Nullable BlockPos surface(final ServerLevel level, final BlockPos base, final Block material) {
        for (int y : new int[] {0, 1, -1, 2, -2}) {
            final BlockPos pos = base.above(y);
            if (level.getBlockState(pos).is(material) && level.getBlockState(pos.above()).canBeReplaced()) {
                return pos;
            }
        }
        return null;
    }
}
