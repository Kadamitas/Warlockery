package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.util.EnumLookup;
import com.kadamitas.warlockery.util.StringIdentified;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public enum DollKind implements StringIdentified {
    TEMPLATE("doll", 0),
    EARTH_GUARD("earth_guard_doll", 32),
    WATER_GUARD("water_guard_doll", 32),
    HUNGER_GUARD("hunger_guard_doll", 32),
    FIRE_GUARD("fire_guard_doll", 32),
    TOOL_MENDING("tool_mending_doll", 128),
    DEATH_GUARD("death_guard_doll", 32),
    HEX_GUARD("hex_guard_doll", 32),
    HEXING("hexing_doll", 64),
    BLOOD_LINK("blood_link_doll", 64),
    DOLL_GUARD("doll_guard", 32),
    ARMOR_MENDING("armor_mending_doll", 128);

    private static final EnumLookup<DollKind> LOOKUP = EnumLookup.create("doll", values());

    private final String id;
    private final int durability;

    DollKind(final String id, final int durability) {
        this.id = id;
        this.durability = durability;
    }

    @Override
    public String id() {
        return id;
    }

    int durability() {
        return durability;
    }

    public String descriptionKey() {
        return "tooltip.warlockery.doll." + id;
    }

    public static Optional<DollKind> find(final String id) {
        return LOOKUP.find(id);
    }

    boolean isMending() {
        return this == TOOL_MENDING || this == ARMOR_MENDING;
    }

    boolean isCorruptibleProtection() {
        return switch (this) {
            case EARTH_GUARD, WATER_GUARD, HUNGER_GUARD, FIRE_GUARD, DEATH_GUARD, HEX_GUARD -> true;
            default -> false;
        };
    }

    boolean canApplyToSelf() {
        return isCorruptibleProtection() || isMending() || this == DOLL_GUARD;
    }

    boolean protectsAgainst(final DamageSource source) {
        return switch (this) {
            case EARTH_GUARD -> source.is(DamageTypeTags.IS_FALL)
                || source.is(DamageTypeTags.IS_MACE_SMASH)
                || source.is(DamageTypes.FALLING_ANVIL)
                || source.is(DamageTypes.FALLING_BLOCK)
                || source.is(DamageTypes.FALLING_STALACTITE)
                || source.is(DamageTypes.STALAGMITE)
                || source.is(DamageTypes.FLY_INTO_WALL);
            case WATER_GUARD -> source.is(DamageTypeTags.IS_DROWNING);
            case HUNGER_GUARD -> source.is(DamageTypes.STARVE);
            case FIRE_GUARD -> source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION);
            case DEATH_GUARD -> true;
            default -> false;
        };
    }

    void recover(final ServerPlayer player, final DamageSource source) {
        switch (this) {
            case EARTH_GUARD -> {
                player.resetFallDistance();
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0));
            }
            case WATER_GUARD -> {
                player.setAirSupply(player.getMaxAirSupply());
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 600, 0));
            }
            case HUNGER_GUARD -> {
                player.getFoodData().setFoodLevel(20);
                player.getFoodData().setSaturation(10.0F);
                player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 60, 0));
            }
            case DEATH_GUARD -> {
                if (player.isOnFire() || FIRE_GUARD.protectsAgainst(source)) {
                    player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 120, 0));
                } else if (WATER_GUARD.protectsAgainst(source)) {
                    player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 120, 0));
                } else if (HUNGER_GUARD.protectsAgainst(source)) {
                    player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 120, 0));
                }
            }
            case FIRE_GUARD -> {
                player.clearFire();
                player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1200, 0));
                if (source.is(DamageTypes.LAVA)) {
                    rescueFromLava(player);
                }
            }
        }
    }

    private static void rescueFromLava(final ServerPlayer player) {
        final ServerLevel level = (ServerLevel) player.level();
        final BlockPos origin = player.blockPosition();
        BlockPos.betweenClosedStream(origin.offset(-4, 0, -4), origin.offset(4, 10, 4))
            .map(BlockPos::immutable)
            .filter(pos -> isSafeStandingSpot(level, pos))
            .min(Comparator.comparingDouble(pos -> pos.distSqr(origin)))
            .ifPresent(pos -> {
                player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                player.resetFallDistance();
            });
    }

    private static boolean isSafeStandingSpot(final ServerLevel level, final BlockPos pos) {
        final BlockPos below = pos.below();
        return level.isEmptyBlock(pos)
            && level.isEmptyBlock(pos.above())
            && level.getFluidState(pos).isEmpty()
            && level.getFluidState(pos.above()).isEmpty()
            && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }
}
