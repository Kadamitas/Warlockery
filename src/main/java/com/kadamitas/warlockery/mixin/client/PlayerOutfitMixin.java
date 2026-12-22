package com.kadamitas.warlockery.mixin.client;

import com.kadamitas.warlockery.client.model.PlayerOutfit;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HumanoidArmorLayer.class)
abstract class PlayerOutfitMixin {
    @ModifyExpressionValue(
        method = "renderArmorPiece",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;getArmorModel("
            + "Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;Lnet/minecraft/world/entity/EquipmentSlot;)"
            + "Lnet/minecraft/client/model/HumanoidModel;")
    )
    private HumanoidModel<?> warlockery$selectOutfit(
        final HumanoidModel<?> original, final PoseStack poses, final SubmitNodeCollector collector,
        final ItemStack stack, final EquipmentSlot slot, final int light, final HumanoidRenderState state
    ) {
        if ((slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST)
            && state instanceof AvatarRenderState avatar
            && avatar.entityType == EntityTypes.PLAYER && original.getClass() == PlayerModel.class) {
            return PlayerOutfit.select(avatar, slot, (PlayerModel) original, poses, collector);
        }
        return original;
    }
}
