package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.brew.custom.CustomBrewCloudRuntime;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModFluids;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

final class BrewTerrainRuntime {
    private BrewTerrainRuntime() {
    }

    static ImpactResult callRain(final BrewImpact context) {
        final var weather = context.level().getWeatherData();
        final int duration = (300 + context.level().getRandom().nextInt(600)) * 20;
        final boolean rain = !weather.isRaining();
        final boolean thunder = context.strength() >= 1 && !weather.isThundering();
        if (!rain && !thunder) {
            return ImpactResult.ZERO;
        }
        weather.setClearWeatherTime(0);
        if (rain) {
            weather.setRainTime(duration);
            weather.setRaining(true);
        }
        if (thunder) {
            weather.setThunderTime(duration);
            weather.setThundering(true);
        }
        return ImpactResult.event();
    }

    static ImpactResult extinguish(final BrewImpact context) {
        if (context.level().dimension().equals(Level.NETHER) && context.strength() < 2) {
            return ImpactResult.ZERO;
        }
        int targets = 0;
        for (LivingEntity entity : context.targets()) {
            final boolean blaze = entity.getType() == EntityTypes.BLAZE && context.strength() > 0;
            if (blaze || entity.isOnFire()) {
                entity.clearFire();
                if (blaze) {
                    harm(context, entity, 4.0F * (1 + context.strength()));
                }
                targets++;
            }
        }
        return new ImpactResult(targets, clearCylinder(context, false), 0);
    }

    private static void harm(final BrewImpact context, final LivingEntity target, final float amount) {
        target.hurtServer(context.level(), context.owner() == null
            ? context.level().damageSources().magic()
            : context.level().damageSources().indirectMagic(context.owner(), context.owner()), amount);
    }

    private static int clearCylinder(final BrewImpact context, final boolean gas) {
        if (context.skipBlocks()) {
            return 0;
        }
        final ServerLevel level = context.level();
        final BlockPos center = context.blockCenter();
        final int radius = context.blockRadius();
        // The ritual widens the fire search without extending its height or gas dispersal.
        final int horizontalRadius = !gas && context.ritual() ? radius + 5 : radius;
        int changed = 0;
        for (BlockPos column : BrewArea.circle(center, horizontalRadius).distinct().toList()) {
            if (!level.isLoaded(column)) {
                continue;
            }
            for (int dy = -radius; dy <= radius; dy++) {
                final BlockPos pos = column.above(dy);
                final BlockState state = level.getBlockState(pos);
                final boolean matches = gas
                    ? state.is(ModBlocks.ALL.get("brewgas").get()) || context.strength() >= 1 && state.is(BrewCompatibilityTags.GASES)
                    : state.is(BlockTags.FIRE);
                if (matches && MagicBlockProtection.mayReplace(level, pos, context.owner())
                    && level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())) {
                    level.levelEvent(LevelEvent.SOUND_EXTINGUISH_FIRE, pos, 0);
                    changed++;
                }
            }
        }
        return changed;
    }

    static ImpactResult freeze(final BrewImpact context) {
        final List<LivingEntity> targets = context.targets();
        targets.forEach(entity -> {
            entity.clearFire();
            entity.setTicksFrozen(Math.max(entity.getTicksFrozen(), entity.getTicksRequiredToFreeze() + 100));
        });
        final int entities = targets.size();
        final int blocks = context.changeBlocks((pos, state) -> {
            if (!BrewRules.shouldFreeze(
                state.canBeReplaced(),
                state.getFluidState().is(FluidTags.WATER),
                state.getFluidState().isSource()
            )) {
                return false;
            }
            return context.level().setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState());
        });
        return new ImpactResult(entities, blocks, 0);
    }

    static ImpactResult placeWebs(final BrewImpact context) {
        final int limit = Math.clamp((int) Math.ceil(context.radius() * context.radius() * 2.0F), 1, 96);
        final int changed = context.changeBlocks(limit, (pos, state) -> {
            if (!BrewRules.canPlaceOnSurface(
                state.canBeReplaced(),
                context.level().getBlockState(pos.below()).isFaceSturdy(
                    context.level(), pos.below(), Direction.UP
                )
            )) {
                return false;
            }
            return context.level().setBlockAndUpdate(pos, Blocks.COBWEB.defaultBlockState());
        });
        return ImpactResult.blocks(changed);
    }

    static ImpactResult ignite(final BrewImpact context) {
        final List<LivingEntity> targets = context.targets();
        targets.forEach(entity ->
            entity.igniteForSeconds(6.0F * context.potency())
        );
        final int entities = targets.size();
        final int limit = Math.clamp((int) Math.ceil(context.radius() * context.radius()), 1, 64);
        final int blocks = context.changeBlocks(limit, (pos, state) -> {
            if (!state.canBeReplaced()) {
                return false;
            }
            final BlockState fire = BaseFireBlock.getState(context.level(), pos);
            return fire.canSurvive(context.level(), pos) && context.level().setBlockAndUpdate(pos, fire);
        });
        return new ImpactResult(entities, blocks, 0);
    }

    static ImpactResult explode(final BrewImpact context) {
        BrewExplosion.detonate(context.level(), context.directSource(), context.owner(), context.center(),
            Math.clamp(context.potency() * 2.0F, 1.0F, 6.0F), Level.ExplosionInteraction.MOB);
        return ImpactResult.event();
    }

    static ImpactResult erode(final BrewImpact context) {
        final List<LivingEntity> entities = context.targets();
        entities.forEach(entity -> {
            entity.hurtServer(
                context.level(),
                context.level().damageSources().magic(),
                8.0F * context.potency()
            );
            BrewMarkerState.apply(entity, BrewMarkerKind.EROSION);
            EquipmentSlot.VALUES.stream()
                .map(slot -> Map.entry(slot, entity.getItemBySlot(slot)))
                .filter(entry -> entry.getValue().isDamageableItem())
                .forEach(entry -> entry.getValue().hurtAndBreak(2, entity, entry.getKey()));
        });
        final int blocks = context.changeBlocks(Math.clamp((int) (24 * context.potency()), 8, 96), (pos, state) -> {
            if (!state.is(WarlockeryTags.Blocks.BREW_ERODIBLE)) {
                return false;
            }
            return state.is(Blocks.OBSIDIAN)
                ? context.level().destroyBlock(pos, true, context.owner(), BrewImpact.MAX_CONNECTED_BLOCKS)
                : context.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        });
        final BlockPos fluidPosition = context.blockCenter();
        final boolean fluidPlaced = context.level().getBlockState(fluidPosition).canBeReplaced()
            && context.level().setBlockAndUpdate(
                fluidPosition, ModFluids.EROSION_SOURCE.get().defaultFluidState().createLegacyBlock()
            );
        return new ImpactResult(entities.size(), blocks + (fluidPlaced ? 1 : 0), fluidPlaced ? 1 : 0);
    }

    static ImpactResult iceShell(final BrewImpact context) {
        final BlockPos center = context.blockCenter();
        final int radius = Math.clamp(context.blockRadius(), 2, 8);
        final int inner = Math.max(1, radius - 1);
        final long outerSquared = (long) radius * radius;
        final long innerSquared = (long) inner * inner;
        final List<BlockPos> shell = BrewArea.sphere(center, radius)
            .filter(pos -> {
                final double distance = pos.distSqr(center);
                return distance <= outerSquared && distance >= innerSquared;
            })
            .limit(768)
            .toList();
        final int changed = (int) shell.stream().filter(pos -> {
            final BlockState state = context.level().getBlockState(pos);
            return (state.canBeReplaced() || state.getFluidState().is(FluidTags.WATER))
                && context.level().setBlockAndUpdate(pos, Blocks.PACKED_ICE.defaultBlockState());
        }).count();
        return ImpactResult.blocks(changed);
    }

    static ImpactResult placeSnow(final BrewImpact context) {
        return context.skipBlocks() ? ImpactResult.ZERO : ImpactResult.blocks(coverWithSnow(
            context.level(), context.blockCenter(), 2 + 2 * context.strength(), context.owner()
        ));
    }

    static int coverWithSnow(final ServerLevel level, final BlockPos center, final int radius, final @Nullable Entity owner) {
        int changed = 0;
        for (BlockPos column : BrewArea.circle(center, radius).distinct().toList()) {
            if (!level.isLoaded(column)) {
                continue;
            }
            final boolean descend = level.isEmptyBlock(column);
            for (int step = 1; step <= 7; step++) {
                final BlockPos probe = column.above(descend ? -step : step);
                if (level.isEmptyBlock(probe) == descend) {
                    continue;
                }
                final BlockPos pos = descend ? probe.above() : probe;
                final BlockState below = level.getBlockState(pos.below());
                if ((below.isSolidRender() || below.is(BlockTags.LEAVES))
                    && MagicBlockProtection.mayReplace(level, pos, owner)
                    && level.setBlockAndUpdate(pos, Blocks.SNOW.defaultBlockState())) {
                    changed++;
                }
                break;
            }
        }
        return changed;
    }

    static ImpactResult dissipateGas(final BrewImpact context) {
        int targets = 0;
        for (LivingEntity entity : context.targets()) {
            if (entity.entityTags().contains(BrewAdvancedStatus.RAISED)) {
                harm(context, entity, 5.0F * (1 + context.strength()));
                targets++;
            }
        }
        int blocks = clearCylinder(context, true);
        if (!context.skipBlocks()) {
            blocks += CustomBrewCloudRuntime.dissipate(context.level(), context.blockCenter(), context.blockRadius());
        }
        return new ImpactResult(targets, blocks, blocks > 0 ? 1 : 0);
    }

    static ImpactResult placeWater(final BrewImpact context) {
        final int limit = Math.clamp((int) (16 * context.potency()), 4, 48);
        final int changed = context.changeBlocks(limit, (pos, state) ->
            state.canBeReplaced()
                && state.getFluidState().isEmpty()
                && MagicBlockProtection.mayReplace(context.level(), pos, context.owner())
                && context.level().setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState())
        );
        return ImpactResult.blocks(changed);
    }

    static ImpactResult partWater(final BrewImpact context) {
        return holdFluid(context, Blocks.WATER);
    }

    static ImpactResult partLava(final BrewImpact context) {
        return holdFluid(context, Blocks.LAVA);
    }

    private static ImpactResult holdFluid(final BrewImpact context, final Block fluid) {
        if (context.skipBlocks()) {
            return ImpactResult.ZERO;
        }
        final ServerLevel level = context.level();
        final List<BlockPos> positions = BrewArea.innerSphere(context.blockCenter(), context.blockRadius() + 2)
            .filter(pos -> level.isLoaded(pos) && level.getBlockState(pos).is(fluid))
            .filter(pos -> MagicBlockProtection.mayReplace(level, pos, context.owner()))
            .toList();
        // Custom splash halves entity durations. A block hold receives the full duration.
        final boolean splash = context.custom() && !context.ritual() && context.target() == null;
        final long ticks = Math.max(1L, (long) Math.ceil(200.0 * context.durationScale() * (splash ? 2.0 : 1.0)));
        // Structure void is passable but prevents adjacent flowing fluids from refilling the passage.
        return ImpactResult.blocks(BrewWorldData.get(level).replaceTemporarily(
            level, positions, Blocks.STRUCTURE_VOID.defaultBlockState(), level.getGameTime() + ticks, positions.size()
        ));
    }

    static ImpactResult solidify(final BrewImpact context, final BlockState solid) {
        final int changed = context.changeBlocks(128, (pos, state) ->
            state.getFluidState().is(WarlockeryTags.Fluids.HOLLOW_TEARS)
                && MagicBlockProtection.mayReplace(context.level(), pos, context.owner())
                && context.level().setBlockAndUpdate(pos, solid)
        );
        return ImpactResult.blocks(changed);
    }

    static ImpactResult erodeHollowTears(final BrewImpact context) {
        final BlockPos center = context.blockCenter();
        final List<BlockPos> tears = BrewArea.sphere(center, context.blockRadius())
            .filter(pos -> context.level().getFluidState(pos).is(WarlockeryTags.Fluids.HOLLOW_TEARS))
            .sorted(Comparator.comparingDouble(pos -> pos.distSqr(center)))
            .limit(64)
            .toList();
        final List<BlockPos> removable = tears.stream()
            .flatMap(source -> erosionColumn(context, source).stream())
            .distinct()
            .limit(128)
            .toList();
        final int changed = (int) removable.stream()
            .filter(pos -> context.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()))
            .count();
        return ImpactResult.blocks(changed);
    }

    private static List<BlockPos> erosionColumn(final BrewImpact context, final BlockPos tears) {
        final List<BlockPos> removable = new ArrayList<>(32);
        for (int depth = 1; depth <= 32; depth++) {
            final BlockPos pos = tears.below(depth);
            if (!context.level().isLoaded(pos)) {
                break;
            }
            final BlockState state = context.level().getBlockState(pos);
            final boolean blockEntity = context.level().getBlockEntity(pos) != null;
            final float destroySpeed = state.getDestroySpeed(context.level(), pos);
            if (blockEntity || destroySpeed < 0.0F || !MagicBlockProtection.mayReplace(context.level(), pos, context.owner())) {
                break;
            }
            if (BrewRules.canErodeBelowHollowTears(
                state.getFluidState().is(WarlockeryTags.Fluids.HOLLOW_TEARS),
                state.isAir(),
                blockEntity,
                destroySpeed
            )) {
                removable.add(pos.immutable());
            }
        }
        return List.copyOf(removable);
    }

    static ImpactResult levelLand(final BrewImpact context) {
        final int targetY = context.blockCenter().getY() - 1;
        return changeSurface(context, 8, top -> levelColumn(context.level(), top, targetY));
    }

    private static int levelColumn(final ServerLevel level, final BlockPos top, final int targetY) {
        final BlockState fill = level.getBlockState(top);
        int changed = 0;
        for (int y = top.getY(); y > targetY; y--) {
            final BlockPos pos = new BlockPos(top.getX(), y, top.getZ());
            if (!level.getBlockState(pos).is(WarlockeryTags.Blocks.BREW_LEVELABLE_TERRAIN)) {
                break;
            }
            if (level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())) {
                changed++;
            }
        }
        for (int y = top.getY() + 1; y <= targetY; y++) {
            final BlockPos pos = new BlockPos(top.getX(), y, top.getZ());
            if (!level.getBlockState(pos).canBeReplaced()) {
                break;
            }
            if (level.setBlockAndUpdate(pos, fill)) {
                changed++;
            }
        }
        return changed;
    }

    static ImpactResult raiseLand(final BrewImpact context) {
        return changeSurface(context, 7, top -> {
            final BlockPos above = top.above();
            return context.level().getBlockState(above).canBeReplaced()
                && context.level().setBlockAndUpdate(above, context.level().getBlockState(top)) ? 1 : 0;
        });
    }

    private static ImpactResult changeSurface(
        final BrewImpact context,
        final int maxRadius,
        final ToIntFunction<BlockPos> change
    ) {
        final BlockPos center = context.blockCenter();
        final int radius = Math.clamp(context.blockRadius(), 1, maxRadius);
        int changed = 0;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x * x + z * z > radius * radius) {
                    continue;
                }
                final Optional<BlockPos> surface = findSurface(context, center.offset(x, 0, z), radius);
                if (surface.isPresent()) {
                    changed += change.applyAsInt(surface.orElseThrow());
                }
            }
        }
        return ImpactResult.blocks(changed);
    }

    private static Optional<BlockPos> findSurface(
        final BrewImpact context,
        final BlockPos column,
        final int radius
    ) {
        for (int y = column.getY() + radius; y >= column.getY() - radius; y--) {
            final BlockPos pos = new BlockPos(column.getX(), y, column.getZ());
            if (context.level().getBlockState(pos).is(WarlockeryTags.Blocks.BREW_LEVELABLE_TERRAIN)) {
                return Optional.of(pos);
            }
        }
        return Optional.empty();
    }

    static ImpactResult pulverizeRock(final BrewImpact context) {
        if (context.skipBlocks()) {
            return ImpactResult.ZERO;
        }
        final ServerLevel level = context.level();
        final int radius = Math.max(1, context.blockRadius() - 1);
        final int changed = (int) BrewArea.innerSphere(context.blockCenter(), radius)
            .filter(level::isLoaded)
            .filter(pos -> {
                final BlockState state = level.getBlockState(pos);
                if (state.is(Blocks.SAND)) {
                    return MagicBlockProtection.mayReplace(level, pos, context.owner()) && level.destroyBlock(pos, true, context.owner());
                }
                final Block next;
                if (state.is(Blocks.STONE)) {
                    next = Blocks.COBBLESTONE;
                } else if (state.is(Blocks.COBBLESTONE)) {
                    next = Blocks.GRAVEL;
                } else if (state.is(Blocks.GRAVEL) || state.is(Blocks.SANDSTONE)) {
                    next = Blocks.SAND;
                } else {
                    return false;
                }
                return MagicBlockProtection.mayReplace(level, pos, context.owner()) && level.setBlockAndUpdate(pos, next.defaultBlockState());
            }).count();
        return ImpactResult.blocks(changed);
    }

    static ImpactResult transposeOres(final BrewImpact context) {
        final BlockPos center = context.blockCenter();
        final List<BlockPos> ores = BrewArea.sphere(center, Math.clamp(context.blockRadius(), 1, 12))
            .filter(pos -> context.level().getBlockState(pos).is(WarlockeryTags.Blocks.BREW_TRANSPOSABLE_ORES))
            .sorted(Comparator.comparingDouble(pos -> pos.distSqr(center)))
            .limit(32)
            .toList();
        final List<BlockPos> destinations = BrewArea.sphere(center, 2)
            .filter(pos -> context.level().getBlockState(pos).canBeReplaced())
            .sorted(Comparator.comparingDouble(pos -> pos.distSqr(center)))
            .limit(ores.size())
            .toList();
        int moved = 0;
        for (int index = 0; index < Math.min(ores.size(), destinations.size()); index++) {
            final BlockPos source = ores.get(index);
            final BlockPos destination = destinations.get(index);
            final BlockState ore = context.level().getBlockState(source);
            final BlockState replacement = source.getY() < 0
                ? Blocks.DEEPSLATE.defaultBlockState()
                : Blocks.STONE.defaultBlockState();
            if (context.level().setBlockAndUpdate(source, replacement)
                && context.level().setBlockAndUpdate(destination, ore)) {
                moved++;
            }
        }
        return ImpactResult.blocks(moved * 2);
    }

    static ImpactResult substituteBlocks(final BrewImpact context) {
        final Optional<ItemEntity> offered = context.level().getEntitiesOfClass(
            ItemEntity.class,
            context.bounds(),
            item -> item.isAlive() && item.getItem().getItem() instanceof BlockItem
        ).stream().min(Comparator.comparingDouble(item -> item.distanceToSqr(context.center())));
        if (offered.isEmpty()) {
            return ImpactResult.ZERO;
        }
        final ItemEntity drop = offered.orElseThrow();
        final BlockItem blockItem = (BlockItem) drop.getItem().getItem();
        final BlockState replacement = blockItem.getBlock().defaultBlockState();
        final BlockPos center = context.blockCenter();
        final Optional<Block> target = BrewArea.sphere(center, context.blockRadius())
            .sorted(Comparator.comparingDouble(pos -> pos.distSqr(center)))
            .map(context.level()::getBlockState)
            .filter(state -> state.is(BrewCompatibilityTags.SUBSTITUTABLE))
            .map(BlockState::getBlock)
            .findFirst();
        if (target.isEmpty()) {
            return ImpactResult.ZERO;
        }
        final Block targetBlock = target.orElseThrow();
        final int limit = Math.min(64, drop.getItem().getCount());
        final int changed = context.changeBlocks(limit, (pos, state) ->
            canSubstitute(
                state,
                targetBlock,
                replacement.getBlock(),
                context.level().getBlockEntity(pos) != null,
                replacement.canSurvive(context.level(), pos)
            )
                && MagicBlockProtection.mayReplace(context.level(), pos, context.owner())
                && context.level().setBlockAndUpdate(pos, replacement)
        );
        drop.getItem().shrink(changed);
        if (drop.getItem().isEmpty()) {
            drop.discard();
        }
        return new ImpactResult(changed > 0 ? 1 : 0, changed, changed > 0 ? 1 : 0);
    }

    static boolean canSubstitute(
        final BlockState state,
        final Block target,
        final Block replacement,
        final boolean hasBlockEntity,
        final boolean replacementCanSurvive
    ) {
        return !hasBlockEntity
            && replacementCanSurvive
            && state.is(target)
            && !state.is(replacement);
    }

    static ImpactResult infect(final BrewImpact context) {
        int affected = 0;
        for (LivingEntity entity : context.targets()) {
            if (entity instanceof Villager villager) {
                final ZombieVillager zombie = EntityTypes.ZOMBIE_VILLAGER.spawn(
                    context.level(), villager.blockPosition(), EntitySpawnReason.CONVERSION
                );
                if (zombie == null) {
                    continue;
                }
                zombie.setVillagerData(villager.getVillagerData());
                zombie.setVillagerXp(villager.getVillagerXp());
                zombie.setCustomName(villager.getCustomName());
                villager.discard();
                affected++;
                continue;
            }
            entity.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 10));
            if (entity instanceof Mob mob) {
                mob.getNavigation().stop();
            }
            BrewMarkerState.apply(entity, BrewMarkerKind.INFECTION);
            affected++;
        }
        final int blocks = context.changeBlocks((pos, state) -> infectionVariant(state)
            .filter(replacement -> MagicBlockProtection.mayReplace(context.level(), pos, context.owner()))
            .filter(replacement -> context.level().setBlockAndUpdate(pos, replacement))
            .isPresent());
        return new ImpactResult(affected, blocks, 0);
    }

    static Optional<BlockState> infectionVariant(final BlockState state) {
        if (state.is(Blocks.STONE)) {
            return Optional.of(Blocks.INFESTED_STONE.defaultBlockState());
        }
        if (state.is(Blocks.COBBLESTONE)) {
            return Optional.of(Blocks.INFESTED_COBBLESTONE.defaultBlockState());
        }
        if (state.is(Blocks.STONE_BRICKS)) {
            return Optional.of(Blocks.INFESTED_STONE_BRICKS.defaultBlockState());
        }
        return Optional.empty();
    }

    static ImpactResult shiftSeasons(final BrewImpact context) {
        final int season = Math.floorMod(context.level().getOverworldClockTime() / 24_000L, 4);
        final ImpactResult landscape = switch (season) {
            case 0 -> BrewPlantRuntime.grow(context);
            case 1 -> BrewPlantRuntime.grow(context).plus(extinguish(context));
            case 2 -> BrewPlantRuntime.harvestCrops(context).plus(BrewPlantRuntime.pruneLeaves(context));
            default -> freeze(context).plus(placeSnow(context));
        };
        final BlockPos center = context.blockCenter();
        final int radius = Math.clamp(context.blockRadius(), 1, 8);
        final boolean biomeChanged = context.level().registryAccess().lookupOrThrow(Registries.BIOME)
            .getRandomElementOf(BrewCompatibilityTags.SEASONS.get(season), context.level().getRandom())
            .map(biome -> {
                FillBiomeCommand.fill(
                    context.level(),
                    center.offset(-radius, -radius, -radius),
                    center.offset(radius, radius, radius),
                    biome
                );
                return true;
            })
            .orElse(false);
        return biomeChanged ? landscape.plus(ImpactResult.event()) : landscape;
    }
}
