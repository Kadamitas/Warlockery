package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Short-lived, attackable magic. The server advances the flight and sends its colored trail. */
public final class BranchBolt extends Projectile {
    private BranchGestures.Sign sign;
    private Vec3 thrust = Vec3.ZERO;
    private int age;

    public BranchBolt(final EntityType<? extends BranchBolt> type, final Level level) {
        super(type, level);
        noPhysics = true;
    }

    static boolean launch(final ServerPlayer player, final BranchGestures.Sign sign) {
        final ServerLevel level = (ServerLevel) player.level();
        final BranchBolt bolt = new BranchBolt(ModEntities.BRANCH_BOLT.get(), level);
        final Vec3 direction = player.getLookAngle().normalize();
        bolt.sign = sign;
        bolt.setOwner(player);
        bolt.setPos(player.getEyePosition().add(0, -0.1, 0).add(direction.scale(1.5)));
        bolt.thrust = direction.scale(0.3);
        if (!level.addFreshEntity(bolt)) return false;
        level.playSound(null, player.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.PLAYERS, 1, 1);
        return true;
    }

    /** Mirror guardians aim from the middle of the body and launch a slower first-rank sign. */
    public static void reflect(final MimicEntity caster, final LivingEntity target, final SymbolSpell spell, final float power) {
        if (!caster.isMirrorGuardian() || !(caster.level() instanceof ServerLevel level) || target.level() != level) return;
        switch (spell) {
            case BECKON, DISARM, REPULSE, HOBBLE, BEWILDER, SOULFIRE_LANCE -> {}
            default -> { return; }
        }
        final var bolt = new BranchBolt(ModEntities.BRANCH_BOLT.get(), level);
        final var random = caster.getRandom();
        final double spread = Math.sqrt(power) * 0.5;
        bolt.setOwner(caster);
        bolt.sign = new BranchGestures.Sign(spell, 1);
        bolt.setPos(caster.getX(), caster.getY(0.5), caster.getZ());
        bolt.thrust = new Vec3(
            target.getX() - caster.getX() + random.nextGaussian() * spread + random.nextGaussian() * 0.4,
            target.getY(0.5) - caster.getY(0.5) + random.nextGaussian() * 0.4,
            target.getZ() - caster.getZ() + random.nextGaussian() * spread + random.nextGaussian() * 0.4
        ).normalize().scale(0.1);
        level.addFreshEntity(bolt);
        caster.playSound(SoundEvents.GHAST_SHOOT, 1, 1);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder data) {}

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public float getPickRadius() {
        return 1.0F;
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource damage, final float amount) {
        if (sign == null || sign.spell() == SymbolSpell.REINFORCE
                || !(damage.getEntity() instanceof ServerPlayer player)
                || !player.getMainHandItem().is(ModItems.ALL.get("mysticbranch").get())) return false;
        setOwner(player);
        setDeltaMovement(player.getLookAngle());
        thrust = getDeltaMovement().scale(0.1);
        needsSync = true;
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (sign == null || !(getOwner() instanceof LivingEntity caster) || !caster.isAlive()
                || !(caster instanceof ServerPlayer || caster instanceof MimicEntity mirror && mirror.isMirrorGuardian())
                || caster.level() != level || !level.isLoaded(blockPosition())) {
            discard();
            return;
        }
        ++age;
        final Vec3 start = position();
        final Vec3 motion = getDeltaMovement();
        final Vec3 end = start.add(motion);
        if (!level.isLoaded(BlockPos.containing(end)) || !level.getWorldBorder().isWithinBounds(BlockPos.containing(end))) {
            discard();
            return;
        }
        final HitResult hit = firstHit(level, caster, start, end);
        final boolean curse = sign.spell().infernal() || sign.spell().soulIngredient().isPresent();
        final boolean impact = hit.getType() != HitResult.Type.MISS || sign.spell() == SymbolSpell.DREAD_SIGIL && age >= 8;
        final Vec3 last = hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
        final Vec3 middle = start.lerp(last, 0.5);
        level.sendParticles(trail(sign.spell()), middle.x, middle.y, middle.z, impact ? 14 : 5,
            Math.abs(last.x - start.x) * 0.25 + 0.03, Math.abs(last.y - start.y) * 0.25 + 0.03,
            Math.abs(last.z - start.z) * 0.25 + 0.03, 0.0);
        if (curse) {
            level.sendParticles(ParticleTypes.FLAME, start.x, start.y + 0.5, start.z, 1, 0.0, 0.0, 0.0, 0.0);
        }
        if (impact) {
            level.sendParticles(curse ? ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF5A1E7D)
                : ParticleTypes.ITEM_SLIME, start.x, start.y + 0.5, start.z, 16, 0.5, 0.5, 0.5, 0.05);
            final var sound = curse ? SoundEvents.ENDER_DRAGON_HURT : SoundEvents.SLIME_SQUISH_SMALL;
            if (caster instanceof MimicEntity) {
                final float pitch = 0.4F / (0.8F + (float) level.getRandom().nextDouble() * 0.4F);
                level.playSound(null, start.x, start.y, start.z, sound, SoundSource.HOSTILE, 0.5F, pitch);
            } else {
                level.playSound(null, blockPosition(), sound, SoundSource.PLAYERS, 0.45F, 1.0F);
            }
            // The original area spells center on the bolt before this tick's displacement.
            if (caster instanceof ServerPlayer player) {
                BranchCasting.impact(player, sign, this, hit);
            } else if (sign.spell() == SymbolSpell.SOULFIRE_LANCE) {
                BranchSouls.lance(level, caster, start);
            } else {
                final var target = hit instanceof net.minecraft.world.phys.EntityHitResult impactHit
                    && impactHit.getEntity() instanceof LivingEntity living ? living : null;
                BranchEnchantments.castLiving(sign.spell(), caster, this, start, target, 1, motion);
            }
            discard();
            return;
        }
        if (age >= 200) {
            discard();
            return;
        }
        final boolean water = isInWater();
        if (water) level.sendParticles(ParticleTypes.BUBBLE, middle.x, middle.y, middle.z, 4, 0.1, 0.1, 0.1, 0.02);
        setPos(end);
        if (sign.rank() == 1 && (sign.spell() == SymbolSpell.AWAKEN || sign.spell() == SymbolSpell.STUN
                || sign.spell() == SymbolSpell.ABYSSAL_BANISHMENT)) {
            thrust = thrust.scale(0.8);
            setDeltaMovement(motion.add(thrust).add(0, -0.05, 0));
        } else {
            setDeltaMovement(motion.add(thrust).scale(water ? 0.8F : 0.95F));
        }
    }

    private HitResult firstHit(final ServerLevel level, final LivingEntity caster, final Vec3 start, final Vec3 end) {
        // A sign can strike selectable blocks without a collision box, such as torches.
        final var block = level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, this));
        HitResult result = block;
        final Vec3 limit = block.getLocation();
        double closest = start.distanceToSqr(limit);
        final var area = getBoundingBox().expandTowards(getDeltaMovement()).inflate(1);
        for (Entity other : level.getEntities(this, area, e -> e.isPickable() && !e.isSpectator()
                && (e != caster || age >= 25))) {
            final var box = other.getBoundingBox().inflate(0.3F);
            // Legacy collision also accepted the exit face of a target overlapping the launch point.
            final var intercept = box.contains(start) ? box.clip(limit, start) : box.clip(start, limit);
            if (intercept.isPresent() && start.distanceToSqr(intercept.get()) <= closest) {
                closest = start.distanceToSqr(intercept.get());
                result = new net.minecraft.world.phys.EntityHitResult(other, intercept.get());
            }
        }
        return result;
    }

    private static DustParticleOptions trail(final SymbolSpell spell) {
        return switch (spell) {
            case GRASP_OF_AIR -> new DustParticleOptions(0x513726, 1.0F);
            case WELLSPRING -> new DustParticleOptions(0x11F3FF, 2.0F);
            case UNSEAL -> new DustParticleOptions(0x513726, 0.5F);
            case DEATH_KNELL -> new DustParticleOptions(0x00FF00, 2.0F);
            case REINFORCE -> new DustParticleOptions(0x303030, 3.0F);
            case SEAL -> new DustParticleOptions(0x513726, 1.0F);
            case BEWILDER -> new DustParticleOptions(0xFFE900, 1.5F);
            case AGONY -> new DustParticleOptions(0x6600FF, 2.0F);
            case DELVE -> new DustParticleOptions(0x3D291C, 2.5F);
            case AWAKEN -> new DustParticleOptions(0xFF077B, 1.5F);
            case DISARM -> new DustParticleOptions(0xFF8D02, 3.0F);
            case REPULSE -> new DustParticleOptions(0xFFF999, 3.0F);
            case HOBBLE -> new DustParticleOptions(0x5E79FF, 1.5F);
            case DOMINATE -> new DustParticleOptions(0xA30FFF, 1.5F);
            case KINDLE -> new DustParticleOptions(0xFF3037, 2.0F);
            case WARLOCKLIGHT -> new DustParticleOptions(0xFFFF3A, 0.5F);
            case STUN -> new DustParticleOptions(0x0004FF, 1.5F);
            case SOULFIRE_LANCE -> new DustParticleOptions(0xFFE760, 3.0F);
            case DREAD_SIGIL -> new DustParticleOptions(0x000000, 3.0F);
            case ABYSSAL_BANISHMENT -> new DustParticleOptions(0x222222, 4.0F);
            case BECKON -> new DustParticleOptions(0x513726, 1.0F);
            default -> throw new IllegalArgumentException("Not a projectile " + spell);
        };
    }
}
