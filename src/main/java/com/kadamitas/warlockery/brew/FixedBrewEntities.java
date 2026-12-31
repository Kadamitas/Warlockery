package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class FixedBrewEntities {
    private FixedBrewEntities() {
    }

    static ImpactResult affect(final BrewImpact c, final String id) {
        final boolean enhanced = !id.equals("cursed_leaping") && !id.equals("frogs_tongue") && FixedBrewRuntime.enhanced(c);
        final int radius = switch (id) {
            case "bats" -> enhanced ? 4 : 3;
            case "revealing" -> enhanced ? 8 : 5;
            case "cursed_leaping" -> 5;
            default -> enhanced ? 5 : 4;
        };
        final Entity victim = FixedBrewRuntime.victim(c);
        final Vec3 center = !id.equals("wasting") ? c.center()
            : victim == null ? Vec3.atLowerCornerOf(c.blockCenter()) : victim.position();
        final int spawned = id.equals("bats") ? bats(c, FixedBrewRuntime.placement(c), enhanced ? 14 : 10) : 0;
        int affected = 0;
        for (LivingEntity target : FixedBrewRuntime.targets(c, center, radius, id.equals("revealing"))) {
            final double fraction = target == victim ? 0 : target.position().distanceTo(center) / radius;
            final int time = (int) Math.round(400 * (1.0 - fraction));
            switch (id) {
                case "bats", "ink" -> {
                    final boolean ink = id.equals("ink");
                    target.addEffect(new MobEffectInstance(ink ? MobEffects.BLINDNESS : MobEffects.SLOWNESS,
                        ink ? time : (int) Math.round(100 * (1.0 - fraction)), ink ? 0 : 5));
                    if (target instanceof Mob mob) {
                        mob.setTarget(null);
                        mob.setLastHurtByMob(null);
                        mob.getNavigation().stop();
                    }
                }
                case "wasting" -> {
                    if (target instanceof Player player) {
                        final var food = player.getFoodData();
                        final int cost = enhanced ? 6 : 10;
                        if (food.getFoodLevel() > cost) {
                            food.setFoodLevel(food.getFoodLevel() - cost);
                        }
                        target.addEffect(new MobEffectInstance(MobEffects.HUNGER, time * 2, enhanced ? 2 : 1));
                    } else {
                        target.addEffect(new MobEffectInstance(MobEffects.WITHER, time * 2, enhanced ? 1 : 0));
                    }
                    target.addEffect(new MobEffectInstance(MobEffects.POISON, Math.max(40, time / 3)));
                }
                case "cursed_leaping" -> {
                    target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 200, 3));
                    target.addDeltaMovement(new Vec3(0, 1.6 - 0.4 * fraction, 0));
                    target.syncVelocity = true;
                }
                case "frogs_tongue" -> {
                    if (c.owner() == null || target == c.owner() || target.getType() == EntityTypes.ENDER_DRAGON
                        || target.getType() == ModEntities.ALL.get("thorned_pursuer").get()) {
                        continue;
                    }
                    final Vec3 pull = c.owner().position().subtract(target.position()).scale(0.15);
                    target.setDeltaMovement(pull.x, 0.4, pull.z);
                    target.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 20, 1));
                    target.syncVelocity = true;
                }
                case "revealing" -> FixedBrewRuntime.reveal(target);
                default -> throw new IllegalArgumentException(id);
            }
            affected++;
        }
        final int changed = id.equals("wasting") ? wither(c, BlockPos.containing(center), radius - 1) : 0;
        return new ImpactResult(affected, changed, spawned);
    }

    private static int wither(final BrewImpact c, final BlockPos center, final int radius) {
        return (int) BrewArea.sphere(center, radius).filter(pos -> {
            final BlockState state = c.level().getBlockState(pos);
            return state.is(BlockTags.LEAVES) || state.is(BlockTags.CROPS) || state.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock
                || state.is(BlockTags.FLOWERS) || state.is(Blocks.VINE) || state.is(Blocks.SHORT_GRASS)
                || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.LILY_PAD);
        }).filter(pos -> FixedBrewTerrain.allowed(c, pos) && c.level().destroyBlock(pos, true, c.owner())).count();
    }

    static int bats(final BrewImpact c, final BlockPos pos, final int count) {
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            final var bat = EntityTypes.BAT.create(c.level(), EntitySpawnReason.EVENT);
            if (bat != null) {
                bat.snapTo(pos.getX(), pos.getY(), pos.getZ(), 0, 0);
                bat.addTag(CreatureBehaviorState.NO_DROPS);
                spawned += c.level().addFreshEntity(bat) ? 1 : 0;
            }
        }
        return spawned;
    }

    static ImpactResult owls(final BrewImpact c) {
        if (!(FixedBrewRuntime.victim(c) instanceof LivingEntity victim)) {
            return ImpactResult.ZERO;
        }
        final int spawned = owls(c, victim, 3 + c.level().getRandom().nextInt(2));
        return new ImpactResult(spawned, 0, 1);
    }

    static int owls(final BrewImpact c, final LivingEntity victim, final int count) {
        final var random = c.level().getRandom();
        int spawned = 0;
        for (int index = 0; index < count; index++) {
            if (ModEntities.ALL.get("owl").get().create(c.level(), EntitySpawnReason.EVENT) instanceof Mob owl) {
                owl.snapTo(victim.getX() + random.nextInt(5) - 2, victim.getY() + victim.getBbHeight() + 1 + random.nextInt(2),
                    victim.getZ() + random.nextInt(5) - 2, 0, 0);
                owl.setTarget(victim);
                WarlockeryEntityData.get(owl).putInt(FixedBrewDrinks.OWL_LIFETIME, 400);
                spawned += c.level().addFreshEntity(owl) ? 1 : 0;
            }
        }
        return spawned;
    }

    static ImpactResult love(final BrewImpact c) {
        final List<Villager> villagers = new ArrayList<>();
        final List<Zombie> zombies = new ArrayList<>();
        int changed = 0;
        for (LivingEntity target : FixedBrewRuntime.targets(c, c.center(), FixedBrewRuntime.enhanced(c) ? 5 : 4, false)) {
            if (target instanceof Animal animal && animal.getAge() >= 0) {
                animal.setAge(0);
                animal.setInLove(null);
                changed++;
            } else if (target instanceof Villager villager && villager.getAge() >= 0 && villagers.size() < 20) {
                villagers.add(villager);
            } else if (target instanceof Zombie zombie && !(zombie instanceof ArcaneCreature)
                && !zombie.isBaby() && zombies.size() < 20
                && c.owner() instanceof Player owner && CreatureBehaviorState.isOwnedBy(zombie, owner.getUUID())) {
                zombies.add(zombie);
            }
        }
        for (int i = 1; i < villagers.size(); i += 2) {
            final Villager mate = villagers.get(i);
            final Villager adult = villagers.get(i - 1);
            adult.snapTo(mate.getX(), mate.getY(), mate.getZ());
            final Villager child = adult.getBreedOffspring(c.level(), mate);
            if (child != null) {
                mate.setAge(6_000);
                adult.setAge(6_000);
                child.setAge(-24_000);
                child.snapTo(mate.getX(), mate.getY(), mate.getZ());
                changed += c.level().addFreshEntity(child) ? 1 : 0;
            }
        }
        for (int i = 1; i < zombies.size(); i += 2) {
            final Zombie mate = zombies.get(i);
            final Zombie adult = zombies.get(i - 1);
            adult.snapTo(mate.getX(), mate.getY(), mate.getZ());
            final Zombie child = EntityTypes.ZOMBIE.create(c.level(), EntitySpawnReason.BREEDING);
            if (child != null) {
                child.setBaby(true);
                child.snapTo(mate.getX(), mate.getY(), mate.getZ());
                changed += c.level().addFreshEntity(child) ? 1 : 0;
            }
            for (Zombie parent : List.of(mate, adult)) {
                if (!(parent instanceof ZombieVillager) && c.owner() != null) {
                    parent.convertTo(EntityTypes.ZOMBIE_VILLAGER, ConversionParams.single(parent, true, true),
                        converted -> CreatureBehaviorState.bind(converted, c.owner().getUUID()));
                }
            }
        }
        return ImpactResult.entities(changed);
    }

    static ImpactResult infect(final BrewImpact c) {
        final Entity victim = FixedBrewRuntime.victim(c);
        if (victim instanceof Villager villager) {
            villager.convertTo(EntityTypes.ZOMBIE_VILLAGER, ConversionParams.single(villager, false, false), converted -> {
                converted.setBaby(villager.isBaby());
                converted.setVillagerData(villager.getVillagerData());
            });
            return ImpactResult.entities(1);
        }
        if (victim instanceof LivingEntity target) {
            target.hurtServer(c.level(), c.level().damageSources().indirectMagic(
                c.directSource() == null ? target : c.directSource(), c.owner()), FixedBrewRuntime.enhanced(c) ? 4 : 1);
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 8));
            return ImpactResult.entities(1);
        }
        final BlockHitResult hit = FixedBrewRuntime.block(c);
        if (hit == null || !FixedBrewTerrain.allowed(c, hit.getBlockPos())) {
            return ImpactResult.ZERO;
        }
        final BlockPos pos = hit.getBlockPos();
        return BrewTerrainRuntime.infectionVariant(c.level().getBlockState(pos))
            .filter(replacement -> c.level().setBlockAndUpdate(pos, replacement))
            .map(ignored -> ImpactResult.blocks(1)).orElse(ImpactResult.ZERO);
    }

    static ImpactResult raise(final BrewImpact c) {
        final BlockHitResult hit = FixedBrewRuntime.block(c);
        if (hit == null || hit.getDirection() != Direction.UP) {
            return ImpactResult.ZERO;
        }
        final BlockPos struck = hit.getBlockPos();
        final BlockPos origin = FixedBrewTerrain.solid(c.level().getBlockState(struck)) ? struck : struck.below();
        int spawned = raiseAt(c, origin);
        final var random = c.level().getRandom();
        final double roll = random.nextDouble();
        final int extras = roll < 0.1 ? 2 : roll < 0.4 ? 1 : 0;
        for (int i = 0; i < extras; i++) {
            final BlockPos column = origin.offset(random.nextInt(6) - 2, 0, random.nextInt(6) - 2);
            for (int dy = 6; dy > -6; dy--) {
                final BlockPos pos = column.above(dy);
                if (FixedBrewTerrain.solid(c.level().getBlockState(pos))) {
                    spawned += raiseAt(c, pos);
                    break;
                }
            }
        }
        return new ImpactResult(spawned, 0, 1);
    }

    private static int raiseAt(final BrewImpact c, final BlockPos ground) {
        final ServerLevel level = c.level();
        final BlockState state = level.getBlockState(ground);
        final BlockPos pos = state.is(Blocks.DIRT) || state.is(Blocks.STONE) || state.is(Blocks.GRASS_BLOCK)
            || state.is(Blocks.GRAVEL) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.SAND)
            || state.is(Blocks.ICE) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.MYCELIUM) ? ground : ground.above();
        if (!FixedBrewTerrain.allowed(c, pos) || !FixedBrewTerrain.allowed(c, pos.above())) {
            return 0;
        }
        level.removeBlock(pos, false);
        level.removeBlock(pos.above(), false);
        final double roll = level.getRandom().nextDouble();
        final EntityType<? extends Mob> type = roll < 0.60 ? EntityTypes.ZOMBIE
            : roll < 0.97 ? EntityTypes.SKELETON : EntityTypes.ZOMBIFIED_PIGLIN;
        final Mob undead = type.spawn(level, pos, EntitySpawnReason.EVENT);
        if (undead == null) {
            return 0;
        }
        undead.snapTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1.0F, 0.0F);
        undead.setPersistenceRequired();
        undead.addTag("warlockery_raised");
        if (c.owner() instanceof Player player) {
            CreatureBehaviorState.bind(undead, player.getUUID());
        }
        return 1;
    }
}
