package com.kadamitas.warlockery.entity.guardian;

import com.kadamitas.warlockery.entity.boss.BossAction;
import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** A single physical cast along the marked lane. Only the hunter's current quarry can be struck. */
public final class HuntSpear extends Arrow {
    private static final float SPEED = 1.5F;
    private static final double BASE_DAMAGE = 7.0D;
    private static final int MAX_TICKS = 10;

    public HuntSpear(final EntityType<? extends HuntSpear> type, final Level level) {
        super(type, level);
        pickup = Pickup.DISALLOWED;
    }

    static void throwAt(final ServerLevel level, final ThornedPursuerEntity hunter,
                        final LivingEntity target, final BossAction action) {
        final HuntSpear spear = new HuntSpear(ModEntities.HUNT_SPEAR.get(), level);
        spear.setOwner(hunter);
        spear.setPos(hunter.getX(), hunter.getY(0.66D), hunter.getZ());
        // Compensate for gravity at the original mark, never for a dodge during the windup.
        final double range = Math.max(0.45D, action.aim().subtract(action.origin()).horizontalDistance());
        final double ticks = range / SPEED;
        final double lift = spear.getDefaultGravity() * ticks * Math.max(0, ticks - 1) * 0.5D;
        final double dy = action.aim().y + target.getBbHeight() * 0.5D - spear.getY() + lift;
        spear.shoot(action.direction().x * range, dy, action.direction().z * range, SPEED, 0);
        level.addFreshEntity(spear);
    }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel level && !validFlight(level)) {
            discard();
            return;
        }
        super.tick();
    }

    private boolean validFlight(final ServerLevel level) {
        if (tickCount > MAX_TICKS || isInGround() || !(getOwner() instanceof ThornedPursuerEntity hunter)
            || !hunter.isAlive() || hunter.level() != level) return false;
        final BossAction action = hunter.bossAction();
        if (action.move() != BossMove.HUNT_THROW || action.targetId() == null
            || !(level.getEntity(action.targetId()) instanceof Player player)
            || !player.isAlive() || player.isCreative() || player.isSpectator()
            || player.isSleeping() || !hunter.canAttack(player)) return false;
        final double reach = ThornedPursuerRules.THROW_REACH;
        return position().subtract(action.origin()).horizontalDistanceSqr() <= reach * reach;
    }

    @Override
    protected boolean canHitEntity(final Entity victim) {
        if (!(victim instanceof Player) || !(getOwner() instanceof ThornedPursuerEntity hunter)) return false;
        final BossAction action = hunter.bossAction();
        return victim.getUUID().equals(action.targetId()) && super.canHitEntity(victim)
            && action.inLane(victim.position(), ThornedPursuerRules.THROW_REACH, ThornedPursuerRules.HALF_LANE);
    }

    @Override
    protected void onHitEntity(final EntityHitResult hit) {
        if (level() instanceof ServerLevel level && validFlight(level) && canHitEntity(hit.getEntity())) {
            // Keep arrow damage attribution and shield behavior without embedding a vanilla arrow
            // in the player or bouncing a blocked spear into another hit.
            final float damage = (float) Math.ceil(BASE_DAMAGE * Math.min(SPEED, getDeltaMovement().length()));
            if (hit.getEntity().hurtServer(level, damageSources().arrow(this, getOwner()), damage)) {
                playSound(SoundEvents.TRIDENT_HIT, 1, 0.85F);
            }
        }
        discard();
    }

    @Override
    protected void onHitBlock(final BlockHitResult hit) {
        // Do not forward a projectile hit to a target block or any other block hook.
        if (level() instanceof ServerLevel) playSound(SoundEvents.TRIDENT_HIT_GROUND, 0.85F, 0.85F);
        discard();
    }

    // Retain vanilla swept collision while bypassing entity-inside effects such as wooden buttons.
    @Override public void applyEffectsFromBlocks(final Vec3 start, final Vec3 end) {}
    @Override protected void applyEffectsFromBlocks() {}
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean mayInteract(final ServerLevel level, final BlockPos pos) { return false; }
    @Override public boolean mayBreak(final ServerLevel level, final BlockPos pos) { return false; }
}
