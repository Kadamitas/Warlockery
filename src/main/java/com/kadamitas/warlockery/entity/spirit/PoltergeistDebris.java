package com.kadamitas.warlockery.entity.spirit;

import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One orbiting prop in flight. It is never an item, cannot be collected and is not saved. */
public final class PoltergeistDebris extends Projectile {
    public static final double LAUNCH_HEIGHT = 1.85D;
    private static final EntityDataAccessor<Byte> DATA_PROP =
        SynchedEntityData.defineId(PoltergeistDebris.class, EntityDataSerializers.BYTE);

    public PoltergeistDebris(final EntityType<? extends PoltergeistDebris> type, final Level level) {
        super(type, level);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder data) {
        data.define(DATA_PROP, (byte) 0);
    }

    public int propIndex() {
        return entityData.get(DATA_PROP);
    }

    static boolean launch(final ServerLevel level, final PoltergeistEntity owner, final LivingEntity target) {
        final Vec3 origin = owner.position().add(0.0, LAUNCH_HEIGHT, 0.0);
        if (level.clip(new ClipContext(owner.getEyePosition(), origin, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, owner)).getType() != HitResult.Type.MISS) {
            return false;
        }
        final PoltergeistDebris debris = new PoltergeistDebris(ModEntities.POLTERGEIST_DEBRIS.get(), level);
        debris.setOwner(owner);
        debris.entityData.set(DATA_PROP, (byte) owner.propIndex());
        debris.setPos(origin);
        final Vec3 direction = target.getBoundingBox().getCenter().subtract(origin).normalize();
        debris.setDeltaMovement(direction.scale(PoltergeistRules.THROW_HORIZONTAL_SPEED));
        if (!level.addFreshEntity(debris)) {
            return false;
        }
        final PoltergeistRuntime.TransientState scratch = owner.poltergeistTransient();
        scratch.debris = debris;
        scratch.nextProp = (owner.propIndex() + 1) % PoltergeistRules.ORBIT_PROP_COUNT;
        owner.setPropHidden(true);
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        final Vec3 next = position().add(getDeltaMovement());
        if (!(level() instanceof ServerLevel level)) {
            setPos(next);
            return;
        }
        if (!(getOwner() instanceof PoltergeistEntity owner) || !owner.isAlive()
            || owner.level() != level || owner.poltergeistTransient().debris != this
            || owner.poltergeistState().phase() != PoltergeistRules.Phase.THROW
            || tickCount > PoltergeistRules.THROW_TICKS
            || !level.isLoaded(BlockPos.containing(next))
            || !level.getWorldBorder().isWithinBounds(BlockPos.containing(next))) {
            discard();
            return;
        }
        final ServerPlayer target = level.getServer().getPlayerList().getPlayer(owner.poltergeistTransient().targetId);
        if (target == null || !target.isAlive() || target.level() != level) {
            discard();
            return;
        }
        // Clip the segment to the nearest solid before intersecting the marked player's bounds.
        // Neither the owner nor a bystander can be an accidental target.
        final HitResult block = level.clip(new ClipContext(position(), next, ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, this));
        final var bounds = target.getBoundingBox();
        if (bounds.contains(position()) || bounds.clip(position(), block.getLocation()).isPresent()) {
            PoltergeistRuntime.hitTarget(owner, level, this, target);
            discard();
        } else if (block.getType() != HitResult.Type.MISS || tickCount >= PoltergeistRules.THROW_TICKS) {
            discard();
        } else {
            setPos(next);
        }
    }
}
