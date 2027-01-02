package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.brew.BrewRitual;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.EntityPresence;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CustomBrewCloudRuntime {
    private static final String DELIVERY_KEY = "WarlockeryCustomBrewDelivery";
    private static final String DROPLET_KEY = "WarlockeryBrewDroplet";
    private static final String CELLS_KEY = "WarlockeryBrewCells";
    private static final Map<AreaEffectCloud, CustomBrewSpread> SPREAD = new WeakHashMap<>();

    private CustomBrewCloudRuntime() {
    }

    static boolean spawn(
        final ServerLevel level, final CustomBrewFormula formula, final HitResult hit, final @Nullable Entity owner
    ) {
        final BlockPos pos = hit instanceof BlockHitResult block
            ? block.getBlockPos().relative(block.getDirection())
            : hit instanceof EntityHitResult entity ? entity.getEntity().blockPosition() : BlockPos.containing(hit.getLocation());
        if (!level.isLoaded(pos) || !level.getBlockState(pos).canBeReplaced()) {
            return false;
        }
        final AreaEffectCloud cloud = carrier(level, pos, formula, owner);
        if (!level.addFreshEntity(cloud)) {
            cloud.discard();
            return false;
        }
        final CustomBrewSpread field = spread(cloud);
        if (field == null || !field.plant(level, cloud)) {
            cloud.discard();
            return false;
        }
        WarlockeryEntityData.get(cloud).putLongArray(CELLS_KEY, field.save());
        return true;
    }

    /** A continuation owns existing cells, so it must never plant a fresh liquid source. */
    static boolean continueSpread(final ServerLevel level, final AreaEffectCloud source,
                                  final CustomBrewFormula formula, final long[] stored) {
        if (!level.isLoaded(source.blockPosition())) {
            return false;
        }
        final AreaEffectCloud sibling = carrier(level, source.blockPosition(), formula, source.getOwner());
        WarlockeryEntityData.get(sibling).putLongArray(CELLS_KEY, stored);
        // EntityPresence presents a snapshot to tick(), so this carrier starts on its own next pulse.
        if (!level.addFreshEntity(sibling)) {
            sibling.discard();
            return false;
        }
        return true;
    }

    public static boolean drop(final ServerLevel level, final BlockPos sky, final CustomBrewFormula formula) {
        if (!level.isInWorldBounds(sky) || !level.isLoaded(sky) || formula.delivery() != CustomBrewDelivery.LIQUID) {
            return false;
        }
        final AreaEffectCloud cloud = carrier(level, sky, formula, null);
        WarlockeryEntityData.get(cloud).putBoolean(DROPLET_KEY, true);
        cloud.setDuration(1_200);
        if (!level.addFreshEntity(cloud)) {
            cloud.discard();
            return false;
        }
        return true;
    }

    private static AreaEffectCloud carrier(
        final ServerLevel level, final BlockPos pos, final CustomBrewFormula formula, final @Nullable Entity owner
    ) {
        final AreaEffectCloud cloud = new AreaEffectCloud(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        if (owner instanceof LivingEntity living) {
            cloud.setOwner(living);
        }
        cloud.applyComponentsFromItemStack(CustomBrewRuntime.createOutput(formula));
        cloud.setPotionContents(PotionContents.EMPTY);
        cloud.setCustomParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, ARGB.opaque(formula.color())));
        cloud.setRadius(0.5F);
        cloud.setDuration(-1);
        cloud.setWaitTime(formula.delivery().cloudWaitTime());
        mark(cloud, formula.delivery());
        return cloud;
    }

    private static boolean falling(final AreaEffectCloud cloud) {
        return WarlockeryEntityData.get(cloud).getBooleanOr(DROPLET_KEY, false);
    }

    /** Trace the full distance moved each tick so a fast drop cannot tunnel through a floor or mob. */
    private static void fall(final ServerLevel level, final AreaEffectCloud cloud, final CustomBrewFormula formula) {
        final Vec3 from = cloud.position();
        final Vec3 motion = cloud.getDeltaMovement();
        final Vec3 to = from.add(motion);
        final BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cloud));
        final boolean blocked = hit.getType() == HitResult.Type.BLOCK;
        final Vec3 end = blocked ? hit.getLocation() : to;
        LivingEntity target = null;
        double nearest = Double.POSITIVE_INFINITY;
        if (cloud.tickCount >= 5) {
            for (Entity other : level.getEntities(cloud, cloud.getBoundingBox().expandTowards(motion).inflate(1.0),
                entity -> entity.isPickable() && entity.isAlive())) {
                final var entry = other.getBoundingBox().inflate(0.3).clip(from, end);
                if (entry.isPresent() && entry.get().distanceToSqr(from) < nearest) {
                    nearest = entry.get().distanceToSqr(from);
                    target = other instanceof LivingEntity living ? living : null;
                }
            }
        }
        if (blocked || Double.isFinite(nearest)) {
            if (target != null || !Double.isFinite(nearest)) {
                BrewRitual.droplet(level, formula, target != null ? target.blockPosition() : hit.getBlockPos(), target);
            }
            cloud.discard();
        } else if (to.y < level.getMinY()) {
            cloud.discard();
        } else {
            cloud.setPos(to);
            cloud.setDeltaMovement(motion.scale(cloud.isInWater() ? 0.8 : 0.99).add(0.0, -0.03, 0.0));
            level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, ARGB.opaque(formula.color())),
                to.x, to.y, to.z, 1, 0.03, 0.03, 0.03, 0.0);
        }
    }

    private static @Nullable CustomBrewSpread spread(final AreaEffectCloud cloud) {
        return SPREAD.computeIfAbsent(cloud, source -> CustomBrewRuntime.read(source)
            .map(formula -> new CustomBrewSpread(source.blockPosition(), formula,
                WarlockeryEntityData.get(source).getLongArray(CELLS_KEY).orElse(null)))
            .orElse(null));
    }

    public static int dissipate(final ServerLevel level, final BlockPos center, final int radius) {
        int cleared = 0;
        for (AreaEffectCloud cloud : EntityPresence.brewClouds(level)) {
            if (!cloud.isAlive() || !isDelivery(cloud, CustomBrewDelivery.GAS)) {
                continue;
            }
            final CustomBrewSpread spread = spread(cloud);
            if (spread != null) {
                final int removed = spread.clear(level, center, radius);
                if (removed > 0) {
                    final long[] cells = spread.save();
                    if (cells.length == 0) {
                        cloud.discard();
                    } else {
                        WarlockeryEntityData.get(cloud).putLongArray(CELLS_KEY, cells);
                    }
                    cleared += removed;
                }
            }
        }
        return cleared;
    }

    /** The indexed cloud is the saved carrier. Its occupied blocks control exposure and propagation. */
    static void tick(final ServerLevel level) {
        for (AreaEffectCloud cloud : EntityPresence.brewClouds(level)) {
            if (!cloud.isAlive() || cloud.isWaiting() || !level.isPositionEntityTicking(cloud.blockPosition())
                || level.getEntity(cloud.getId()) != cloud) {
                continue;
            }
            final CustomBrewSpread spread = spread(cloud);
            if (spread == null) {
                cloud.discard();
            } else if (falling(cloud)) {
                fall(level, cloud, spread.formula());
            } else if (cloud.tickCount % 5 == 0) {
                if (!spread.advance(level, cloud)) {
                    cloud.discard();
                } else {
                    WarlockeryEntityData.get(cloud).putLongArray(CELLS_KEY, spread.save());
                }
            }
        }
    }

    private static @Nullable AreaEffectCloud carrierAt(
        final ServerLevel level, final BlockPos pos, final CustomBrewDelivery delivery
    ) {
        for (AreaEffectCloud cloud : EntityPresence.brewClouds(level)) {
            if (cloud.isAlive() && isDelivery(cloud, delivery) && !falling(cloud)) {
                final CustomBrewSpread field = spread(cloud);
                if (field != null && field.contains(pos)) {
                    return cloud;
                }
            }
        }
        return null;
    }

    /** Swept block contacts include every cell the target crossed, with a separate roll per cell. */
    public static void touch(
        final Level world, final BlockPos pos, final Entity entity, final CustomBrewDelivery delivery
    ) {
        if (world instanceof ServerLevel level && entity instanceof LivingEntity living && living.isAlive()
            && level.getRandom().nextInt(10) == 4) {
            final AreaEffectCloud cloud = carrierAt(level, pos, delivery);
            if (cloud != null && !cloud.isWaiting()) {
                final CustomBrewSpread field = spread(cloud);
                if (field != null && !field.formula().skipEntities()) {
                    CustomBrewRuntime.applyActions(level, field.formula(), living, cloud, cloud.getOwner(),
                        true, true, Vec3.atLowerCornerOf(pos));
                }
            }
        }
    }

    /** Cull stranded cells after a carrier was destroyed or a neighboring chunk was unloaded. */
    public static void checkCell(
        final ServerLevel level, final BlockPos pos, final BlockState state, final CustomBrewDelivery delivery
    ) {
        if (carrierAt(level, pos, delivery) == null) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        } else {
            level.scheduleTick(pos, state.getBlock(), 40);
        }
    }

    public static void mark(final Entity cloud, final CustomBrewDelivery delivery) {
        WarlockeryEntityData.get(cloud).putString(DELIVERY_KEY, delivery.id());
        if (cloud instanceof AreaEffectCloud area && cloud.level() instanceof ServerLevel level) {
            EntityPresence.updateCloud(level, area);
        }
    }

    public static boolean isLingering(final AreaEffectCloud cloud) {
        return delivery(cloud).filter(CustomBrewDelivery::lingering).isPresent();
    }

    public static boolean isDelivery(final Entity cloud, final CustomBrewDelivery delivery) {
        return delivery.id().equals(WarlockeryEntityData.get(cloud).getStringOr(DELIVERY_KEY, ""));
    }

    private static Optional<CustomBrewDelivery> delivery(final Entity cloud) {
        final var data = WarlockeryEntityData.getIfPresent(cloud);
        return data == null ? Optional.empty() : CustomBrewDelivery.find(data.getStringOr(DELIVERY_KEY, ""));
    }
}
