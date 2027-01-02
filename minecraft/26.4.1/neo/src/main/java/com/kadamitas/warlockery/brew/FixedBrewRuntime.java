package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MirrorDisguise;
import com.kadamitas.warlockery.brew.BrewRuntime.ImpactResult;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Fixed bottles use the struck face or victim, independently of custom formula modifiers. */
final class FixedBrewRuntime {
    private FixedBrewRuntime() {
    }

    static @Nullable ImpactResult apply(final String id, final BrewImpact c) {
        return switch (id) {
            case "vines" -> FixedBrewPlants.vines(c);
            case "webs" -> FixedBrewPlants.webs(c);
            case "thorns" -> FixedBrewPlants.thorns(c);
            case "sprouting" -> FixedBrewPlants.sprout(c);
            case "ink", "bats", "wasting", "frogs_tongue", "cursed_leaping", "revealing" ->
                FixedBrewEntities.affect(c, id);
            case "raising" -> FixedBrewEntities.raise(c);
            case "bodega" -> FixedBrewEntities.owls(c);
            case "love" -> FixedBrewEntities.love(c);
            case "infection" -> FixedBrewEntities.infect(c);
            case "substitution" -> FixedBrewTerrain.substitute(c);
            case "erosion" -> FixedBrewTerrain.erode(c);
            case "frost" -> FixedBrewTerrain.freeze(c);
            case "flowing_spirit", "hollow_tears" -> FixedBrewTerrain.pour(c, id);
            case "solidify_stone", "solidify_sand", "solidify_dirt", "solidify_sandstone", "solidify_erosion" ->
                FixedBrewTerrain.solidify(c, id);
            case "grotesque", "depths", "sleeping", "combustion", "combustion_2", "combustion_3",
                 "combustion_4", "endless_water" -> ImpactResult.ZERO;
            default -> null;
        };
    }

    static boolean refundsOnFailure(final String id) {
        return switch (id) {
            case "vines", "thorns", "sprouting", "raising", "bodega", "infection", "substitution", "erosion",
                 "frost", "solidify_stone", "solidify_sand", "solidify_dirt", "solidify_sandstone", "solidify_erosion" -> true;
            default -> false;
        };
    }

    static boolean drink(final String id) {
        return id.equals("sleeping") || id.equals("grotesque") || id.equals("depths");
    }

    static void tick(final ServerLevel level, final LivingEntity target) {
        FixedBrewDrinks.tick(level, target);
    }

    static @Nullable Entity victim(final BrewImpact c) {
        return c.hit() instanceof EntityHitResult hit ? hit.getEntity() : c.target();
    }

    static @Nullable BlockHitResult block(final BrewImpact c) {
        if (victim(c) != null || c.hit() != null && c.hit().getType() != HitResult.Type.BLOCK) {
            return null;
        }
        return c.hit() instanceof BlockHitResult hit ? hit
            : new BlockHitResult(c.center(), Direction.UP, c.blockCenter(), false);
    }

    static BlockPos placement(final BrewImpact c) {
        final Entity victim = victim(c);
        if (victim != null) {
            return victim.blockPosition();
        }
        final BlockHitResult hit = block(c);
        if (hit == null) {
            return c.blockCenter();
        }
        final BlockPos base = hit.getBlockPos();
        return hit.getDirection() == Direction.UP && !FixedBrewTerrain.solid(c.level().getBlockState(base))
            ? base : base.relative(hit.getDirection());
    }

    static boolean enhanced(final BrewImpact c) {
        return c.owner() instanceof Player owner
            && EntityPresence.hasActiveFamiliar(owner, ModEntities.ALL.get("toad").get());
    }

    static void reveal(final LivingEntity target) {
        target.removeEffect(MobEffects.INVISIBILITY);
        if (target instanceof Player player) {
            player.setInvisible(false);
            if (MirrorDisguise.clear(player)) {
                if (player.level() instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY(0.5), player.getZ(),
                        16, 0.5, 1.0, 0.5, 0.02);
                    server.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.5F);
                }
            }
        } else if (target.entityTags().contains(BrewAdvancedStatus.RAISED)
            || target.getType() == ModEntities.ALL.get("corpse").get()
            || target.typeHolder().is(WarlockeryTags.EntityTypes.SPECTRAL)) {
            target.setInvisible(false);
        }
    }

    static List<LivingEntity> targets(final BrewImpact c, final Vec3 point, final int radius, final boolean reveal) {
        final AABB box = AABB.ofSize(point, 0.25, 0.25, 0.25).inflate(radius, reveal ? radius : 2.0, radius);
        return c.level().getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && (reveal
            ? e.distanceToSqr(point) <= radius * radius : e.distanceToSqr(point) < radius * radius));
    }

    // Accepted impacts can leave a surface unchanged, e.g. one isolated cell of Hollow Tears.
    static ImpactResult accepted(final int blocks) {
        return blocks == 0 ? ImpactResult.event() : ImpactResult.blocks(blocks);
    }
}
