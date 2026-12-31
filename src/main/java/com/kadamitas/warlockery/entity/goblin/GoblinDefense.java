package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** An adult defends the crew without chasing a monster off a ledge or through a wall. */
final class GoblinDefense {
    private GoblinDefense() {}

    static boolean threat(final LivingEntity candidate) {
        if (!(candidate instanceof Mob mob) || !mob.canBeSeenAsEnemy()
            || mob instanceof GoblinPatronEntity
            || mob instanceof OwnableEntity owned && owned.getOwnerReference() != null
            || CreatureBehaviorState.owner(mob).isPresent()) {
            return false;
        }
        if (mob.getTarget() instanceof GoblinEntity || mob.getTarget() instanceof HobgoblinEntity) {
            return true;
        }
        if (!(mob instanceof Enemy)) return false;
        // A Monster body is also used for civilians and for neutrals such as an idle Enderman.
        if (mob instanceof ArcaneCreature || mob instanceof NeutralMob || mob.is(EntityTypes.PIGLIN)
            || mob.is(EntityTypes.SPIDER) || mob.is(EntityTypes.CAVE_SPIDER)) {
            return mob.isAggressive();
        }
        return true;
    }

    /** Called only when the shared navigation cadence permits a new route. */
    static boolean approach(final GoblinEntity goblin, final ServerLevel level,
                            final LivingEntity target, final double speed) {
        if (walk(goblin, level, target.blockPosition(), speed)) return true;
        if (!(target instanceof RangedAttackMob)) return false;
        // If an archer has no safe approach, step behind adjacent cover and retry on a later scan.
        final BlockPos origin = goblin.blockPosition();
        for (final Direction direction : Direction.Plane.HORIZONTAL) {
            final BlockPos side = origin.relative(direction);
            if (!level.isLoaded(side) || !level.getWorldBorder().isWithinBounds(side)
                || !level.isEmptyBlock(side) || !level.isEmptyBlock(side.above())
                || !level.getBlockState(side.below()).isFaceSturdy(level, side.below(), Direction.UP)) continue;
            final Vec3 eye = Vec3.atBottomCenterOf(side).add(0, goblin.getEyeHeight(), 0);
            if (level.clip(new ClipContext(target.getEyePosition(), eye, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, target)).getType() == HitResult.Type.BLOCK) {
                return walk(goblin, level, side, speed);
            }
        }
        return false;
    }

    static boolean walk(final AbstractGoblinMerchantEntity goblin, final ServerLevel level,
                                final BlockPos destination, final double speed) {
        final var navigation = goblin.getNavigation();
        final var path = navigation.createPath(destination, 0);
        if (path == null || !path.canReach() || path.isDone()) return false;
        // Vanilla pathfinding permits several blocks of controlled fall. Quarry floors move,
        // so permit at most one step down and require solid footing along the whole route.
        int y = goblin.blockPosition().getY();
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            final BlockPos step = path.getNodePos(i);
            if (step.getY() < y - 1 || !level.isLoaded(step) || !level.getWorldBorder().isWithinBounds(step)
                || !level.getFluidState(step).isEmpty()
                || level.getBlockState(step.below()).getCollisionShape(level, step.below()).isEmpty()) {
                return false;
            }
            y = step.getY();
        }
        return navigation.moveTo(path, speed);
    }
}
