package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.brew.BrewTargeting.Target;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.SupernaturalProgression.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Instant effects in a custom mixture are independent of the fixed kettle recipes. */
final class BrewContactActions {
    private static final List<EquipmentSlot> WORN = List.of(
        EquipmentSlot.MAINHAND, EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
    );

    private BrewContactActions() {
    }

    static ImpactResult apply(final BrewBehavior action, final BrewImpact c) {
        int changed = 0;
        int affected = 0;
        if (!c.skipBlocks()) {
            if (action == BrewBehavior.HARM_WEREWOLVES && c.ritualCallback() && !c.taglock()) {
                return BrewTerrainRuntime.callRain(c);
            }
            final BlockPos origin = c.blockCenter();
            final BlockPos outside = c.hit() instanceof BlockHitResult block
                ? origin.relative(block.getDirection()) : origin.above();
            switch (action) {
                case PLACE_WEB -> changed += web(c, outside);
                case ERODE, LEVEL_LAND -> changed += landscape(c, origin, action == BrewBehavior.ERODE);
                case IGNITE -> affected += embers(c, Vec3.atCenterOf(outside));
                case SUMMON_BATS -> affected += bats(c, outside, true);
                case PULL_TO_OWNER -> {
                    if (!c.skipEntities()) {
                        final double radiusSquared = c.radius() * c.radius();
                        for (Entity item : c.level().getEntities((Entity) null, c.bounds(), e ->
                            !(e instanceof LivingEntity) && e.distanceToSqr(c.center()) <= radiusSquared)) {
                            if (item != c.directSource() && pull(c, item)) affected++;
                        }
                    }
                }
                default -> { }
            }
        }
        for (LivingEntity entity : c.targets()) {
            if (c.scale(entity) <= 0) continue;
            switch (action) {
                case PLACE_WEB -> changed += web(c, entity.blockPosition());
                case LIFT -> {
                    entity.fallDistance = 0;
                    entity.setDeltaMovement(0, 0.6 + 0.2 * c.strength(), 0);
                    entity.syncVelocity = true;
                    affected++;
                }
                case PUSH -> affected += push(c, entity);
                case PULL_TO_OWNER -> {
                    if (pull(c, entity)) affected++;
                }
                case WASTE, FULLNESS -> {
                    appetite(c, entity, action == BrewBehavior.FULLNESS);
                    affected++;
                }
                case REVEAL -> {
                    FixedBrewRuntime.reveal(entity);
                    affected++;
                }
                case HARM_UNDEAD, HARM_INSECTS, HARM_WEREWOLVES, WEAKEN_VAMPIRES -> {
                    if (bane(c, entity, action)) affected++;
                }
                case ATTRACT_ANIMALS, REPEL_ANIMALS -> affected += animals(c, entity, action == BrewBehavior.ATTRACT_ANIMALS);
                case IGNITE -> {
                    if (c.direct(entity) || !c.custom() && entity.distanceToSqr(c.center()) <= 1.0) {
                        entity.igniteForSeconds(2 + 2 * c.strength());
                        if (c.scale(entity) == 1.0F) affected += embers(c, entity.position());
                        affected++;
                    }
                }
                case ERODE -> {
                    final float scale = c.scale(entity);
                    if (entity.getRandom().nextInt((int) Math.ceil(5 / scale)) == 0) {
                        entity.hurtServer(c.level(), entity.damageSources().magic(), (float) Math.ceil(8 * scale));
                    }
                    for (EquipmentSlot slot : WORN) {
                        final ItemStack stack = entity.getItemBySlot(slot);
                        if (stack.isDamageableItem()) {
                            stack.hurtAndBreak((int) Math.ceil((50 + entity.getRandom().nextInt(25)) * scale), entity, slot);
                        }
                    }
                    affected++;
                }
                case SUMMON_BATS, SUMMON_OWLS -> {
                    if (entity.getType() == EntityTypes.BAT || entity.getType() == ModEntities.ALL.get("owl").get()) continue;
                    final boolean full = c.direct(entity) && c.scale(entity) == 1;
                    if (full || entity.getRandom().nextInt(20) == 0) {
                        affected += action == BrewBehavior.SUMMON_BATS
                            ? bats(c, entity.blockPosition().above(), full) : owls(c, entity, full);
                    }
                }
                default -> { }
            }
        }
        return new ImpactResult(affected, changed, 0);
    }

    private static void appetite(final BrewImpact c, final LivingEntity entity, final boolean feeding) {
        int rank = c.strength();
        if (feeding) {
            if (entity instanceof Player player) {
                final int amount = 6 + 2 * rank;
                player.getFoodData().eat(amount, amount);
            } else {
                entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, rank));
            }
            return;
        }
        if (entity instanceof Player player) {
            final int cost = Math.max(0, 10 - rank);
            if (player.getFoodData().getFoodLevel() > cost) player.getFoodData().eat(-cost, 2.0F);
        }
        entity.addEffect(new MobEffectInstance(entity instanceof Player ? MobEffects.HUNGER : MobEffects.WITHER,
            c.duration(entity, 400), 1 + rank / 2));
        entity.addEffect(new MobEffectInstance(MobEffects.POISON, Math.max(40, c.duration(entity, 60)), 0));
    }

    private static boolean bane(final BrewImpact c, final LivingEntity target, final BrewBehavior action) {
        if (action == BrewBehavior.WEAKEN_VAMPIRES) {
            if (!BrewTargeting.matches(target, Target.VAMPIRE)) return false;
            if (target instanceof Player player) {
                final int loss = Math.min(50 + c.strength() * 20, SupernaturalProgression.resource(player, Path.VAMPIRE));
                if (loss > 0) SupernaturalProgression.spend(player, Path.VAMPIRE, loss);
            }
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, c.duration(target, 1_800), c.strength()));
            return true;
        }
        final boolean match = switch (action) {
            case HARM_WEREWOLVES -> BrewTargeting.matches(target, Target.WEREWOLF);
            case HARM_INSECTS -> target.typeHolder().is(EntityTypeTags.SENSITIVE_TO_BANE_OF_ARTHROPODS);
            case HARM_UNDEAD -> target.typeHolder().is(EntityTypeTags.SENSITIVE_TO_SMITE)
                || BrewTargeting.matches(target, Target.VAMPIRE)
                || target instanceof Player player && (MagicPathState.active(player).contains(MagicPath.GRAVE)
                    || com.kadamitas.warlockery.item.InfusedBrewItem.grave(player));
            default -> false;
        };
        final boolean silver = action == BrewBehavior.HARM_WEREWOLVES;
        final int base = silver ? (match ? 3 : 1) : (match ? 10 : 3);
        final int rank = Math.min(c.strength(), c.uncappedDamage() ? 3 : 1);
        return target.hurtServer(c.level(), silver && match
            ? WerewolfEntity.harmWerewolvesSource(c.level(), c.directSource(), c.owner())
            : c.level().damageSources().magic(), (float) Math.ceil((base << rank) * c.scale(target)));
    }

    private static int push(final BrewImpact c, final LivingEntity victim) {
        List<? extends Entity> targets = c.target() == null ? List.of(victim)
            : c.level().getEntities(victim, victim.getBoundingBox().inflate(3 + c.strength()),
                entity -> entity instanceof LivingEntity || entity instanceof ItemEntity);
        for (Entity target : targets) {
            final Vec3 delta = target.position().subtract(c.center()).multiply(1, 0, 1).normalize();
            final double force = 1 + c.strength() * c.scale(victim);
            target.setDeltaMovement(delta.x * force, 0.5 + 0.2 * c.strength(), delta.z * force);
            target.syncVelocity = true;
        }
        return targets.size();
    }

    private static boolean pull(final BrewImpact c, final Entity target) {
        if (target.getType() == EntityTypes.ENDER_DRAGON
            || target.getType() == ModEntities.ALL.get("thorned_pursuer").get()) return false;
        final Vec3 destination = c.strength() > 0 && c.owner() instanceof LivingEntity caster
            && (!(caster instanceof Player) || c.level().getServer().getPlayerList().getPlayer(caster.getUUID()) == caster)
            ? caster.position() : c.center();
        final Vec3 delta = destination.subtract(target.position());
        if (delta.lengthSqr() < 0.0001) return false;
        target.setDeltaMovement(delta.x * 0.15, 0.4, delta.z * 0.15);
        target.syncVelocity = true;
        if (target instanceof LivingEntity living) living.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 20, 1));
        return true;
    }

    private static int animals(final BrewImpact c, final LivingEntity center, final boolean attract) {
        final int radius = 16 * (c.strength() + 1);
        int count = 0;
        for (Animal animal : c.level().getEntitiesOfClass(Animal.class, center.getBoundingBox().inflate(radius))) {
            if (animal == center || CreatureBehaviorState.owner(animal).isPresent()
                || animal.getType() == ModEntities.ALL.get("toad").get()
                || animal.getType() == ModEntities.ALL.get("owl").get()) continue;
            if (animal instanceof TamableAnimal tame && c.owner() instanceof Player player) {
                if (attract && !tame.isTame()) {
                    tame.tame(player);
                    tame.setHealth(Math.min(20, tame.getMaxHealth()));
                } else if (!attract && tame.isTame() && !tame.isOwnedBy(player)) {
                    tame.setOwner(null);
                    tame.setTame(false, true);
                }
            }
            final Vec3 point = attract ? center.position()
                : animal.position().add(animal.position().subtract(center.position()).normalize().scale(12));
            if (!animal.getNavigation().moveTo(point.x, point.y, point.z, 1) && !attract) {
                final BlockPos pos = BlockPos.containing(point);
                if (c.level().hasChunkAt(pos) && c.level().isEmptyBlock(pos) && c.level().isEmptyBlock(pos.above())
                    && !c.level().isEmptyBlock(pos.below())) animal.teleportTo(point.x, point.y, point.z);
            }
            count++;
        }
        return count;
    }

    private static int bats(final BrewImpact c, final BlockPos origin, final boolean full) {
        return FixedBrewEntities.bats(c, origin, (full ? 10 : 1) + c.strength());
    }

    private static int owls(final BrewImpact c, final LivingEntity victim, final boolean full) {
        if (!(c.owner() instanceof Player caster)
            || !BodegaBrewingRules.hasBoundFamiliar(c.level(), caster.blockPosition(), "owl", caster.getUUID())) return 0;
        final int number = (full ? 3 + victim.getRandom().nextInt(2) : 1) + c.strength();
        return FixedBrewEntities.owls(c, victim, number);
    }

    private static int embers(final BrewImpact c, final Vec3 center) {
        int spawned = 0;
        for (int i = 0; i < 3 + c.strength(); i++) {
            final double angle = 2 * Math.PI * i / (3 + c.strength());
            final Vec3 direction = new Vec3(Math.sin(angle), 0.25 + c.level().getRandom().nextDouble(), Math.cos(angle));
            var ember = new SmallFireball(c.level(), center.x, center.y + 0.1, center.z, direction);
            if (c.owner() != null) ember.setOwner(c.owner());
            if (c.level().addFreshEntity(ember)) spawned++;
        }
        return spawned;
    }

    private static int web(final BrewImpact c, final BlockPos center) {
        int count = 0;
        for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (Math.abs(x) + Math.abs(y) + Math.abs(z) > Math.min(c.strength(), 2)) continue;
            final BlockPos pos = center.offset(x, y, z);
            if (c.level().hasChunkAt(pos) && c.level().getBlockState(pos).canBeReplaced()
                && MagicBlockProtection.mayReplace(c.level(), pos, c.owner())
                && c.level().setBlockAndUpdate(pos, Blocks.COBWEB.defaultBlockState())) count++;
        }
        return count;
    }

    private static int landscape(final BrewImpact c, final BlockPos origin, final boolean erode) {
        final ServerLevel level = c.level();
        final int radius = c.blockRadius();
        final Map<Block, Integer> stock = new HashMap<>();
        final Block surface = level.getBlockState(origin).getBlock();
        if (!erode && soil(surface)) stock.put(surface, 16);
        int changed = 0;
        final List<BlockPos> disk = BlockPos.betweenClosedStream(origin.offset(-radius, 0, -radius),
            origin.offset(radius, 0, radius)).filter(p -> p.distSqr(origin) <= radius * radius)
            .map(BlockPos::immutable).toList();
        for (BlockPos column : disk) {
            for (int y = erode ? 0 : 1; y <= (erode ? 0 : 3 + c.strength()); y++) {
                final BlockPos pos = column.above(y);
                if (!canChange(c, pos)) continue;
                final var state = level.getBlockState(pos);
                if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || !state.getFluidState().isEmpty()) continue;
                if (MagicBlockProtection.mayReplace(level, pos, c.owner()) && level.removeBlock(pos, false)) {
                    if (state.is(Blocks.OBSIDIAN)) Block.popResource(level, origin, new ItemStack(Blocks.OBSIDIAN));
                    if (!erode && soil(state.getBlock())) stock.merge(state.getBlock(), 1, Integer::sum);
                    changed++;
                }
            }
        }
        if (!erode) {
            for (BlockPos column : disk) {
                for (int y = 0; y <= 4 + c.strength(); y++) {
                    final BlockPos pos = column.below(y);
                    if (!canChange(c, pos) || !level.getBlockState(pos).canBeReplaced()) break;
                    final var material = stock.entrySet().stream().filter(e -> e.getValue() > 0).findFirst();
                    if (material.isEmpty()) return changed;
                    final var entry = material.orElseThrow();
                    if (!MagicBlockProtection.mayReplace(level, pos, c.owner())) break;
                    if (level.setBlockAndUpdate(pos, entry.getKey().defaultBlockState())) {
                        entry.setValue(entry.getValue() - 1);
                        changed++;
                    }
                }
            }
        }
        return changed;
    }

    private static boolean canChange(final BrewImpact c, final BlockPos pos) {
        return BrewGrowthActions.canEdit(c.level(), pos, c.owner())
            && (!(c.owner() instanceof Player player) || player.mayUseItemAt(pos, Direction.UP, player.getMainHandItem()));
    }

    private static boolean soil(final Block block) {
        return block == Blocks.DIRT || block == Blocks.GRASS_BLOCK || block == Blocks.STONE
            || block == Blocks.SAND || block == Blocks.GRAVEL || block == Blocks.COBBLESTONE;
    }
}
