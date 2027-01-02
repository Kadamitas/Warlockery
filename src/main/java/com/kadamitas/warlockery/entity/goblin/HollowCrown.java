package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.StatueBlock;
import com.kadamitas.warlockery.block.StatueProfile;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;

public record HollowCrown(BlockPos center, int layers) {
    private static final TagKey<Block> COPPER_BASE = TagKey.create(Registries.BLOCK,
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "hollow_crown_blocks"));
    private static final int[] WIDTHS = {16, 32, 48, 64, 96};

    public HollowCrown {
        center = center.immutable();
        if (layers < 1 || layers > WIDTHS.length) throw new IllegalArgumentException("Invalid Crown height");
    }

    /** Limits the horizontal footprint only. Every Crown can mine to the world floor. */
    public int maxWidth() {
        return WIDTHS[layers - 1];
    }

    /** The heart is the central base piece of a patron statue standing on a side of the first ring. */
    public static Optional<HollowCrown> find(final ServerLevel level, final BlockPos heart) {
        if (!available(level, heart)) return Optional.empty();
        final var state = level.getBlockState(heart);
        if (!(state.getBlock() instanceof StatueBlock statue)
            || statue.profile().effect() != StatueProfile.Effect.PATRON_BLESSING
            || !StatueBlock.basePosition(state, heart).equals(heart)) {
            return Optional.empty();
        }
        return inspect(heart, state.getValue(StatueBlock.FACING),
            pos -> available(level, pos) && level.isEmptyBlock(pos),
            pos -> matches(level, pos, pos.getY() - heart.getY() + 1));
    }

    /** Only the first tier ages. Waxing or weathering a copper block must never stop the quarry. */
    static Block material(final int layer) {
        return switch (layer) {
            case 0 -> Blocks.COPPER_BLOCK.weathering().unaffected();
            case 1 -> Blocks.IRON_BLOCK;
            case 2 -> Blocks.GOLD_BLOCK;
            case 3 -> Blocks.EMERALD_BLOCK;
            case 4 -> Blocks.DIAMOND_BLOCK;
            default -> throw new IllegalArgumentException("Unknown Crown tier " + layer);
        };
    }

    private static boolean matches(final ServerLevel level, final BlockPos pos, final int layer) {
        if (!available(level, pos)) return false;
        final var state = level.getBlockState(pos);
        return layer == 0 ? state.is(COPPER_BASE) : state.is(material(layer));
    }

    static boolean started(final ServerLevel level, final BlockPos heart) {
        return intendedBase(level, heart).isPresent();
    }

    /** Only used on interaction. Score both possible orientations, ignoring ordinary terrain. */
    private static Optional<BlockPos> intendedBase(final ServerLevel level, final BlockPos heart) {
        final Direction facing = level.getBlockState(heart).getValue(StatueBlock.FACING);
        BlockPos best = null;
        int most = 0;
        for (int side : new int[] {2, -2}) {
            final BlockPos candidate = heart.below().relative(facing, side);
            final int count = countMaterials(level, candidate, 2);
            if (count > most) {
                best = candidate;
                most = count;
            }
        }
        return Optional.ofNullable(best);
    }

    private static int countMaterials(final ServerLevel level, final BlockPos center, final int radius) {
        int count = 0;
        for (int i = 0; i < radius * 8; i++) {
            final BlockPos pos = edge(center, radius, i);
            if (!available(level, pos)) continue;
            final var state = level.getBlockState(pos);
            if (state.is(COPPER_BASE) || state.is(BlockTags.BEACON_BASE_BLOCKS)
                || state.is(Blocks.LAPIS_BLOCK) || state.is(Blocks.REDSTONE_BLOCK)) count++;
        }
        return count;
    }

    record Guide(Component next, Optional<Component> repair) {}

    static Guide guide(final ServerLevel level, final BlockPos heart, final Optional<HollowCrown> built) {
        final int tier = built.map(HollowCrown::layers).orElse(0);
        if (tier == WIDTHS.length) {
            return new Guide(Component.translatable("message.warlockery.colony.complete"), Optional.empty());
        }
        final int radius = tier + 2;
        final Component name = new ItemStack(material(tier)).getHoverName();
        final Component next = Component.translatable("message.warlockery.colony.ring",
            tier, radius * 2 + 1, radius * 8, name);
        final Optional<BlockPos> base = built.map(HollowCrown::center).or(() -> intendedBase(level, heart));
        if (base.isEmpty()) return new Guide(next, Optional.empty());
        final BlockPos center = base.get().above(tier);
        if (countMaterials(level, center, radius) == 0) return new Guide(next, Optional.empty());
        // Prefer a misplaced block over a gap, then report the first gap in construction order.
        BlockPos gap = null;
        for (int i = 0; i < radius * 8; i++) {
            final BlockPos pos = edge(center, radius, i);
            if (matches(level, pos, tier)) continue;
            if (gap == null) gap = pos;
            if (available(level, pos) && !level.isEmptyBlock(pos)) {
                gap = pos;
                break;
            }
        }
        if (gap != null) {
            return new Guide(next, Optional.of(Component.translatable("message.warlockery.colony.fix",
                tier + 1, name, gap.getX(), gap.getY(), gap.getZ())));
        }
        return new Guide(next, Optional.of(Component.translatable("message.warlockery.colony.shaft")));
    }

    private static boolean available(final ServerLevel level, final BlockPos pos) {
        return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.isLoaded(pos);
    }

    static Optional<HollowCrown> inspect(final BlockPos heart, final Direction facing,
                                         final Predicate<BlockPos> clear, final Predicate<BlockPos> material) {
        // The statue spans three blocks across the rim. It may face inward or outward.
        final BlockPos foot = heart.below();
        final BlockPos front = foot.relative(facing, 2);
        final BlockPos back = foot.relative(facing, -2);
        final BlockPos center = openShaft(front, clear) && ring(front, 2, material) ? front
            : openShaft(back, clear) && ring(back, 2, material) ? back : null;
        if (center == null) return Optional.empty();
        int layers = 1;
        while (layers < WIDTHS.length && ring(center.above(layers), layers + 2, material)) {
            layers++;
        }
        return Optional.of(new HollowCrown(center, layers));
    }

    private static boolean openShaft(final BlockPos center, final Predicate<BlockPos> clear) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (!clear.test(center.offset(x, 0, z))) return false;
            }
        }
        return true;
    }

    private static boolean ring(final BlockPos center, final int radius, final Predicate<BlockPos> material) {
        for (int i = 0; i < radius * 8; i++) {
            if (!material.test(edge(center, radius, i))) return false;
        }
        return true;
    }

    private static BlockPos edge(final BlockPos center, final int radius, final int index) {
        final int offset = index % (radius * 2) - radius;
        return switch (index / (radius * 2)) {
            case 0 -> center.offset(offset, 0, -radius);
            case 1 -> center.offset(radius, 0, offset);
            case 2 -> center.offset(-offset, 0, radius);
            default -> center.offset(-radius, 0, -offset);
        };
    }
}
