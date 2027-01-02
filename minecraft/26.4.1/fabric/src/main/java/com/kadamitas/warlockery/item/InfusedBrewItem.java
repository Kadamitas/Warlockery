package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.magic.SymbolMagicRuntime;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;

public final class InfusedBrewItem extends Item {
    public static final int GRAVE_DURATION = 144_000;
    private static final String ACTIVE = "WarlockeryInfusedBrew";
    private static final String LEGACY_EXPIRES = "WarlockeryInfusedBrewExpires";
    private static final String EXPIRES = "WarlockeryInfusedBrewExpiresAt";
    private static final String GRAVE = "ingredient_brew_grave";
    private static final String SOARING = "ingredient_brew_soaring";
    private static final String SPIRIT = "ingredient_brew_congealed_spirit";
    private final String id;

    public InfusedBrewItem(final Properties properties, final String id) {
        super(properties.stacksTo(16).component(DataComponents.CONSUMABLE, Consumable.builder()
            .animation(ItemUseAnimation.DRINK).sound(SoundEvents.GENERIC_DRINK)
            .consumeSeconds(1.6F).hasConsumeParticles(false).build()));
        this.id = id;
    }

    public static boolean handles(final String id) {
        return id.equals(GRAVE) || id.equals(SOARING) || id.equals(SPIRIT) || id.startsWith("ingredient_brew_soul_");
    }

    public static boolean grave(final Player player) {
        return active(player, GRAVE);
    }

    public static void onDeath(final LivingEntity victim, final DamageSource source) {
        // Feeding requires a direct kill. A projectile's owner does not qualify.
        if (!(source.getDirectEntity() instanceof ServerPlayer killer)
            || killer == victim || !killer.isAlive() || !grave(killer)) {
            return;
        }
        if (victim instanceof Player) {
            feed(killer, 20, 0.9F, 0.6F);
        } else if (victim instanceof Villager) {
            feed(killer, 20, 0.9F, 0.4F);
        } else if (victim instanceof Animal) {
            feed(killer, 8, 0.8F, 0.1F);
        }
    }

    private static void feed(final ServerPlayer player, final int food, final float saturation, final float fraction) {
        player.getFoodData().eat(food, saturation);
        player.heal(player.getMaxHealth() * fraction);
    }

    public static boolean soaring(final Player player) {
        return active(player, SOARING);
    }

    // Infusion and command cooldowns use elapsed real time, including time spent offline.
    static long serverTicks() {
        return System.currentTimeMillis() / 50L;
    }

    private static boolean active(final Player player, final String id) {
        final var data = WarlockeryEntityData.get(player);
        if (!id.equals(data.getStringOr(ACTIVE, ""))) {
            return false;
        }
        return data.contains(EXPIRES) ? data.getLongOr(EXPIRES, -1L) >= serverTicks()
            : data.getLongOr(LEGACY_EXPIRES, -1L) >= player.level().getGameTime();
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity entity) {
        final ItemStack result = super.finishUsingItem(stack, level, entity);
        if (entity instanceof ServerPlayer player) {
            if (id.equals(GRAVE) || id.equals(SOARING)) {
                final var data = WarlockeryEntityData.get(player);
                data.putString(ACTIVE, id);
                data.remove(LEGACY_EXPIRES);
                data.putLong(EXPIRES, serverTicks() + GRAVE_DURATION);
            } else if (id.equals(SPIRIT)) {
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 600, 1));
            } else {
                SymbolMagicRuntime.learnSoul(player, id);
            }
        }
        return result;
    }
}
