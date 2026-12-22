package com.kadamitas.warlockery.entity.behavior;

import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Shared interactions and combat traits for mobs that opt into generic behavior. */
public final class CreatureBehavior {
    public static final double OWNER_FOLLOW_DISTANCE_SQUARED = 144.0;
    public static final double OWNER_TELEPORT_DISTANCE_SQUARED = 1_024.0;
    private static final CreatureBehavior DEFAULT = new CreatureBehavior(null, null, 0);
    private static final Map<CreatureKind, CreatureBehavior> BY_KIND = Stream.of(
        new CreatureBehavior(CreatureKind.HEDGE_CRONE, null, 80, Feature.THORN_RETALIATION),
        new CreatureBehavior(CreatureKind.BANSHEE, WarlockeryTags.Items.BANSHEE_EMPOWERMENT, 120),
        new CreatureBehavior(CreatureKind.PALE_STEED, WarlockeryTags.Items.PALE_STEED_BONDING, 20,
            Feature.OWNER_AURA),
        new CreatureBehavior(CreatureKind.CIRCLE_MAGE, WarlockeryTags.Items.COVEN_OFFERINGS, 20,
            Feature.OWNER_AURA, Feature.PROTECT_OWNER),
        new CreatureBehavior(CreatureKind.DEATH, null, 20,
            Feature.DEATH_DISGUISE, Feature.SOUL_REAP, Feature.PHASED),
        new CreatureBehavior(CreatureKind.DEMON, WarlockeryTags.Items.DEMON_BARTER, 20,
            Feature.OWNER_AURA, Feature.PROTECT_OWNER, Feature.FIRE_MELEE),
        new CreatureBehavior(CreatureKind.ENT, null, 20),
        new CreatureBehavior(CreatureKind.CAT, WarlockeryTags.Items.COMPANION_BINDERS, 20,
            Feature.OWNER_AURA, Feature.PROTECT_OWNER),
        new CreatureBehavior(CreatureKind.IMP, WarlockeryTags.Items.INFERNAL_CONTRACTS, 20,
            Feature.OWNER_AURA, Feature.PROTECT_OWNER, Feature.FIRE_MELEE),
        new CreatureBehavior(CreatureKind.STORM_SIMIAN, WarlockeryTags.Items.COMPANION_BINDERS, 20,
            Feature.OWNER_AURA, Feature.PROTECT_OWNER),
        new CreatureBehavior(CreatureKind.FORGEWARDEN, WarlockeryTags.Items.HEART_OFFERINGS, 40,
            Feature.FIRE_MELEE),
        new CreatureBehavior(CreatureKind.HELLHOUND, null, 20, Feature.FIRE_MELEE),
        new CreatureBehavior(CreatureKind.GOBLIN, WarlockeryTags.Items.HOBGOBLIN_CONTRACTS, 20),
        new CreatureBehavior(CreatureKind.HOBGOBLIN, WarlockeryTags.Items.HOBGOBLIN_CONTRACTS, 20),
        new CreatureBehavior(CreatureKind.THORNED_PURSUER, null, 100),
        new CreatureBehavior(CreatureKind.NAAMAH, WarlockeryTags.Items.VAMPIRE_INITIATION, 20,
            Feature.BLOOD_DRAIN),
        new CreatureBehavior(CreatureKind.ABYSSAL_REGENT, null, 80, Feature.TORMENT_BANISHMENT),
        new CreatureBehavior(CreatureKind.LOST_SOUL, WarlockeryTags.Items.SPIRIT_BINDERS, 40,
            Feature.OWNER_AURA, Feature.PHASED),
        new CreatureBehavior(CreatureKind.MANDRAKE, null, 80),
        new CreatureBehavior(CreatureKind.DREAMROOT, WarlockeryTags.Items.HEART_OFFERINGS, 40,
            Feature.ROOTED_DRAIN),
        new CreatureBehavior(CreatureKind.GLASS_DOPPELGANGER, null, 20, Feature.PHASED),
        new CreatureBehavior(CreatureKind.STONEBROKER, WarlockeryTags.Items.HEART_OFFERINGS, 40),
        new CreatureBehavior(CreatureKind.NIGHTMARE, WarlockeryTags.Items.NIGHTMARE_BONDING, 20,
            Feature.OWNER_AURA, Feature.FIRE_MELEE),
        new CreatureBehavior(CreatureKind.OWL, WarlockeryTags.Items.COMPANION_BINDERS, 20,
            Feature.BROOM_AURA, Feature.PROTECT_OWNER),
        new CreatureBehavior(CreatureKind.LOUSE, null, 40),
        new CreatureBehavior(CreatureKind.POLTERGEIST, null, 80, Feature.PHASED),
        new CreatureBehavior(CreatureKind.EMBERHORN_ARCHFIEND, null, 100, Feature.PASSIVE_UNTIL_HURT),
        new CreatureBehavior(CreatureKind.FAMILIAR, WarlockeryTags.Items.COMPANION_BINDERS, 40,
            Feature.PROTECT_OWNER),
        new CreatureBehavior(CreatureKind.SPECTRE, null, 80, Feature.PHASED),
        new CreatureBehavior(CreatureKind.SPIRIT, WarlockeryTags.Items.SPIRIT_BINDERS, 40,
            Feature.OWNER_AURA, Feature.PROTECT_OWNER, Feature.PHASED),
        new CreatureBehavior(CreatureKind.TOAD, WarlockeryTags.Items.COMPANION_BINDERS, 20,
            Feature.AMPHIBIOUS_AURA, Feature.PROTECT_OWNER),
        new CreatureBehavior(CreatureKind.BRAMBLE_COLOSSUS, WarlockeryTags.Items.HEART_OFFERINGS, 40,
            Feature.ROOTED_DRAIN, Feature.THORN_RETALIATION),
        new CreatureBehavior(CreatureKind.VAMPIRE, null, 20, Feature.BLOOD_DRAIN),
        new CreatureBehavior(CreatureKind.BLOOD_THRALL, null, 20),
        new CreatureBehavior(CreatureKind.WEREWOLF_HUNTER, null, 20),
        new CreatureBehavior(CreatureKind.WEREWOLF, null, 20)
    ).collect(Collectors.toUnmodifiableMap(CreatureBehavior::kind, Function.identity()));

    private final CreatureKind kind;
    private final TagKey<Item> offering;
    private final int pulseIntervalTicks;
    private final Set<Feature> features;

    private CreatureBehavior(CreatureKind kind, TagKey<Item> offering, int interval, Feature... features) {
        this.kind = kind;
        this.offering = offering;
        this.pulseIntervalTicks = interval;
        this.features = Set.of(features);
    }

    public static CreatureBehavior forKind(final CreatureKind kind) {
        return BY_KIND.getOrDefault(kind, DEFAULT);
    }

    CreatureKind kind() {
        return kind;
    }

    boolean pulseDue(final Mob creature) {
        return Math.floorMod(creature.tickCount + creature.getId(), pulseIntervalTicks) == 0;
    }

    boolean has(final Feature feature) {
        return features.contains(feature);
    }

    public boolean accepts(final ItemStack stack) {
        return offering != null && stack.is(offering);
    }

    public void tick(final Mob creature, final ServerLevel level) {
        if (this != DEFAULT) {
            CreatureBehaviorRuntime.tick(creature, level, this);
        }
    }

    public InteractionResult interact(final Mob creature, final Player player, final InteractionHand hand) {
        return this == DEFAULT ? InteractionResult.PASS
            : CreatureBehaviorRuntime.interact(creature, player, hand, this);
    }

    public boolean canAttack(final Mob creature, final LivingEntity target) {
        return this == DEFAULT || CreatureBehaviorRuntime.canAttack(creature, target, this);
    }

    public float attackDamageBonus(final Mob creature, final ServerLevel level) {
        return this == DEFAULT ? 0.0F : CreatureBehaviorRuntime.attackDamageBonus(creature, level, this);
    }

    public void afterAttack(final Mob creature, final ServerLevel level, final Entity target) {
        if (this != DEFAULT) {
            CreatureBehaviorRuntime.afterAttack(creature, level, target, this);
        }
    }

    public void afterHurt(final Mob creature, final ServerLevel level, final DamageSource source, final float amount) {
        if (this != DEFAULT) {
            CreatureBehaviorRuntime.afterHurt(creature, level, source, amount, this);
        }
    }

    enum Feature {
        AMPHIBIOUS_AURA,
        BLOOD_DRAIN,
        BROOM_AURA,
        DEATH_DISGUISE,
        FIRE_MELEE,
        OWNER_AURA,
        PASSIVE_UNTIL_HURT,
        PHASED,
        PROTECT_OWNER,
        ROOTED_DRAIN,
        SAFE_BLAST,
        SOUL_REAP,
        THORN_RETALIATION,
        TORMENT_BANISHMENT
    }
}
