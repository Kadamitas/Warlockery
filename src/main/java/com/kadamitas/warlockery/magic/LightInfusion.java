package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.entity.SentinelBarrierBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.jspecify.annotations.Nullable;

final class LightInfusion {
    private static final Identifier SPEED = Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "bend_light");
    private static final Map<ServerPlayer, Boolean> HOLDING = new WeakHashMap<>();

    private LightInfusion() {
    }

    static void hold(final ServerPlayer player, final int elapsed) {
        HOLDING.putIfAbsent(player, false);
        final var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        final double bonus = player.isInWater() ? 0.1 : player.onGround() ? 0.65 : 0;
        if (speed != null) {
            final var current = speed.getModifier(SPEED);
            if (current == null || current.amount() != bonus) {
                if (current != null) speed.removeModifier(SPEED);
                if (bonus > 0) speed.addTransientModifier(new AttributeModifier(SPEED, bonus,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        if (elapsed < 30 || elapsed % 30 != 0) return;
        if (!MagicPathState.spend(player, MagicPath.LIGHT, 1)) {
            stop(player);
            player.stopUsingItem();
            return;
        }
        final var prior = player.getEffect(MobEffects.INVISIBILITY);
        if (prior == null || prior.getDuration() <= 30 && prior.getDuration() >= 0 && prior.getAmplifier() == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, true, false));
            HOLDING.put(player, true);
        }
        for (final Mob pursuer : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(20, 0, 20),
            mob -> mob.getTarget() == player && mob.distanceToSqr(player) <= 400)) {
            pursuer.setTarget(null);
            pursuer.setLastHurtByMob(null);
            pursuer.getNavigation().stop();
        }
    }

    static void checkHeld(final ServerPlayer player) {
        if (HOLDING.containsKey(player) && (!player.isUsingItem()
            || !player.getUseItem().is(ModItems.ALL.get("arcane_focus").get())
            || MagicPathState.selected(player).orElse(null) != MagicPath.LIGHT)) stop(player);
    }

    static void stop(final ServerPlayer player) {
        final Boolean own = HOLDING.remove(player);
        if (own == null) return;
        final var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(SPEED);
        final var invisibility = player.getEffect(MobEffects.INVISIBILITY);
        if (own && invisibility != null && invisibility.isAmbient() && invisibility.getDuration() >= 0
            && invisibility.getDuration() <= 30 && invisibility.getAmplifier() == 0) {
            player.removeEffect(MobEffects.INVISIBILITY);
        }
    }

    static InteractionResult wall(final ServerPlayer player, final BlockPos hit, final Direction face) {
        return MagicPathRuntime.cast(player, MagicPath.LIGHT, 3, () -> {
            final ServerLevel level = (ServerLevel) player.level();
            int placed = 0;
            if (face == Direction.UP) {
                for (final BlockPos pos : MagicConstructData.wall(hit.above(), player.getDirection())) {
                    if (barrier(level, player, pos, player)) placed++;
                }
            } else {
                for (int distance = 1; distance < 16; distance++) {
                    if (!barrier(level, player, hit.relative(face, distance), null)) break;
                    placed++;
                }
            }
            return placed > 0;
        });
    }

    static InteractionResult prison(final ServerPlayer player, final LivingEntity target, final boolean inPlace) {
        return MagicPathRuntime.cast(player, MagicPath.LIGHT, inPlace ? 3 : 5, () -> {
            if (!InfusionAim.hostileTarget(player, target)) return false;
            final ServerLevel level = (ServerLevel) player.level();
            final BlockPos center = target.blockPosition().above(inPlace ? 0 : 4);
            if (!inPlace) {
                for (int height = 0; height < 3; height++) {
                    final BlockPos cell = center.above(height);
                    if (!level.isEmptyBlock(cell)) return false;
                    for (final Direction side : Direction.Plane.HORIZONTAL) {
                        if (!level.isEmptyBlock(cell.relative(side))) return false;
                    }
                }
                if (!level.noCollision(target, target.getBoundingBox().move(0, 4, 0))) return false;
            }
            final ServerPlayer owner = inPlace ? player : null;
            int placed = 0;
            // Radius two has twelve edge cells and a filled disk of twenty-one.
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    final int squared = x * x + z * z;
                    if (squared > 5) continue;
                    if (squared >= 4) {
                        for (int y = 0; y < 3; y++) {
                            if (barrier(level, player, center.offset(x, y, z), owner)) placed++;
                        }
                    }
                    if ((!inPlace || squared <= 1) && barrier(level, player, center.offset(x, -1, z), owner)) placed++;
                    if (barrier(level, player, center.offset(x, 3, z), owner)) placed++;
                }
            }
            if (placed == 0) return false;
            if (!inPlace) {
                target.teleportTo(target.getX(), target.getY() + 4, target.getZ());
                target.resetFallDistance();
            }
            return true;
        });
    }

    private static boolean barrier(final ServerLevel level, final ServerPlayer caster, final BlockPos pos,
        final @Nullable ServerPlayer owner) {
        if (!level.isLoaded(pos)) return false;
        if (level.getBlockEntity(pos) instanceof SentinelBarrierBlockEntity previous) {
            if (previous.isWard() || !previous.belongsTo(caster)) return false;
            previous.renew(owner);
            return true;
        }
        if (!level.getBlockState(pos).canBeReplaced() || !MagicBlockProtection.mayReplace(level, pos, caster)
            || !level.setBlockAndUpdate(pos, ModBlocks.ALL.get("barrier").get().defaultBlockState())) return false;
        if (level.getBlockEntity(pos) instanceof SentinelBarrierBlockEntity barrier) {
            barrier.renew(owner);
            return true;
        }
        return false;
    }
}
