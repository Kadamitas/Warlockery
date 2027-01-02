package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Both quartz sphere charges use the same arc, fuse and recoverable shell. */
public abstract class ThrownCharge extends AbstractThrownPotion {
    protected static final int FUSE = 200;
    private int age;

    protected ThrownCharge(final EntityType<? extends ThrownCharge> type, final Level level) {
        super(type, level);
    }

    protected ThrownCharge(final EntityType<? extends ThrownCharge> type, final Level level,
                           final LivingEntity owner, final ItemStack stack) {
        super(type, level, owner, stack);
    }

    protected ThrownCharge(final EntityType<? extends ThrownCharge> type, final Level level,
                           final double x, final double y, final double z, final ItemStack stack) {
        super(type, level, x, y, z, stack);
    }

    @Override
    protected final void onHitAsPotion(final ServerLevel level, final ItemStack item, final HitResult hit) {
        // Each charge handles its own onHit without breaking like a splash potion.
    }

    @Override
    public final void shootFromRotation(final Entity thrower, final float pitch, final float yaw,
                                        final float offset, final float speed, final float spread) {
        final double angle = Math.toRadians(yaw);
        final double horizontal = Math.cos(Math.toRadians(pitch));
        setPos(thrower.getX() - Math.cos(angle) * 0.16, thrower.getEyeY() - 0.1,
            thrower.getZ() - Math.sin(angle) * 0.16);
        shoot(-Math.sin(angle) * horizontal, -Math.sin(Math.toRadians(pitch - 20.0F)),
            Math.cos(angle) * horizontal, 0.75F, 1.0F);
    }

    @Override
    public final Vec3 getMovementToShoot(final double x, final double y, final double z,
                                         final float speed, final float spread) {
        final double deviation = 0.0075F * spread;
        return new Vec3(x, y, z).normalize().add(random.nextGaussian() * deviation,
            random.nextGaussian() * deviation, random.nextGaussian() * deviation).scale(speed);
    }

    @Override
    public final void tick() {
        // NoGravity is saved and synchronized by Entity. It marks a sun charge lodged at impact.
        if (!isNoGravity()) super.tick();
        if (isRemoved() || !(level() instanceof ServerLevel level)) return;
        if (++age >= FUSE) release(level);
        else tickFuse(level, age);
    }

    protected void tickFuse(final ServerLevel level, final int age) {}

    protected final int ticksRemaining() {
        return FUSE - age;
    }

    protected final void release(final ServerLevel level) {
        if (isRemoved()) return;
        spawnAtLocation(level, new ItemStack(ModItems.ALL.get("ingredient_quartz_sphere").get()), 0.5F);
        onRelease(level);
        discard();
    }

    protected abstract void onRelease(ServerLevel level);

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("FuseAge", age);
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        age = Math.clamp(input.getIntOr("FuseAge", 0), 0, FUSE - 1);
        if (isNoGravity()) setDeltaMovement(Vec3.ZERO);
    }
}
