package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class FixedBrewDrinks {
    static final Consumable DRINK = Consumable.builder().consumeSeconds(1.6F)
        .animation(ItemUseAnimation.DRINK).sound(SoundEvents.GENERIC_DRINK).hasConsumeParticles(false).build();
    static final String OWL_LIFETIME = "WarlockeryBodegaLifetime";
    private static final String DEPTHS = "WarlockeryFixedDepths";
    private static final String GROTESQUE = "WarlockeryFixedGrotesque";

    private FixedBrewDrinks() {
    }

    static boolean drink(final ServerPlayer player, final String id) {
        switch (id) {
            case "depths" -> WarlockeryEntityData.get(player).putInt(DEPTHS, 300);
            case "grotesque" -> WarlockeryEntityData.get(player).putInt(GROTESQUE, 1_200);
            case "sleeping" -> {
                if (player.level().dimension().equals(Level.OVERWORLD) && !SpiritWorldRuntime.isDreaming(player)) {
                    return SpiritWorldRuntime.enterFromFixedBrew(player).entered();
                }
            }
            default -> { }
        }
        return false;
    }

    static void tick(final ServerLevel level, final LivingEntity target) {
        if (target.getType() == com.kadamitas.warlockery.registry.ModEntities.ALL.get("owl").get()) {
            final CompoundTag data = WarlockeryEntityData.get(target);
            if (data.contains(OWL_LIFETIME) && decrement(data, OWL_LIFETIME)) {
                target.discard();
            }
        }
        if (!(target instanceof ServerPlayer player) || level.getGameTime() % 4 != 0) {
            return;
        }
        final CompoundTag data = WarlockeryEntityData.get(player);
        if (data.contains(GROTESQUE)) {
            repel(level, player);
            decrement(data, GROTESQUE);
        }
        if (level.getGameTime() % 20 == 0 && data.contains(DEPTHS)) {
            if (!player.hasEffect(MobEffects.WATER_BREATHING)) {
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 6_000));
            }
            if (player.isUnderWater()) {
                player.removeEffect(MobEffects.WITHER);
            } else if (!player.hasEffect(MobEffects.WITHER)) {
                player.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));
            }
            if (decrement(data, DEPTHS)) {
                player.removeEffect(MobEffects.WATER_BREATHING);
                player.removeEffect(MobEffects.POISON);
            }
        }
    }

    private static boolean decrement(final CompoundTag data, final String key) {
        final int remaining = data.getIntOr(key, 0) - 1;
        if (remaining <= 0) {
            data.remove(key);
            return true;
        }
        data.putInt(key, remaining);
        return false;
    }

    private static void repel(final ServerLevel level, final ServerPlayer player) {
        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(4))) {
            final Vec3 delta = mob.position().subtract(player.position());
            final double squared = delta.lengthSqr();
            if (squared >= 16 || squared < 1.0E-9 || mob instanceof AbstractGolem || mob instanceof Witch
                || mob.getType() == EntityTypes.WITHER || mob.getType() == EntityTypes.ENDER_DRAGON
                || mob.typeHolder().is(WarlockeryTags.EntityTypes.DEMONS)
                || mob.getType() == com.kadamitas.warlockery.registry.ModEntities.ALL.get("thorned_pursuer").get()) {
                continue;
            }
            final double y = 4.32 * delta.y / (squared * squared);
            mob.addDeltaMovement(new Vec3(0.22 * Math.signum(delta.x), y > 0.2 || y < -0.1 ? 0.12 : y,
                0.22 * Math.signum(delta.z)));
            mob.syncVelocity = true;
        }
    }

    static Vec3 refundPosition(final HitResult hit, final String id) {
        if (hit instanceof EntityHitResult entity) {
            return entity.getEntity().position();
        }
        if (hit instanceof BlockHitResult block) {
            final Direction side = block.getDirection();
            return Vec3.atCenterOf(block.getBlockPos().relative(id.equals("thorns") ? side
                : side == Direction.DOWN ? Direction.DOWN : Direction.UP));
        }
        return hit.getLocation();
    }

    static InteractionResult water(final UseOnContext context) {
        final Level level = context.getLevel();
        final BlockPos clicked = context.getClickedPos();
        final BlockState state = level.getBlockState(clicked);
        final Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        final boolean cauldron = state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON);
        final BlockPos destination = cauldron ? clicked : clicked.relative(context.getClickedFace());
        if (!player.mayUseItemAt(destination, context.getClickedFace(), context.getItemInHand())
            || !level.mayInteract(player, destination)
            || cauldron && state.is(Blocks.WATER_CAULDRON) && state.getValue(LayeredCauldronBlock.LEVEL) == 3
            || !cauldron && !level.getBlockState(destination).canBeReplaced()) {
            return InteractionResult.PASS;
        }
        final BlockState fill = cauldron
            ? Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3)
            : Blocks.WATER.defaultBlockState();
        if (level instanceof ServerLevel server && !MagicBlockProtection.mayReplace(server, destination, player)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide() && level.setBlockAndUpdate(destination, fill)) {
            context.getItemInHand().hurtAndBreak(1, player, context.getHand().asEquipmentSlot());
            level.playSound(null, destination, SoundEvents.GENERIC_SPLASH, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }
}
