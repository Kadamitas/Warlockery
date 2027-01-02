package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.brew.BrewFactory;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.brew.BrewRuntime;
import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import org.jspecify.annotations.Nullable;

public final class CustomBrewRuntime {
    private static final String FORMULA_KEY = "WarlockeryCustomBrew";
    private static final int MAX_TARGETS = 128;

    private CustomBrewRuntime() {
    }

    public static ItemStack createOutput(final CustomBrewFormula formula) {
        final Item item = formula.delivery() == CustomBrewDelivery.DRINKABLE
            ? Items.POTION
            : BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(
                "warlockery",
                BrewFactory.itemId(BrewKind.BOTTLING)
            ));
        if (item == null || item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        final ItemStack output = new ItemStack(item);
        output.setCount(formula.outputCount());
        final PotionContents contents = formula.potionContents();
        // Let ordinary potions consume their own effects. A mixed drink must preserve action order,
        // so only the finish hook doses it. The item still displays the resolved potion tooltip.
        final boolean orderedDrink = formula.delivery() == CustomBrewDelivery.DRINKABLE
            && !formula.behaviors().isEmpty() && contents.hasEffects();
        output.set(DataComponents.POTION_CONTENTS, orderedDrink
            ? new PotionContents(Optional.empty(), Optional.of(formula.color()), List.of(), Optional.of("warlockery_custom"))
            : contents);
        output.set(DataComponents.POTION_DURATION_SCALE, 1.0F);
        output.set(DataComponents.CUSTOM_NAME, Component.translatable("item.warlockery.custom_brew"));
        final List<Component> lore = new ArrayList<>(List.of(
            Component.translatable("tooltip.warlockery.custom_brew.effects", formula.selectedEffects().size()),
            Component.translatable(
                "tooltip.warlockery.custom_brew.delivery",
                Component.translatable("custom_brew_delivery.warlockery." + formula.delivery().id())
            ),
            Component.translatable("tooltip.warlockery.custom_brew.power", formula.powerLevel())
        ));
        if (orderedDrink) {
            PotionContents.addPotionTooltip(contents.getAllEffects(), lore::add, 1.0F, 20.0F);
        }
        output.set(DataComponents.LORE, new ItemLore(lore));
        if (formula.delivery() == CustomBrewDelivery.DRINKABLE) {
            output.set(DataComponents.CONSUMABLE, Consumable.builder()
                .consumeSeconds(formula.drinkSeconds())
                .animation(ItemUseAnimation.DRINK)
                .sound(SoundEvents.GENERIC_DRINK)
                .hasConsumeParticles(false)
                .build());
        }
        write(output, formula);
        return output;
    }

    public static void write(final ItemStack stack, final CustomBrewFormula formula) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.store(
            FORMULA_KEY,
            CustomBrewFormula.CODEC,
            formula
        ));
    }

    public static Optional<CustomBrewFormula> read(final ItemStack stack) {
        return read(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY));
    }

    public static Optional<CustomBrewFormula> read(final Entity entity) {
        return read(Optional.ofNullable(entity.get(DataComponents.CUSTOM_DATA)).orElse(CustomData.EMPTY));
    }

    private static Optional<CustomBrewFormula> read(final CustomData data) {
        if (data.isEmpty()) {
            return Optional.empty();
        }
        return data.copyTag().read(FORMULA_KEY, CustomBrewFormula.CODEC);
    }

    /** One dispatch path for both potion payloads and behavior-only projectiles. */
    public static BrewRuntime.ImpactResult handleImpact(
        final ServerLevel level, final CustomBrewFormula formula, final HitResult hit,
        final @Nullable Entity directSource, final @Nullable Entity owner
    ) {
        if (formula.delivery().lingering()) {
            return CustomBrewCloudRuntime.spawn(level, formula, hit, owner)
                ? BrewRuntime.ImpactResult.event() : BrewRuntime.ImpactResult.ZERO;
        }
        if (formula.delivery().triggered()) {
            return BrewRuntime.ImpactResult.ZERO;
        }
        final Vec3 center = hit.getLocation();
        BrewRuntime.ImpactResult result = BrewRuntime.ImpactResult.ZERO;
        for (CustomBrewFormula action : formula.actions()) {
            if (!action.effects().isEmpty()) {
                result = result.plus(BrewRuntime.ImpactResult.entities(
                    applyEffects(level, action, center, directSource, owner, hit)
                ));
            }
            if (!action.behaviors().isEmpty()) {
                result = result.plus(BrewRuntime.handleCustom(
                    level, action, center, directSource, owner, null, hit, false
                ));
            }
        }
        return result;
    }

    public static BrewRuntime.ImpactResult handleImpactTo(
        final ServerLevel level, final CustomBrewFormula formula, final LivingEntity target,
        final @Nullable Entity directSource, final @Nullable Entity owner
    ) {
        return applyActions(level, formula, target, directSource, owner, false, false);
    }

    static BrewRuntime.ImpactResult applyActions(
        final ServerLevel level, final CustomBrewFormula formula, final LivingEntity target,
        final @Nullable Entity directSource, final @Nullable Entity owner,
        final boolean cloud, final boolean includeEffects
    ) {
        return applyActions(level, formula, target, directSource, owner, cloud, includeEffects, target.position());
    }

    static BrewRuntime.ImpactResult applyActions(
        final ServerLevel level, final CustomBrewFormula formula, final LivingEntity target,
        final @Nullable Entity directSource, final @Nullable Entity owner,
        final boolean cloud, final boolean includeEffects, final Vec3 contact
    ) {
        BrewRuntime.ImpactResult result = BrewRuntime.ImpactResult.ZERO;
        for (CustomBrewFormula action : formula.actions()) {
            if (action.skipEntities()) {
                continue;
            }
            if (includeEffects && !action.effects().isEmpty()) {
                result = result.plus(BrewRuntime.ImpactResult.entities(
                    applyEffectsTo(level, action, target, directSource, owner)
                ));
            }
            if (!action.behaviors().isEmpty()) {
                result = result.plus(BrewRuntime.handleCustom(level, action, contact,
                    directSource, owner, target, null, cloud));
            }
        }
        return result;
    }

    public static int applyEffects(
        final ServerLevel level, final CustomBrewFormula formula, final Vec3 center,
        final @Nullable Entity directSource, final @Nullable Entity owner
    ) {
        return applyEffects(level, formula, center, directSource, owner, null);
    }

    private static int applyEffects(
        final ServerLevel level, final CustomBrewFormula formula, final Vec3 center,
        final @Nullable Entity directSource, final @Nullable Entity owner, final @Nullable HitResult hit
    ) {
        if (formula.effects().isEmpty() || formula.skipEntities()) {
            return 0;
        }
        final double radius = formula.radius();
        final AABB area = AABB.ofSize(center, radius * 2.0, radius * 2.0, radius * 2.0);
        final List<LivingEntity> targets = BoundedEntityQuery.collect(
            level, LivingEntity.class, area,
            entity -> entity.isAlive() && entity.distanceToSqr(center) <= radius * radius,
            MAX_TARGETS
        );
        final var effects = formula.potionContents().customEffects();
        int affected = 0;
        for (LivingEntity target : targets) {
            final boolean direct = hit instanceof EntityHitResult entityHit && entityHit.getEntity() == target;
            final double power = splashPower(direct, target.position().distanceTo(center), radius);
            if (power <= 0.0) {
                continue;
            }
            for (MobEffectInstance template : effects) {
                applyEffect(level, template, target, directSource, owner, power, power * 0.5);
            }
            affected++;
        }
        return affected;
    }

    static double splashPower(final boolean direct, final double distance, final double radius) {
        return direct ? 1.0 : Math.clamp(1.0 - distance / radius, 0.0, 1.0);
    }

    public static int applyDrinkEffects(
        final ServerLevel level,
        final CustomBrewFormula formula,
        final LivingEntity drinker
    ) {
        if (formula.effects().isEmpty() || formula.skipEntities()) {
            return 0;
        }
        return (int) formula.potionContents().customEffects().stream()
            .filter(effect -> applyEffect(level, effect, drinker, drinker, drinker, 1.0, 1.0))
            .count();
    }

    public static int applyEffectsTo(
        final ServerLevel level,
        final CustomBrewFormula formula,
        final LivingEntity target,
        final @Nullable Entity directSource,
        final @Nullable Entity owner
    ) {
        if (formula.effects().isEmpty() || formula.skipEntities()) {
            return 0;
        }
        final boolean cloud = formula.delivery().lingering();
        final boolean mask = formula.delivery() == CustomBrewDelivery.GAS
            && BrewMarkerState.isActive(target, BrewMarkerKind.BREW_GAS_IMMUNITY);
        return (int) formula.potionContents().customEffects().stream()
            .filter(effect -> !mask || effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL)
            .filter(effect -> applyEffect(level, effect, target, directSource, owner,
                cloud ? 0.25 : 1.0, cloud ? 0.5 : 1.0))
            .count();
    }

    public static void handleFinishUse(final LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        finishDrink(level, event.getEntity(), event.getItem());
    }

    private static void finishDrink(final ServerLevel level, final LivingEntity drinker, final ItemStack consumed) {
        read(consumed).filter(formula -> formula.delivery() == CustomBrewDelivery.DRINKABLE).ifPresent(formula -> {
            // Also covers older saved mixed bottles whose PotionContents already supplied the dose.
            final boolean alreadyApplied = consumed.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
                .hasEffects();
            applyActions(level, formula, drinker, drinker, drinker, false, !alreadyApplied);
        });
    }

    public static void applyRitualEffects(
        final ServerLevel level, final CustomBrewFormula action, final LivingEntity target, final int strengthCap
    ) {
        for (MobEffectInstance effect : action.potionContents().customEffects()) {
            final MobEffectInstance capped = new MobEffectInstance(
                effect.getEffect(), effect.getDuration(), Math.min(strengthCap, effect.getAmplifier()),
                effect.isAmbient(), effect.isVisible(), effect.showIcon()
            );
            applyEffect(level, capped, target, null, null, 1.0, 1.0);
        }
    }

    private static boolean applyEffect(
        final ServerLevel level,
        final MobEffectInstance template,
        final LivingEntity target,
        final @Nullable Entity directSource,
        final @Nullable Entity owner,
        final double power,
        final double durationScale
    ) {
        if (template.getEffect().value().isInstantaneous()) {
            template.getEffect().value().applyInstantaneousEffect(
                level, directSource, owner, target, template.getAmplifier(), power
            );
            return true;
        }
        final int duration = (int) Math.ceil(template.getDuration() * durationScale);
        return target.addEffect(new MobEffectInstance(
            template.getEffect(),
            duration,
            template.getAmplifier(),
            template.isAmbient(),
            template.isVisible(),
            template.showIcon()
        ), directSource);
    }
}
