package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.fetish.FetishRuntime;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.entity.lycan.LycanVillagerEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.item.DollItem;
import com.kadamitas.warlockery.item.EquipmentSetEffects;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.ritual.RitualManager.RequirementStatus;
import com.kadamitas.warlockery.ritual.hex.HexKind;
import com.kadamitas.warlockery.ritual.hex.HexRuntime;
import com.kadamitas.warlockery.transformation.SupernaturalAdvancement;
import com.kadamitas.warlockery.transformation.SupernaturalForm;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.world.WerewolfVillagerInfectionRuntime;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class CurseRites {
    private CurseRites() {}

    static boolean targeted(final RitualDefinition definition) {
        return switch (RitualAction.require(definition.action())) {
            case TRANSFORM_WEREWOLF, REMOVE_WEREWOLF, REMOVE_VAMPIRISM -> true;
            case HEX, CLEANSE -> !definition.target().equals("blindness") && !definition.target().equals("heat_metal");
            default -> false;
        };
    }

    static boolean cat(final @Nullable Player caster) {
        return caster != null && EntityPresence.hasActiveFamiliar(caster, ModEntities.ALL.get("familiar_cat").get());
    }

    // A bound doll in the offering pile is never a substitute for the vial.
    private record Offering(ItemEntity vial, LivingEntity target) {
        boolean finish(final ServerLevel level, final BlockPos center, final boolean curse) {
            final var remainder = vial.getItem().copy();
            remainder.shrink(1);
            if (remainder.isEmpty()) vial.discard();
            else vial.setItem(remainder);
            level.sendParticles(curse ? ParticleTypes.FLAME : ParticleTypes.HAPPY_VILLAGER,
                center.getX() + 0.5, center.getY() + 0.1, center.getZ() + 0.5, 16, 0.5, 0.6, 0.5, 0.05);
            level.playSound(null, center, curse ? SoundEvents.ENDER_DRAGON_GROWL : SoundEvents.PLAYER_LEVELUP,
                SoundSource.BLOCKS, 1.0F, 1.0F);
            return true;
        }
    }

    private static Optional<Offering> offering(final ServerLevel level, final BlockPos center) {
        return RitualTargets.nearbyItems(level, center).stream()
            .filter(item -> item.getItem().is(ModItems.ALL.get("sympathetic_vial").get()))
            .flatMap(item -> SympatheticBinding.read(item.getItem())
                .flatMap(binding -> binding.resolve(level.getServer()))
                .filter(LivingEntity::isAlive)
                .map(target -> new Offering(item, target)).stream())
            .findFirst();
    }

    static Optional<RequirementStatus> requirement(
        final ServerLevel level, final BlockPos center, final @Nullable Player caster, final RitualDefinition definition
    ) {
        final RitualAction action = RitualAction.require(definition.action());
        final boolean corruption = definition.target().equals("corrupt_doll");
        if ((corruption || action == RitualAction.TRANSFORM_WEREWOLF || action == RitualAction.REMOVE_WEREWOLF
            || action == RitualAction.REMOVE_VAMPIRISM) && !cat(caster)) return check("cat_familiar", false);
        final var target = offering(level, center).map(Offering::target).orElse(null);
        if (target == null) return check("bound_hex_target", false);
        if (action == RitualAction.REMOVE_VAMPIRISM) {
            return check("vampire_target", curable(level, center, definition.radius(), target, SupernaturalForm.VAMPIRE));
        }
        if (action == RitualAction.REMOVE_WEREWOLF) {
            return check("werewolf_target", curable(level, center, definition.radius(), target, SupernaturalForm.WEREWOLF));
        }
        if (action == RitualAction.TRANSFORM_WEREWOLF && !human(target)) return check("susceptible_human", false);
        if (action != RitualAction.CLEANSE && !corruption && immune(target, definition.target())) {
            return check("black_magic_dampening", false);
        }
        return check("bound_hex_target", true);
    }

    private static Optional<RequirementStatus> check(final String name, final boolean met) {
        return Optional.of(new RequirementStatus("condition", name, 1, met ? 1 : 0, met));
    }

    private static boolean human(final LivingEntity target) {
        return target instanceof Player player && SupernaturalState.getForm(player) == SupernaturalForm.NONE
            || target.getType() == EntityTypes.VILLAGER && !WerewolfVillagerInfectionRuntime.isInfected(target);
    }

    private static boolean curable(final ServerLevel level, final BlockPos center, final int radius,
                                  final LivingEntity target, final SupernaturalForm form) {
        if (!(target instanceof Player player)) {
            return form == SupernaturalForm.WEREWOLF && (target instanceof LycanVillagerEntity
                || target instanceof WerewolfEntity || WerewolfVillagerInfectionRuntime.isInfected(target));
        }
        if (SupernaturalState.getForm(player) != form) return false;
        if (form == SupernaturalForm.WEREWOLF
            && SupernaturalProgression.level(player, SupernaturalProgression.Path.WEREWOLF) == 1) return true;
        return target.level() == level && target.distanceToSqr(Vec3.atCenterOf(center)) <= (double) radius * radius;
    }

    static boolean cure(final ServerLevel level, final BlockPos center, final int radius, final SupernaturalForm form) {
        final var offering = offering(level, center).orElse(null);
        if (offering == null || !curable(level, center, radius, offering.target(), form)) return false;
        if (offering.target() instanceof Player player) SupernaturalProgression.cure(player);
        else if (!WerewolfVillagerInfectionRuntime.cure(offering.target())) return false;
        return offering.finish(level, center, false);
    }

    private static boolean immune(final LivingEntity target, final String kind) {
        return FetishRuntime.protects(target)
            || (kind.equals("misfortune") || kind.equals("nightmare") || kind.isEmpty())
                && EquipmentSetEffects.suppressesProtectionDolls(target);
    }

    static boolean transform(final ServerLevel level, final BlockPos center, final @Nullable Player caster) {
        final var offering = offering(level, center).orElse(null);
        if (offering == null || !human(offering.target()) || immune(offering.target(), "")) return false;
        final LivingEntity victim = offering.target();
        HexRuntime.blackMagic(caster);
        if (DollItem.blockRitual(victim, caster, 3)) return false;
        final var coat = caster != null && SupernaturalState.getForm(caster) == SupernaturalForm.WEREWOLF
            ? SupernaturalProgression.wolfVariant(caster) : null;
        // The original hex replaces a villager with an ordinary one of the same profession.
        // Only a player receives the wolf curse here. A werewolf bite has separate rules.
        final boolean changed = victim instanceof Player player
            ? SupernaturalAdvancement.beginWerewolf(player, coat)
            : WerewolfVillagerInfectionRuntime.cure(victim);
        return changed && offering.finish(level, center, true);
    }

    static boolean cast(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                        final RitualDefinition definition, final boolean curse) {
        final var offering = offering(level, center).orElse(null);
        if (offering == null) return false;
        final var victim = offering.target();
        if (definition.target().equals("corrupt_doll")) {
            if (victim instanceof ServerPlayer player && !DollItem.corruptProtectiveDolls(player, caster)) return false;
            return offering.finish(level, center, true);
        }
        final HexKind kind = HexKind.find(definition.target()).orElseThrow();
        if (!curse) {
            HexRuntime.remove(victim, kind);
            HexRuntime.cleanse(victim);
            return offering.finish(level, center, false);
        }
        if (immune(victim, definition.target())) return false;
        HexRuntime.blackMagic(caster);
        final int helpers = RitualManager.helpers(level, center, caster);
        final int rank = 1 + (cat(caster) ? 1 : 0) + (helpers >= 6 ? 2 : helpers >= 3 ? 1 : 0);
        final boolean blocked = DollItem.blockRitual(victim, caster, rank > 1 ? 3 : 1);
        if (!blocked) HexRuntime.apply(victim, kind, definition.duration(), rank);
        return offering.finish(level, center, !blocked);
    }

    static boolean wave(final ServerLevel level, final BlockPos center, final @Nullable Player caster,
                        final RitualDefinition definition) {
        final int radius = definition.radius() + 2 * RitualManager.helpers(level, center, caster);
        HexRuntime.blackMagic(caster);
        RitualUpkeep.start(level, center, caster, null, radius, definition.duration(),
            definition.target().equals("blindness"));
        return true;
    }
}
