package com.kadamitas.warlockery.block.fetish;

import com.kadamitas.warlockery.block.StatueWardData;
import com.kadamitas.warlockery.block.WarlockLadderBlock;
import com.kadamitas.warlockery.block.WarlockCompatibilityTags;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.ritual.ManifestationRuntime;
import com.kadamitas.warlockery.entity.guardian.IronboundSentinelEntity;
import com.kadamitas.warlockery.entity.spirit.SpectreEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class FetishRuntime {
    private static final String SENTINEL = "WarlockeryFetishSentinel";
    private static final String EXPIRATION = "WarlockeryFetishExpiration";

    private FetishRuntime() {
    }

    public static boolean tick(final ServerLevel level, final BlockPos center, final FetishMode mode) {
        return tick(level, center, mode, false);
    }

    public static boolean tick(
        final ServerLevel level,
        final BlockPos center,
        final FetishMode mode,
        final boolean silentAlarm
    ) {
        return pulse(level, center, mode, silentAlarm).alarm();
    }

    public record Pulse(boolean alarm, int delay) {}

    public static Pulse pulse(
        final ServerLevel level, final BlockPos center, final FetishMode mode, final boolean silentAlarm
    ) {
        final double radius = switch (mode) {
            case SHRIEKING -> 16;
            case DISORIENTATION, GHOST_WALKING, SENTINEL -> 8;
            default -> FetishMode.RADIUS;
        };
        final AABB area = AABB.ofSize(Vec3.atCenterOf(center), 2 * radius, 2 * radius, 2 * radius);
        int delay = FetishMode.TICK_INTERVAL;
        final var detection = mode == FetishMode.VOODOO_PROTECTION
            ? new FetishWatch.Detection(false, List.of()) : FetishWatch.detect(level, center, area, mode);
        final List<LivingEntity> threats = detection.targets();
        // Old saves can still contain the original temporary golems.
        expireLegacySentinels(level, area);
        switch (mode) {
            case DISORIENTATION -> disorient(center, threats);
            case GHOST_WALKING -> {
                for (final LivingEntity visitor : threats) {
                    if (visitor instanceof ServerPlayer ghost) ManifestationRuntime.pauseNextDeduction(ghost);
                }
            }
            case SENTINEL -> {
                if (summonSpectres(level, threats)) delay = FetishMode.SPECTRE_LIFETIME;
            }
            case IRON_SENTINEL -> {
                if (!threats.isEmpty() && summonIron(level, center, area)) delay = FetishMode.SENTINEL_LIFETIME;
            }
            case SHRIEKING -> shriek(level, center, detection.triggered() && !silentAlarm);
            case VOODOO_PROTECTION -> level.sendParticles(
                ParticleTypes.ENCHANT,
                center.getX() + 0.5,
                center.getY() + 1.0,
                center.getZ() + 0.5,
                3,
                0.4,
                0.5,
                0.4,
                0.01
            );
        }
        return new Pulse(mode == FetishMode.SHRIEKING && detection.triggered(), delay);
    }

    public static boolean protects(final LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return false;
        }
        final BlockPos center = target.blockPosition();
        return StatueWardData.get(level).protectsHex(center) || nearbyProtection(level, center, FetishMode.RADIUS);
    }

    public static boolean enhancesDolls(final LivingEntity target) {
        return target.level() instanceof ServerLevel level && nearbyProtection(level, target.blockPosition(), 16);
    }

    private static boolean nearbyProtection(final ServerLevel level, final BlockPos center, final int radius) {
        return BlockPos.betweenClosedStream(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))
            .filter(pos -> pos.distSqr(center) <= radius * radius)
            .filter(level::isLoaded)
            .map(level::getBlockState)
            .anyMatch(state -> state.getBlock() instanceof FetishBlock
                && state.getValue(FetishBlock.BOUND)
                && state.getValue(FetishBlock.ENABLED)
                && state.getValue(FetishBlock.MODE) == FetishMode.VOODOO_PROTECTION
                || WarlockLadderBlock.isActiveProtection(state));
    }

    public static int attractZombies(final ServerLevel level, final BlockPos center) {
        final Vec3 origin = Vec3.atCenterOf(center);
        final List<Zombie> attracted = level.getEntitiesOfClass(
            Zombie.class,
            new AABB(center).inflate(24.0),
            zombie -> zombie.isAlive() && zombie.distanceToSqr(origin) <= 24.0 * 24.0
        );
        attracted.forEach(zombie -> {
            if (zombie.getTarget() == null) {
                zombie.getNavigation().moveTo(
                    center.getX() + 0.5,
                    center.getY(),
                    center.getZ() + 0.5,
                    1.0
                );
            }
        });
        return attracted.size();
    }

    static boolean eligible(final LivingEntity entity) {
        return entity.isAlive() && !entity.isSpectator()
            && !(entity instanceof Player player && player.getAbilities().invulnerable)
            && !(entity instanceof SpectreEntity)
            && !(entity instanceof IronboundSentinelEntity sentinel && sentinel.isRitualGuard())
            && !entity.typeHolder().is(WarlockCompatibilityTags.FETISH_IMMUNE);
    }

    static boolean isThreat(final LivingEntity entity) {
        final boolean threateningMob = entity instanceof Mob mob
            && mob.getType().getCategory() == MobCategory.MONSTER;
        final boolean threateningPlayer = entity instanceof Player player && FetishMode.isPlayerThreat(
            !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty(),
            !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                || !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
                || !player.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
                || !player.getItemBySlot(EquipmentSlot.FEET).isEmpty()
        );
        return threateningMob || threateningPlayer;
    }

    private static void disorient(final BlockPos center, final List<LivingEntity> threats) {
        for (final LivingEntity entity : threats) {
            if (entity instanceof ServerPlayer player && isThreat(player)) {
                final float away = (float) Math.toDegrees(Math.atan2(player.getZ() - center.getZ() - 0.5,
                    player.getX() - center.getX() - 0.5)) - 90.0F;
                if (Math.abs(Mth.wrapDegrees(player.getYRot() - away)) > 135.0F) {
                    player.forceSetRotation(away, false, player.getXRot(), false);
                }
            } else if (entity instanceof Mob mob && mob.getMaxHealth() < 50.0F) {
                mob.getNavigation().stop();
                mob.setTarget(null);
                mob.setLastHurtByMob(null);
                if (threats.size() < 2) continue;
                final int start = mob.getRandom().nextInt(threats.size());
                for (int offset = 0; offset < threats.size(); ++offset) {
                    final LivingEntity other = threats.get((start + offset) % threats.size());
                    if (other != mob && mob.canAttack(other) && !mob.isAlliedTo(other)) {
                        mob.setTarget(other);
                        break;
                    }
                }
            }
        }
    }

    private static boolean summonSpectres(final ServerLevel level, final List<LivingEntity> threats) {
        boolean summoned = false;
        for (final LivingEntity target : threats) {
            for (int i = 0; i < (threats.size() == 1 ? 2 : 1); i++) {
                if (!(ModEntities.ALL.get("spectre").get().create(level, EntitySpawnReason.EVENT)
                    instanceof SpectreEntity ghost)) continue;
                if (!place(level, ghost, target.blockPosition(), i * 4)) continue;
                ghost.defendAgainst(target, level.getGameTime() + FetishMode.SPECTRE_LIFETIME);
                summoned |= level.addFreshEntity(ghost);
            }
        }
        return summoned;
    }

    private static boolean summonIron(final ServerLevel level, final BlockPos center, final AABB area) {
        if (BoundedEntityQuery.any(level, IronboundSentinelEntity.class, area,
            keeper -> keeper.isAlive() && keeper.isFetishGuard())) return false;
        if (!(ModEntities.ALL.get("ironbound_sentinel").get().create(level, EntitySpawnReason.EVENT)
            instanceof IronboundSentinelEntity keeper) || !place(level, keeper, center, 0)) return false;
        keeper.guardFetish(keeper.blockPosition(), level.getGameTime() + FetishMode.SENTINEL_LIFETIME);
        return level.addFreshEntity(keeper);
    }

    private static boolean place(final ServerLevel level, final Mob defender, final BlockPos origin, final int start) {
        for (int dy : new int[]{0, 1, -1}) {
            for (int i = 0; i < 8; i++) {
                final int side = (i + start) % 8;
                final int x = switch (side) { case 0, 1, 7 -> 1; case 3, 4, 5 -> -1; default -> 0; };
                final int z = switch (side) { case 1, 2, 3 -> 1; case 5, 6, 7 -> -1; default -> 0; };
                final int radius = defender instanceof IronboundSentinelEntity ? 2 : 1;
                final BlockPos pos = origin.offset(x * radius, dy, z * radius);
                if (!level.isLoaded(pos) || !level.isInWorldBounds(pos)
                    || !level.getWorldBorder().isWithinBounds(pos)) continue;
                if (defender instanceof IronboundSentinelEntity
                    && !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)) continue;
                defender.setPos(Vec3.atBottomCenterOf(pos));
                if (level.noCollision(defender) && level.isUnobstructed(defender)) return true;
            }
        }
        return false;
    }

    public static boolean isLegacySentinel(final IronGolem golem) {
        return WarlockeryEntityData.get(golem).getBooleanOr(SENTINEL, false);
    }

    private static void expireLegacySentinels(final ServerLevel level, final AABB area) {
        for (final IronGolem golem : level.getEntitiesOfClass(IronGolem.class, area, FetishRuntime::isLegacySentinel)) {
            if (level.getGameTime() >= WarlockeryEntityData.get(golem).getLongOr(EXPIRATION, 0L)) golem.discard();
        }
    }

    private static void shriek(final ServerLevel level, final BlockPos center, final boolean alarm) {
        if (!alarm) {
            return;
        }
        level.playSound(
            null,
            center,
            SoundEvents.SCULK_SHRIEKER_SHRIEK,
            SoundSource.BLOCKS,
            0.8F,
            1.2F
        );
    }
}
