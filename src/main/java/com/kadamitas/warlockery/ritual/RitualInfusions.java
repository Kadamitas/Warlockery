package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathState;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

final class RitualInfusions {
    private static final SpellParticleOption SPARKS =
        SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFFFF, 1.0F);

    private RitualInfusions() {}

    static boolean createsItem(final RitualDefinition definition) {
        return switch (definition.target()) {
            case "warlockery:ingredient_attuned_stone_charged", "warlockery:ingredient_broom_enchanted",
                "warlockery:ingredient_necro_stone", "warlockery:mysticbranch", "warlockery:crystalball",
                "warlockery:ingredient_seer_stone", "warlockery:ingredient_brew_soaring",
                "warlockery:ingredient_brew_grave", "warlockery:mirror", "warlockery:spectralstone" -> true;
            default -> false;
        };
    }

    static boolean summon(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                          final RitualDefinition definition) {
        final var item = BuiltInRegistries.ITEM.get(Identifier.parse(definition.target()));
        if (item.isEmpty()) return false;
        final ItemEntity result = new ItemEntity(level, center.getX() + 0.5, center.getY() + 1.5,
            center.getZ() + 0.5, new ItemStack(item.orElseThrow().value(), Math.clamp(definition.count(), 1, 64)));
        result.setDeltaMovement(0, 0.3, 0);
        if (!level.addFreshEntity(result)) return false;
        if (caster != null && definition.target().equals("warlockery:crystalball")) {
            MagicPathState.learnFortuneTelling(caster);
        }
        level.sendParticles(SpellParticleOption.create(ParticleTypes.EFFECT, 0xFFFFFFFF, 1.0F),
            result.getX(), result.getY(), result.getZ(), 16, 0.25, 0.25, 0.25, 0.02);
        fizz(level, center);
        return true;
    }

    // These rites address every player intersecting the chalk's height. A stray vial cannot redirect them.
    static List<ServerPlayer> players(final ServerLevel level, final BlockPos center, final int radius) {
        final int x = center.getX(), y = center.getY(), z = center.getZ();
        return level.getEntitiesOfClass(ServerPlayer.class, new AABB(x - radius, y, z - radius, x + radius, y + 1, z + radius),
            player -> player.isAlive() && !player.isSpectator() && player.distanceToSqr(x, y, z) <= (double) radius * radius);
    }

    static boolean infuse(final ServerLevel level, final BlockPos center, final RitualDefinition definition) {
        final MagicPath path = MagicPath.require(definition.target());
        for (final ServerPlayer player : players(level, center, definition.radius())) {
            player.hurtServer(level, level.damageSources().magic(), 100.0F);
            if (player.isAlive() && player.getHealth() > 0.1F) MagicPathState.infuse(player, path);
        }
        burst(level, center);
        return true;
    }

    static boolean recharge(final ServerLevel level, final BlockPos center, final RitualDefinition definition) {
        if (!rechargePulse(level, center, definition.radius())) return false;
        RitualSessionData.get(level).startRecharge(center, definition, level.getGameTime());
        return true;
    }

    static boolean rechargePulse(final ServerLevel level, final BlockPos center, final int radius) {
        if (!AltarPowerNetwork.consume(level, center, 40)) return false;
        for (final ServerPlayer player : players(level, center, radius)) {
            MagicPathState.selected(player).ifPresent(path -> {
                if (MagicPathState.reserve(player, path) >= MagicPathState.maximumReserve(player, path)) return;
                MagicPathState.recharge(player, path, 10);
                level.sendParticles(SPARKS, player.getX(), player.getY() + 1, player.getZ(), 8, 0.5, 1, 0.5, 0.02);
                level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(),
                    SoundSource.PLAYERS, 1.0F, 1.0F);
            });
        }
        return true;
    }

    static boolean manifest(final ServerLevel level, final BlockPos center, final int radius, final int duration) {
        final List<ServerPlayer> players = players(level, center, radius);
        if (players.isEmpty()) return false;
        players.forEach(player -> ManifestationRuntime.charge(player, duration));
        level.sendParticles(SPARKS, center.getX(), center.getY(), center.getZ(), 16, 1.5, 1.5, 1.5, 0.02);
        fizz(level, center);
        return true;
    }

    static boolean nature(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                          final int covenSize) {
        final NatureGrowth growth = new NatureGrowth(level, center, caster, covenSize);
        if (growth.pulse()) RitualPulses.schedule(level, 20, growth::pulse);
        return true;
    }

    static void burst(final ServerLevel level, final BlockPos center) {
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
            center.getX(), center.getY(), center.getZ(), 1, 0, 0, 0, 0);
        fizz(level, center);
    }

    private static void fizz(final ServerLevel level, final BlockPos center) {
        level.playSound(null, center, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.5F);
    }
}
