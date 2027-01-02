package com.kadamitas.warlockery.entity.lycan;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.CreatureCombat;
import com.kadamitas.warlockery.item.EquipmentSetEffects;
import com.kadamitas.warlockery.item.InfusedBrewItem;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A hunter fits the tip when firing, since the quarry can change during a crossbow charge. */
public final class HunterBoltItem extends ArrowItem {
    public static final String POWERED = "warlockery_powered_nullifying_bolt";

    public HunterBoltItem(final Properties properties) {
        super(properties);
    }

    /** A hidden lycan still reacts to wearing silver but does not trigger its on-hit protection. */
    public static boolean needsSilver(final LivingEntity target) {
        if (target instanceof ArcaneCreature creature
            && creature.creatureKind() == ArcaneCreature.CreatureKind.LYCAN_VILLAGER) return false;
        return CreatureCombat.isWerewolfTarget(target)
            && (!(target instanceof Player p) || SupernaturalProgression.werewolfShape(p) != WerewolfShape.HUMAN);
    }

    private static boolean undead(final LivingEntity target) {
        return target.typeHolder().is(EntityTypeTags.UNDEAD) || CreatureCombat.isVampireTarget(target)
            || target instanceof ArcaneCreature creature && creature.creatureKind().isUndead()
            || target instanceof Player player
                && (InfusedBrewItem.grave(player) || MagicPathState.has(player, MagicPath.GRAVE));
    }

    private static Item bolt(final String type) {
        return ModItems.ALL.get("ingredient_bolt_" + type).get();
    }

    static ItemStack ammunition(final WerewolfHunterEntity hunter) {
        final LivingEntity target = hunter.getTarget();
        if (target == null || needsSilver(target)) {
            return hunter.silverBoltCount() == 0 ? ItemStack.EMPTY : hunter.getOffhandItem().copyWithCount(1);
        }
        return new ItemStack(bolt(undead(target) ? "holy" : "stake"));
    }

    static boolean prepareShot(final WerewolfHunterEntity hunter, final LivingEntity target) {
        final ItemStack crossbow = hunter.getMainHandItem();
        final ChargedProjectiles loaded = crossbow.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
        if (loaded.isEmpty()) return false;
        final boolean silver = needsSilver(target);
        if (silver && hunter.silverBoltCount() == 0) return false;
        final Item tip = bolt(silver ? "silver" : undead(target) ? "holy"
            : hunter.getRandom().nextInt(4) == 0 ? "anti_magic" : "stake");
        // Keep the vanilla multishot count, component patches and intangible projectile flags.
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(loaded.itemCopies()
            .map(stack -> stack.transmuteCopy(tip, 1)).toList()));
        if (silver) hunter.getOffhandItem().shrink(1);
        return true;
    }

    @Override
    public AbstractArrow createArrow(final Level level, final ItemStack stack, final LivingEntity owner,
        final @Nullable ItemStack firedFromWeapon) {
        final AbstractArrow arrow = super.createArrow(level, stack, owner, firedFromWeapon);
        if (level instanceof net.minecraft.server.level.ServerLevel && owner instanceof Player shooter
            && stack.is(bolt("anti_magic")) && EquipmentSetEffects.wearsCompleteHunterSet(shooter)) {
            arrow.addTag(POWERED);
            for (final var path : MagicPathState.active(shooter)) {
                MagicPathState.spend(shooter, path, MagicPathState.reserve(shooter, path));
            }
        }
        if (owner instanceof WerewolfHunterEntity hunter) {
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            arrow.setBaseDamage(hunter.shotPower() * 2.0 + hunter.getRandom().nextGaussian() * 0.25
                + level.getDifficulty().getId() * 0.11);
            if (hunter.getTarget() != null && CreatureCombat.isVampireTarget(hunter.getTarget())
                && hunter.getRandom().nextInt(3) == 0) {
                arrow.igniteForSeconds(100);
            }
        }
        return arrow;
    }

    public static boolean isBoneBolt(final ItemStack projectile) {
        return projectile.is(bolt("holy"));
    }

    public static boolean holyWeakness(final LivingEntity target) {
        return undead(target) || target instanceof ArcaneCreature creature && creature.creatureKind().isDemonic()
            || target.getType() == EntityTypes.BLAZE || target.getType() == EntityTypes.GHAST
            || target.getType() == EntityTypes.MAGMA_CUBE;
    }

    public static float silverDamage(final LivingEntity target, final float damage) {
        if (!needsSilver(target)) return damage;
        if (!(target instanceof Player player)) return Math.min(15.0F, damage * 1.5F);
        final int level = SupernaturalProgression.level(player, SupernaturalProgression.Path.WEREWOLF);
        final float resistance = SupernaturalProgression.werewolfShape(player) == WerewolfShape.WOLFMAN
            ? (level >= 9 ? 5 : level >= 7 ? 4 : level >= 5 ? 3 : 0)
            : (level >= 9 ? 3 : level >= 8 ? 2 : level >= 6 ? 1 : 0);
        return Math.max(0.0F, damage - resistance) + 5.0F;
    }
}
