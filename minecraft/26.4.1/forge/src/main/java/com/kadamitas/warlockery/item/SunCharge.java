package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.SunCollectorRules;
import com.kadamitas.warlockery.block.WarlockLightBlock;
import com.kadamitas.warlockery.entity.CreatureCombat;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A grenade survives impact. Its registered type, fuse and temporary light survive a chunk reload too. */
public final class SunCharge extends ThrownCharge {
    private @Nullable BlockPos light;
    private @Nullable UUID creditedOwner;

    public SunCharge(final EntityType<? extends SunCharge> type, final Level level) {
        super(type, level);
    }

    SunCharge(final Level level, final LivingEntity owner, final ItemStack stack) {
        super(ModEntities.SUN_CHARGE.get(), level, owner, stack);
    }

    SunCharge(final Level level, final double x, final double y, final double z, final ItemStack stack) {
        super(ModEntities.SUN_CHARGE.get(), level, x, y, z, stack);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.ALL.get("sungrenade").get();
    }

    private static boolean vulnerable(final LivingEntity target) {
        return target.typeHolder().is(WarlockeryTags.EntityTypes.SUNLIGHT_VULNERABLE)
            || target.typeHolder().is(EntityTypeTags.UNDEAD) || CreatureCombat.isVampireTarget(target);
    }

    @Override
    protected void tickFuse(final ServerLevel level, final int age) {
        if (age % 5 == 4) moveLight(level);
        if (!isNoGravity()) return;
        if (age % 4 == 0) level.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(),
            2, 0.1, 0.1, 0.1, 0.01);
        for (final var target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(1.0),
            Entity::isAlive)) {
            if (vulnerable(target)) target.igniteForSeconds(3.0F);
        }
    }

    @Override
    protected void onRelease(final ServerLevel level) {
        clearLight(level);
        level.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 20, 0.3, 0.3, 0.3, 0.12);
        for (final var target : level.getEntitiesOfClass(LivingEntity.class,
            getBoundingBox().inflate(3.0, 2.0, 3.0), Entity::isAlive)) {
            if (vulnerable(target)) {
                target.igniteForSeconds(5.0F);
                // Preserve early self-hit credit at night without counting the same grenade twice.
                if (target instanceof ServerPlayer player && !player.getUUID().equals(creditedOwner)) {
                    SupernaturalProgressionRuntime.recordSunGrenadeBurn(player, true);
                }
            }
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200 + 20 * random.nextInt(3), 0, true, true));
        }
    }

    @Override
    protected void onHit(final HitResult hit) {
        if (isNoGravity() || !(level() instanceof ServerLevel level)) return;
        final Vec3 center = hit.getLocation();
        setPos(center);
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
        moveLight(level);
        level.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z, 36, 2.5, 1.5, 2.5, 0.08);
        final int strength = getItem().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .copyTag().getIntOr("WarlockerySunlightStrength", 3);
        final float baseDamage = SunCollectorRules.baseDamage(strength);
        for (final var target : level.getEntitiesOfClass(LivingEntity.class,
            AABB.ofSize(center, 10.0, 6.0, 10.0), Entity::isAlive)) {
            final boolean vulnerable = vulnerable(target);
            target.hurtServer(level, target.damageSources().onFire(), SunlightRules.grenadeDamage(vulnerable, baseDamage));
            if (vulnerable) target.igniteForSeconds(8.0F);
            if (target == getOwner() && target instanceof ServerPlayer player
                && SupernaturalProgressionRuntime.recordSunGrenadeBurn(player, false)) {
                creditedOwner = player.getUUID();
            }
        }
    }

    private static boolean temporaryLight(final ServerLevel level, final BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        final var state = level.getBlockState(pos);
        return state.getBlock() instanceof WarlockLightBlock && state.getValue(WarlockLightBlock.TEMPORARY);
    }

    private void clearLight(final ServerLevel level) {
        if (light != null && temporaryLight(level, light)) level.removeBlock(light, false);
        light = null;
    }

    private void moveLight(final ServerLevel level) {
        if (light != null && (light.equals(blockPosition()) || light.equals(blockPosition().above()))
            && temporaryLight(level, light)) return;
        clearLight(level);
        for (final BlockPos pos : List.of(blockPosition(), blockPosition().above())) {
            if (!level.isLoaded(pos) || !level.isEmptyBlock(pos)
                || !MagicBlockProtection.mayReplace(level, pos, getOwner())) continue;
            final var block = ModBlocks.ALL.get("glowglobe").get();
            if (level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(WarlockLightBlock.TEMPORARY, true))) {
                light = pos;
                level.scheduleTick(pos, block, ticksRemaining() + 1);
                break;
            }
        }
    }

    @Override
    public void remove(final RemovalReason reason) {
        if (reason.shouldDestroy() && level() instanceof ServerLevel level) clearLight(level);
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (light != null) output.putLong("TemporaryLight", light.asLong());
        if (creditedOwner != null) output.store("CreditedOwner", UUIDUtil.CODEC, creditedOwner);
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        light = input.getLong("TemporaryLight").map(BlockPos::of)
            .filter(pos -> pos.distSqr(blockPosition()) <= 64.0).orElse(null);
        creditedOwner = input.read("CreditedOwner", UUIDUtil.CODEC).orElse(null);
    }
}
