package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.brew.BrewTargeting;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.world.WerewolfVillagerInfectionRuntime;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class WerewolfCombat {
    private static final List<EquipmentSlot> ARMOR = List.of(
        EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
    );

    private WerewolfCombat() {
    }

    static void howl(final ServerPlayer player, final int level) {
        final int rolls = Math.clamp(level - 6, 1, 4);
        for (final LivingEntity target : player.level().getEntitiesOfClass(
            LivingEntity.class, player.getBoundingBox().inflate(16.0), other -> other != player && other.isAlive()
        )) {
            if (target.isAlliedTo(player) || target.isSpectator()
                || target instanceof Player other && (other.isCreative() || !player.canHarmPlayer(other))
                || BrewTargeting.matches(target, BrewTargeting.Target.WEREWOLF)
                || BrewTargeting.matches(target, BrewTargeting.Target.VAMPIRE)
                || target instanceof Villager && WerewolfVillagerInfectionRuntime.isInfected(target)) {
                continue;
            }
            final int duration = 20 * (4 + player.getRandom().nextInt(rolls));
            BrewMarkerState.apply(target, BrewMarkerKind.PARALYSIS, duration, 3);
        }
    }

    /** Health after armor and absorption. Resolve the infection before the claw can break a silver piece. */
    public static void onHit(final LivingEntity victim, final DamageSource source, final float remainingHealth) {
        if (!source.is(DamageTypes.PLAYER_ATTACK) || !(source.getDirectEntity() instanceof ServerPlayer attacker)
            || source.getEntity() != attacker || victim == attacker
            || SupernaturalState.getForm(attacker) != SupernaturalForm.WEREWOLF) return;
        final int level = SupernaturalProgression.level(attacker, SupernaturalProgression.Path.WEREWOLF);
        if (level < 9) return;
        final WerewolfShape shape = SupernaturalProgression.werewolfShape(attacker);
        if (level >= 10 && SupernaturalAbilityRules.canSpreadWerewolfCurse(
            level, shape, true, remainingHealth > 0 && remainingHealth < victim.getMaxHealth() * 0.25F,
            victim instanceof Player || victim instanceof Villager, silveredSuit(victim), true
        ) && attacker.getRandom().nextInt(4) == 0) {
            SupernaturalProgressionRuntime.spreadWerewolfCurse(attacker, victim);
        }
        if (SupernaturalAbilityRules.armorRendingActive(level, shape)) {
            // Draw from all four slots, even empty ones. Vanilla applies Unbreaking and handles breakage.
            final EquipmentSlot slot = ARMOR.get(attacker.getRandom().nextInt(ARMOR.size()));
            final ItemStack piece = victim.getItemBySlot(slot);
            if (piece.isDamageableItem()) {
                piece.hurtAndBreak((int) Math.ceil(piece.getMaxDamage() * 0.25), victim, slot);
            }
        }
    }

    static boolean silveredSuit(final LivingEntity target) {
        for (final EquipmentSlot slot : ARMOR) {
            final ItemStack armor = target.getItemBySlot(slot);
            // Dawn is the further-treated silver suit. A mixed silver and Dawn set still protects.
            if (!armor.is(WarlockeryTags.Items.SILVERED_HUNTER_ARMOR)
                && !armor.is(WarlockeryTags.Items.DAWN_HUNTER_ARMOR)) return false;
        }
        return true;
    }
}
