package com.kadamitas.warlockery.item;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class QuicklimeItem extends Item {
    public QuicklimeItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        level.playSound(player, player.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS,
            0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        if (level instanceof ServerLevel server) {
            Projectile.spawnProjectileFromRotation(Powder::new, server, stack, player, -20.0F, 0.5F, 1.0F);
        }
        player.awardStat(Stats.ITEM_USED.get(this));
        stack.consume(1, player);
        return InteractionResult.SUCCESS;
    }

    static float damage(final boolean slime, final boolean fullHealth) {
        return slime ? 4.0F : fullHealth ? 0.5F : 0.1F;
    }

    // Use potion flight and item rendering, but no splash, glass or area effects.
    static final class Powder extends ThrownSplashPotion {
        Powder(final ServerLevel level, final LivingEntity owner, final ItemStack item) {
            super(level, owner, item);
        }

        @Override
        protected void onHit(final HitResult hit) {
            if (!(level() instanceof ServerLevel level) || isRemoved()) return;
            if (hit instanceof EntityHitResult entity && entity.getEntity() instanceof LivingEntity target) {
                if (!target.hasEffect(MobEffects.BLINDNESS)) {
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60), getOwner());
                }
                target.hurtServer(level, damageSources().thrown(this, getOwner()),
                    damage(target instanceof Slime, target.getHealth() == target.getMaxHealth()));
            } else if (hit instanceof BlockHitResult block) {
                final var pos = block.getBlockPos().above(block.getDirection() == Direction.DOWN ? -1 : 1);
                level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5,
                    pos.getZ() + 0.5, getItem().copyWithCount(1)));
            }
            discard();
        }
    }
}
