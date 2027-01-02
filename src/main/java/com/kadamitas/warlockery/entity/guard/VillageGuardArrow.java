package com.kadamitas.warlockery.entity.guard;

import java.util.Collection;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Guard arrows retain their launch physics and Punch through chunk unloads. */
public final class VillageGuardArrow extends Arrow {
    private int punch;

    public VillageGuardArrow(EntityType<? extends Arrow> type, Level level) {
        super(type, level);
    }

    void fire(ServerLevel level, VillageGuardEntity shooter, LivingEntity target, float power) {
        double dx = target.getX() - shooter.getX();
        double dz = target.getZ() - shooter.getZ();
        float distance = (float) Math.sqrt(dx * dx + dz * dz);
        if (distance < 1.0E-7F) return;
        setOwner(shooter);
        setPos(shooter.getX() + dx / distance, shooter.getEyeY() - 0.1F, shooter.getZ() + dz / distance);
        double dy = target.getBoundingBox().minY + target.getBbHeight() / 3.0F - getY() + distance * 0.2F;

        // Apply enchantments exactly once, before impact damage is rounded to a whole point.
        var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        ItemStack bow = shooter.getMainHandItem();
        int bonus = EnchantmentHelper.getItemEnchantmentLevel(enchantments.getOrThrow(Enchantments.POWER), bow);
        punch = EnchantmentHelper.getItemEnchantmentLevel(enchantments.getOrThrow(Enchantments.PUNCH), bow);
        int difficulty = level.getDifficulty().getId();
        double damage = power * 2.0F + shooter.getRandom().nextGaussian() * 0.25 + difficulty * 0.11F;
        setBaseDamage(bonus > 0 ? damage + bonus * 0.5 + 0.5 : damage);
        if (shooter.getGuardType() == 1
            || EnchantmentHelper.getItemEnchantmentLevel(enchantments.getOrThrow(Enchantments.FLAME), bow) > 0) {
            igniteForSeconds(100.0F);
        }
        Projectile.spawnProjectileUsingShoot(this, level, new ItemStack(Items.ARROW), dx, dy, dz, 1.6F, 16 - difficulty * 4);
    }

    @Override
    public Vec3 getMovementToShoot(double x, double y, double z, float speed, float spread) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return new Vec3(x / length + deviation(spread), y / length + deviation(spread),
            z / length + deviation(spread)).scale(speed);
    }

    private double deviation(float spread) {
        return random.nextGaussian() * (random.nextBoolean() ? -1 : 1) * 0.0075F * spread;
    }

    @Override
    protected Collection<EntityHitResult> findHitEntities(Vec3 start, Vec3 end) {
        // The full collision margin applies even in the first few ticks of flight.
        var hit = ProjectileUtil.getEntityHitResult(level(), this, start, end,
            getBoundingBox().expandTowards(getDeltaMovement()).inflate(1.0),
            entity -> (tickCount >= 5 || entity != getOwner()) && canHitEntity(entity), 0.3F);
        return hit == null ? List.of() : List.of(hit);
    }

    @Override
    protected void doKnockback(LivingEntity target, DamageSource source) {
        if (punch == 0) return;
        Vec3 velocity = getDeltaMovement();
        float horizontal = (float) velocity.horizontalDistance();
        if (horizontal > 0.0F) {
            target.push(velocity.x * punch * 0.6F / horizontal, 0.1, velocity.z * punch * 0.6F / horizontal);
        }
    }

    @Override protected float getWaterInertia() { return 0.8F; }
    @Override protected double getDefaultGravity() { return 0.05F; }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Punch", punch);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        punch = input.getIntOr("Punch", 0);
    }
}
