package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.brew.custom.CustomBrewCloudRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewFormula;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class BrewRitualDelivery {
    private static final String CURSE = "WarlockeryItemCurse";
    private static final String CHARGES = "WarlockeryItemCurseCharges";
    private static final String DELAY = "WarlockeryItemCurseDelay";

    private BrewRitualDelivery() {}

    static BrewRitual.Status release(final ServerLevel source, final ServerLevel world, final BlockPos at,
                                     final CustomBrewFormula formula, final BrewCast cast) {
        final int extent = formula.extent() - 1;
        final int pulses;
        switch (formula.delivery()) {
            case GAS -> {
                ring(world, at, formula, cast);
                pulses = 8 + 8 * extent;
            }
            case LIQUID -> {
                final int radius = 16 + 8 * extent;
                final int quantity = radius / 4 + world.getRandom().nextInt(radius / 4);
                for (int i = 0; i < quantity; i++) {
                    final int dx = world.getRandom().nextInt(2 * radius) - radius;
                    final int dz = world.getRandom().nextInt(2 * radius) - radius;
                    if (dx * dx + dz * dz <= radius * radius) {
                        final BlockPos sky = new BlockPos(cast.cauldron().getX() + dx, 100 + world.getRandom().nextInt(20),
                            cast.cauldron().getZ() + dz);
                        if (world.isLoaded(sky)) CustomBrewCloudRuntime.drop(world, sky, formula);
                    }
                }
                pulses = 10 + (formula.lingering() - 1) * 5;
            }
            case TRIGGER -> {
                return bindItem(source, cast.cauldron(), formula) ? BrewRitual.Status.FINISHED : BrewRitual.Status.FAILED;
            }
            default -> {
                final var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
                int total = 1;
                for (var action : formula.actions()) {
                    BrewRuntime.ritual(world, action, cast, hit.getLocation(), null, hit, 3 + extent);
                    if (action.behaviors().contains(BrewBehavior.TRANSPOSE_ORES) && !action.skipBlocks()) {
                        total = cast.covenSize() * (1 + Math.min(action.powerLevel(), cast.maxStrength()));
                    }
                }
                pulses = total;
            }
        }
        return cast.pulse() < pulses ? BrewRitual.Status.ONGOING : BrewRitual.Status.FINISHED;
    }

    private static void ring(final ServerLevel world, final BlockPos at, final CustomBrewFormula formula, final BrewCast cast) {
        if (cast.pulse() == 1) {
            gasContact(world, at, formula, cast);
            return;
        }
        int x = cast.pulse() - 1;
        int error = 1 - x;
        int z = 0;
        while (x >= z) {
            for (int signX : new int[]{1, -1}) {
                for (int signZ : new int[]{1, -1}) {
                    gasContact(world, at.offset(signX * x, 0, signZ * z), formula, cast);
                    gasContact(world, at.offset(signX * z, 0, signZ * x), formula, cast);
                }
            }
            z++;
            if (error < 0) error += 2 * z + 1;
            else error += 2 * (z - --x + 1);
        }
    }

    private static void gasContact(final ServerLevel world, final BlockPos pos, final CustomBrewFormula formula,
                                   final BrewCast cast) {
        if (!world.isLoaded(pos)) return;
        for (int distance = 0; distance < 8; distance++) {
            if (surface(world, pos.above(distance)) || distance > 0 && surface(world, pos.below(distance))) {
                final Vec3 center = Vec3.atLowerCornerOf(pos);
                world.sendParticles(ParticleTypes.WITCH, center.x + 0.5, center.y + 1, center.z + 0.5,
                    5, 0.4, 0.5, 0.4, 0.0);
                final var actions = formula.actions();
                if (world.getRandom().nextDouble() < 0.01) {
                    final var hit = new BlockHitResult(center, Direction.UP, pos, false);
                    for (var action : actions) BrewRuntime.ritual(world, action, cast, center, null, hit, 1);
                }
                for (var entity : world.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(center, 3, 3, 3),
                        mob -> mob.isAlive() && mob.distanceToSqr(center) <= 2.25)) {
                    for (var action : actions) BrewRuntime.ritual(world, action, cast, center, entity, null, 1);
                }
                return;
            }
        }
    }

    private static boolean surface(final ServerLevel world, final BlockPos pos) {
        return !world.isEmptyBlock(pos) && world.isEmptyBlock(pos.above());
    }

    private static boolean bindItem(final ServerLevel level, final BlockPos pot, final CustomBrewFormula formula) {
        final AABB volume = new AABB(pot.above());
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, volume, ItemEntity::isAlive)) {
            final ItemStack original = item.getItem();
            final ItemStack stack = original.copyWithCount(1);
            final int added = level.getEntitiesOfClass(Player.class, volume.inflate(3)).stream().anyMatch(player ->
                EntityPresence.hasActiveFamiliar(player, ModEntities.ALL.get("familiar_cat").get())) ? 2 : 1;
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                final boolean same = tag.read(CURSE, CustomBrewFormula.CODEC).filter(formula::sameIngredients).isPresent();
                final int previous = same ? tag.getIntOr(CHARGES, 0) : 0;
                if (!same) tag.store(CURSE, CustomBrewFormula.CODEC, formula);
                tag.putInt(CHARGES, previous + added);
                if (!same) tag.remove(DELAY);
            });
            if (original.getCount() == 1) item.setItem(stack);
            else {
                if (!level.addFreshEntity(new ItemEntity(level, item.getX(), item.getY(), item.getZ(), stack))) return false;
                item.setItem(original.copyWithCount(original.getCount() - 1));
            }
            return true;
        }
        return false;
    }

    public static void onItemUse(final Player player, final ItemStack stack) {
        if (stack.isEmpty() || !(player.level() instanceof ServerLevel level)) return;
        final var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        if (data.isEmpty()) return;
        final var tag = data.copyTag();
        if (!tag.contains(CURSE)) return;
        final long now = System.currentTimeMillis();
        if (tag.getLongOr(DELAY, 0) >= now) return;
        final var formula = tag.read(CURSE, CustomBrewFormula.CODEC);
        final int charges = tag.getIntOr(CHARGES, 0);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, updated -> {
            if (charges <= 1 || formula.isEmpty()) {
                updated.remove(CURSE);
                updated.remove(CHARGES);
                updated.remove(DELAY);
            } else {
                updated.putInt(CHARGES, charges - 1);
                updated.putLong(DELAY, now + 5_000L);
            }
        });
        if (charges > 0 && formula.isPresent()) {
            final var curse = formula.orElseThrow();
            CustomBrewRuntime.applyEffectsTo(level, curse, player, null, null);
            CustomBrewRuntime.handleImpactTo(level, curse, player, null, null);
            level.sendParticles(ParticleTypes.WITCH, player.getX(), player.getY() + 1, player.getZ(), 14, 0.4, 0.4, 0.4, 0);
        }
    }
}
