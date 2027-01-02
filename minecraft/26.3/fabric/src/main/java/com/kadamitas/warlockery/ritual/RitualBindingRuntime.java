package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.block.fetish.FetishBindingRules;
import com.kadamitas.warlockery.block.fetish.FetishBindingState;
import com.kadamitas.warlockery.item.SpectralStoneState;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class RitualBindingRuntime {
    private RitualBindingRuntime() {
    }

    static boolean entityBindingReady(
        final ServerLevel level,
        final BlockPos center,
        final @Nullable Player caster,
        final RitualDefinition definition
    ) {
        if (definition.target().equals(RitualBindTarget.SPECTRAL.id())) {
            return bindSpectralStone(level, center, definition.radius(), false);
        }
        return definition.target().equals(RitualBindTarget.FAMILIAR.id())
            && RitualSummons.bindFamiliars(level, center, caster, definition, false);
    }

    static boolean bindEntity(
        final ServerLevel level,
        final BlockPos center,
        final @Nullable Player caster,
        final RitualDefinition definition
    ) {
        if (definition.target().equals(RitualBindTarget.SPECTRAL.id())) {
            return bindSpectralStone(level, center, definition.radius(), true);
        }
        return definition.target().equals(RitualBindTarget.FAMILIAR.id())
            && RitualSummons.bindFamiliars(level, center, caster, definition, true);
    }

    private static boolean bindSpectralStone(final ServerLevel level, final BlockPos center,
                                              final int radius, final boolean apply) {
        final var stone = RitualTargets.nearbyItems(level, center).stream()
            .filter(item -> item.getItem().is(ModItems.ALL.get("spectralstone").get()))
            .filter(item -> SpectralStoneState.read(item.getItem()).captured().isEmpty()).findFirst();
        if (stone.isEmpty()) return false;
        final var candidates = spectralCandidates(level, center, radius).stream()
            .filter(mob -> !spectralKind(mob).equals("spirit"))
            .filter(mob -> mob.distanceToSqr(Vec3.atBottomCenterOf(center)) <= radius * radius).toList();
        if (candidates.isEmpty()) return false;
        if (!apply) return true;
        // Encounter order decides the kind, even when another kind is more numerous.
        final var first = candidates.getFirst().getType();
        final var selected = candidates.stream().filter(mob -> mob.getType() == first)
            .limit(SpectralStoneState.CAPACITY).toList();
        final ItemStack result = stone.get().getItem().copyWithCount(1);
        new SpectralStoneState(selected.stream().map(mob -> BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()))
            .toList()).write(result);
        if (!release(level, center, result)) return false;
        consumeVessel(stone.get());
        selected.forEach(mob -> RitualSummons.consumeSpirit(level, mob));
        RitualSummons.fizz(level, center);
        return true;
    }

    static boolean fetishBindingReady(final ServerLevel level, final BlockPos center, final int radius) {
        final var counts = fetishCandidates(level, center, radius).counts();
        return FetishBindingRules.plan(counts).isPresent() || callsDeath(counts);
    }

    private static boolean callsDeath(final Map<String, Integer> counts) {
        return counts.getOrDefault("spectre", 0) >= 5 && counts.getOrDefault("banshee", 0) >= 5
            && counts.getOrDefault("poltergeist", 0) >= 5;
    }

    static boolean bindFetish(
        final ServerLevel level,
        final BlockPos center,
        final RitualDefinition definition
    ) {
        final Identifier id = Identifier.tryParse(definition.target());
        if (id == null) return false;
        final var vessel = RitualTargets.nearbyItems(level, center).stream()
            .filter(item -> id.equals(BuiltInRegistries.ITEM.getKey(item.getItem().getItem()))).findFirst();
        if (vessel.isEmpty()) return false;
        final var candidates = fetishCandidates(level, center, definition.radius());
        final var plan = FetishBindingRules.plan(candidates.counts());
        final Map<String, Integer> payment;
        if (plan.isPresent()) {
            final ItemStack result = vessel.get().getItem().copyWithCount(1);
            FetishBindingState.write(result, plan.get().mode());
            if (!release(level, center, result)) return false;
            payment = plan.get().requirements();
            RitualSummons.fizz(level, center);
        } else {
            if (!callsDeath(candidates.counts()) || !RitualSummons.callDeath(level, center)) return false;
            payment = Map.of("spectre", 5, "banshee", 5, "poltergeist", 5);
        }
        consumeVessel(vessel.get());
        payment.forEach((kind, count) -> candidates.candidates(kind).stream().limit(count)
            .forEach(mob -> RitualSummons.consumeSpirit(level, mob)));
        return true;
    }

    private static void consumeVessel(final ItemEntity item) {
        if (item.getItem().getCount() == 1) item.discard();
        else item.setItem(item.getItem().copyWithCount(item.getItem().getCount() - 1));
    }

    private static RitualCandidateIndex<String, Mob> fetishCandidates(
        final ServerLevel level, final BlockPos center, final int radius
    ) {
        final var spirits = spectralCandidates(level, center, radius);
        // Never take a golem from a partial spirit binding or let a borrowed sentinel pay for itself.
        if (!spirits.isEmpty()) return RitualCandidateIndex.create(spirits, RitualBindingRuntime::spectralKind);
        final var golems = level.getEntitiesOfClass(IronGolem.class, new AABB(center).inflate(radius),
            golem -> golem.isAlive() && golem.getType() == net.minecraft.world.entity.EntityTypes.IRON_GOLEM
                && !com.kadamitas.warlockery.block.fetish.FetishRuntime.isLegacySentinel(golem));
        golems.sort(java.util.Comparator.comparingDouble(golem -> golem.distanceToSqr(Vec3.atCenterOf(center))));
        return RitualCandidateIndex.create(new java.util.ArrayList<Mob>(golems), RitualBindingRuntime::spectralKind);
    }

    private static String spectralKind(final Mob mob) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
    }

    private static List<Mob> spectralCandidates(final ServerLevel level, final BlockPos center, final int radius) {
        final Vec3 origin = Vec3.atLowerCornerOf(center);
        return level.getEntitiesOfClass(Mob.class, new AABB(origin, origin).inflate(radius), mob ->
            mob.isAlive() && mob.typeHolder().is(WarlockeryTags.EntityTypes.SPECTRAL)
                && !(mob instanceof com.kadamitas.warlockery.entity.spirit.SpectreEntity ghost && ghost.isDefender())
                && switch (BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString()) {
                    case "warlockery:spectre", "warlockery:banshee", "warlockery:poltergeist", "warlockery:spirit" -> true;
                    default -> false;
                });
    }

    static boolean bindingReady(final ServerLevel level, final BlockPos center, final RitualDefinition definition) {
        return switch (RitualAction.require(definition.action())) {
            case TELEPORT_ENTITY -> BloodedWaystoneRitual.hasVial(level, center);
            case COPY_WAYSTONE -> BloodedWaystoneRitual.positionStone(level, center).isPresent();
            default -> itemBinding(level, center, definition).isPresent();
        };
    }

    private static Optional<SympatheticBinding> itemBinding(
        final ServerLevel level, final BlockPos center, final RitualDefinition definition
    ) {
        final boolean stone = BloodedWaystoneRitual.TARGET.equals(definition.target());
        if (!stone && !"warlockery:statueofworship".equals(definition.target())) {
            return RitualTargets.firstBinding(level, center);
        }
        final int x = center.getX(), y = center.getY(), z = center.getZ();
        final AABB floor = new AABB(x - 4, y, z - 4, x + 4, y + 1, z + 4);
        // Both rites need a player on the circle. A creature takes precedence only for the blooded stone.
        final List<Player> players = level.getEntitiesOfClass(Player.class, floor,
            player -> player.isAlive() && !player.isSpectator() && player.distanceToSqr(x, y, z) <= 16);
        if (players.isEmpty()) {
            return Optional.empty();
        }
        if (stone) {
            final List<Mob> creatures = level.getEntitiesOfClass(Mob.class, floor,
                mob -> mob.isAlive() && mob.distanceToSqr(x, y, z) <= 16);
            if (!creatures.isEmpty()) {
                return Optional.of(SympatheticBinding.from(creatures.getLast()));
            }
        }
        return Optional.of(SympatheticBinding.from(players.getLast()));
    }

    static boolean bindItem(
        final ServerLevel level,
        final BlockPos center,
        final RitualDefinition definition
    ) {
        final Identifier id = Identifier.tryParse(definition.target());
        if (id == null) {
            return false;
        }
        return itemBinding(level, center, definition).flatMap(binding -> BuiltInRegistries.ITEM.get(id).map(holder -> {
            final ItemStack output = new ItemStack(holder.value(), Math.clamp(definition.count(), 1, 64));
            binding.write(output);
            if (BloodedWaystoneRitual.TARGET.equals(definition.target())) {
                output.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.translatable("tooltip.warlockery.waystone.creature", binding.targetName()))));
            }
            final boolean released = release(level, center, output);
            if (released && BloodedWaystoneRitual.TARGET.equals(definition.target())) {
                binding.resolve(level.getServer()).filter(Mob.class::isInstance).map(Mob.class::cast)
                    .ifPresent(Mob::setPersistenceRequired);
            }
            return released;
        })).orElse(false);
    }

    static boolean bindWaystone(final ServerLevel level, final BlockPos center) {
        final ItemStack stone = new ItemStack(ModItems.ALL.get("ingredient_waystone_bound").get());
        WaystoneState.write(stone, level.dimension().identifier(), center);
        stone.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("tooltip.warlockery.waystone.position",
            level.dimension().identifier().toString(), center.getX(), center.getY(), center.getZ()))));
        return release(level, center, stone);
    }

    static boolean copyWaystone(final ServerLevel level, final BlockPos center) {
        final ItemEntity source = BloodedWaystoneRitual.positionStone(level, center).orElse(null);
        if (source == null) {
            return false;
        }
        final ItemStack copy = new ItemStack(ModItems.ALL.get("ingredient_waystone_bound").get());
        final WaystoneState.Location binding = WaystoneState.read(source.getItem()).orElseThrow();
        WaystoneState.write(copy, binding.dimension(), binding.position());
        copy.set(DataComponents.LORE, source.getItem().getOrDefault(DataComponents.LORE, ItemLore.EMPTY));
        if (source.getItem().has(DataComponents.CUSTOM_NAME)) {
            copy.set(DataComponents.CUSTOM_NAME, source.getItem().get(DataComponents.CUSTOM_NAME));
        }
        if (!release(level, center, copy)) {
            return false;
        }
        source.setPos(center.getX() + 0.5, center.getY() + 1.5, center.getZ() + 0.5);
        source.setDeltaMovement(0.0, 0.3, 0.0);
        return true;
    }

    private static boolean release(final ServerLevel level, final BlockPos center, final ItemStack stack) {
        final ItemEntity item = new ItemEntity(level, center.getX() + 0.5, center.getY() + 1.5,
            center.getZ() + 0.5, stack);
        item.setDeltaMovement(0.0, 0.3, 0.0);
        return level.addFreshEntity(item);
    }

    static boolean teleportToWaystone(final ServerLevel level, final BlockPos center, final @Nullable Player caster) {
        return BloodedWaystoneRitual.toPosition(level, center, caster);
    }

    static boolean teleportBoundEntity(
        final ServerLevel level, final BlockPos center, final RitualDefinition definition, final @Nullable Player caster
    ) {
        return BloodedWaystoneRitual.summon(level, center, caster);
    }
}
