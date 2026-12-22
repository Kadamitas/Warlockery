package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.item.BiomeNoteState;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

final class BrewAdvancedTerrain {
    private BrewAdvancedTerrain() {
    }

    private static boolean writable(final BrewImpact c, final BlockPos pos) {
        return writable(c, c.level(), pos);
    }

    static boolean writable(final BrewImpact c, final ServerLevel level, final BlockPos pos) {
        return MagicBlockProtection.mayReplace(level, pos, c.owner());
    }

    private static boolean replace(final BrewImpact c, final BlockPos pos, final Block block) {
        return writable(c, pos) && c.level().setBlockAndUpdate(pos, block.defaultBlockState());
    }

    static ImpactResult blight(final BrewImpact c) {
        int changed = 0;
        if (!c.skipBlocks()) {
            final BlockPos center = c.level().getBlockState(c.blockCenter()).canBeReplaced()
                ? c.blockCenter() : c.blockCenter().above();
            final int radius = c.blockRadius();
            if (radius == 1) {
                changed += blightGround(c, center);
            } else {
                // The original rolls again on repeated midpoint rows, including the center line.
                int x = radius - 1;
                int error = 1 - x;
                for (int z = 0; z <= x; z++) {
                    changed += blightRow(c, center, z, x) + blightRow(c, center, x, z)
                        + blightRow(c, center, -z, x) + blightRow(c, center, -x, z);
                    if (error < 0) {
                        error += 2 * (z + 1) + 1;
                    } else {
                        x--;
                        error += 2 * (z + 2 - x);
                    }
                }
            }
        }
        int affected = 0;
        final int rank = c.strength();
        final var random = c.level().getRandom();
        for (LivingEntity target : c.targets()) {
            if (target instanceof Villager villager && random.nextInt(Math.max(1, 10 - 2 * rank)) == 0) {
                final var undead = EntityTypes.ZOMBIE_VILLAGER.spawn(c.level(), target.blockPosition(), EntitySpawnReason.CONVERSION);
                if (undead != null) {
                    undead.setBaby(villager.isBaby());
                    villager.discard();
                    affected++;
                }
            } else if (target.getType() == EntityTypes.COW && random.nextInt(Math.max(1, 20 - 3 * rank)) == 0) {
                if (EntityTypes.MOOSHROOM.spawn(c.level(), target.blockPosition(), EntitySpawnReason.CONVERSION) != null) {
                    target.discard();
                    affected++;
                }
            } else if (target instanceof Animal && random.nextInt(rank > 1 ? 2 : 3) == 0
                && target.hurtServer(c.level(), c.level().damageSources().magic(), 20)) {
                affected++;
            }
        }
        return new ImpactResult(affected, changed, 0);
    }

    private static int blightRow(final BrewImpact c, final BlockPos center, final int dz, final int width) {
        int changed = 0;
        for (int dx = -width; dx <= width; dx++) {
            changed += blightGround(c, center.offset(dx, 0, dz));
        }
        return changed;
    }

    private static int blightGround(final BrewImpact c, final BlockPos pos) {
        if (!BrewGrowthActions.canEdit(c.level(), pos, c.owner())) {
            return 0;
        }
        final BlockState state = c.level().getBlockState(pos);
        int changed = 0;
        BlockPos ground = pos.below();
        if (state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN)) {
            changed += replace(c, pos, Blocks.AIR) ? 1 : 0;
        } else if (state.is(BlockTags.CROPS) || state.is(BlockTags.FLOWERS) || state.is(Blocks.SUGAR_CANE)
            || state.is(Blocks.CACTUS) || state.is(Blocks.PUMPKIN_STEM) || state.is(Blocks.MELON_STEM)) {
            changed += replace(c, pos, Blocks.DEAD_BUSH) ? 1 : 0;
        } else if (state.is(Blocks.FARMLAND)) {
            return replace(c, pos, Blocks.SAND) ? 1 : 0;
        } else if (state.isSolidRender()) {
            ground = pos;
        }
        final BlockState soil = c.level().getBlockState(ground);
        if (soil.is(Blocks.DIRT) || soil.is(Blocks.GRASS_BLOCK) || soil.is(Blocks.MYCELIUM) || soil.is(Blocks.FARMLAND)) {
            final int roll = c.level().getRandom().nextInt(5);
            if (roll <= 1 && replace(c, ground, roll == 0 ? Blocks.SAND : Blocks.DIRT)) {
                changed++;
            }
        }
        return changed;
    }

    static ImpactResult transposeOres(final BrewImpact c) {
        if (c.skipBlocks() || c.strength() == 0) {
            return ImpactResult.ZERO;
        }
        final int radius = c.blockRadius() + (c.ritualCallback() ? c.covenSize() : 0);
        final int depth = c.ritualCallback() ? 4 : radius + c.strength();
        final BlockPos origin = c.ritualCallback() ? c.blockCenter().below(4 * Math.max(0, c.pulse() - 1)) : c.blockCenter();
        int changed = 0;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -depth, -radius),
            origin.offset(radius, radius, radius))) {
            if (!c.level().isLoaded(pos)) {
                continue;
            }
            final BlockState ore = c.level().getBlockState(pos);
            if (!(ore.is(Blocks.IRON_ORE) || c.strength() >= 2 && ore.is(Blocks.GOLD_ORE)
                || c.strength() >= 3 && ore.is(Blocks.LAPIS_ORE)
                || c.strength() >= 4 && ore.is(Blocks.EMERALD_ORE)) || !writable(c, pos)) {
                continue;
            }
            final ItemEntity drop = new ItemEntity(c.level(), origin.getX() + 0.5, origin.getY() + 0.5,
                origin.getZ() + 0.5, new ItemStack(ore.getBlock()));
            if (c.level().removeBlock(pos, false)) {
                if (c.level().addFreshEntity(drop)) {
                    changed++;
                } else {
                    c.level().setBlockAndUpdate(pos, ore);
                }
            }
        }
        return ImpactResult.blocks(changed);
    }

    static ImpactResult raiseLand(final BrewImpact c) {
        final Set<BlockPos> origins = new HashSet<>();
        final int height = (c.ritual() ? 2 : 3) * (1 + c.strength());
        if (!c.skipBlocks()) {
            if (c.ritualCallback()) {
                for (int x = 1 - height; x < height; x++) {
                    for (int z = 1 - height; z < height; z++) {
                        if (x * x + z * z < height * height) {
                            origins.add(c.blockCenter().offset(x, 0, z));
                        }
                    }
                }
            } else {
                origins.add(c.blockCenter());
            }
        }
        for (LivingEntity target : c.targets()) {
            origins.add(target.blockPosition().below());
        }
        int moved = 0;
        for (BlockPos origin : origins) {
            BlockPos top = origin;
            while (top.getY() < c.level().getMaxY() && !c.level().isEmptyBlock(top.above())) {
                top = top.above();
            }
            final List<BlockState> column = new ArrayList<>(height);
            for (int index = 0; index < height; index++) {
                final BlockPos from = top.below(index);
                final BlockPos to = from.above(height);
                if (!writable(c, from) || !writable(c, to) || !c.level().getBlockState(to).canBeReplaced()) {
                    break;
                }
                column.add(c.level().getBlockState(from));
            }
            if (column.size() != height || column.stream().allMatch(BlockState::isAir)) {
                continue;
            }
            final var occupants = c.level().getEntitiesOfClass(LivingEntity.class, new AABB(top).expandTowards(0, 1, 0));
            for (int index = height - 1; index >= 0; index--) {
                final BlockPos from = top.below(index);
                c.level().setBlock(from, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                c.level().setBlock(from.above(height), column.get(index), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                moved++;
            }
            for (LivingEntity entity : occupants) {
                entity.teleportTo(top.getX() + 0.5, top.getY() + height + 1, top.getZ() + 0.5);
            }
        }
        return ImpactResult.blocks(moved);
    }

    static ImpactResult iceShell(final BrewImpact c) {
        int changed = 0;
        if (!c.skipBlocks()) {
            final BlockPos block = shellBase(c);
            if (block != null) {
                changed += shell(c, block);
            }
        }
        int affected = 0;
        for (LivingEntity target : c.targets()) {
            if (resistsIce(target)) {
                if (c.level().dimension() != Level.NETHER && c.level().getBlockState(target.blockPosition()).canBeReplaced()
                    && replace(c, target.blockPosition(), Blocks.WATER)) {
                    changed++;
                }
                continue;
            }
            final int ticks = c.duration(target, 200);
            if (ticks > 0) {
                BrewMarkerState.apply(target, BrewMarkerKind.CHILLED, ticks, c.strength());
                affected++;
            }
            if (c.direct(target)) {
                changed += shell(c, target.blockPosition());
            }
        }
        return new ImpactResult(affected, changed, 0);
    }

    private static boolean resistsIce(final LivingEntity target) {
        return target.getType() == EntityTypes.IRON_GOLEM || target.getType() == EntityTypes.BLAZE
            || target.getType() == EntityTypes.WITHER || target.getType() == EntityTypes.ENDER_DRAGON
            || target instanceof ArcaneCreature creature && switch (creature.creatureKind()) {
                case DEMON, ENT, EMBERHORN_ARCHFIEND, ABYSSAL_REGENT, DEATH, NAAMAH -> true;
                default -> false;
            };
    }

    private static @Nullable BlockPos shellBase(final BrewImpact c) {
        BlockPos pos = c.blockCenter();
        if (c.level().getBlockState(pos).canBeReplaced()) {
            do {
                pos = pos.below();
            } while (c.level().isInsideBuildHeight(pos) && c.level().getBlockState(pos).canBeReplaced());
            if (!c.level().isInsideBuildHeight(pos)) {
                return null;
            }
        } else if (c.hit() instanceof BlockHitResult hit && hit.getDirection() != Direction.UP) {
            if (hit.getDirection() == Direction.DOWN) {
                return null;
            }
            final BlockPos side = pos.relative(hit.getDirection());
            if (c.level().getBlockState(side).canBeReplaced()
                && !c.level().getBlockState(side.below()).canBeReplaced()) {
                return BrewGrowthActions.canEdit(c.level(), side, c.owner()) ? side : null;
            }
            return null;
        }
        return BrewGrowthActions.canEdit(c.level(), pos.above(), c.owner()) ? pos.above() : null;
    }

    private static int shell(final BrewImpact c, final BlockPos origin) {
        final int radius = c.strength() + (c.strength() > 3 ? 2 : 1);
        final Block ice = ModBlocks.ALL.get("perpetualice").get();
        int changed = 0;
        final Set<BlockPos> shell = new HashSet<>();
        int edge = radius - 1;
        int outerError = 1 - edge;
        for (int y = 0; y <= edge; y++) {
            int x = edge;
            int error = outerError;
            for (int z = 0; z <= x; z++) {
                shellSymmetry(shell, origin, x, y, z);
                if (error < 0) {
                    error += 2 * (z + 1) + 1;
                } else {
                    x--;
                    error += 2 * (z + 2 - x);
                }
            }
            if (outerError < 0) {
                outerError += 2 * (y + 1) + 1;
            } else {
                edge--;
                outerError += 2 * (y + 2 - edge);
            }
        }
        for (BlockPos pos : shell) {
            if (c.level().getBlockState(pos).canBeReplaced() && replace(c, pos, ice)) {
                changed++;
            }
        }
        // Drain water and active brew media inside the shell, leaving plants and structures intact.
        for (int vertical : SIGNS) {
            for (int dy = 0; dy <= radius; dy++) {
                final BlockPos row = origin.above(vertical == 1 ? dy : -1 - dy);
                if (c.level().getBlockState(row).is(ice)) {
                    break;
                }
                for (int x = -radius - 1; x <= radius; x++) {
                    for (int direction : SIGNS) {
                        for (int dz = 0; dz <= radius; dz++) {
                            final BlockPos pos = row.offset(x, 0, direction == 1 ? dz : -1 - dz);
                            final BlockState state = c.level().getBlockState(pos);
                            if (state.is(ice)) {
                                break;
                            }
                            if ((state.is(Blocks.WATER) || state.is(ModBlocks.ALL.get("brewliquid").get())
                                || state.is(ModBlocks.ALL.get("brewgas").get())) && replace(c, pos, Blocks.AIR)) {
                                changed++;
                            }
                        }
                    }
                }
            }
        }
        return changed;
    }

    private static final int[] SIGNS = {1, -1};

    private static void shellSymmetry(final Set<BlockPos> shell, final BlockPos origin, final int x,
                                      final int y, final int z) {
        for (int sx : SIGNS) {
            for (int sy : SIGNS) {
                for (int sz : SIGNS) {
                    shell.add(origin.offset(sx * x, sy * y, sz * z));
                    shell.add(origin.offset(sx * z, sy * y, sz * x));
                    shell.add(origin.offset(sx * y, sy * x, sz * z));
                    shell.add(origin.offset(sx * z, sy * x, sz * y));
                }
            }
        }
    }

    static ImpactResult iceWorld(final BrewImpact c) {
        if (c.skipBlocks()) {
            return ImpactResult.ZERO;
        }
        final int radius = Math.max(1, (int) Math.ceil(c.blockRadius() * 1.5));
        final BlockPos center = c.blockCenter();
        int changed = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius),
            center.offset(radius, radius, radius))) {
            if ((radius == 1 ? !pos.equals(center) : pos.distSqr(center) >= radius * radius - 1)
                || !c.level().isLoaded(pos)) {
                continue;
            }
            final BlockState state = c.level().getBlockState(pos);
            final Block replacement = frozenBlock(state);
            if (replacement == null || replacement == state.getBlock() || !writable(c, pos)) {
                continue;
            }
            if (state.getBlock() instanceof DoorBlock) {
                final BlockPos other = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.above();
                final BlockState sibling = c.level().getBlockState(other);
                if (!sibling.is(state.getBlock()) || !writable(c, other)) {
                    continue;
                }
                c.level().setBlock(other, replacement.withPropertiesOf(sibling), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                changed++;
            }
            if (c.level().setBlock(pos, replacement.withPropertiesOf(state), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
                changed++;
            }
        }
        return ImpactResult.blocks(changed);
    }

    private static @Nullable Block frozenBlock(final BlockState state) {
        if (state.isAir()) {
            return null;
        }
        if (state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM) || state.is(Blocks.SAND)) {
            return Blocks.SNOW_BLOCK;
        }
        if (state.is(Blocks.COBBLESTONE) || state.is(Blocks.OBSIDIAN) || state.is(BlockTags.LOGS)) {
            return Blocks.PACKED_ICE;
        }
        if (state.is(Blocks.STONE) || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.BRICKS)
            || state.is(Blocks.SANDSTONE) || state.is(BlockTags.PLANKS) || state.is(BlockTags.LEAVES)) {
            return ModBlocks.ALL.get("perpetualice").get();
        }
        if (state.is(BlockTags.WOODEN_DOORS)) {
            return ModBlocks.ALL.get("icedoor").get();
        }
        if (state.is(BlockTags.WOODEN_PRESSURE_PLATES) || state.is(BlockTags.STONE_PRESSURE_PLATES)) {
            return ModBlocks.ALL.get("icepressureplate").get();
        }
        if (state.is(BlockTags.STAIRS)) {
            return ModBlocks.ALL.get("icestairs").get();
        }
        if (state.getBlock() instanceof SlabBlock) {
            return ModBlocks.ALL.get(state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? "icedoubleslab" : "iceslab").get();
        }
        if (state.is(ModBlocks.ALL.get("stockade").get())) {
            return ModBlocks.ALL.get("icestockade").get();
        }
        if (state.is(BlockTags.FENCES)) {
            return ModBlocks.ALL.get("icefence").get();
        }
        if (state.is(BlockTags.FENCE_GATES)) {
            return ModBlocks.ALL.get("icefencegate").get();
        }
        return null;
    }

    static ImpactResult shiftSeasons(final BrewImpact c) {
        if (c.skipBlocks()) {
            return ImpactResult.ZERO;
        }
        // Newly brewed notes carry their choice through delivery. Bottles predating this field
        // can still read a held note without mutating the saved formula.
        final var selected = Optional.ofNullable(c.biome()).or(() -> c.owner() instanceof LivingEntity caster
            ? BiomeNoteState.read(caster.getOffhandItem()).or(() -> BiomeNoteState.read(caster.getMainHandItem()))
            : Optional.empty());
        final var biome = selected.flatMap(id -> c.level().registryAccess().lookupOrThrow(Registries.BIOME).get(id));
        if (biome.isEmpty()) {
            return ImpactResult.ZERO;
        }
        final BlockPos center = c.blockCenter();
        final int radius = (c.ritualCallback() ? 16 : 1) * (c.strength() + 1) - 1;
        final Set<Long> columns = new HashSet<>();
        final Set<ChunkPos> chunks = new HashSet<>();
        final boolean dry = !biome.orElseThrow().value().hasPrecipitation();
        final int[] widths = circleHalfWidths(radius);
        for (int z = -radius; z <= radius; z++) {
            final int width = widths[Math.abs(z)];
            for (int x = -width; x <= width; x++) {
                final BlockPos pos = center.offset(x, 0, z);
                if (!MagicBlockProtection.accessible(c.level(), pos, c.owner())) {
                    continue;
                }
                columns.add(ChunkPos.pack(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getZ())));
                chunks.add(ChunkPos.containing(pos));
                if (dry) {
                    final BlockPos surface = c.level().getHeightmapPos(Heightmap.Types.WORLD_SURFACE, pos).below();
                    if (c.level().getBlockState(surface).is(Blocks.SNOW)) {
                        replace(c, surface, Blocks.AIR);
                    }
                }
            }
        }
        final var sampler = c.level().getChunkSource().randomState().sampler();
        final List<ChunkAccess> touched = new ArrayList<>();
        for (ChunkPos chunkPos : chunks) {
            final ChunkAccess chunk = c.level().getChunk(chunkPos.x(), chunkPos.z());
            chunk.fillBiomesFromNoise((x, y, z, _) -> columns.contains(ChunkPos.pack(x, z))
                ? biome.orElseThrow() : chunk.getNoiseBiome(x, y, z), sampler);
            chunk.markUnsaved();
            touched.add(chunk);
        }
        c.level().getChunkSource().chunkMap.resendBiomesForChunks(touched);
        return ImpactResult.blocks(columns.size());
    }

    private static int[] circleHalfWidths(final int radius) {
        final int[] widths = new int[radius + 1];
        int edge = radius;
        int error = 1 - edge;
        for (int offset = 0; offset <= edge; offset++) {
            widths[offset] = Math.max(widths[offset], edge);
            widths[edge] = Math.max(widths[edge], offset);
            if (error < 0) {
                error += 2 * (offset + 1) + 1;
            } else {
                edge--;
                error += 2 * (offset + 2 - edge);
            }
        }
        return widths;
    }
}
