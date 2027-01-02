package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModSounds;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Crystal ball readings belong to the subject, independently of the ball or teller. */
public final class Fortunes {
    private static final String PENDING = "WarlockeryFortune";
    private static final String VISITED = "WarlockeryVisitedNether";
    private static final String MESSAGE = "message.warlockery.divination.";

    enum Fate {
        ZOMBIE(13), ARROW(13), ENT(3), FALL(13), IRON(8), DIAMOND(3), EMERALD(3), TREASURE(2),
        LOVE(2), HOSTILE_CRONE(2), FRIENDLY_CRONE(2), FRIEND_WOLF(3), OWL_RESCUE(13), WOLF_RESCUE(13),
        WET(13), NETHER(3), COAL(13);

        final int weight;

        Fate(final int weight) {
            this.weight = weight;
        }
    }

    private static final Fate[] FATES = Fate.values();

    private Fortunes() {}

    static CompoundTag data(final Entity entity) {
        return com.kadamitas.warlockery.data.WarlockeryEntityData.get(entity);
    }

    public static void copyAfterClone(final Entity original, final Entity replacement) {
        final CompoundTag old = data(original);
        if (old.getBooleanOr(VISITED, false)) data(replacement).putBoolean(VISITED, true);
        old.getCompound(PENDING).ifPresent(fortune -> data(replacement).put(PENDING, fortune.copy()));
    }

    // Readings continue to age while a subject is offline.
    private static long now() {
        return System.currentTimeMillis() / 50L;
    }

    static Fate pending(final ServerPlayer player) {
        final CompoundTag root = data(player);
        if (!root.contains(PENDING)) return null;
        final String id = root.getCompoundOrEmpty(PENDING).getStringOr("id", "");
        for (final Fate fate : FATES) if (fate.name().equals(id)) return fate;
        return null;
    }

    private static long age(final ServerPlayer player) {
        return now() - data(player).getCompoundOrEmpty(PENDING).getLongOr("made", now());
    }

    private static Fate draw(final ServerPlayer player) {
        final boolean nether = data(player).getBooleanOr(VISITED, false) && player.level().dimension() != Level.NETHER;
        int total = 0;
        for (final Fate fate : FATES) if (nether || fate != Fate.NETHER) total += fate.weight;
        int roll = player.getRandom().nextInt(total);
        for (final Fate fate : FATES) {
            if (!nether && fate == Fate.NETHER) continue;
            roll -= fate.weight;
            if (roll < 0) {
                final CompoundTag tag = new CompoundTag();
                tag.putString("id", fate.name());
                tag.putLong("made", now());
                data(player).put(PENDING, tag);
                return fate;
            }
        }
        throw new IllegalStateException("Empty fortune pool");
    }

    public static boolean read(final ServerPlayer reader, final BlockPos pos) {
        final var level = reader.level();
        final Vec3 center = Vec3.atCenterOf(pos);
        final var nearby = level.getEntitiesOfClass(ServerPlayer.class, new AABB(center, center).inflate(5, 2, 5),
            player -> player != reader && player.isAlive() && !player.isSpectator());
        final ServerPlayer subject = nearby.isEmpty() ? reader : nearby.getFirst();
        if (!subject.hasInfiniteMaterials() && !MagicPathState.canTellFortunes(reader)) {
            reader.sendSystemMessage(Component.translatable(MESSAGE + "unskilled").withStyle(ChatFormatting.RED));
            return false;
        }
        if (!AltarPowerNetwork.consume(level, pos, 500)) {
            reader.sendOverlayMessage(Component.translatable(MESSAGE + "no_power").withStyle(ChatFormatting.RED));
            return false;
        }
        final Fate saved = pending(subject);
        final Fate fate = saved != null ? saved : draw(subject);
        final Component omen = Component.translatable(MESSAGE + "fate." + fate.name().toLowerCase(Locale.ROOT))
            .withStyle(ChatFormatting.LIGHT_PURPLE);
        subject.sendSystemMessage(omen);
        if (subject != reader) reader.sendSystemMessage(subject.getDisplayName().copy().append(" · ").append(omen));
        level.sendParticles(ParticleTypes.WITCH, center.x, center.y, center.z, 18, 0.3, 0.4, 0.3, 0.02);
        level.playSound(null, pos, ModSounds.HYPNOSIS.get(), SoundSource.BLOCKS, 0.65F, 1.2F);
        return true;
    }

    public static void tick(final ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        final boolean nether = player.level().dimension() == Level.NETHER;
        if (nether && !data(player).getBooleanOr(VISITED, false)) data(player).putBoolean(VISITED, true);
        if (player.tickCount % 100 != 0) return;
        final Fate fate = pending(player);
        if (fate == null) return;
        final boolean fulfilled = switch (fate) {
            case WET -> player.isInWaterOrRain() || (overdue(player) && FortuneTerrain.collapse(player, true));
            case FALL -> overdue(player) && FortuneTerrain.collapse(player, false);
            case NETHER -> nether || (overdue(player) && FortuneEncounters.nether(player));
            case LOVE -> player.getRandom().nextDouble() < (age(player) > 1210 ? 0.05 : 0.01)
                && FortuneEncounters.approach(player);
            case ZOMBIE, ARROW, ENT, HOSTILE_CRONE, FRIENDLY_CRONE, FRIEND_WOLF ->
                overdue(player) && FortuneEncounters.meet(player, fate);
            default -> false;
        };
        if (fulfilled) data(player).remove(PENDING);
    }

    private static boolean overdue(final ServerPlayer player) {
        return age(player) > 9600 && player.getRandom().nextDouble() < 0.05;
    }

    public static void hurt(final ServerPlayer player, final DamageSource source) {
        final Fate fate = pending(player);
        if (fate == null) return;
        final boolean fulfilled = switch (fate) {
            case FALL -> source.is(DamageTypes.FALL);
            case ARROW -> source.is(DamageTypes.ARROW);
            case OWL_RESCUE, WOLF_RESCUE -> FortuneEncounters.rescue(player, source.getEntity(), fate);
            case ZOMBIE, ENT, HOSTILE_CRONE, FRIENDLY_CRONE, FRIEND_WOLF ->
                FortuneEncounters.matches(source.getEntity(), fate);
            default -> false;
        };
        if (fulfilled) data(player).remove(PENDING);
    }

    public static void harvested(final ServerPlayer player, final BlockPos pos, final BlockState state) {
        final Fate fate = pending(player);
        if (fate != null && FortuneTerrain.harvest(player, fate, age(player), pos, state)) data(player).remove(PENDING);
    }
}
