package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.fabric.WarlockeryFabricEvents;
import com.kadamitas.warlockery.fabric.event.LivingDamageContext;
import com.kadamitas.warlockery.magic.MagicPathRuntime;
import com.kadamitas.warlockery.transformation.WerewolfCombat;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Unique
    private List<ItemEntity> warlockery$deathDrops;

    @Inject(method = "tick", at = @At("TAIL"))
    private void warlockery$tickRuntime(final CallbackInfo callback) {
        WarlockeryFabricEvents.dispatchLivingTick((LivingEntity) (Object) this);
    }

    @WrapMethod(method = "hurtServer")
    private boolean warlockery$modifyDamage(
        final ServerLevel level,
        final DamageSource source,
        final float amount,
        final Operation<Boolean> original
    ) {
        final LivingEntity entity = (LivingEntity) (Object) this;
        final LivingDamageContext context = WarlockeryFabricEvents.dispatchDamage(entity, source, amount);
        if (context.isCanceled()) {
            return false;
        }
        // Fabric's dispatch runs before vanilla mitigation and hit rejection.
        final float before = entity.getHealth();
        final boolean hit = original.call(level, source, context.getAmount());
        if (hit && entity.getHealth() < before) {
            WerewolfCombat.onHit(entity, source, entity.getHealth());
            MagicPathRuntime.onMeleeHit(entity, source);
        }
        return hit;
    }

    @Inject(method = "dropAllDeathLoot", at = @At("HEAD"))
    private void warlockery$beginCollectingDrops(
        final ServerLevel level,
        final DamageSource source,
        final CallbackInfo callback
    ) {
        warlockery$deathDrops = new ArrayList<>();
    }

    @Inject(method = "drop", at = @At("HEAD"), cancellable = true)
    private void warlockery$collectDeathDrop(
        final ItemStack stack,
        final boolean randomOffset,
        final net.minecraft.util.Prediction prediction,
        final CallbackInfoReturnable<ItemEntity> callback
    ) {
        if (warlockery$deathDrops == null || stack.isEmpty()) {
            return;
        }
        final LivingEntity entity = (LivingEntity) (Object) this;
        final ItemEntity drop = new ItemEntity(
            entity.level(),
            entity.getX(),
            entity.getY() + 0.25,
            entity.getZ(),
            stack.copy()
        );
        drop.setDefaultPickUpDelay();
        warlockery$deathDrops.add(drop);
        callback.setReturnValue(drop);
    }

    @Inject(method = "dropAllDeathLoot", at = @At("TAIL"))
    private void warlockery$finishCollectingDrops(
        final ServerLevel level,
        final DamageSource source,
        final CallbackInfo callback
    ) {
        final List<ItemEntity> drops = warlockery$deathDrops;
        warlockery$deathDrops = null;
        if (drops == null) {
            return;
        }
        final LivingEntity entity = (LivingEntity) (Object) this;
        WarlockeryFabricEvents.dispatchDrops(entity, source, drops);
        drops.stream().filter(drop -> !drop.getItem().isEmpty()).forEach(level::addFreshEntity);
    }

    @WrapOperation(
        method = "completeUsingItem",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;")
    )
    private ItemStack warlockery$finishItemUse(
        final ItemStack stack, final Level level, final LivingEntity entity, final Operation<ItemStack> original
    ) {
        if (!(level instanceof ServerLevel)) {
            return original.call(stack, level, entity);
        }
        final ItemStack consumed = stack.copy();
        final ItemStack result = original.call(stack, level, entity);
        WarlockeryFabricEvents.dispatchFinishedItemUse(entity, consumed);
        return result;
    }

    @Inject(method = "randomTeleport(DDDZLjava/util/function/Predicate;)Z", at = @At("HEAD"), cancellable = true)
    private void warlockery$blockRandomTeleport(
        final double x,
        final double y,
        final double z,
        final boolean showParticles,
        final java.util.function.Predicate<net.minecraft.world.level.block.state.BlockState> isInvalidPosition,
        final CallbackInfoReturnable<Boolean> callback
    ) {
        if (WarlockeryFabricEvents.blocksTeleport((LivingEntity) (Object) this)) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "getProjectile", at = @At("RETURN"), cancellable = true)
    private void warlockery$selectProjectile(
        final ItemStack weapon,
        final CallbackInfoReturnable<ItemStack> callback
    ) {
        callback.setReturnValue(WarlockeryFabricEvents.dispatchProjectileSelection(
            (LivingEntity) (Object) this,
            weapon,
            callback.getReturnValue()
        ));
    }
}
