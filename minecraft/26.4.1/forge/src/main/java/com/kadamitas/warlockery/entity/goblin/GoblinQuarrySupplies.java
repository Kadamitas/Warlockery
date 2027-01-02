package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

/** Reserve the first stack in the merchant's saved inventory, including across partially filled slots. */
final class GoblinQuarrySupplies {
    private static final int RESERVE = 64;
    private static final double REACH_SQUARED = 9.0;
    private static final List<Direction> INFLOW = List.of(
        Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    );

    private GoblinQuarrySupplies() {}

    static int reserve(final GoblinEntity goblin) {
        return Math.min(RESERVE, goblin.countInventory(stack -> stack.is(Items.COBBLESTONE)));
    }

    /** Number of items a hauler may take from this slot. Only the excess goes to storage. */
    static int transferable(final GoblinEntity goblin, final int slot) {
        final var inventory = goblin.getInventory();
        final ItemStack stack = inventory.getItem(slot);
        if (!stack.is(Items.COBBLESTONE)) return stack.getCount();
        int missing = RESERVE;
        for (int i = 0; i < slot && missing > 0; i++) {
            final ItemStack previous = inventory.getItem(i);
            if (previous.is(Items.COBBLESTONE)) missing -= previous.getCount();
        }
        return Math.max(0, stack.getCount() - Math.max(0, missing));
    }

    static boolean offer(final GoblinEntity goblin, final Player player, final ItemStack held) {
        if (!(goblin.level() instanceof ServerLevel) || player.isSpectator() || !goblin.isAlive()
            || goblin.isBaby() || goblin.isTrading() || goblin.isAssaultMember() || !held.is(Items.COBBLESTONE)) {
            return false;
        }
        return accept(goblin, held, player.hasInfiniteMaterials());
    }

    /** A nearby hauler can spend its reserve on a miner's repair, even when no surplus remains. */
    static boolean supply(final GoblinEntity hauler, final GoblinEntity miner) {
        if (hauler == miner || !(hauler.level() instanceof ServerLevel) || hauler.level() != miner.level()
            || hauler.distanceToSqr(miner) > REACH_SQUARED || !hauler.isAlive() || !miner.isAlive()
            || hauler.isBaby() || miner.isBaby() || !hauler.getSensing().hasLineOfSight(miner)) return false;
        final var inventory = hauler.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final ItemStack held = inventory.getItem(slot);
            if (held.is(Items.COBBLESTONE) && accept(miner, held, false)) {
                inventory.setChanged();
                return true;
            }
        }
        return false;
    }

    private static boolean accept(final GoblinEntity goblin, final ItemStack stack, final boolean infinite) {
        final int offered = Math.min(RESERVE - reserve(goblin), stack.getCount());
        if (offered <= 0) return false;
        final int accepted = offered - goblin.getInventory().addItem(stack.copyWithCount(offered)).getCount();
        if (accepted <= 0) return false;
        if (!infinite) stack.shrink(accepted);
        return true;
    }

    /** Only exposed water and lava can be plugged. Never erase the block hosting a waterlogged state. */
    private static boolean fluid(final BlockState state) {
        return state.is(Blocks.WATER) || state.is(Blocks.LAVA);
    }

    static Optional<BlockPos> adjacentFluid(final ServerLevel level, final BlockPos target) {
        for (Direction face : INFLOW) {
            final BlockPos pos = target.relative(face);
            if (level.isInWorldBounds(pos) && level.isLoaded(pos) && fluid(level.getBlockState(pos))) {
                return Optional.of(pos);
            }
        }
        return Optional.empty();
    }

    static boolean seal(final GoblinEntity goblin, final ServerLevel level, final BlockPos pos) {
        return build(goblin, level, pos, true);
    }

    static boolean place(final GoblinEntity goblin, final ServerLevel level, final BlockPos pos) {
        return build(goblin, level, pos, false);
    }

    private static boolean build(final GoblinEntity goblin, final ServerLevel level, final BlockPos pos,
                                 final boolean sealOnly) {
        if (goblin.level() != level || !goblin.isAlive() || goblin.isBaby() || goblin.isTrading()
            || goblin.isAssaultMember() || goblin.getTarget() != null
            || pos.distToCenterSqr(goblin.position()) > REACH_SQUARED
            || !level.getGameRules().get(GameRules.MOB_GRIEFING)
            || !MagicBlockProtection.accessible(level, pos, goblin)) return false;
        final BlockState before = level.getBlockState(pos);
        if (!(fluid(before) || (!sealOnly && before.isAir())) || before.hasBlockEntity()
            || level.getBlockEntity(pos) != null || reserve(goblin) == 0
            || BoundedEntityQuery.any(level, LivingEntity.class, new AABB(pos),
                body -> body.isAlive() && !body.isSpectator())) return false;

        final BlockState placed = Blocks.COBBLESTONE.defaultBlockState();
        if (!level.setBlockAndUpdate(pos, placed)) return false;
        goblin.consumeInventory(stack -> stack.is(Items.COBBLESTONE), 1);
        goblin.getInventory().setChanged();
        goblin.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        placed.getSounds(level).placeSound().ifPresent(sound ->
            level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, 0.8F, 1.0F));
        return true;
    }
}