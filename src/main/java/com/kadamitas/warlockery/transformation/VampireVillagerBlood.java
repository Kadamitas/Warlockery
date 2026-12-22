package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class VampireVillagerBlood {
    static final String REMAINING = "WarlockeryBloodRemaining";
    static final String DRAINED = "WarlockeryCreationTargetDrained";
    static final int CAPACITY = 500;
    private static final int MINUTE = 20 * 60;

    private VampireVillagerBlood() {}

    static CompoundTag data(final Villager villager) {
        return WarlockeryEntityData.get(villager);
    }

    static int remaining(final Villager villager) {
        return Math.clamp(data(villager).getIntOr(REMAINING, CAPACITY), 0, CAPACITY);
    }

    static int take(final Villager villager, final ServerPlayer player, final int sip) {
        final boolean resting = villager.isSleeping() || SupernaturalTargeting.isTransfixed(villager);
        final int before = remaining(villager);
        final int taken = Math.min(before, resting ? sip : (int) Math.ceil(0.66F * sip));
        if (taken <= 0) return 0;
        final int after = before - taken;
        data(villager).putInt(REMAINING, after);
        final float wound = after < CAPACITY / 2 ? 1.3F : resting ? 0.0F : 0.1F;
        // Feeding may weaken even a sleeping subject. Leave at least one point for the turning.
        final float damage = Math.min(wound, villager.getHealth() - 1.0F);
        // Keep the biter responsible for the injury without applying their melee bonus and knockback.
        if (damage > 0.0F) {
            villager.hurtServer(player.level(), villager.damageSources().indirectMagic(null, player), damage);
        }
        return taken;
    }

    /** Only uninterrupted, actually slept minutes count. The first minute must be exceeded. */
    public static void wake(final Villager villager, final int ticks) {
        if (ticks <= MINUTE || !villager.isAlive()) return;
        if (ticks >= 2 * MINUTE) villager.setHealth(villager.getMaxHealth());
        final int blood = remaining(villager);
        if (blood < CAPACITY) data(villager).putInt(REMAINING, Math.min(CAPACITY, blood + 50 * (ticks / MINUTE)));
        data(villager).remove(DRAINED);
    }

    static boolean isCaged(final Villager villager) {
        // An occupant pressed against a bar can have its feet in an adjacent block.
        final BlockPos feet = villager.blockPosition();
        for (final BlockPos cell : BlockPos.betweenClosed(feet.offset(-1, 0, -1), feet.offset(1, 0, 1))) {
            if (closedCell(villager.level(), cell)) return true;
        }
        return false;
    }

    private static boolean closedCell(final Level level, final BlockPos cell) {
        int gaps = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                final BlockPos base = cell.offset(dx, 0, dz);
                if (!level.hasChunkAt(base) || level.getBlockState(base.above(2)).canBeReplaced()) return false;
                if (dx == 0 && dz == 0) continue;
                if (!level.getBlockState(base).is(Blocks.IRON_BARS)) gaps++;
                if (!level.getBlockState(base.above()).is(Blocks.IRON_BARS)) gaps++;
                if (gaps > 1) return false;
            }
        }
        return true;
    }
}
