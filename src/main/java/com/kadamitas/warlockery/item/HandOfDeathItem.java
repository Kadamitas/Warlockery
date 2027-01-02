package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.undead.DeathRuntime;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

public final class HandOfDeathItem extends Item {
    private static final String SCYTHE = "WarlockeryDeathScythe";

    public HandOfDeathItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (!DeathRuntime.isComplete(player)) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.warlockery.death_hand.incomplete"));
            }
            return InteractionResult.FAIL;
        }
        final ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            final boolean next = !isScythe(stack);
            CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.putBoolean(SCYTHE, next));
            player.sendOverlayMessage(Component.translatable(
                next ? "message.warlockery.death_hand.scythe" : "message.warlockery.death_hand.hand"
            ));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(final ItemStack stack, final ServerLevel level, final Entity holder,
                              final @Nullable EquipmentSlot slot) {
        if (!(holder instanceof Player player) || level.getGameTime() % 20 != 0 || !isScythe(stack)) return;
        if (!EquipmentSetEffects.wearsDeathSet(player)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.remove(SCYTHE));
            return;
        }
        final var food = player.getFoodData();
        food.setFoodLevel(Math.max(0, food.getFoodLevel() - 2));
    }

    public static boolean attack(final Player player, final Entity target) {
        if (player.isSpectator() || !(player.getMainHandItem().getItem() instanceof HandOfDeathItem)
            || !(target instanceof LivingEntity victim)) return false;
        if (!(player.level() instanceof ServerLevel level)) return true;
        if (!isScythe(player.getMainHandItem())) {
            touch(level, player, victim, 2.0F);
            return true;
        }
        // All victims use the hunger tier at the start of the sweep.
        final var food = player.getFoodData();
        final int hunger = food.getFoodLevel();
        final float fraction = hunger == 0 ? 0.5F : hunger <= 4 ? 0.25F : hunger <= 10 ? 0.2F : 0.15F;
        final float minimum = hunger <= 4 ? 4.0F : 3.0F;
        final int nourish = hunger == 0 ? 10 : hunger <= 4 ? 3 : hunger <= 10 ? 2 : 1;
        final int heal = hunger == 0 ? 3 : hunger <= 4 ? 2 : hunger <= 10 ? 1 : 0;
        final AABB box = new AABB(victim.getX() - 1.5, victim.getBoundingBox().minY, victim.getZ() - 1.5,
            victim.getX() + 1.5, victim.getBoundingBox().maxY, victim.getZ() + 1.5);
        for (final LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class, box, entity -> entity != player)) {
            final float damage = Math.max(minimum, Math.min(20.0F, nearby.getMaxHealth()) * fraction);
            if (touch(level, player, nearby, damage)) {
                food.setFoodLevel(Math.min(20, food.getFoodLevel() + nourish));
                if (heal > 0) player.heal(heal);
            }
        }
        return true;
    }

    private static boolean touch(final ServerLevel level, final Player attacker, final LivingEntity victim, final float damage) {
        return touch(level, attacker, victim, damage, attacker.damageSources().playerAttack(attacker));
    }

    public static boolean spectreStrike(final ServerLevel level,
        final com.kadamitas.warlockery.entity.spirit.SpectreEntity spectre, final LivingEntity victim) {
        return touch(level, spectre, victim, Math.max(1.0F, victim.getMaxHealth() * 0.15F),
            spectre.damageSources().mobAttack(spectre));
    }

    private static boolean touch(final ServerLevel level, final LivingEntity attacker, final LivingEntity victim,
        final float damage, final net.minecraft.world.damagesource.DamageSource source) {
        if (!victim.isAlive() || victim.isSpectator() || victim.isInvulnerableTo(level, source)
            || victim instanceof Player player && (player.getAbilities().invulnerable || attacker instanceof Player user && !user.canHarmPlayer(player))) {
            return false;
        }
        final float amount = victim instanceof ArcaneCreature creature ? switch (creature.creatureKind()) {
            case VAMPIRE, EMBERHORN_ARCHFIEND -> 0.0F;
            case ABYSSAL_REGENT -> Math.min(5.0F, damage);
            case GLASS_DOPPELGANGER -> Math.min(2.0F, damage);
            default -> damage;
        } : damage;
        if (amount <= 0) return false;
        // This touch takes health directly. A second ordinary melee hit would apply armor and sweep twice.
        victim.setLastHurtByMob(attacker);
        if (attacker instanceof Player player) victim.setLastHurtByPlayer(player, 100);
        victim.setHealth(Math.max(0.0F, victim.getHealth() - amount));
        if (!victim.isAlive()) victim.die(source);
        else level.broadcastDamageEvent(victim, source);
        return true;
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return isScythe(stack) || super.isFoil(stack);
    }

    public static boolean isScythe(final ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .copyTag()
            .getBooleanOr(SCYTHE, false);
    }
}
