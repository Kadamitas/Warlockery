package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.WarlockLightBlock;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import com.kadamitas.warlockery.block.SunCollectorRules;
import java.util.Optional;
import net.minecraft.core.Position;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;

public final class SunGrenadeItem extends SplashPotionItem {
    public SunGrenadeItem(final Properties properties) {
        super(properties.stacksTo(16).component(
            DataComponents.POTION_CONTENTS,
            new PotionContents(Optional.empty(), Optional.of(0xFFEFA3), java.util.List.of(), Optional.empty())
        ));
    }

    @Override
    public Component getName(final ItemStack stack) {
        return Component.translatable("item.warlockery.sungrenade");
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final ServerLevel level,
        final LivingEntity owner,
        final ItemStack stack
    ) {
        return new SunCharge(level, owner, stack);
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final Level level,
        final Position position,
        final ItemStack stack
    ) {
        return new SunCharge(level, position.x(), position.y(), position.z(), stack);
    }

    private static final class SunCharge extends ThrownSplashPotion {
        private boolean lodged;
        private @Nullable BlockPos light;

        private SunCharge(final Level level, final LivingEntity owner, final ItemStack stack) {
            super(level, owner, stack);
        }

        private SunCharge(final Level level, final double x, final double y, final double z, final ItemStack stack) {
            super(level, x, y, z, stack);
        }

        @Override
        public void shootFromRotation(final Entity thrower, final float pitch, final float yaw,
            final float offset, final float speed, final float spread) {
            final double angle = Math.toRadians(yaw);
            final double horizontal = Math.cos(Math.toRadians(pitch));
            setPos(thrower.getX() - Math.cos(angle) * 0.16, thrower.getEyeY() - 0.1,
                thrower.getZ() - Math.sin(angle) * 0.16);
            shoot(-Math.sin(angle) * horizontal, -Math.sin(Math.toRadians(pitch - 20.0F)),
                Math.cos(angle) * horizontal, 0.75F, 1.0F);
        }

        private static boolean vulnerable(final LivingEntity target) {
            return target.typeHolder().is(WarlockeryTags.EntityTypes.SUNLIGHT_VULNERABLE)
                || target.typeHolder().is(EntityTypeTags.UNDEAD)
                || com.kadamitas.warlockery.entity.CreatureCombat.isVampireTarget(target);
        }

        @Override
        public void tick() {
            if (!lodged) super.tick();
            if (isRemoved() || !(level() instanceof ServerLevel level)) return;
            if (tickCount >= 200) {
                clearLight(level);
                spawnAtLocation(level, new ItemStack(ModItems.ALL.get("ingredient_quartz_sphere").get()), 0.5F);
                for (final var target : level.getEntitiesOfClass(LivingEntity.class,
                    getBoundingBox().inflate(3.0, 2.0, 3.0), Entity::isAlive)) {
                    if (vulnerable(target)) target.igniteForSeconds(5.0F);
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200 + 20 * random.nextInt(3), 0, true, true));
                }
                discard();
                return;
            }
            if (tickCount % 5 == 4) moveLight(level);
            if (!lodged) return;
            if (tickCount % 4 == 0) level.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(),
                2, 0.1, 0.1, 0.1, 0.01);
            for (final var target : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(1.0),
                Entity::isAlive)) {
                if (vulnerable(target)) target.igniteForSeconds(3.0F);
            }
        }

        private void clearLight(final ServerLevel level) {
            if (light != null && level.isLoaded(light)) {
                final var state = level.getBlockState(light);
                if (state.getBlock() instanceof WarlockLightBlock && state.getValue(WarlockLightBlock.TEMPORARY)) {
                    level.removeBlock(light, false);
                }
            }
            light = null;
        }

        private void moveLight(final ServerLevel level) {
            if (light != null && (light.equals(blockPosition()) || light.equals(blockPosition().above()))) return;
            clearLight(level);
            for (final BlockPos pos : java.util.List.of(blockPosition(), blockPosition().above())) {
                if (!level.isLoaded(pos) || !level.isEmptyBlock(pos) || !MagicBlockProtection.mayReplace(level, pos, getOwner())) continue;
                final var block = ModBlocks.ALL.get("glowglobe").get();
                if (level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(WarlockLightBlock.TEMPORARY, true))) {
                    light = pos;
                    level.scheduleTick(pos, block, 201 - tickCount);
                    break;
                }
            }
        }

        @Override
        protected void onHit(final HitResult hit) {
            final Level current = level();
            if (!lodged && current instanceof ServerLevel serverLevel) {
                final var center = hit.getLocation();
                lodged = true;
                setPos(center);
                setNoGravity(true);
                setDeltaMovement(Vec3.ZERO);
                moveLight(serverLevel);
                serverLevel.sendParticles(ParticleTypes.END_ROD, center.x, center.y, center.z, 36, 2.5, 1.5, 2.5, 0.08);
                serverLevel.getEntitiesOfClass(
                    LivingEntity.class,
                    AABB.ofSize(center, 10.0, 6.0, 10.0),
                    Entity::isAlive
                ).forEach(target -> {
                    final boolean vulnerable = vulnerable(target);
                    final int strength = getItem().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                        .copyTag().getIntOr("WarlockerySunlightStrength", 3);
                    final float damage = SunlightRules.grenadeDamage(
                        vulnerable,
                        SunCollectorRules.baseDamage(strength)
                    );
                    target.hurtServer(serverLevel, target.damageSources().onFire(), damage);
                    if (vulnerable) {
                        target.igniteForSeconds(8.0F);
                    }
                    if (target == getOwner() && target instanceof ServerPlayer player) {
                        com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime
                            .recordSunGrenadeBurn(player);
                    }
                });
            }
        }
    }
}
