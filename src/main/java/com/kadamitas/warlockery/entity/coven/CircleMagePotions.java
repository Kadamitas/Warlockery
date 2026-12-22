package com.kadamitas.warlockery.entity.coven;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.jspecify.annotations.Nullable;

/** A mage drinks from her own bottle or throws a real splash potion, never both at once. */
final class CircleMagePotions {
    private static final AttributeModifier DRINKING = new AttributeModifier(
        Identifier.fromNamespaceAndPath("warlockery", "mage_drinking"), -0.25,
        AttributeModifier.Operation.ADD_VALUE
    );
    private int drinkingTicks;

    boolean drinking() {
        return drinkingTicks > 0;
    }

    void tick(final CircleMageEntity mage) {
        if (drinking()) {
            if (--drinkingTicks == 0) {
                final var speed = mage.getAttribute(Attributes.MOVEMENT_SPEED);
                if (speed != null) speed.removeModifier(DRINKING.id());
                final ItemStack bottle = mage.getMainHandItem();
                if (bottle.is(Items.POTION)) {
                    mage.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                    final var contents = bottle.get(DataComponents.POTION_CONTENTS);
                    if (contents != null) contents.applyToLivingEntity(mage, 1.0F);
                }
            }
            return;
        }
        if (!mage.getMainHandItem().isEmpty()) return;
        final var potion = drinkFor(mage);
        if (potion == null) return;
        final var drink = PotionContents.createItemStack(Items.POTION, potion);
        mage.setItemSlot(EquipmentSlot.MAINHAND, drink);
        mage.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
        drinkingTicks = drink.getUseDuration(mage);
        final var speed = mage.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addTransientModifier(DRINKING);
        mage.playSound(SoundEvents.WITCH_DRINK, 1.0F, 1.0F);
    }

    private static @Nullable Holder<Potion> drinkFor(final CircleMageEntity mage) {
        final var random = mage.getRandom();
        if (mage.isOnFire() && !mage.hasEffect(MobEffects.FIRE_RESISTANCE) && random.nextFloat() < 0.15F) {
            return Potions.FIRE_RESISTANCE;
        }
        if (mage.getHealth() < mage.getMaxHealth() && random.nextFloat() < 0.05F) return Potions.HEALING;
        // The original rolls twice for a distant target.
        final LivingEntity target = mage.getTarget();
        if (target != null && mage.distanceToSqr(target) > 121 && !mage.hasEffect(MobEffects.SPEED)
            && (random.nextFloat() < 0.25F || random.nextFloat() < 0.25F)) return Potions.SWIFTNESS;
        return null;
    }

    boolean throwAt(final CircleMageEntity mage, final ServerLevel level, final LivingEntity target) {
        if (drinking()) return false;
        final var motion = target.getDeltaMovement();
        final double dx = target.getX() + motion.x - mage.getX();
        final double dy = target.getEyeY() - 1.1 - mage.getY();
        final double dz = target.getZ() + motion.z - mage.getZ();
        final double distance = Math.sqrt(dx * dx + dz * dz);
        final Holder<Potion> potion;
        if (distance >= 8 && !target.hasEffect(MobEffects.SLOWNESS)) {
            potion = Potions.SLOWNESS;
        } else if (target.getHealth() >= 8 && !target.hasEffect(MobEffects.POISON)) {
            potion = Potions.POISON;
        } else if (distance <= 3 && !target.hasEffect(MobEffects.WEAKNESS) && mage.getRandom().nextFloat() < 0.25F) {
            potion = Potions.WEAKNESS;
        } else {
            potion = Potions.HARMING;
        }
        final var thrown = new ThrownSplashPotion(level, mage, PotionContents.createItemStack(Items.SPLASH_POTION, potion));
        thrown.shoot(dx, dy + distance * 0.2, dz, 0.75F, 8.0F);
        if (!level.addFreshEntity(thrown)) return false;
        mage.playSound(SoundEvents.WITCH_THROW, 1.0F, 0.8F + mage.getRandom().nextFloat() * 0.4F);
        return true;
    }
}
