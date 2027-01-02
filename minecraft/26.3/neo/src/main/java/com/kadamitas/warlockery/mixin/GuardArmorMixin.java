package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarMob;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronEntity;
import com.kadamitas.warlockery.entity.guard.VillageGuardArrow;
import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterEntity;
import com.kadamitas.warlockery.item.EquipmentSetEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class GuardArmorMixin {
    // Reject friendly fire before a flaming arrow can count as a successful hit.
    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void warlockery$protectVillagers(ServerLevel level, DamageSource source, float damage,
                                             CallbackInfoReturnable<Boolean> result) {
        Object victim = this;
        if ((victim instanceof Villager || victim instanceof WerewolfHunterEntity)
            && (source.getEntity() instanceof VillageGuardEntity || source.getEntity() instanceof WerewolfHunterEntity)) {
            result.setReturnValue(false);
        }
    }

    // Filter the original slot array so other armor still uses vanilla wear and Unbreaking.
    @ModifyVariable(method = "doHurtEquipment", at = @At("HEAD"), argsOnly = true)
    private EquipmentSlot[] warlockery$wearableSlots(EquipmentSlot[] slots, DamageSource source,
                                                     float damage, EquipmentSlot[] original) {
        return (Object) this instanceof Player player
            ? EquipmentSetEffects.damageableSlots(player, source, slots) : slots;
    }

    // Keep the engine's armor wear, invulnerability and enchantment hooks. Only replace the
    // toughness calculation for guard combat with the original four percent per armor point.
    @Inject(method = "getDamageAfterArmorAbsorb", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;hurtArmor(Lnet/minecraft/world/damagesource/DamageSource;F)V",
        shift = At.Shift.AFTER), cancellable = true)
    private void warlockery$guardArmor(DamageSource source, float damage, CallbackInfoReturnable<Float> result) {
        LivingEntity target = (LivingEntity) (Object) this;
        if (target instanceof Player player) {
            final float protectedDamage = EquipmentSetEffects.hunterArmorDamage(player, source, damage);
            if (protectedDamage < damage) {
                result.setReturnValue(protectedDamage);
                return;
            }
        }
        if (target instanceof AnimalFamiliarMob familiar && EntityPresence.isBoundFamiliar(familiar)
            || target instanceof GoblinPatronEntity patron && patron.isStatueSummon()
            || source.getDirectEntity() instanceof GoblinPatronEntity attacker && attacker.isStatueSummon()
            || target instanceof VillageGuardEntity || source.getDirectEntity() instanceof VillageGuardArrow
            || source.getDirectEntity() instanceof VillageGuardEntity) {
            result.setReturnValue(damage * (25 - Math.min(20, target.getArmorValue())) / 25.0F);
        }
    }
}
