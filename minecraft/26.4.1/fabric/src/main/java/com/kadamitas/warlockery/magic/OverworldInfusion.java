package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class OverworldInfusion {
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private OverworldInfusion() {
    }

    static InteractionResult push(final ServerPlayer player, final LivingEntity target, final boolean high) {
        return MagicPathRuntime.cast(player, MagicPath.OVERWORLD, high ? 4 : 2, () -> {
            if (!InfusionAim.hostileTarget(player, target) || SLOTS.stream().map(target::getItemBySlot)
                .noneMatch(item -> item.is(MagicCompatibilityTags.METAL_EQUIPMENT))) return false;
            final Vec3 look = player.getLookAngle();
            target.setDeltaMovement(look.x * 2.4, high ? 1.5 : 0.3, look.z * 2.4);
            target.syncVelocity = true;
            return true;
        });
    }

    static InteractionResult disarm(final ServerPlayer player, final Mob target) {
        return MagicPathRuntime.cast(player, MagicPath.OVERWORLD, 2, () -> {
            final ItemStack held = target.getMainHandItem();
            if (!held.is(MagicCompatibilityTags.METAL_EQUIPMENT)) return false;
            if (target.spawnAtLocation((ServerLevel) player.level(), held.copy(), 2.0F) == null) return false;
            target.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            return true;
        });
    }

    static void extract(final ServerPlayer player) {
        if (!MagicPathState.spend(player, MagicPath.OVERWORLD, 1)) {
            player.stopUsingItem();
            return;
        }
        final ServerLevel level = (ServerLevel) player.level();
        final BlockPos origin = player.blockPosition();
        final AABB area = new AABB(origin).inflate(6);
        final List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, area);
        final List<AABB> offerings = drops.isEmpty() ? List.of() : RitualOfferingProtection.nearbyZones(level, area);
        for (final ItemEntity item : drops) {
            if (offerings.stream().anyMatch(zone -> zone.intersects(item.getBoundingBox()))) continue;
            final var stack = item.getItem();
            if (!stack.is(MagicCompatibilityTags.METAL_DROPS) && !stack.is(MagicCompatibilityTags.METAL_EQUIPMENT)
                && !stack.is(Items.IRON_INGOT) && !stack.is(Items.GOLD_INGOT) && !stack.is(Items.COPPER_INGOT)) continue;
            final Vec3 delta = player.getEyePosition().subtract(item.position());
            item.setPos(item.position().add(delta.scale(1.0 / Math.max(1, delta.length()))));
        }
        int reserve = MagicPathState.reserve(player, MagicPath.OVERWORLD);
        for (final BlockPos cell : BlockPos.betweenClosed(origin.offset(-6, -3, -6), origin.offset(6, 3, 6))) {
            if (reserve < 2) break;
            if (level.isLoaded(cell) && ore(level.getBlockState(cell))
                && convert(player, cell.immutable(), 1).consumesAction()) reserve -= 2;
        }
    }

    private static boolean ore(final BlockState state) {
        return state.is(MagicCompatibilityTags.OVERWORLD_TRANSMUTABLE_ORES) || state.is(BlockTags.IRON_ORES)
            || state.is(BlockTags.GOLD_ORES) || state.is(BlockTags.COPPER_ORES);
    }

    static InteractionResult convert(final ServerPlayer player, final BlockPos pos, final int count) {
        final ServerLevel level = (ServerLevel) player.level();
        final BlockState state = level.getBlockState(pos);
        if (!ore(state)) return InteractionResult.FAIL;
        final var input = new SingleRecipeInput(new ItemStack(state.getBlock()));
        final var ingot = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level)
            .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
        if (ingot.isEmpty() || !BuiltInRegistries.ITEM.getKey(ingot.getItem()).getPath().endsWith("_ingot")) {
            return InteractionResult.FAIL;
        }
        return MagicPathRuntime.cast(player, MagicPath.OVERWORLD, 2, () -> {
            if (!MagicBlockProtection.mayReplace(level, pos, player)
                || !level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState())) return false;
            Block.popResource(level, pos, ingot.copyWithCount(count));
            return true;
        });
    }

    static InteractionResult raise(final ServerPlayer player, final BlockPos surface) {
        return MagicPathRuntime.cast(player, MagicPath.OVERWORLD, 2, () -> {
            final ServerLevel level = (ServerLevel) player.level();
            if (!level.getBlockState(surface.below(10)).isSolid()) return false;
            for (int dy = -5; dy <= 3; dy++) {
                final var pos = surface.above(dy);
                final var state = level.getBlockState(pos);
                if ((dy > 0 ? !state.canBeReplaced() : !state.is(MagicCompatibilityTags.EARTH_CONTROLLED_BLOCKS))
                    || !MagicBlockProtection.mayReplace(level, pos, player)) return false;
            }
            for (final var traveler : level.getEntitiesOfClass(LivingEntity.class, new AABB(surface.above()).expandTowards(0, 1, 0))) {
                traveler.teleportTo(traveler.getX(), traveler.getY() + 3, traveler.getZ());
            }
            for (int offset = 0; offset < 6; offset++) {
                final var from = surface.below(offset);
                level.setBlockAndUpdate(from.above(3), level.getBlockState(from));
                level.removeBlock(from, false);
            }
            return true;
        });
    }

    static InteractionResult wave(final ServerPlayer player, final int seconds) {
        return MagicPathRuntime.cast(player, MagicPath.OVERWORLD, 6 * seconds, () -> {
            MagicConstructData.get((ServerLevel) player.level()).startWave(player, seconds);
            return true;
        });
    }
}
