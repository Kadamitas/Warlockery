package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.brew.BrewBehavior;
import com.kadamitas.warlockery.brew.BrewEffectSpec;
import com.kadamitas.warlockery.brew.BrewKind;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.PotionContents;

public record CustomBrewFormula(
    List<String> components,
    List<String> selectedEffects,
    CustomBrewDelivery delivery,
    List<BrewEffectSpec> effects,
    List<BrewBehavior> behaviors,
    int capacity,
    int capacityCost,
    int powerLevel,
    int durationMultiplier,
    int extent,
    int lingering,
    int altarPower,
    int color,
    float radius,
    float potency,
    boolean hideParticles,
    boolean skipBlocks,
    boolean skipEntities,
    boolean uncappedDamage,
    int quaff,
    List<Step> steps
) {
    public static final int MAX_COMPONENTS = 24;
    public static final int MAX_PAYLOADS = 12;
    public static final Codec<CustomBrewFormula> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.listOf().fieldOf("components").forGetter(CustomBrewFormula::components),
        Codec.STRING.listOf().fieldOf("selected_effects").forGetter(CustomBrewFormula::selectedEffects),
        CustomBrewDelivery.CODEC.fieldOf("delivery").forGetter(CustomBrewFormula::delivery),
        Payload.CODEC.fieldOf("payload").forGetter(CustomBrewFormula::payload),
        Metrics.CODEC.fieldOf("metrics").forGetter(CustomBrewFormula::metrics),
        Options.CODEC.fieldOf("options").forGetter(CustomBrewFormula::options),
        Step.CODEC.listOf().optionalFieldOf("steps", List.of()).forGetter(CustomBrewFormula::steps)
    ).apply(instance, CustomBrewFormula::fromParts));

    /** Older bottles have one set of modifiers for their entire payload. */
    public CustomBrewFormula(
        List<String> components, List<String> selectedEffects, CustomBrewDelivery delivery,
        List<BrewEffectSpec> effects, List<BrewBehavior> behaviors, int capacity, int capacityCost,
        int powerLevel, int durationMultiplier, int extent, int lingering, int altarPower, int color,
        float radius, float potency, boolean hideParticles, boolean skipBlocks, boolean skipEntities,
        boolean uncappedDamage, int quaff
    ) {
        this(components, selectedEffects, delivery, effects, behaviors, capacity, capacityCost,
            powerLevel, durationMultiplier, extent, lingering, altarPower, color, radius, potency,
            hideParticles, skipBlocks, skipEntities, uncappedDamage, quaff, List.of());
    }

    public CustomBrewFormula {
        components = List.copyOf(components);
        selectedEffects = List.copyOf(selectedEffects);
        effects = List.copyOf(effects);
        behaviors = List.copyOf(behaviors);
        steps = List.copyOf(steps);
        if (!steps.isEmpty() && (steps.size() != selectedEffects.size() || steps.size() > MAX_COMPONENTS
            || steps.stream().mapToInt(Step::effectCount).sum() != effects.size()
            || steps.stream().mapToInt(Step::behaviorCount).sum() != behaviors.size())) {
            throw new IllegalArgumentException("Custom brew steps do not match the stored payload");
        }
        if (components.size() > MAX_COMPONENTS || effects.size() > MAX_PAYLOADS || behaviors.size() > MAX_PAYLOADS) {
            throw new IllegalArgumentException("Custom brew formula exceeds execution bounds");
        }
    }

    /** Charges belong to the ordered recipe. Recoloring the liquid leaves that recipe intact. */
    public boolean sameIngredients(final CustomBrewFormula other) {
        if (equals(other)) return true;
        if (components.isEmpty() || delivery != other.delivery() || !selectedEffects.equals(other.selectedEffects())) {
            return false;
        }
        return ingredientsWithoutWool().equals(other.ingredientsWithoutWool())
            && steps.stream().map(Step::biome).toList().equals(other.steps().stream().map(Step::biome).toList());
    }

    private List<String> ingredientsWithoutWool() {
        // Bottles saved before wool became cosmetic still list the color modifier.
        return components.stream().filter(id -> !"warlockery:color".equals(id)).toList();
    }

    public @Nullable Identifier biome() {
        return steps.size() == 1 ? steps.getFirst().biome().orElse(null) : null;
    }

    /** Keep effect order and scope the modifiers to the ingredient that consumed them. */
    public List<CustomBrewFormula> actions() {
        if (steps.isEmpty() || steps.size() == 1 && steps.getFirst().color() == color) {
            return List.of(this);
        }
        final List<CustomBrewFormula> result = new ArrayList<>(steps.size());
        int effect = 0;
        int behavior = 0;
        for (int i = 0; i < steps.size(); i++) {
            final Step step = steps.get(i);
            final int nextEffect = effect + step.effectCount();
            final int nextBehavior = behavior + step.behaviorCount();
            result.add(new CustomBrewFormula(
                components, List.of(selectedEffects.get(i)), delivery, effects.subList(effect, nextEffect),
                behaviors.subList(behavior, nextBehavior), capacity, capacityCost, step.powerLevel(),
                step.durationMultiplier(), extent, lingering, altarPower, step.color(), radius, potencyAt(step.powerLevel()),
                step.hideParticles(), step.skipBlocks(), step.skipEntities(), step.uncappedDamage(), quaff, List.of(step)
            ));
            effect = nextEffect;
            behavior = nextBehavior;
        }
        return result;
    }

    private float potencyAt(final int strength) {
        // Retain the cauldron's circle bonus without giving every dose the strongest one's power.
        return Math.clamp(potency * (2.0F + strength) / (2.0F + powerLevel), 0.1F, 8.0F);
    }

    CustomBrewFormula liquidBlockAction() {
        return new CustomBrewFormula(
            components, selectedEffects, delivery, List.of(), behaviors, capacity, capacityCost,
            Math.max(0, powerLevel - 1), durationMultiplier, extent, lingering, altarPower, color,
            1.0F, potencyAt(Math.max(0, powerLevel - 1)), hideParticles, false, true, uncappedDamage, quaff,
            steps.isEmpty() ? List.of() : List.of(new Step(0, behaviors.size(), Math.max(0, powerLevel - 1),
                durationMultiplier, color, hideParticles, false, true, uncappedDamage, Optional.ofNullable(biome())))
        );
    }

    public PotionContents potionContents() {
        final List<MobEffectInstance> resolved = new ArrayList<>(effects.size());
        for (CustomBrewFormula action : actions()) {
            if (action.skipEntities()) {
                continue;
            }
            for (BrewEffectSpec effect : action.effects()) {
                final MobEffectInstance instance = effect.resolve();
                resolved.add(new MobEffectInstance(
                    instance.getEffect(), instance.getDuration(),
                    Math.min(instance.getAmplifier(), amplifierLimit(effect.effect(), action.uncappedDamage())),
                    false, !action.hideParticles(), true
                ));
            }
        }
        return new PotionContents(Optional.empty(), Optional.of(color), resolved, Optional.of("warlockery_custom"));
    }

    static int amplifierLimit(final String effect, final boolean uncapped) {
        return switch (effect) {
            case "minecraft:instant_health", "minecraft:instant_damage" -> uncapped ? 10 : 1;
            default -> 10;
        };
    }

    public BrewKind behaviorKind() {
        return behaviorKind(behaviors);
    }

    public BrewKind entityBehaviorKind() {
        return behaviorKind(behaviors.stream()
            .filter(CustomBrewBehaviorTargets::affectsEntities)
            .toList());
    }

    private BrewKind behaviorKind(final List<BrewBehavior> selectedBehaviors) {
        return new BrewKind(
            "custom/composed",
            color,
            List.of(),
            selectedBehaviors.stream()
                .filter(behavior -> behavior != BrewBehavior.BOTTLE_YIELD)
                .filter(behavior -> CustomBrewBehaviorTargets.allows(behavior, skipBlocks, skipEntities))
                .toList(),
            radius,
            potency
        );
    }

    public int outputCount() {
        return behaviors.contains(BrewBehavior.BOTTLE_YIELD) ? Math.clamp(3 + powerLevel, 3, 8) : 1;
    }

    public float drinkSeconds() {
        return Math.max(2, 32 - 4 * quaff) / 20.0F;
    }

    private Payload payload() {
        return new Payload(effects, behaviors, color, radius, potency);
    }

    private Metrics metrics() {
        return new Metrics(capacity, capacityCost, powerLevel, durationMultiplier, extent, lingering, altarPower);
    }

    private Options options() {
        return new Options(hideParticles, skipBlocks, skipEntities, uncappedDamage, quaff);
    }

    private static CustomBrewFormula fromParts(
        final List<String> components,
        final List<String> selectedEffects,
        final CustomBrewDelivery delivery,
        final Payload payload,
        final Metrics metrics,
        final Options options,
        final List<Step> steps
    ) {
        return new CustomBrewFormula(
            components,
            selectedEffects,
            delivery,
            payload.effects(),
            payload.behaviors(),
            metrics.capacity(),
            metrics.capacityCost(),
            metrics.powerLevel(),
            metrics.durationMultiplier(),
            metrics.extent(),
            metrics.lingering(),
            metrics.altarPower(),
            payload.color(),
            payload.radius(),
            payload.potency(),
            options.hideParticles(),
            options.skipBlocks(),
            options.skipEntities(),
            options.uncappedDamage(),
            options.quaff(),
            steps
        );
    }

    public record Step(
        int effectCount, int behaviorCount, int powerLevel, int durationMultiplier, int color,
        boolean hideParticles, boolean skipBlocks, boolean skipEntities, boolean uncappedDamage,
        Optional<Identifier> biome
    ) {
        private static final Codec<Step> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, MAX_PAYLOADS).fieldOf("effects").forGetter(Step::effectCount),
            Codec.intRange(0, MAX_PAYLOADS).fieldOf("behaviors").forGetter(Step::behaviorCount),
            Codec.intRange(0, 8).fieldOf("power").forGetter(Step::powerLevel),
            Codec.intRange(1, 16).fieldOf("duration").forGetter(Step::durationMultiplier),
            Codec.intRange(0, 0xFFFFFF).fieldOf("color").forGetter(Step::color),
            Codec.BOOL.optionalFieldOf("hidden", false).forGetter(Step::hideParticles),
            Codec.BOOL.optionalFieldOf("skip_blocks", false).forGetter(Step::skipBlocks),
            Codec.BOOL.optionalFieldOf("skip_entities", false).forGetter(Step::skipEntities),
            Codec.BOOL.optionalFieldOf("uncapped_damage", false).forGetter(Step::uncappedDamage),
            Identifier.CODEC.optionalFieldOf("biome").forGetter(Step::biome)
        ).apply(instance, Step::new));
    }

    private record Payload(
        List<BrewEffectSpec> effects,
        List<BrewBehavior> behaviors,
        int color,
        float radius,
        float potency
    ) {
        private static final Codec<Payload> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BrewEffectSpec.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(Payload::effects),
            BrewBehavior.CODEC.listOf().optionalFieldOf("behaviors", List.of()).forGetter(Payload::behaviors),
            Codec.intRange(0, 0xFFFFFF).fieldOf("color").forGetter(Payload::color),
            Codec.floatRange(0.5F, 12.0F).fieldOf("radius").forGetter(Payload::radius),
            Codec.floatRange(0.1F, 8.0F).fieldOf("potency").forGetter(Payload::potency)
        ).apply(instance, Payload::new));
    }

    private record Metrics(
        int capacity,
        int capacityCost,
        int powerLevel,
        int durationMultiplier,
        int extent,
        int lingering,
        int altarPower
    ) {
        private static final Codec<Metrics> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, 64).fieldOf("capacity").forGetter(Metrics::capacity),
            Codec.intRange(0, 64).fieldOf("capacity_cost").forGetter(Metrics::capacityCost),
            Codec.intRange(0, 8).fieldOf("power_level").forGetter(Metrics::powerLevel),
            Codec.intRange(1, 16).fieldOf("duration_multiplier").forGetter(Metrics::durationMultiplier),
            Codec.intRange(1, 4).fieldOf("extent").forGetter(Metrics::extent),
            Codec.intRange(1, 4).fieldOf("lingering").forGetter(Metrics::lingering),
            Codec.intRange(0, 50_000).fieldOf("altar_power").forGetter(Metrics::altarPower)
        ).apply(instance, Metrics::new));
    }

    private record Options(
        boolean hideParticles,
        boolean skipBlocks,
        boolean skipEntities,
        boolean uncappedDamage,
        int quaff
    ) {
        private static final Codec<Options> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("hide_particles", false).forGetter(Options::hideParticles),
            Codec.BOOL.optionalFieldOf("skip_blocks", false).forGetter(Options::skipBlocks),
            Codec.BOOL.optionalFieldOf("skip_entities", false).forGetter(Options::skipEntities),
            Codec.BOOL.optionalFieldOf("uncapped_damage", false).forGetter(Options::uncappedDamage),
            Codec.intRange(0, 8).optionalFieldOf("quaff", 0).forGetter(Options::quaff)
        ).apply(instance, Options::new));
    }
}
