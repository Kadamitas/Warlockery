package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.transformation.VampireSunlightRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Living targets for drawn signs. The caller resolves the impact and pays for the cast. */
public final class BranchEnchantments {
    private BranchEnchantments() {
    }

    public static boolean cast(final SymbolSpell spell, final ServerPlayer player, final Vec3 point,
                               final @Nullable LivingEntity target, final int rank, final Vec3 velocity) {
        return castLiving(spell, player, player, point, target, rank, velocity);
    }

    static boolean castLiving(final SymbolSpell spell, final LivingEntity player, final Entity source,
                              final Vec3 point, final @Nullable LivingEntity target, final int rank, final Vec3 velocity) {
        if (rank < 1 || rank > 3 || player.isSpectator() || !player.isAlive()) {
            return false;
        }
        final ServerLevel level = (ServerLevel) player.level();
        final Vec3 center = spell == SymbolSpell.MEND_FLESH ? player.position() : point;
        final BlockPos origin = BlockPos.containing(center);
        if (!level.isLoaded(origin) || !level.getWorldBorder().isWithinBounds(origin)) {
            return false;
        }
        final int radius = switch (spell) {
            case BEWILDER, AWAKEN, MEND_FLESH -> (rank - 1) * 2;
            case DISARM -> rank == 1 ? 0 : rank == 2 ? 3 : 5;
            case REPULSE, HOBBLE -> (rank - 1) * 3;
            case BECKON -> rank == 1 ? 2 : rank == 2 ? 3 : 9;
            default -> 0;
        };
        if (radius == 0) {
            final LivingEntity direct = spell == SymbolSpell.MEND_FLESH ? player : target;
            return direct != null && affect(level, spell, player, source, direct, rank, velocity);
        }
        boolean changed = false;
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
            new AABB(center, center).inflate(radius), entity -> entity.distanceToSqr(center) <= radius * radius)) {
            changed |= affect(level, spell, player, source, victim, rank, velocity);
        }
        return changed;
    }

    private static boolean affect(final ServerLevel level, final SymbolSpell spell, final LivingEntity caster,
                                  final Entity source, final LivingEntity target, final int rank, final Vec3 motion) {
        if (target.level() != level || !target.isAlive() || target.isSpectator() || target.isInvulnerable()
            || !level.getWorldBorder().isWithinBounds(target.blockPosition())) {
            return false;
        }
        // Check every bystander as well as the entity under the crosshair. ServerPlayer checks
        // both the world's PvP setting and friendly fire on the scoreboard team.
        if (target instanceof Player other && other != caster && (other.isCreative()
            || spell != SymbolSpell.AWAKEN && spell != SymbolSpell.MEND_FLESH
                && caster instanceof ServerPlayer player && !player.canHarmPlayer(other))) {
            return false;
        }
        return switch (spell) {
            case BEWILDER -> applyOnce(target, MobEffects.NAUSEA, 600, 0);
            case AGONY -> target != caster && (target instanceof Player || target instanceof Mob)
                && target.hurtServer(level, level.damageSources().indirectMagic(source, caster),
                    target instanceof Player ? 4.0F * rank : 4.0F);
            case AWAKEN -> awaken(target);
            case MEND_FLESH -> mend(level, target);
            case DISARM -> target != caster && disarm(level, target);
            case REPULSE -> (rank == 2 || target != caster) && repulse(target, motion);
            case HOBBLE -> target != caster && applyOnce(target, MobEffects.SLOWNESS, 600, 1);
            case STUN -> target != caster && applyOnce(target, MobEffects.SLOWNESS, 6_000, 9);
            case DEATH_KNELL -> caster instanceof ServerPlayer player && target != caster && deathKnell(level, player, source, target);
            case BECKON -> beckon(caster, target);
            case DOMINATE -> caster instanceof ServerPlayer player && target instanceof Mob mob && BranchDomination.bind(level, player, mob);
            default -> false;
        };
    }

    private static boolean applyOnce(final LivingEntity target, final Holder<MobEffect> kind,
                                     final int ticks, final int amplifier) {
        return !target.hasEffect(kind) && target.addEffect(new MobEffectInstance(kind, ticks, amplifier));
    }

    private static boolean awaken(final LivingEntity target) {
        boolean changed = target.removeEffect(MobEffects.SLOWNESS);
        changed |= target.removeEffect(MobEffects.MINING_FATIGUE);
        changed |= target.removeEffect(MobEffects.NAUSEA);
        return changed;
    }

    private static boolean mend(final ServerLevel level, final LivingEntity target) {
        final int food = target instanceof Player patient ? patient.getFoodData().getFoodLevel() : 5;
        if (food <= 1 || target.getHealth() >= target.getMaxHealth()) {
            return false;
        }
        final int amount = Math.min(5, food);
        target.heal(amount);
        if (target instanceof Player patient) {
            patient.getFoodData().eat(-amount, 0.0F);
        }
        applyOnce(target, MobEffects.NAUSEA, 80, 0);
        level.sendParticles(ParticleTypes.SPLASH, target.getX(), target.getY() + 0.5, target.getZ(),
            16, 0.5, 0.5, 0.5, 0.05);
        level.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH_SMALL, SoundSource.PLAYERS, 1, 1);
        return true;
    }

    private static boolean disarm(final ServerLevel level, final LivingEntity target) {
        final ItemStack held = target.getMainHandItem();
        if (held.isEmpty() || target instanceof ArcaneCreature creature && switch (creature.creatureKind()) {
            case GLASS_DOPPELGANGER, BLOOD_THRALL -> true;
            default -> false;
        }) {
            return false;
        }
        if (target instanceof Player player) {
            if (player.containerMenu != player.inventoryMenu || player.drop(held.copy(), true, net.minecraft.util.Prediction.SERVER_ONLY) == null) {
                return false;
            }
        } else if (target.spawnAtLocation(level, held.copy(), 0.5F) == null) {
            return false;
        }
        target.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        return true;
    }

    private static boolean repulse(final LivingEntity target, final Vec3 motion) {
        final double factor = target.hasEffect(MobEffects.SLOWNESS) ? 2.5 : 2.0;
        target.setDeltaMovement(motion.x * factor, 0.3, motion.z * factor);
        target.syncVelocity = true;
        return true;
    }

    private static boolean beckon(final LivingEntity caster, final LivingEntity target) {
        final Vec3 delta = caster.position().subtract(target.position());
        if (delta.lengthSqr() < 0.0001 || target.getType() == EntityTypes.ENDER_DRAGON
            || target instanceof ArcaneCreature creature
                && creature.creatureKind() == ArcaneCreature.CreatureKind.THORNED_PURSUER) {
            return false;
        }
        target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 20, 1));
        target.setDeltaMovement(delta.x * 0.14, delta.y * 0.2 + 0.3, delta.z * 0.14);
        target.syncVelocity = true;
        return true;
    }

    private static boolean deathKnell(final ServerLevel level, final ServerPlayer caster, final Entity projectile,
                                      final LivingEntity target) {
        if (!(target instanceof Mob || target instanceof Player)) {
            return false;
        }
        if (target instanceof Player || caster.isCreative()) {
            final boolean vampire = target instanceof Player player
                && SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE;
            final var type = vampire ? VampireSunlightRules.sunlight(level).typeHolder()
                : level.damageSources().magic().typeHolder();
            final DamageSource source = new DamageSource(type, caster);
            if (target.isInvulnerableTo(level, source)) {
                return false;
            }
            if (target.isSleeping()) {
                target.stopSleeping();
            }
            // This is the sign's immediate death branch. An oversized damage event here
            // would also reflect a lethal amount back onto the caster.
            target.setHealth(0.0F);
            target.die(source);
            return !target.isAlive();
        }
        // Witches, ents and golems are explicitly vulnerable even though domination excludes them.
        final boolean resistant = target.getMaxHealth() > 200 || target.getType() == EntityTypes.ENDER_DRAGON
            || target.getType() == EntityTypes.WITHER
            || target instanceof ArcaneCreature creature && switch (creature.creatureKind()) {
                case DEMON, IMP, HEDGE_CRONE, FORGEWARDEN, STONEBROKER, DEATH, THORNED_PURSUER,
                     EMBERHORN_ARCHFIEND, NAAMAH, ABYSSAL_REGENT, GLASS_DOPPELGANGER -> true;
                default -> false;
            };
        return target.hurtServer(level, level.damageSources().indirectMagic(projectile, caster), resistant ? 25 : 200);
    }
}
