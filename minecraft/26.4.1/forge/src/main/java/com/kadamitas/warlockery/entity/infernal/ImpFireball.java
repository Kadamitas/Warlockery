package com.kadamitas.warlockery.entity.infernal;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.magic.NymphFrost;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Retains the old class and protection tag for compatibility. Nymphs now throw vanilla snowballs. */
public final class ImpFireball extends Snowball {
    static final float SPEED = 1.6F;
    public static final TagKey<Block> PROTECTED_BLOCKS = TagKey.create(
        Registries.BLOCK,
        Identifier.fromNamespaceAndPath("warlockery", "ai/imp_fireball_protected")
    );

    public ImpFireball(final Level level, final LivingEntity owner, final Vec3 direction) {
        super(level, owner, new ItemStack(Items.SNOWBALL));
        shoot(direction.x, direction.y, direction.z, SPEED, 0.0F);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public void tick() {
        if (tickCount >= 60) {
            discard();
            return;
        }
        // Counter the extra drag underwater so a submerged Nymph can reach the same target.
        setNoGravity(isInWater());
        if (isInWater()) setDeltaMovement(getDeltaMovement().scale(0.99 / 0.8));
        if (level() instanceof ServerLevel level && tickCount % 2 == 0) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(), getZ(), 2, 0.06, 0.06, 0.06, 0.01);
        }
        super.tick();
    }

    @Override
    protected boolean canHitEntity(final Entity entity) {
        return super.canHitEntity(entity) && !isEffectiveAlly(entity);
    }

    @Override
    protected void onHitEntity(final EntityHitResult hit) {
        if (getOwner() instanceof LivingEntity caster && hit.getEntity() instanceof LivingEntity target
            && !isEffectiveAlly(target)) {
            NymphFrost.strike(this, caster, target);
        }
    }

    private boolean isEffectiveAlly(final Entity entity) {
        final Entity shooter = getOwner();
        if (!(entity instanceof LivingEntity)) return false;
        if (shooter == null || shooter == entity || shooter.isAlliedTo(entity) || entity.isAlliedTo(shooter)) {
            return true;
        }
        final Optional<UUID> shooterOwner = CreatureBehaviorState.owner(shooter);
        if (shooterOwner.isEmpty()) {
            return false;
        }
        final UUID ownerId = shooterOwner.orElseThrow();
        if (entity.getUUID().equals(ownerId) || CreatureBehaviorState.isOwnedBy(entity, ownerId)) return true;
        final Player owner = level().getPlayerByUUID(ownerId);
        if (entity instanceof Player player && (owner == null || !owner.canHarmPlayer(player))) return true;
        return owner != null && (owner.isAlliedTo(entity) || entity.isAlliedTo(owner));
    }
}
