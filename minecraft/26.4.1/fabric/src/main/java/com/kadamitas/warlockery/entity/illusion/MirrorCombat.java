package com.kadamitas.warlockery.entity.illusion;

import com.kadamitas.warlockery.block.MirrorDisguise;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.CreatureCombat;
import com.kadamitas.warlockery.magic.BranchBolt;
import com.kadamitas.warlockery.magic.SymbolSpell;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;

/** Only the guardian inside a linked mirror room borrows a visitor's combat abilities. */
final class MirrorCombat {
    private static final List<EquipmentSlot> ARMOR = List.of(
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private final MimicEntity guardian;
    private UUID visitor;
    private int ticks;

    MirrorCombat(MimicEntity guardian, GoalSelector goals, GoalSelector targets) {
        this.guardian = guardian;
        visitor = guardian.reflectedTargetIdentity().orElse(null);
        targets.addGoal(1, new NearestAttackableTargetGoal<>(guardian, Player.class, 0, true, false, null));
        targets.addGoal(2, new HurtByTargetGoal(guardian));
        goals.addGoal(3, new RandomStrollGoal(guardian, 1.0));
        goals.addGoal(2, new MeleeAttackGoal(guardian, 1.2, false) {
            @Override public boolean canUse() { return !ranged() && super.canUse(); }
            @Override public boolean canContinueToUse() { return !ranged() && super.canContinueToUse(); }
        });
        goals.addGoal(2, new RangedAttackGoal(guardian, 1.0, () -> 20, () -> 60, 15.0F) {
            @Override public boolean canUse() { return ranged() && super.canUse(); }
            @Override public boolean canContinueToUse() { return ranged() && super.canContinueToUse(); }
        });
    }

    private boolean ranged() {
        final var held = guardian.getMainHandItem();
        return held.getItem() instanceof BowItem || held.getItem() instanceof CrossbowItem
            || held.is(ModItems.ALL.get("mysticbranch").get());
    }

    void tick(ServerLevel level) {
        final LivingEntity target = guardian.getTarget();
        guardian.setAggressive(target != null);
        if (ticks % 30 == 0) {
            copyVisitor(level, ticks % 60 == 0);
            if (target != null && guardian.getNavigation().isDone() && guardian.hasLineOfSight(target)) {
                BranchBolt.reflect(guardian, target, SymbolSpell.BECKON, 1);
            }
        }
        ++ticks;
        if (target != null && (!target.onGround() || target instanceof Player p && p.getAbilities().flying)
            && !target.hasEffect(MobEffects.SLOWNESS) && guardian.getRandom().nextDouble() < 0.05) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 5));
        }
    }

    private void copyVisitor(ServerLevel level, boolean copyEffects) {
        final var nearby = level.getEntitiesOfClass(Player.class, AABB.ofSize(guardian.position(), 20, 16, 20),
            player -> player.isAlive() && !player.isSpectator());
        final var owner = nearby.stream().filter(p -> p.getUUID().equals(visitor)).findFirst()
            .orElseGet(() -> nearby.stream().min(Comparator.comparingDouble(guardian::distanceToSqr)).orElse(null));
        if (owner == null) {
            ArcaneCreature.clearEquipment(guardian);
            guardian.showReflection(null, false, false);
            guardian.setCustomName(null);
            guardian.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(2);
            visitor = null;
            return;
        }
        visitor = owner.getUUID();
        for (EquipmentSlot slot : ARMOR) copy(slot, owner.getItemBySlot(slot));
        final boolean wolfman = SupernaturalProgression.werewolfShape(owner) == WerewolfShape.WOLFMAN;
        guardian.showReflection(wolfman ? ResolvableProfile.createResolved(owner.getGameProfile()) : MirrorDisguise.appearance(owner),
            wolfman, CreatureCombat.isVampireTarget(owner));
        guardian.setCustomName(Component.translatable("entity.warlockery.reflection_of", owner.getName()));
        guardian.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(wolfman ? 6 : 2);
        copy(EquipmentSlot.MAINHAND, wolfman ? ItemStack.EMPTY : bestWeapon(owner));
        if (copyEffects) {
            guardian.removeAllEffects();
            for (var effect : owner.getActiveEffects()) guardian.addEffect(new MobEffectInstance(effect));
        }
    }

    private void copy(EquipmentSlot slot, ItemStack source) {
        guardian.setDropChance(slot, 0);
        if (!ItemStack.matches(guardian.getItemBySlot(slot), source)) guardian.setItemSlot(slot, source.copy());
    }

    private static ItemStack bestWeapon(Player owner) {
        ItemStack best = owner.getMainHandItem();
        double highest = 0;
        for (int i = 0; i < 9; i++) {
            final ItemStack item = owner.getInventory().getItem(i);
            if (item.isEmpty()) continue;
            final double[] bonus = {0};
            item.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
                if (attribute.is(Attributes.ATTACK_DAMAGE) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE)
                    bonus[0] += modifier.amount();
            });
            if (bonus[0] > highest) {
                highest = bonus[0];
                best = item;
            }
        }
        return best;
    }

    static void shoot(MimicEntity guardian, ServerLevel level, LivingEntity target, float power) {
        final var weapon = guardian.getMainHandItem();
        final var random = guardian.getRandom();
        if (weapon.is(ModItems.ALL.get("mysticbranch").get())) {
            if (random.nextBoolean()) {
                final SymbolSpell spell = switch (random.nextInt(21)) {
                    case 0, 1 -> SymbolSpell.DISARM;
                    case 2, 3 -> SymbolSpell.REPULSE;
                    case 4, 5 -> SymbolSpell.HOBBLE;
                    case 6 -> SymbolSpell.BEWILDER;
                    default -> SymbolSpell.SOULFIRE_LANCE;
                };
                BranchBolt.reflect(guardian, target, spell, power);
            }
            return;
        }
        final boolean crossbow = weapon.getItem() instanceof CrossbowItem;
        if (!crossbow && !(weapon.getItem() instanceof BowItem)) return;
        final ItemStack ammo = crossbow ? bolt(guardian, target) : new ItemStack(Items.ARROW);
        final Arrow arrow = new Arrow(level, guardian, ammo, weapon);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        final int difficulty = level.getDifficulty().getId();
        arrow.setBaseDamage(power * 2.0F + random.nextGaussian() * 0.25 + difficulty * 0.11F);
        if (crossbow && CreatureCombat.isVampireTarget(target) && random.nextInt(3) == 0) arrow.igniteForSeconds(100);
        final double dx = target.getX() - guardian.getX();
        final double dz = target.getZ() - guardian.getZ();
        final double dy = target.getY(1.0 / 3.0) - arrow.getY() + Math.sqrt(dx * dx + dz * dz) * 0.2;
        Projectile.spawnProjectileUsingShoot(arrow, level, ammo, dx, dy, dz, 1.6F, 14 - difficulty * (crossbow ? 4 : 3));
        guardian.playSound(SoundEvents.ARROW_SHOOT, 1, 1 / (random.nextFloat() * 0.4F + 0.8F));
    }

    private static ItemStack bolt(MimicEntity guardian, LivingEntity target) {
        final String type = CreatureCombat.isWerewolfTarget(target) ? "silver"
            : target.typeHolder().is(EntityTypeTags.UNDEAD) || CreatureCombat.isVampireTarget(target) ? "holy"
            : guardian.getRandom().nextInt(4) == 0 ? "anti_magic" : "stake";
        return new ItemStack(ModItems.ALL.get("ingredient_bolt_" + type).get());
    }
}
