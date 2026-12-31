package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class WolfsbaneItem extends Item {
    public WolfsbaneItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final var from = player.getEyePosition();
        final var ray = player.getLookAngle().scale(2.0);
        final var hit = ProjectileUtil.getEntityHitResult(player, from, from.add(ray),
            player.getBoundingBox().expandTowards(ray).inflate(1),
            entity -> entity instanceof LivingEntity && entity.isPickable() && !entity.isSpectator(), 4.0);
        if (hit == null || !(hit.getEntity() instanceof LivingEntity target)) return InteractionResult.PASS;
        return interactLivingEntity(player.getItemInHand(hand), player, target, hand);
    }

    @Override
    public InteractionResult interactLivingEntity(final ItemStack stack, final Player player,
                                                   final LivingEntity target, final InteractionHand hand) {
        if (!target.isAlive() || target.getBoundingBox().distanceToSqr(player.getEyePosition()) > 4.0
            || !player.hasLineOfSight(target)) return InteractionResult.PASS;
        if (player.level() instanceof ServerLevel level) {
            final boolean detected = target.typeHolder().is(WarlockeryTags.EntityTypes.WEREWOLVES)
                || target instanceof MimicEntity mimic && mimic.reflectsWolfman()
                || target instanceof Player targetPlayer && SupernaturalState.getForm(targetPlayer) == SupernaturalForm.WEREWOLF;
            player.sendOverlayMessage(Component.translatable(detected
                ? "message.warlockery.wolfsbane.detected"
                : "message.warlockery.wolfsbane.clear"));
            if (detected) {
                level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY(0.5), target.getZ(),
                    16, 0.25, 0.6, 0.25, 0.02);
                target.playSound(ModSounds.voice(CreatureKind.WEREWOLF).ambient().get(), 1.0F, 1.0F);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 1));
                target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200));
            } else {
                player.playSound(SoundEvents.NOTE_BLOCK_SNARE.value(), 1.0F, 1.0F);
            }
            stack.consume(1, player);
        }
        return InteractionResult.SUCCESS;
    }
}
