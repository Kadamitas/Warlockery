package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.brew.custom.CustomBrewFormula;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class BrewRuntime {
    private BrewRuntime() {
    }

    public static ImpactResult handleImpact(
        final ServerLevel level,
        final BrewKind kind,
        final Vec3 center,
        final @Nullable Entity directSource,
        final @Nullable Entity owner
    ) {
        return impact(level, kind, center, directSource, owner, null, null);
    }

    public static ImpactResult handleImpactTo(
        final ServerLevel level,
        final BrewKind kind,
        final Vec3 center,
        final @Nullable Entity directSource,
        final @Nullable Entity owner,
        final LivingEntity target
    ) {
        return impact(level, kind, center, directSource, owner, target, null);
    }

    public static ImpactResult handleHit(
        final ServerLevel level, final BrewKind kind, final HitResult hit,
        final @Nullable Entity directSource, final @Nullable Entity owner
    ) {
        return impact(level, kind, hit.getLocation(), directSource, owner, null, hit);
    }

    private static ImpactResult impact(
        final ServerLevel level, final BrewKind kind, final Vec3 center,
        final @Nullable Entity directSource, final @Nullable Entity owner,
        final @Nullable LivingEntity target, final @Nullable HitResult hit
    ) {
        final BrewImpact context = fixedImpact(level, kind, center, directSource, owner, target, hit);
        final ImpactResult fixed = FixedBrewRuntime.apply(kind.id(), context);
        return fixed != null ? fixed : execute(kind, context);
    }

    private static BrewImpact fixedImpact(
        final ServerLevel level, final BrewKind kind, final Vec3 center,
        final @Nullable Entity directSource, final @Nullable Entity owner,
        final @Nullable LivingEntity target, final @Nullable HitResult hit
    ) {
        return new BrewImpact(
            level, center, kind.radius(), kind.potency(), directSource, owner, target,
            hit, false, 0, 1.0F, false, false, kind.color(), false, false, null, null
        );
    }

    public static void growMineCactus(final ServerLevel level, final BlockPos pos) {
        final BrewImpact context = fixedImpact(level, BrewKind.THORNS, Vec3.atCenterOf(pos), null, null, null, null);
        FixedBrewPlants.cactus(context, pos, 4);
    }

    public static void growMineBranch(final ServerLevel level, final BlockPos pos) {
        BrewBranchGrowth.extend(level, pos, Direction.UP, 10, new AABB(pos), null, true);
    }

    public static ImpactResult handleCustom(
        final ServerLevel level, final CustomBrewFormula formula, final Vec3 center,
        final @Nullable Entity directSource, final @Nullable Entity owner,
        final @Nullable LivingEntity target, final @Nullable HitResult hit, final boolean cloud
    ) {
        final BrewKind kind = cloud ? formula.entityBehaviorKind() : formula.behaviorKind();
        final boolean splash = target == null && !cloud;
        final BrewImpact context = new BrewImpact(
            level, center, formula.radius(), formula.potency(), directSource, owner, target,
            hit, true, formula.powerLevel(), formula.durationMultiplier() * (cloud || splash ? 0.5F : 1.0F),
            formula.skipBlocks() || !(hit instanceof BlockHitResult), formula.skipEntities(),
            formula.color(), cloud, formula.uncappedDamage(), formula.biome(), null
        );
        return execute(kind, context);
    }

    static void ritual(
        final ServerLevel level, final CustomBrewFormula action, final BrewCast cast, final Vec3 center,
        final @Nullable LivingEntity target, final @Nullable BlockHitResult hit, final int radius
    ) {
        final boolean entityCast = target != null;
        if (entityCast ? action.skipEntities() : action.skipBlocks()) {
            return;
        }
        if (entityCast && !action.effects().isEmpty()) {
            com.kadamitas.warlockery.brew.custom.CustomBrewRuntime.applyRitualEffects(level, action, target, cast.maxStrength());
        }
        if (!action.behaviors().isEmpty()) {
            final BrewImpact context = new BrewImpact(
                level, center, radius, 1.0F, null, null, target, hit, true,
                Math.min(cast.maxStrength(), action.powerLevel()), action.durationMultiplier(),
                entityCast, !entityCast, action.color(), false, action.uncappedDamage(), action.biome(), cast
            );
            execute(action.behaviorKind(), context);
        }
    }

    private static ImpactResult execute(final BrewKind kind, final BrewImpact context) {
        return kind.behaviors().stream()
            .map(behavior -> apply(behavior, context))
            .reduce(ImpactResult.ZERO, ImpactResult::plus);
    }

    private static ImpactResult apply(final BrewBehavior behavior, final BrewImpact context) {
        return switch (behavior) {
            case GROW, GROW_FLOWERS, GROW_SAPLING, HARVEST_CROPS, TILL_SOIL, PLANT_DROPS, PRUNE_LEAVES,
                FELL_LOGS, PLACE_LILIES, WRAP_VINES, SPIKED, SPROUT_BRANCHES, GROW_OAK, GROW_SPRUCE, GROW_BIRCH,
                GROW_JUNGLE, GROW_ACACIA, GROW_DARK_OAK, GROW_ROWAN, GROW_ALDER, GROW_HAWTHORN ->
                BrewGrowthActions.apply(behavior, context);
            case BLIGHT, RANDOM_TELEPORT, TRANSPOSE_ORES, RAISE_DEAD, RAISE_LAND, HARM_DEMONS, ICE_SHELL,
                INFERNO, EXPLODE, SUMMON_POISON_TOADS, ICE_WORLD, DRAIN_RESERVES, FORTUNE, EXTEND_EFFECTS,
                STEAL_BENEFICIAL, SHIFT_SEASONS, SPREAD_HARMFUL, DARKNESS_PREY, APPLY_SUNLIGHT_CURSE,
                APPLY_REINCARNATE ->
                BrewAdvancedActions.apply(behavior, context);
            case EXTRA_JUMPS, INVERTED_FROGS_LEG, FLOATING, FEATHER_FALL, REMOVE_NAUSEA, PARALYSIS, FREEZE, BREW_MASTERY,
                BREED_ANIMALS, APPLY_NIGHTMARE, APPLY_INSANITY, APPLY_DISEASE, APPLY_OVERHEATING, APPLY_SINKING,
                FEAR ->
                BrewVitality.apply(behavior, context);
            case LIFT, PUSH, PULL_TO_OWNER, HARM_UNDEAD, HARM_INSECTS, HARM_WEREWOLVES, WEAKEN_VAMPIRES, IGNITE,
                PLACE_WEB, ERODE, LEVEL_LAND, ATTRACT_ANIMALS, REPEL_ANIMALS, FULLNESS, WASTE, REVEAL,
                SUMMON_BATS, SUMMON_OWLS ->
                BrewContactActions.apply(behavior, context);
            case EXTINGUISH -> BrewTerrainRuntime.extinguish(context);
            case PULL -> BrewEntityRuntime.moveRadially(context, true);
            case REMOVE_BENEFICIAL -> BrewDispelRuntime.remove(context, true);
            case REMOVE_HARMFUL -> BrewDispelRuntime.remove(context, false);
            case SUMMON_MURDEROUS_FLOCK -> BrewSummoningRuntime.summonMurderousFlock(context);
            case PLACE_SNOW -> BrewTerrainRuntime.placeSnow(context);
            case PULVERIZE_ROCK -> BrewTerrainRuntime.pulverizeRock(context);
            case BUFF_UNDEAD -> BrewEntityRuntime.buffUndead(context);
            case PLACE_THORNS -> BrewPlantRuntime.placeThorns(context);
            case CURSE_UNDEAD -> BrewEntityRuntime.curseUndead(context);
            case PLACE_VINES -> BrewPlantRuntime.placeVines(context);
            case DISSIPATE_GAS -> BrewTerrainRuntime.dissipateGas(context);
            case PLACE_WATER -> BrewTerrainRuntime.placeWater(context);
            case MOONLIGHT -> BrewEntityRuntime.moonlight(context);
            case APPLY_MOONSHINE -> applyMarker(context, BrewMarkerKind.MOONSHINE);
            case PART_WATER -> BrewTerrainRuntime.partWater(context);
            case PART_LAVA -> BrewTerrainRuntime.partLava(context);
            case APPLY_SWIM_BOOST -> applyMarker(context, BrewMarkerKind.SWIM_BOOST);
            case BAT_SWARM -> fixedAction("bats", context);
            case RAISE_HOST -> fixedAction("raising", context);
            case SPLASH_INK -> fixedAction("ink", context);
            case FROST_BARRIER -> fixedAction("frost", context);
            case HOLLOW_TEARS -> fixedAction("hollow_tears", context);
            case FLOWING_SPIRIT -> fixedAction("flowing_spirit", context);
            case FUEL -> ImpactResult.ZERO;
            case APPLY_ABSORB_MAGIC -> applyMarker(context, BrewMarkerKind.ABSORB_MAGIC);
            case APPLY_ATTRACT_ARROWS -> applyMarker(context, BrewMarkerKind.ATTRACT_ARROWS);
            case BOTTLE_YIELD -> bottleYield(context);
            case APPLY_GAS_IMMUNITY -> applyMarker(context, BrewMarkerKind.BREW_GAS_IMMUNITY);
            case APPLY_ENDER_INHIBITION -> applyMarker(context, BrewMarkerKind.ENDER_INHIBITION);
            case APPLY_ILL_FITTING -> applyMarker(context, BrewMarkerKind.ILL_FITTING);
            case APPLY_KEEP_EFFECTS -> applyMarker(context, BrewMarkerKind.KEEP_EFFECTS);
            case APPLY_KEEP_INVENTORY -> applyMarker(context, BrewMarkerKind.KEEP_INVENTORY);
            case APPLY_POISON_WEAPON -> applyMarker(context, BrewMarkerKind.POISON_WEAPON);
            case APPLY_REFLECT_ARROWS -> applyMarker(context, BrewMarkerKind.REFLECT_ARROWS);
            case APPLY_REFLECT_DAMAGE -> applyMarker(context, BrewMarkerKind.REFLECT_DAMAGE);
            case APPLY_REPEL_ATTACKER -> applyMarker(context, BrewMarkerKind.REPEL_ATTACKER);
            case APPLY_RESIZING -> applyMarker(context, BrewMarkerKind.RESIZING);
            case SUMMON_ABYSSAL_REGENT -> BrewSummoningRuntime.summonAbyssalRegent(context);
            case APPLY_TINT_SKIN -> applyMarker(context, BrewMarkerKind.TINT_SKIN);
            case APPLY_WEREWOLF_LOCK -> applyMarker(context, BrewMarkerKind.WEREWOLF_LOCK);
            case APPLY_INFECTION -> BrewTerrainRuntime.infect(context);
            case APPLY_VOLATILITY -> applyMarker(context, BrewMarkerKind.VOLATILITY);
            case APPLY_CURSED_LEAPING -> applyMarker(context, BrewMarkerKind.CURSED_LEAPING);
            case APPLY_SLEEPING -> applyMarker(context, BrewMarkerKind.SLEEPING);
            case APPLY_SNOW_TRAIL -> applyMarker(context, BrewMarkerKind.SNOW_TRAIL);
            case SUBSTITUTE_BLOCKS -> BrewTerrainRuntime.substituteBlocks(context);
            case APPLY_DEPTHS -> applyMarker(context, BrewMarkerKind.DEPTHS);
            case APPLY_GROTESQUE -> applyMarker(context, BrewMarkerKind.GROTESQUE);
            case SOLIDIFY_STONE -> BrewTerrainRuntime.solidify(context, Blocks.STONE.defaultBlockState());
            case SOLIDIFY_DIRT -> BrewTerrainRuntime.solidify(context, Blocks.DIRT.defaultBlockState());
            case SOLIDIFY_SAND -> BrewTerrainRuntime.solidify(context, Blocks.SAND.defaultBlockState());
            case SOLIDIFY_SANDSTONE -> BrewTerrainRuntime.solidify(context, Blocks.SANDSTONE.defaultBlockState());
            case SOLIDIFY_EROSION -> BrewTerrainRuntime.erodeHollowTears(context);
        };
    }

    private static ImpactResult fixedAction(final String id, final BrewImpact context) {
        final ImpactResult result = FixedBrewRuntime.apply(id, context);
        return result == null ? ImpactResult.ZERO : result;
    }

    private static ImpactResult applyMarker(final BrewImpact context, final BrewMarkerKind kind) {
        final List<? extends LivingEntity> entities = switch (kind) {
            case KEEP_EFFECTS, KEEP_INVENTORY -> context.targets(Player.class);
            default -> context.targets();
        };
        for (LivingEntity entity : entities) {
            BrewMarkerState.apply(entity, kind, context);
        }
        return ImpactResult.entities(entities.size());
    }

    private static ImpactResult bottleYield(final BrewImpact context) {
        final int count = Math.clamp((int) Math.ceil(context.potency() * 3.0F), 1, 8);
        final ItemEntity bottles = new ItemEntity(
            context.level(),
            context.center().x,
            context.center().y + 0.25,
            context.center().z,
            new ItemStack(Items.GLASS_BOTTLE, count)
        );
        return context.level().addFreshEntity(bottles)
            ? new ImpactResult(0, 0, 1)
            : ImpactResult.ZERO;
    }

    public record ImpactResult(int affectedEntities, int changedBlocks, int emittedEvents) {
        public static final ImpactResult ZERO = new ImpactResult(0, 0, 0);

        public ImpactResult {
            if (affectedEntities < 0 || changedBlocks < 0 || emittedEvents < 0) {
                throw new IllegalArgumentException("Impact result counts cannot be negative");
            }
        }

        public ImpactResult plus(final ImpactResult other) {
            return new ImpactResult(
                affectedEntities + other.affectedEntities,
                changedBlocks + other.changedBlocks,
                emittedEvents + other.emittedEvents
            );
        }

        public static ImpactResult entities(final int count) {
            return new ImpactResult(count, 0, 0);
        }

        public static ImpactResult blocks(final int count) {
            return new ImpactResult(0, count, 0);
        }

        public static ImpactResult event() {
            return new ImpactResult(0, 0, 1);
        }
    }
}
