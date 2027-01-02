package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.util.BlockSupport;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class BrewAdvancedActions {
    private BrewAdvancedActions() {
    }

    static ImpactResult apply(final BrewBehavior action, final BrewImpact c) {
        return switch (action) {
            case BLIGHT -> BrewAdvancedTerrain.blight(c);
            case RANDOM_TELEPORT -> teleport(c);
            case TRANSPOSE_ORES -> BrewAdvancedTerrain.transposeOres(c);
            case RAISE_DEAD -> raiseDead(c);
            case RAISE_LAND -> BrewAdvancedTerrain.raiseLand(c);
            case HARM_DEMONS -> demonbane(c);
            case ICE_SHELL -> BrewAdvancedTerrain.iceShell(c);
            case INFERNO -> inferno(c);
            case EXPLODE -> blast(c);
            case SUMMON_POISON_TOADS -> poisonToad(c);
            case ICE_WORLD -> BrewAdvancedTerrain.iceWorld(c);
            case DRAIN_RESERVES -> drain(c);
            case FORTUNE -> mark(c, BrewMarkerKind.FORTUNE);
            case EXTEND_EFFECTS -> BrewEffectTransfer.extend(c);
            case STEAL_BENEFICIAL -> BrewEffectTransfer.steal(c);
            case SHIFT_SEASONS -> BrewAdvancedTerrain.shiftSeasons(c);
            case SPREAD_HARMFUL -> BrewEffectTransfer.spread(c);
            case DARKNESS_PREY -> mark(c, BrewMarkerKind.GRUES_PREY);
            case APPLY_SUNLIGHT_CURSE -> mark(c, BrewMarkerKind.SUNLIGHT_CURSE);
            case APPLY_REINCARNATE -> mark(c, BrewMarkerKind.REINCARNATE);
            default -> throw new IllegalArgumentException("Unsupported advanced brew action " + action);
        };
    }

    static void tick(final ServerLevel level, final LivingEntity target) {
        BrewAdvancedStatus.tick(level, target);
    }

    static float damage(final LivingEntity target, final DamageSource source, final float amount) {
        return BrewAdvancedStatus.damage(target, source, amount);
    }

    static void reincarnate(final ServerLevel level, final LivingEntity target, final @Nullable DamageSource source) {
        BrewAdvancedStatus.reincarnate(level, target, source);
    }

    private static ImpactResult mark(final BrewImpact c, final BrewMarkerKind kind) {
        int count = 0;
        for (LivingEntity target : c.targets()) {
            if (c.duration(target, kind.defaultDuration()) > 0 && !BrewMarkerState.apply(target, kind, c).isEmpty()) {
                count++;
            }
        }
        return ImpactResult.entities(count);
    }

    private static ImpactResult teleport(final BrewImpact c) {
        if (c.ritualCallback()) {
            return BrewRitualTranspose.apply(c);
        }
        int moved = 0;
        final int range = 10 * (1 + c.strength());
        final var random = c.level().getRandom();
        for (LivingEntity target : c.targets()) {
            if (BrewMarkerState.isActive(target, BrewMarkerKind.ENDER_INHIBITION)
                && BrewMarkerState.strength(target, BrewMarkerKind.ENDER_INHIBITION) >= c.strength()) {
                continue;
            }
            int x = c.blockCenter().getX();
            int z = c.blockCenter().getZ();
            int y = c.blockCenter().getY();
            for (int retry = 0; retry < 3; retry++) {
                x += random.nextInt(2 * range) - range;
                z += random.nextInt(2 * range) - range;
                BlockPos floor = new BlockPos(x, y, z);
                if (!c.level().isLoaded(floor) || !c.level().getWorldBorder().isWithinBounds(floor)) {
                    continue;
                }
                final int ceiling = Math.min(y + 64, c.level().getMaxY() - 2);
                while (floor.getY() > c.level().getMinY() && !c.level().getBlockState(floor).isSolidRender()) {
                    floor = floor.below();
                }
                while (floor.getY() < ceiling && (!c.level().getBlockState(floor).isSolidRender()
                    || c.level().getBlockState(floor).is(Blocks.BEDROCK) || !c.level().isEmptyBlock(floor.above())
                    || !c.level().isEmptyBlock(floor.above(2)) || !c.level().isEmptyBlock(floor.above(3)))) {
                    floor = floor.above();
                }
                y = floor.getY();
                if (y < ceiling && target.randomTeleport(x + 0.5, y + 1, z + 0.5, true, BlockSupport.NO_ADDITIONAL_TELEPORT_AVOIDANCE)) {
                    moved++;
                    break;
                }
            }
        }
        return ImpactResult.entities(moved);
    }

    private static ImpactResult drain(final BrewImpact c) {
        int count = 0;
        for (LivingEntity target : c.targets()) {
            final float fraction = 0.25F * (1 + c.strength()) * c.scale(target);
            if (fraction <= 0) {
                continue;
            }
            boolean changed = false;
            if (target instanceof Player player) {
                final var selected = MagicPathState.selected(player);
                if (selected.isPresent()) {
                    final var path = selected.orElseThrow();
                    final int amount = Math.min(MagicPathState.reserve(player, path),
                        Math.max(1, (int) (path.maximumReserve() * fraction)));
                    changed = amount > 0 && MagicPathState.spend(player, path, amount);
                }
            }
            if (BrewMagicCompatibility.drain(target, fraction) || changed) {
                count++;
            }
        }
        return ImpactResult.entities(count);
    }

    private static ImpactResult demonbane(final BrewImpact c) {
        final int rank = Math.min(c.strength(), c.uncappedDamage() ? 3 : 1);
        final DamageSource damage = c.owner() != null && c.directSource() != null
            ? c.level().damageSources().indirectMagic(c.directSource(), c.owner()) : c.level().damageSources().magic();
        int count = 0;
        for (LivingEntity target : c.targets()) {
            final boolean demon = BrewTargeting.matches(target, BrewTargeting.Target.DEMON)
                || target instanceof ArcaneCreature creature && creature.creatureKind().isDemonic()
                || target.getType() == EntityTypes.GHAST || target.getType() == EntityTypes.BLAZE
                || target.getType() == EntityTypes.MAGMA_CUBE || target.getType() == EntityTypes.WITHER;
            final boolean archfiend = target instanceof ArcaneCreature creature
                && creature.creatureKind() == ArcaneCreature.CreatureKind.EMBERHORN_ARCHFIEND;
            int amount = (int) Math.ceil(((demon ? 10 : 3) << rank) * c.scale(target));
            if (archfiend) {
                if (target.getHealth() >= target.getMaxHealth() * 0.4F) {
                    continue;
                }
                final boolean enlarged = BrewMarkerState.isActive(target, BrewMarkerKind.RESIZING)
                    && BrewMarkerState.strength(target, BrewMarkerKind.RESIZING) >= 2;
                amount = Math.min(amount, enlarged ? 8 : 15);
            }
            if (amount > 0 && target.hurtServer(c.level(), archfiend ? c.level().damageSources().magic() : damage, amount)) {
                count++;
            }
        }
        return ImpactResult.entities(count);
    }

    private static ImpactResult inferno(final BrewImpact c) {
        if (c.ritualCallback() && !c.skipBlocks()) {
            final BlockPos center = c.blockCenter();
            for (BlockPos plane : List.of(center, center.above())) {
                if (CauldronChalkCircles.inspect(c.level(), plane).medium().kind() != CauldronChalkCircles.RingKind.INFERNAL) {
                    continue;
                }
                final BlockPos at = c.level().getBlockState(plane).getCollisionShape(c.level(), plane).isEmpty()
                    ? plane : plane.above();
                if (!c.level().isEmptyBlock(at.above())
                    || c.owner() != null && !c.level().mayInteract(c.owner(), at)) {
                    return ImpactResult.ZERO;
                }
                final Entity demon = ModEntities.ALL.get("demon").get().spawn(c.level(), at, EntitySpawnReason.TRIGGERED);
                if (demon == null) {
                    return ImpactResult.ZERO;
                }
                c.level().sendParticles(ParticleTypes.FLAME, demon.getX(), demon.getY() + 1, demon.getZ(),
                    24, 0.45, 0.75, 0.45, 0.04);
                return new ImpactResult(1, 0, 1);
            }
        }
        return c.ritualCallback() && !c.skipBlocks() ? ImpactResult.ZERO : mark(c, BrewMarkerKind.INFERNO);
    }

    private static ImpactResult blast(final BrewImpact c) {
        int count = 0;
        final List<LivingEntity> targets = c.targets();
        if (!c.skipBlocks()) {
            final Vec3 point = c.hit() instanceof BlockHitResult block
                ? Vec3.atCenterOf(block.getBlockPos().relative(block.getDirection())) : c.center();
            explode(c, point);
            count++;
        }
        for (LivingEntity target : targets) {
            final float scale = c.scale(target);
            if (scale == 1.0F || c.level().getRandom().nextFloat() < scale * 0.2F) {
                explode(c, target.position());
                count++;
            }
        }
        return new ImpactResult(0, 0, count);
    }

    private static void explode(final BrewImpact c, final Vec3 point) {
        BrewExplosion.detonate(c.level(), c.owner(), c.owner(), point, c.strength(),
            c.skipBlocks() ? Level.ExplosionInteraction.NONE : Level.ExplosionInteraction.BLOCK);
    }

    private static ImpactResult poisonToad(final BrewImpact c) {
        int count = 0;
        final List<LivingEntity> targets = c.targets();
        if (!c.skipBlocks() && spawnToad(c, Vec3.atCenterOf(c.blockCenter().above(2)))) {
            count++;
        }
        for (LivingEntity target : targets) {
            final float scale = c.scale(target);
            if ((!target.typeHolder().is(WarlockeryTags.EntityTypes.HEX_TOADS) && scale == 1.0F
                || c.level().getRandom().nextFloat() < scale * 0.2F)
                && spawnToad(c, target.position().add(0, target.getBbHeight() + 1.0, 0))) {
                count++;
            }
        }
        return new ImpactResult(count, 0, count);
    }

    private static boolean spawnToad(final BrewImpact c, final Vec3 pos) {
        final Entity toad = ModEntities.ALL.get("toad").get().create(c.level(), EntitySpawnReason.EVENT);
        if (!(toad instanceof LivingEntity living)) {
            return false;
        }
        living.snapTo(pos.x, pos.y, pos.z);
        BrewMarkerState.poisonToad(living, 60 + 40 * c.strength(), c.strength());
        return c.level().addFreshEntity(living);
    }

    private static ImpactResult raiseDead(final BrewImpact c) {
        if (c.skipBlocks()) {
            return ImpactResult.ZERO;
        }
        final BlockPos origin = c.hit() instanceof BlockHitResult block
            ? block.getBlockPos().relative(block.getDirection()) : c.blockCenter();
        final var random = c.level().getRandom();
        int count = spawnUndead(c, origin) ? 1 : 0;
        final int extra = c.ritual() ? 0 : Math.min(3, c.strength());
        for (int rank = 1; rank <= extra; rank++) {
            if (random.nextFloat() >= c.strength() * (rank == 1 ? 0.5F : 0.25F)) {
                continue;
            }
            final BlockPos column = origin.offset(random.nextInt(6) - 2, 0, random.nextInt(6) - 2);
            for (int dy = 6; dy >= -6; dy--) {
                final BlockPos at = column.above(dy);
                if (c.level().getBlockState(at.below()).isSolidRender() && c.level().isEmptyBlock(at)) {
                    if (spawnUndead(c, at)) {
                        count++;
                    }
                    break;
                }
            }
        }
        return new ImpactResult(count, 0, count);
    }

    private static boolean spawnUndead(final BrewImpact c, final BlockPos pos) {
        final float roll = c.level().getRandom().nextFloat();
        final EntityType<? extends Mob> type = roll < 0.6F ? EntityTypes.ZOMBIE
            : roll < 0.97F ? EntityTypes.SKELETON : EntityTypes.ZOMBIFIED_PIGLIN;
        final Mob undead = type.spawn(c.level(), pos, EntitySpawnReason.EVENT);
        if (undead == null) {
            return false;
        }
        undead.setPersistenceRequired();
        undead.setCanPickUpLoot(false);
        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            undead.setDropChance(slot, 0.0F);
        }
        undead.addTag(BrewAdvancedStatus.RAISED);
        if (c.ritual()) {
            undead.addTag(BrewAdvancedStatus.MORTAL_COIL + (c.level().getGameTime() + 200L * (1 + c.strength())));
        }
        if (c.owner() instanceof LivingEntity raiser) {
            CreatureBehaviorState.bind(undead, raiser.getUUID());
        }
        return true;
    }
}
