package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.ritual.hex.HexRuntime;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/** Both long calls save their stage, including which part of the search to visit next. */
public final class HellRiftData extends SavedData {
    private static final ColorParticleOption RIFT_SPELL = ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF000000);
    private static final Codec<HellRiftData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Rift.CODEC.listOf().optionalFieldOf("rifts", List.of()).forGetter(data -> data.rifts)
    ).apply(instance, HellRiftData::new));
    public static final SavedDataType<HellRiftData> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "hell_rifts"),
        () -> new HellRiftData(List.of()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final List<Rift> rifts;

    private HellRiftData(final List<Rift> rifts) {
        this.rifts = new ArrayList<>(rifts);
    }

    public static HellRiftData get(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    boolean open(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                 final RitualDefinition definition) {
        if (!level.isLoaded(center) || !level.getWorldBorder().isWithinBounds(center)) return false;
        final int radius = Math.clamp(definition.radius() + 2 * RitualManager.helpers(level, center, caster), 4, 253);
        final var owner = Optional.ofNullable(caster).map(Player::getUUID);
        HexRuntime.blackMagic(caster);
        RitualSummons.fizz(level, center);
        start(level, new Rift(center.asLong(), center.asLong(), radius, level.getGameTime() + definition.duration(),
            level.getGameTime(), 0, owner, false));
        return true;
    }

    void callBeasts(final ServerLevel level, final BlockPos center, final int radius) {
        start(level, new Rift(center.asLong(), center.asLong(), Math.clamp(radius, 1, 128),
            level.getGameTime() + 15_000, level.getGameTime(), 0, Optional.empty(), true));
    }

    private void start(final ServerLevel level, final Rift ritual) {
        rifts.removeIf(old -> old.beasts() == ritual.beasts() && old.center() == ritual.center());
        final var next = ritual.pulse(level);
        if (next != null) rifts.add(next);
        setDirty();
    }

    public void tick(final ServerLevel level) {
        final long now = level.getGameTime();
        for (int index = rifts.size() - 1; index >= 0; index--) {
            final var ritual = rifts.get(index);
            if (now < ritual.nextSpawn() || !level.isLoaded(BlockPos.of(ritual.center()))) continue;
            final var next = now > ritual.expiration() ? null : ritual.pulse(level);
            if (next == null) rifts.remove(index);
            else rifts.set(index, next);
            setDirty();
        }
    }

    public record Rift(long center, long powerCenter, int radius, long expiration, long nextSpawn,
                       int stage, Optional<UUID> owner, boolean beasts) {
        private static final Codec<Rift> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("center").forGetter(Rift::center),
            Codec.LONG.optionalFieldOf("power_center", Long.MIN_VALUE).forGetter(Rift::powerCenter),
            Codec.intRange(1, 253).fieldOf("radius").forGetter(Rift::radius),
            Codec.LONG.fieldOf("expiration").forGetter(Rift::expiration),
            Codec.LONG.fieldOf("next_spawn").forGetter(Rift::nextSpawn),
            Codec.INT.optionalFieldOf("stage", 24).forGetter(Rift::stage),
            UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(Rift::owner),
            Codec.BOOL.optionalFieldOf("beasts", false).forGetter(Rift::beasts)
        ).apply(instance, Rift::new));

        private @Nullable Rift pulse(final ServerLevel level) {
            final BlockPos pos = BlockPos.of(center);
            final int step = stage + 1;
            if (beasts) {
                RitualSummons.allure(level, pos, radius, step);
                if (step >= 250) return null;
            } else {
                // Stage 251 closes the breach without billing or summoning again.
                if (step > 250) return null;
                final int ring = step + 3;
                if (ring <= radius) {
                    final var caster = owner.map(level::getPlayerByUUID);
                    if (caster.isPresent()) expand(level, pos, ring, caster.get());
                }
                // Five ticks per stage, with the first stage at time zero. Upkeep is
                // paid at the breach even when a bound waystone moved it from the circle.
                if (ring >= radius && (step - 1) % 8 == 0) {
                    if (!AltarPowerNetwork.consume(level, pos, 200)) return null;
                    summon(level, pos);
                }
            }
            return new Rift(center, center, radius, expiration,
                level.getGameTime() + (beasts ? 60 : 5), step, owner, beasts);
        }
    }

    private static void summon(final ServerLevel level, final BlockPos center) {
        final double roll = level.getRandom().nextDouble();
        final EntityType<?> type = roll < 0.02 ? ModEntities.ALL.get("demon").get()
            : roll < 0.10 ? EntityTypes.GHAST : roll < 0.40 ? EntityTypes.BLAZE
            : roll < 0.60 ? EntityTypes.MAGMA_CUBE : EntityTypes.ZOMBIFIED_PIGLIN;
        if (!(type.create(level, EntitySpawnReason.TRIGGERED) instanceof Mob mob)) return;
        mob.snapTo(center.getX() + 0.5, center.getY() + 2, center.getZ() + 0.5, 0, 0);
        mob.finalizeSpawn(level, level.getCurrentDifficultyAt(center), EntitySpawnReason.TRIGGERED, null);
        if (!level.addFreshEntity(mob)) return;
        level.sendParticles(ParticleTypes.EXPLOSION, mob.getX(), mob.getY() + 1, mob.getZ(), 20, 0.5, 0.5, 0.5, 0);
        level.playSound(null, center, SoundEvents.BLAZE_DEATH, SoundSource.HOSTILE, 1, 1);
    }

    /** Preserve the repeated axis and diagonal visits of the original eight-way circle. */
    private static void expand(final ServerLevel level, final BlockPos center, final int radius, final Player caster) {
        final boolean enhanced = EntityPresence.hasActiveFamiliar(caster, ModEntities.ALL.get("familiar_cat").get());
        int x = radius;
        int z = 0;
        int error = 1 - x;
        while (x >= z) {
            surface(level, center.offset(x, 0, z), radius, caster, enhanced);
            surface(level, center.offset(z, 0, x), radius, caster, enhanced);
            surface(level, center.offset(-x, 0, z), radius, caster, enhanced);
            surface(level, center.offset(-z, 0, x), radius, caster, enhanced);
            surface(level, center.offset(-x, 0, -z), radius, caster, enhanced);
            surface(level, center.offset(-z, 0, -x), radius, caster, enhanced);
            surface(level, center.offset(x, 0, -z), radius, caster, enhanced);
            surface(level, center.offset(z, 0, -x), radius, caster, enhanced);
            z++;
            if (error < 0) error += 2 * z + 1;
            else {
                x--;
                error += 2 * (z - x + 1);
            }
        }
    }

    private static void surface(final ServerLevel level, final BlockPos column, final int radius,
                                final Player caster, final boolean enhanced) {
        if (!level.isLoaded(column)) return;
        for (int step = 0; step < 29; step++) {
            final int dy = (step & 1) == 0 ? -step / 2 : (step + 1) / 2;
            final BlockPos pos = column.above(dy);
            final var state = level.getBlockState(pos);
            if (state.isAir() || !level.isEmptyBlock(pos.above())) continue;
            level.sendParticles(RIFT_SPELL, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5,
                20, 0.5, 0.25, 0.5, 0);
            final boolean growth = state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN) || state.is(BlockTags.SMALL_FLOWERS)
                || state.is(Blocks.CARROTS) || state.is(Blocks.POTATOES) || state.is(Blocks.WHEAT)
                || state.is(Blocks.PUMPKIN_STEM) || state.is(Blocks.MELON_STEM)
                || state.is(Blocks.ATTACHED_PUMPKIN_STEM) || state.is(Blocks.ATTACHED_MELON_STEM)
                || state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN) || state.is(Blocks.CARVED_PUMPKIN);
            if (enhanced && growth && MagicBlockProtection.mayReplace(level, pos, caster)) {
                level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
            }
            final BlockPos soil = growth || !state.isSolid() ? pos.below() : pos;
            final var ground = level.getBlockState(soil);
            // Coarse dirt, podzol and red sand used to be variants of dirt and sand.
            if ((ground.is(Blocks.DIRT) || ground.is(Blocks.COARSE_DIRT) || ground.is(Blocks.PODZOL)
                || ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.MYCELIUM) || ground.is(Blocks.FARMLAND)
                || ground.is(Blocks.SAND) || ground.is(Blocks.RED_SAND))
                && level.getRandom().nextInt(radius < 6 ? 2 : radius < 10 ? 4 : 6) == 0
                && MagicBlockProtection.mayReplace(level, soil, caster)) {
                level.setBlockAndUpdate(soil, Blocks.NETHERRACK.defaultBlockState());
            }
            return;
        }
    }
}
