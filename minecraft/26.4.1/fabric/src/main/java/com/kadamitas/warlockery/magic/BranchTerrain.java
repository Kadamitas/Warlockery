package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.SignalDoorBlock;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.block.entity.SentinelBarrierBlockEntity;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.ritual.HuntsmanSummoningStructure;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import com.kadamitas.warlockery.util.FluidContents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

/** Block impacts for the Mystic Branch. Each square lies in the plane of the struck face. */
public final class BranchTerrain {
    // Pickaxe mining also includes metal and glass. Restrict the fallback to stone families.
    private static final Set<net.minecraft.resources.ResourceKey<net.minecraft.world.level.block.sounds.BlockSoundSet>> ROCK_SOUNDS = Set.of(
        BlockSoundSets.STONE, BlockSoundSets.BASALT, BlockSoundSets.NETHERRACK, BlockSoundSets.NETHER_BRICKS, BlockSoundSets.NETHER_ORE,
        BlockSoundSets.NETHER_GOLD_ORE, BlockSoundSets.GILDED_BLACKSTONE, BlockSoundSets.TUFF, BlockSoundSets.TUFF_BRICKS,
        BlockSoundSets.POLISHED_TUFF, BlockSoundSets.CALCITE, BlockSoundSets.DRIPSTONE_BLOCK, BlockSoundSets.POINTED_DRIPSTONE,
        BlockSoundSets.DEEPSLATE, BlockSoundSets.DEEPSLATE_BRICKS, BlockSoundSets.DEEPSLATE_TILES, BlockSoundSets.POLISHED_DEEPSLATE
    );

    private BranchTerrain() {}

    public static boolean cast(final SymbolSpell spell, final ServerPlayer player, final BlockHitResult hit, final int rank) {
        if (spell == SymbolSpell.SNUFF_LIGHT) return snuff(player);
        if (spell == SymbolSpell.KINDLE) return kindle(player, player, hit.getLocation(), hit, rank);
        final ServerLevel level = (ServerLevel) player.level();
        final BlockPos pos = hit.getBlockPos();
        if (rank < 1 || rank > 3 || hit.getType() != HitResult.Type.BLOCK || !MagicBlockProtection.accessible(level, pos, player)) {
            return false;
        }
        return switch (spell) {
            case UNSEAL -> toggleDoor(level, player, pos);
            case SEAL -> replaceDoor(level, player, pos, level.getBlockState(pos), ModBlocks.ALL.get("rowanwooddoor").get());
            case WARLOCKLIGHT -> warlocklight(level, player, pos.relative(hit.getDirection()));
            case SENTINEL_WARD -> shield(level, player, pos);
            case INFERNAL_GLYPH -> draw(level, player, pos, hit.getDirection());
            case WELLSPRING -> water(level, player, pos, hit.getDirection(), rank);
            case REINFORCE, DELVE -> square(level, player, hit, rank, spell);
            default -> false;
        };
    }

    private static boolean square(final ServerLevel level, final ServerPlayer player, final BlockHitResult hit,
        final int rank, final SymbolSpell spell) {
        final BlockPos center = hit.getBlockPos();
        final int radius = rank - 1;
        boolean changed = false;
        for (int a = -radius; a <= radius; a++) {
            for (int b = -radius; b <= radius; b++) {
                final BlockPos pos = switch (hit.getDirection().getAxis()) {
                    case X -> center.offset(0, a, b);
                    case Y -> center.offset(a, 0, b);
                    case Z -> center.offset(a, b, 0);
                };
                if (!MagicBlockProtection.accessible(level, pos, player)) continue;
                final BlockState state = level.getBlockState(pos);
                if (state.isAir() || !MagicBlockProtection.mutable(level, pos, state)) continue;
                changed |= switch (spell) {
                    case DELVE -> delve(level, player, pos, state);
                    case REINFORCE -> reinforce(level, player, pos, state);
                    case KINDLE -> MagicBlockProtection.mayReplace(level, pos, player) && fire(level, player, pos.above(), true);
                    default -> false;
                };
            }
        }
        return changed;
    }

    /** Open signs are toggles, even on a keyed Rowan door. Trapdoors and gates are not doors. */
    private static boolean toggleDoor(final ServerLevel level, final ServerPlayer player, final BlockPos pos) {
        final BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof DoorBlock door)) return false;
        final BlockPos foot = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        if (!MagicBlockProtection.accessible(level, foot, player) || !MagicBlockProtection.accessible(level, foot.above(), player)) return false;
        final BlockState lower = level.getBlockState(foot);
        if (!lower.is(door) || !level.getBlockState(foot.above()).is(door)
            || !MagicBlockProtection.mayUse(level, foot, player) || !MagicBlockProtection.mayUse(level, foot.above(), player)) return false;
        final boolean open = !lower.getValue(DoorBlock.OPEN);
        door.setOpen(player, level, lower, foot, open);
        if (door instanceof SignalDoorBlock) {
            level.updateNeighborsAt(foot, door);
            level.updateNeighborsAt(foot.below(), door);
        }
        return level.getBlockState(foot).is(door) && level.getBlockState(foot).getValue(DoorBlock.OPEN) == open;
    }

    private static boolean warlocklight(final ServerLevel level, final ServerPlayer player, final BlockPos pos) {
        if (!MagicBlockProtection.accessible(level, pos, player)) return false;
        final BlockState state = level.getBlockState(pos);
        if ((!state.isAir() && !state.is(Blocks.SNOW)) || !MagicBlockProtection.mayReplace(level, pos, player)) return false;
        return level.setBlockAndUpdate(pos, ModBlocks.ALL.get("glowglobe").get().defaultBlockState());
    }

    public static boolean snuff(final ServerPlayer player) {
        final ServerLevel level = (ServerLevel) player.level();
        final BlockPos center = player.blockPosition();
        if (!player.mayBuild() || player.isSpectator()) return false;
        boolean changed = false;
        for (BlockPos cell : BlockPos.betweenClosed(center.offset(-10, -10, -10), center.offset(10, 10, 10))) {
            if (!level.isInWorldBounds(cell) || !level.isLoaded(cell)) continue;
            final BlockState state = level.getBlockState(cell);
            if (state.getLightEmission() == 0) continue;
            final BlockPos pos = cell.immutable();
            if (!MagicBlockProtection.mayReplace(level, pos, player)) continue;
            if (level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())) {
                Block.dropResources(state, level, pos, null, player, ItemStack.EMPTY);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean shield(final ServerLevel level, final ServerPlayer player, final BlockPos hit) {
        final BlockState anchor = level.getBlockState(hit);
        final BlockPos origin = anchor.canBeReplaced() || anchor.getCollisionShape(level, hit).isEmpty() ? hit : hit.above();
        final double yaw = Math.toRadians(player.getYRot());
        final BlockState wall = ModBlocks.ALL.get("barrier").get().defaultBlockState();
        boolean changed = false;
        // Round the two horizontal components separately to retain diagonal casts.
        for (int side = -1; side <= 1; side++) {
            final BlockPos column = origin.offset((int) Math.floor(0.5 + side * Math.cos(yaw)), 0,
                (int) Math.floor(0.5 + side * Math.sin(yaw)));
            for (int y = 0; y < 3; y++) {
                final BlockPos pos = column.above(y);
                if (!MagicBlockProtection.accessible(level, pos, player)) continue;
                final BlockState state = level.getBlockState(pos);
                if (!state.is(wall.getBlock())) {
                    if (!state.canBeReplaced() || !MagicBlockProtection.mayReplace(level, pos, player)
                        || !level.setBlockAndUpdate(pos, wall)) continue;
                } else if (!MagicBlockProtection.mayUse(level, pos, player)) {
                    continue;
                }
                if (level.getBlockEntity(pos) instanceof SentinelBarrierBlockEntity barrier) {
                    barrier.renew(player);
                    changed = true;
                }
            }
        }
        return changed;
    }

    private static boolean reinforce(final ServerLevel level, final ServerPlayer player, final BlockPos pos,
        final BlockState state) {
        if (state.is(BlockTags.WOODEN_DOORS)) {
            return replaceDoor(level, player, pos, state, Blocks.IRON_DOOR);
        }
        final Block result;
        if (state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.PODZOL)
            || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.MYCELIUM) || state.is(Blocks.COBBLESTONE)
            || state.is(BlockTags.PLANKS)) {
            result = Blocks.STONE;
        } else if (state.is(BlockTags.STONE_BRICKS)) {
            result = Blocks.BRICKS;
        } else if (state.is(BlockTags.SAND)) {
            result = Blocks.SANDSTONE;
        } else if (state.is(Blocks.CLAY)) {
            result = Blocks.TERRACOTTA;
        } else {
            return false;
        }
        return MagicBlockProtection.mayReplace(level, pos, player) && level.setBlockAndUpdate(pos, result.defaultBlockState());
    }

    private static boolean replaceDoor(final ServerLevel level, final ServerPlayer player, final BlockPos pos,
        final BlockState state, final Block replacement) {
        if (!(state.getBlock() instanceof DoorBlock)) return false;
        final BlockPos foot = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        final BlockPos head = foot.above();
        if (!MagicBlockProtection.accessible(level, foot, player) || !MagicBlockProtection.accessible(level, head, player)) return false;
        final BlockState lower = level.getBlockState(foot);
        final BlockState upper = level.getBlockState(head);
        if (!lower.is(state.getBlock()) || !upper.is(state.getBlock())
            || lower.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER
            || upper.getValue(DoorBlock.HALF) != DoubleBlockHalf.UPPER
            || !MagicBlockProtection.mayReplace(level, foot, player) || !MagicBlockProtection.mayReplace(level, head, player)) return false;
        final boolean powered = replacement == Blocks.IRON_DOOR && (level.hasNeighborSignal(foot) || level.hasNeighborSignal(head));
        final BlockState door = replacement.defaultBlockState()
            .setValue(DoorBlock.FACING, player.getDirection())
            .setValue(DoorBlock.HINGE, lower.getValue(DoorBlock.HINGE))
            .setValue(DoorBlock.POWERED, powered).setValue(DoorBlock.OPEN, powered);
        if (!door.canSurvive(level, foot)) return false;
        // Install both halves before the neighbor update can remove an unmatched half.
        final int flags = Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_CLIENTS;
        if (!lower.equals(door) && !level.setBlock(foot, door, flags)) return false;
        final BlockState doorTop = door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        if (upper.equals(doorTop) || level.setBlockAndUpdate(head, doorTop)) return true;
        level.setBlock(foot, lower, flags);
        return false;
    }

    private static boolean delve(final ServerLevel level, final ServerPlayer player, final BlockPos pos,
        final BlockState state) {
        final boolean earth = state.is(BlockTags.DIRT) || state.is(BlockTags.GRASS_BLOCKS)
            || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)
            || state.is(Blocks.CLAY) || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH)
            || state.is(Blocks.SOUL_SAND) || state.is(Blocks.SOUL_SOIL) || state.is(Blocks.SNOW_BLOCK);
        final boolean stone = state.is(Blocks.ICE) || state.is(BlockTags.BASE_STONE_OVERWORLD)
            || state.is(BlockTags.BASE_STONE_NETHER) || state.is(BlockTags.MINEABLE_WITH_PICKAXE)
            && state.getSounds().filter(ROCK_SOUNDS::contains).isPresent();
        if ((!earth && !stone) || !MagicBlockProtection.mayReplace(level, pos, player)) return false;
        final ItemStack tool = new ItemStack(earth ? Items.DIAMOND_SHOVEL : Items.DIAMOND_PICKAXE);
        final List<ItemStack> drops = Block.getDrops(state, level, pos, null, player, tool);
        if (!level.removeBlock(pos, false)) return false;
        drops.forEach(stack -> Block.popResource(level, pos, stack));
        return true;
    }

    private static boolean draw(final ServerLevel level, final ServerPlayer player, final BlockPos clicked,
        final Direction face) {
        final BlockState original = level.getBlockState(clicked);
        final boolean redraw = original.is(ModBlocks.ALL.get("circleglyphritual").get())
            || original.is(ModBlocks.ALL.get("circleglyph_veil").get())
            || original.is(ModBlocks.ALL.get("circleglyphinfernal").get());
        if (!redraw && (face != Direction.UP || original.getBlock() instanceof ConnectedGlyphBlock)) return false;
        final BlockPos pos = redraw ? clicked : clicked.above();
        if (!MagicBlockProtection.accessible(level, pos, player)) return false;
        final BlockState state = level.getBlockState(pos);
        if (!redraw && (!state.canBeReplaced() || !MagicBlockProtection.mutable(level, pos, state))) return false;
        final var glyph = (ConnectedGlyphBlock) ModBlocks.ALL.get("circleglyphinfernal").get();
        final BlockState ink = glyph.connectedState(level, pos);
        if (!ink.canSurvive(level, pos) || !MagicBlockProtection.mayUse(level, pos, player)) return false;
        if (!state.equals(ink) && !level.setBlockAndUpdate(pos, ink)) return false;
        level.playSound(null, pos, ModSounds.CHALK.get(), SoundSource.BLOCKS, 0.7F, 0.9F + level.getRandom().nextFloat() * 0.2F);
        return true;
    }

    @SuppressWarnings("deprecation")
    private static BlockPos beside(final ServerLevel level, final BlockPos pos, final Direction face) {
        return face == Direction.UP && !level.getBlockState(pos).isSolid() ? pos : pos.relative(face);
    }

    private static boolean water(final ServerLevel level, final ServerPlayer player, final BlockPos pos,
        final Direction face, final int rank) {
        final boolean nether = level.dimension().equals(Level.NETHER);
        if (nether && rank < 3) return false;
        final boolean single = rank == 1 || nether;
        if (single && level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
            final int volume = switch (machine.machineKind()) {
                case "kettle" -> 1_000;
                case "cauldron" -> 3_000;
                default -> 0;
            };
            if (volume > 0) return MagicBlockProtection.mayUse(level, pos, player) && fill(level, machine, volume);
        }
        return waterAt(level, player, beside(level, pos, face), single);
    }

    public static boolean waterEntity(final ServerPlayer player, final Entity target, final int rank) {
        final ServerLevel level = (ServerLevel) player.level();
        final boolean nether = level.dimension().equals(Level.NETHER);
        if (rank < 1 || rank > 3 || nether && rank < 3 || target.level() != level
            || !target.isAlive() || target.isSpectator()) return false;
        return waterAt(level, player, target.blockPosition(), rank == 1 || nether);
    }

    private static boolean waterAt(final ServerLevel level, final ServerPlayer player, final BlockPos center,
        final boolean single) {
        // A direct source can displace a normal solid. The six outer sources require empty cells.
        final BlockState source = Blocks.WATER.defaultBlockState();
        boolean changed = MagicBlockProtection.mayReplace(level, center, player) && level.setBlockAndUpdate(center, source);
        if (!single) {
            for (Direction side : Direction.values()) {
                final BlockPos next = center.relative(side);
                if (level.isLoaded(next) && level.isEmptyBlock(next) && MagicBlockProtection.mayReplace(level, next, player)) {
                    changed |= level.setBlockAndUpdate(next, source);
                }
            }
        }
        return changed;
    }

    private static boolean fill(final ServerLevel level, final MagicMachineBlockEntity machine, final int amount) {
        final var tank = machine.getFluidStorage(Direction.UP);
        if (tank == null) return false;
        try (Transaction transaction = Transaction.openOuter()) {
            final long droplets = FluidContents.dropletsFromMilliBuckets(amount);
            if (tank.insert(FluidVariant.of(Fluids.WATER), droplets, transaction) <= 0) return false;
            transaction.commit();
            return true;
        }
    }

    public static boolean kindleEntity(final ServerPlayer player, final LivingEntity target, final int rank) {
        return kindle(player, player, target.position(), new EntityHitResult(target), rank);
    }

    static boolean kindle(final ServerPlayer player, final Entity source, final Vec3 point, final HitResult hit,
                          final int rank) {
        if (rank < 1 || rank > 3 || hit.getType() == HitResult.Type.MISS) return false;
        final ServerLevel level = (ServerLevel) player.level();
        if (hit instanceof BlockHitResult block) {
            if (!MagicBlockProtection.accessible(level, block.getBlockPos(), player)) return false;
            if (rank == 1) return kindleBlock(level, player, block.getBlockPos(), block.getDirection());
        } else if (hit instanceof EntityHitResult struck && struck.getEntity().level() != level) {
            return false;
        }
        if (rank > 1) {
            // Burn around the bolt even when it strikes a non-living object. Only the fire
            // on the ground is centered on the struck block, and only on its top face.
            final boolean burned = igniteNearby(level, player, point, rank);
            final boolean lit = hit instanceof BlockHitResult block && block.getDirection() == Direction.UP
                && square(level, player, block, rank, SymbolSpell.KINDLE);
            return burned || lit;
        }
        if (!(hit instanceof EntityHitResult struck) || !canBurn(player, struck.getEntity())) return false;
        final Entity target = struck.getEntity();
        target.igniteForSeconds(1.0F);
        target.hurtServer(level, new DamageSource(level.damageSources().onFire().typeHolder(), source, player), 0.1F);
        return true;
    }

    private static boolean canBurn(final ServerPlayer player, final Entity target) {
        if (target == player || player.level() != target.level() || !target.isAlive() || target.isSpectator()
            || target.isInvulnerable() || !player.level().getWorldBorder().isWithinBounds(target.blockPosition())) {
            return false;
        }
        if (target instanceof Player other) return !other.isCreative() && player.canHarmPlayer(other);
        return target instanceof LivingEntity || MagicBlockProtection.mayUse((ServerLevel) player.level(), target.blockPosition(), player);
    }

    private static boolean igniteNearby(final ServerLevel level, final ServerPlayer player, final Vec3 center,
        final int rank) {
        final double radius = rank == 2 ? 3.0 : 6.0;
        final var targets = level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
            target -> canBurn(player, target) && target.distanceToSqr(center) <= radius * radius);
        targets.forEach(target -> target.igniteForSeconds(rank));
        return !targets.isEmpty();
    }

    private static boolean kindleBlock(final ServerLevel level, final ServerPlayer player, final BlockPos pos,
        final Direction face) {
        if (level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine && machine.machineKind().equals("brazier")) {
            return MagicBlockProtection.mayUse(level, pos, player) && machine.igniteBrazier();
        }
        final var effigy = HuntsmanSummoningStructure.igniteEffigy(level, player, pos);
        if (effigy != InteractionResult.PASS) return effigy.consumesAction();
        return fire(level, player, beside(level, pos, face), false);
    }

    private static boolean fire(final ServerLevel level, final ServerPlayer player, final BlockPos pos,
        final boolean airOnly) {
        if (!MagicBlockProtection.accessible(level, pos, player)) return false;
        final BlockState state = level.getBlockState(pos);
        if (airOnly ? !state.isAir() : !state.canBeReplaced() || !state.getFluidState().isEmpty()) return false;
        final BlockState flame = BaseFireBlock.getState(level, pos);
        return flame.canSurvive(level, pos)
            && MagicBlockProtection.mayReplace(level, pos, player) && level.setBlockAndUpdate(pos, flame);
    }
}
