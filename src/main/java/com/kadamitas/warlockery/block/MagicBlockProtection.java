package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.fetish.FetishBlock;
import com.kadamitas.warlockery.block.fetish.FetishProjection;
import com.kadamitas.warlockery.block.glyph.ConnectedGlyphBlock;
import com.kadamitas.warlockery.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.level.BlockEvent;
import org.jspecify.annotations.Nullable;

/** Protection shared by magical changes. Search for candidates without sending speculative break events. */
public final class MagicBlockProtection {
    private record Probe(Player player, BlockPos pos) {}
    private static final ScopedValue<Probe> PROBE = ScopedValue.newInstance();

    private MagicBlockProtection() {}

    /** A protection query must not itself smelt ore, reward mining, or consume the held tool. */
    public static boolean checking(final Player player, final BlockPos pos) {
        return PROBE.isBound() && PROBE.get().player() == player && PROBE.get().pos().equals(pos);
    }

    public static boolean accessible(final ServerLevel level, final BlockPos pos, final @Nullable Entity actor) {
        if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
            return false;
        }
        if (actor instanceof Player player) {
            return player.mayBuild() && !player.isSpectator() && level.mayInteract(player, pos);
        }
        // A dispenser or a lingering brew whose caster left has no player to pass to mayInteract.
        if (level.getServer() instanceof DedicatedServer server && server.spawnProtectionRadius() > 0
            && !server.getPlayerList().getOps().isEmpty()) {
            final var spawn = level.getRespawnData();
            if (level.dimension().equals(spawn.dimension())
                && Math.max(Math.abs(pos.getX() - spawn.pos().getX()), Math.abs(pos.getZ() - spawn.pos().getZ()))
                    <= server.spawnProtectionRadius()) {
                return false;
            }
        }
        return actor == null || level.mayInteract(actor, pos);
    }

    public static boolean mutable(final ServerLevel level, final BlockPos pos, final BlockState state) {
        // These devices also own state outside a vanilla block entity. A raw block change bypasses
        // the normal player-destruction hooks which recover their contents and remove their bindings.
        return !state.hasBlockEntity() && !FetishProjection.isLinked(state)
            && !(state.getBlock() instanceof MirrorBlock)
            && !(state.getBlock() instanceof ConnectedGlyphBlock)
            && !(state.getBlock() instanceof StatueBlock)
            && !(state.getBlock() instanceof GrassperBlock && state.getValue(GrassperBlock.OCCUPIED))
            && !(state.getBlock() instanceof FetishBlock && state.getValue(FetishBlock.BOUND))
            && !state.is(Blocks.DRAGON_EGG) && !state.is(Blocks.BEDROCK)
            && !state.is(ModBlocks.ALL.get("force").get()) && !state.is(ModBlocks.ALL.get("barrier").get())
            && !state.is(ModBlocks.ALL.get("refillingchest").get())
            && !state.is(ModBlocks.ALL.get("abyssal_portal").get())
            && !state.is(ModBlocks.ALL.get("abyssal_stone").get())
            && state.getDestroySpeed(level, pos) >= 0.0F;
    }

    public static boolean mayReplace(final ServerLevel level, final BlockPos pos, final @Nullable Entity actor) {
        if (!accessible(level, pos, actor)) return false;
        final BlockState state = level.getBlockState(pos);
        if (!mutable(level, pos, state)) return false;
        if (state.getBlock() instanceof VoidBrambleBlock) {
            final var claims = VoidBrambleOwnershipData.get(level);
            if (actor instanceof ServerPlayer player ? !claims.permits(pos, player) : claims.owner(pos).isPresent()) {
                return false;
            }
        }
        return approved(level, pos, state, actor);
    }

    /**
     * A fissure can cut through ordinary chalk. The old circle heart and utility tiles were
     * protected, including those whose state now lives outside a block entity.
     */
    public static boolean mayExcavate(final ServerLevel level, final BlockPos pos, final @Nullable Entity actor) {
        if (!accessible(level, pos, actor)) return false;
        final BlockState state = level.getBlockState(pos);
        if (state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0.0F) return false;
        if (state.getBlock() instanceof ConnectedGlyphBlock) {
            return !state.is(ModBlocks.ALL.get("circle").get()) && approved(level, pos, state, actor);
        }
        final var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id != null && Warlockery.MOD_ID.equals(id.getNamespace())) {
            switch (id.getPath()) {
                case "alluringskull", "altar", "beartrap", "bloodcrucible", "bloodrose", "brazier",
                    "candelabra", "chalice", "coffinblock", "crystalball", "demonheart", "dreamcatcher",
                    "fumefunnel", "filteredfumefunnel", "garlicgarland", "grassper", "leechchest",
                    "mirrorblock", "mirrorblock2", "placeditem", "scarecrow", "trent", "hex_ladder",
                    "statuegoddess", "statueofworship", "wolfaltar", "occluded_summons_statue",
                    "broken_hexes_statue", "voidbramble", "wolfhead" -> { return false; }
            }
        }
        return mayReplace(level, pos, actor);
    }

    /** Lift a single cell one block, preserving its state and checking claims at both ends. */
    public static boolean lift(final ServerLevel level, final BlockPos from, final @Nullable Entity actor) {
        return MagicBlockLift.move(level, from.immutable(), actor);
    }

    /** For explicit interactions such as filling a kettle or redrawing a selected glyph. */
    public static boolean mayUse(final ServerLevel level, final BlockPos pos, final @Nullable Entity actor) {
        return accessible(level, pos, actor) && approved(level, pos, level.getBlockState(pos), actor);
    }

    private static boolean approved(final ServerLevel level, final BlockPos pos, final BlockState state,
        final @Nullable Entity actor) {
        // A callback can handle the change itself. Never overwrite its replacement or grant a second drop.
        if (!(actor instanceof Player player)) return true;
        final BlockPos cell = pos.immutable();
        if (checking(player, cell)) return false;
        return ScopedValue.where(PROBE, new Probe(player, cell)).call(() -> permits(level, cell, state, player))
            && level.getBlockState(cell) == state;
    }

    private static boolean permits(final ServerLevel level, final BlockPos pos, final BlockState state,
        final Player player) {
        final var event = new BlockEvent.BreakEvent(level, pos, state, player, Result.DEFAULT);
        return !BlockEvent.BreakEvent.BUS.fire(event).getResult().isDenied();
    }
}
