package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** A rising front two blocks high, followed by a one-block crest. Persist each displaced column until it settles. */
final class EarthWave {
    private final BlockPos center;
    private final UUID caster;
    private final int last;
    private final Set<UUID> hit = new HashSet<>();
    private int radius = 2;

    EarthWave(final ServerPlayer player, final int seconds) {
        center = player.blockPosition().below();
        caster = player.getUUID();
        last = 4 + 2 * seconds;
    }

    boolean advance(final ServerLevel level, final List<Column> columns) {
        if (!(level.getPlayerByUUID(caster) instanceof ServerPlayer player) || !player.isAlive()) return true;
        ++radius;
        final var box = new AABB(center.above()).inflate(radius + 1, 0, radius + 1).expandTowards(0, 1, 0);
        for (final LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!InfusionAim.hostileTarget(player, target) || hit.contains(target.getUUID())) continue;
            final double d2 = target.blockPosition().distSqr(center);
            if (d2 < radius * radius || d2 > (radius + 1) * (radius + 1)) continue;
            hit.add(target.getUUID());
            target.hurtServer(level, level.damageSources().playerAttack(player), 8.0F);
            if (d2 <= 36 && !(target instanceof Player) && target.getType() != EntityTypes.ENDER_DRAGON) {
                target.push(Math.signum(target.getX() - center.getX()) * 0.22,
                    (target.getY() - center.getY()) * 4.32 / (d2 * d2), Math.signum(target.getZ() - center.getZ()) * 0.22);
                target.syncVelocity = true;
            }
        }
        if (radius == 3) lift(level, player, columns, 3, 1);
        if (radius < last) lift(level, player, columns, radius + 1, 2);
        return radius >= last;
    }

    private void lift(final ServerLevel level, final ServerPlayer player, final List<Column> columns,
        final int r, final int height) {
        for (int x = -r; x <= r; x++) {
            final int z = (int) Math.round(Math.sqrt(r * r - x * x));
            if (z < Math.abs(x)) continue;
            for (int sign : new int[] {-1, 1}) {
                rise(level, player, columns, center.offset(x, 0, sign * z), height);
                if (Math.abs(x) != z) rise(level, player, columns, center.offset(sign * z, 0, x), height);
            }
        }
    }

    private static void rise(final ServerLevel level, final ServerPlayer player, final List<Column> columns,
        final BlockPos pos, final int height) {
        if (!level.isLoaded(pos)) return;
        final BlockState top = level.getBlockState(pos);
        final BlockState bottom = level.getBlockState(pos.below());
        if (!top.is(MagicCompatibilityTags.EARTH_CONTROLLED_BLOCKS)
            || !bottom.is(MagicCompatibilityTags.EARTH_CONTROLLED_BLOCKS)) return;
        for (int i = -1; i <= height; i++) {
            final BlockPos cell = pos.above(i);
            if (i > 0 && !level.isEmptyBlock(cell) || !MagicBlockProtection.mayReplace(level, cell, player)) return;
        }
        final var column = new Column(pos, top, bottom, height);
        column.move(level, 0, height);
        columns.add(column);
    }

    record Column(BlockPos pos, BlockState top, BlockState bottom, int height) {
        static final Codec<Column> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(Column::pos),
            BlockState.CODEC.fieldOf("top").forGetter(Column::top),
            BlockState.CODEC.fieldOf("bottom").forGetter(Column::bottom),
            Codec.intRange(1, 2).fieldOf("height").forGetter(Column::height)
        ).apply(instance, Column::new));

        private void move(final ServerLevel level, final int from, final int to) {
            for (int i = Math.min(from, to) - 1; i <= Math.max(from, to); i++) {
                level.setBlock(pos.above(i), i == to ? top : i == to - 1 ? bottom : Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }

        static boolean settle(final ServerLevel level, final List<Column> columns) {
            boolean changed = false;
            final var cursor = columns.listIterator();
            while (cursor.hasNext()) {
                final Column column = cursor.next();
                if (!level.isLoaded(column.pos)) continue;
                changed = true;
                final BlockPos current = column.pos.above(column.height);
                // Never regenerate mined blocks or overwrite a new occupant.
                if (!level.getBlockState(current).equals(column.top)
                    || !level.getBlockState(current.below()).equals(column.bottom)
                    || !level.isEmptyBlock(current.below(2))) {
                    cursor.remove();
                    continue;
                }
                column.move(level, column.height, column.height - 1);
                if (column.height == 1) cursor.remove();
                else cursor.set(new Column(column.pos, column.top, column.bottom, 1));
            }
            return changed;
        }
    }
}
