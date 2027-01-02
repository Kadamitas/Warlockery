package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.entity.spectral.SpectralSteedEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.ritual.hex.HexKind;
import com.kadamitas.warlockery.ritual.hex.HexState;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

/** The hostile apparition has its own quarry and combat rules, independent of mount bonds. */
public final class BrewNightmare {
    private static final List<EquipmentSlot> ARMOR = List.of(
        EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
    private final UUID victim;
    private int defenseTicks;

    public BrewNightmare(UUID victim) {
        this.victim = victim;
    }

    public UUID victim() {
        return victim;
    }

    public static String wakingTag(final LivingEntity victim) {
        return "warlockery_waking_nightmare_" + victim.getUUID();
    }

    public static boolean isHauntedWhileAwake(final LivingEntity victim) {
        return BrewMarkerState.isActive(victim, BrewMarkerKind.WAKING_NIGHTMARE)
            || HexState.isActive(victim, HexKind.WAKING_NIGHTMARE);
    }

    public static void haunt(SpectralSteedEntity mob, LivingEntity victim) {
        mob.beginHaunting(new BrewNightmare(victim.getUUID()));
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.35);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        mob.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
        mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
        mob.setHealth(mob.getMaxHealth());
        mob.setTarget(victim);
    }

    public void tick(ServerLevel level, SpectralSteedEntity mob) {
        if (defenseTicks > 0) defenseTicks--;
        if (!(level.getEntity(victim) instanceof LivingEntity target) || !target.isAlive()
            || mob.distanceToSqr(target) > 256
            || target instanceof ServerPlayer player && level.getRandom().nextInt(5) == 0
                && !SpiritWorldRuntime.isNightmare(player)
                && !isHauntedWhileAwake(player)) {
            level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 1, mob.getZ(), 16, 0.5, 1, 0.5, 0);
            mob.discard();
        } else if (mob.getTarget() != target) {
            mob.setTarget(target);
        }
    }

    public boolean strike(ServerLevel level, SpectralSteedEntity mob, Entity target) {
        if (!victim.equals(target.getUUID())) return false;
        if (target instanceof Player player && player.getInventory().getNonEquipmentItems().stream()
            .noneMatch(stack -> stack.is(WarlockeryTags.Items.NIGHTMARE_GUARD_CHARMS))) {
            EquipmentSlot slot = ARMOR.get(level.getRandom().nextInt(ARMOR.size()));
            ItemStack armor = player.getItemBySlot(slot);
            if (!armor.isEmpty()) {
                player.setItemSlot(slot, ItemStack.EMPTY);
                player.drop(armor, true, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        }
        mob.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
        float damage = level.dimension().equals(SpiritWorldRuntime.SPIRIT_WORLD) ? 4.0F : 0.5F;
        return target.hurtServer(level, level.damageSources().mobAttack(mob), damage);
    }

    public boolean shielded(ServerLevel level, SpectralSteedEntity mob, DamageSource source) {
        if (defenseTicks > 0) return true;
        if (!level.getBlockState(mob.blockPosition()).is(ModBlocks.ALL.get("spiritflowing").get())) {
            boolean spear = source.getEntity() instanceof LivingEntity attacker
                && attacker.getMainHandItem().is(ModItems.ALL.get("thorn_spear").get());
            defenseTicks = level.dimension().equals(SpiritWorldRuntime.SPIRIT_WORLD)
                ? (spear ? 40 : 80) : (spear ? 30 : 40);
        }
        return false;
    }

    public static void drop(ServerLevel level, SpectralSteedEntity mob, DamageSource source) {
        if (!level.dimension().equals(SpiritWorldRuntime.SPIRIT_WORLD)) return;
        int looting = source.getEntity() instanceof Player player ? EnchantmentHelper.getEnchantmentLevel(
            level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), player) : 0;
        int count = looting > 0 && mob.getRandom().nextInt(Math.max(10 - looting, 5)) == 0 ? 2 : 1;
        mob.spawnAtLocation(level, new ItemStack(ModItems.ALL.get("ingredient_mellifluous_hunger").get(), count));
    }
}
