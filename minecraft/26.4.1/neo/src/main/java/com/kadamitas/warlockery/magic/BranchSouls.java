package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules;
import com.kadamitas.warlockery.item.AbyssalBanishment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The four soul teachings. A communion restores reserve before the branch takes its casting cost. */
public final class BranchSouls {
    private BranchSouls() {}

    public static boolean cast(final SymbolSpell spell, final ServerPlayer player, final Vec3 point,
                               final @Nullable LivingEntity target) {
        final ServerLevel level = (ServerLevel) player.level();
        if (spell == SymbolSpell.RAVENOUS_COMMUNION) {
            return communion(level, player);
        }
        final BlockPos center = BlockPos.containing(point);
        if (!level.isLoaded(center) || !level.getWorldBorder().isWithinBounds(center)) {
            return false;
        }
        // A collision supplies a center. Even a missed creature can be inside the blast.
        return switch (spell) {
            case SOULFIRE_LANCE -> lance(level, player, point);
            case DREAD_SIGIL -> BranchSoulData.get(level).summon(level, point);
            case ABYSSAL_BANISHMENT -> banish(level, player, point);
            default -> false;
        };
    }

    public static void tick(final ServerLevel level) {
        BranchSoulData.get(level).tick(level);
        BranchAbyss.tick(level);
    }

    public static int cooldownRemaining(final ServerPlayer player) {
        if (player.hasInfiniteMaterials()) return 0;
        final ServerLevel level = (ServerLevel) player.level();
        return BranchSoulData.get(level.getServer().overworld()).remaining(player);
    }

    private static boolean permitted(final LivingEntity caster, final LivingEntity victim) {
        if (!victim.isAlive() || victim.isSpectator() || victim.isPermanentlyInvulnerable()) return false;
        return !(victim instanceof Player player)
            || !player.hasInfiniteMaterials() && (player == caster || !(caster instanceof ServerPlayer user)
                || user.canHarmPlayer(player));
    }

    // Absolute magic ignores armor and resistance. Retain normal immunity and PvP checks.
    private static final class SoulDamage extends DamageSource {
        SoulDamage(final ServerLevel level, final @Nullable LivingEntity caster) {
            super(level.damageSources().magic().typeHolder(), caster);
        }

        @Override
        public boolean is(final TagKey<DamageType> tag) {
            return tag == DamageTypeTags.BYPASSES_ARMOR || tag == DamageTypeTags.BYPASSES_EFFECTS || super.is(tag);
        }
    }

    static boolean lance(final ServerLevel level, final LivingEntity caster, final Vec3 point) {
        final float health = 20.0F * (caster.getHealth() / caster.getMaxHealth());
        final float damage = health > 19 ? 2 : health > 15 ? 3 : health > 10 ? 5 : 6 + (12 - health) / 2;
        boolean affected = false;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(1.5),
            entity -> entity.distanceToSqr(point) <= 2.25 && permitted(caster, entity))) {
            final float scale = victim instanceof Player ? victim.getMaxHealth() / 20.0F : 1.0F;
            affected |= victim.hurtServer(level, new SoulDamage(level, victim == caster ? null : caster), damage * scale);
            level.sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + 1, victim.getZ(), 16, 0.5, 1, 0.5, 0);
            level.playSound(null, victim.blockPosition(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 1, 1);
        }
        return affected;
    }

    private static boolean communion(final ServerLevel level, final ServerPlayer caster) {
        final float damage = caster.getMaxHealth() * 0.1F;
        caster.hurtServer(level, new SoulDamage(level, null), damage);
        level.sendParticles(new DustParticleOptions(0xFF0000, 1), caster.getX(), caster.getY() + 1, caster.getZ(),
            16, 0.5, 1, 0.5, 0);
        level.playSound(null, caster.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1, 1);
        MagicPathState.selected(caster).ifPresent(path -> MagicPathState.recharge(caster, path, 10));
        BloodNetwork.credit(caster, (int) damage * 100);
        return true;
    }

    private static boolean banish(final ServerLevel level, final ServerPlayer caster, final Vec3 point) {
        if (level.dimension().equals(AbyssalBanishment.DIMENSION) || cooldownRemaining(caster) > 0) return false;
        boolean affected = false;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(2),
                entity -> permitted(caster, entity))) {
            if (victim instanceof ServerPlayer player) {
                affected |= BranchAbyss.summon(level, player);
            } else if (victim instanceof Mob mob && !boss(mob)) {
                mob.discard();
                affected = true;
            }
        }
        if (affected && !caster.hasInfiniteMaterials()) {
            BranchSoulData.get(level.getServer().overworld()).startCooldown(caster);
        }
        return affected;
    }

    private static boolean boss(final Mob mob) {
        if (mob.typeHolder().is(MagicCompatibilityTags.INFERNAL_ENTHRALLMENT_IMMUNE)) return true;
        if (mob instanceof MimicEntity mimic && mimic.isMirrorGuardian()) return true;
        // Ordinary Reef Demons share their combat implementation with the two infernal bosses.
        if (mob instanceof InfernalHierarchyEntity infernal) {
            return infernal.hierarchyRank() != InfernalHierarchyRules.Rank.DEMON;
        }
        return mob instanceof BossFighter;
    }

    /** Optional Soul Network API also recognized by Drain Magic. */
    private static final class BloodNetwork {
        private static final @Nullable Class<?> API = lookup();

        private static @Nullable Class<?> lookup() {
            try {
                return Class.forName("WayofTime.alchemicalWizardry.api.soulNetwork.SoulNetworkHandler");
            } catch (ClassNotFoundException | LinkageError absent) {
                return null;
            }
        }

        static void credit(final ServerPlayer player, final int amount) {
            if (API == null || amount <= 0) return;
            try {
                final String name = player.getGameProfile().name();
                final int before = ((Number) API.getMethod("getCurrentEssence", String.class).invoke(null, name)).intValue();
                API.getMethod("setCurrentEssence", String.class, int.class)
                    .invoke(null, name, (int) Math.min(Integer.MAX_VALUE, (long) before + amount));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                Warlockery.LOGGER.warn("Could not credit the optional Soul Network", failure);
            }
        }
    }
}
