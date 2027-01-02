package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.client.model.FamiliarCatModel;
import com.kadamitas.warlockery.client.model.OwlModel;
import com.kadamitas.warlockery.client.model.PlayerOutfit;
import com.kadamitas.warlockery.client.model.ToadModel;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarMob;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Consumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3fc;

/** Attach the synced head slot to the animated rig, in the creature's own model coordinates. */
final class FamiliarHeadLayer<S extends LivingEntityRenderState, M extends EntityModel<? super S>>
    extends RenderLayer<S, M> {
    private final ModelPart body;
    private final ModelPart head;
    private final Fit fit;
    private final Helmet helmet;

    // The neck pivot in model pixels and the scale of a normal player helmet.
    private record Fit(float y, float z, float width, float height, float depth) {}

    static <S extends LivingEntityRenderState, M extends EntityModel<? super S>> FamiliarHeadLayer<S, M> create(
        final EntityRendererProvider.Context context, final RenderLayerParent<S, M> parent
    ) {
        final Fit fit = switch (parent.getModel()) {
            case FamiliarCatModel cat -> new Fit(1.68F, -1.5F, 0.76F, 0.67F, 0.68F);
            case OwlModel owl -> new Fit(2.4F, 0.0F, 0.98F, 0.96F, 0.96F);
            case ToadModel toad -> new Fit(-1.12F, -0.25F, 1.05F, 0.67F, 0.94F);
            default -> null;
        };
        return fit == null ? null : new FamiliarHeadLayer<>(context, parent, fit);
    }

    private FamiliarHeadLayer(
        final EntityRendererProvider.Context context, final RenderLayerParent<S, M> parent, final Fit fit
    ) {
        super(parent);
        this.fit = fit;
        this.body = parent.getModel().root().getChild("body");
        // The toad's eyes and crown move with the entire body during hops and swimming.
        this.head = body.hasChild("head") ? body.getChild("head") : null;
        this.helmet = new Helmet(context);
    }

    void extract(final Mob entity, final S state, final ItemModelResolver resolver) {
        if (!(entity instanceof AnimalFamiliarMob)) {
            state.headItem.clear();
            return;
        }
        final ItemStack stack = entity.getItemBySlot(EquipmentSlot.HEAD);
        // Vanilla already resolves regular wearable items. It reserves armor and skulls for separate layers.
        if (HumanoidArmorLayer.shouldRender(stack, EquipmentSlot.HEAD)) {
            state.headItem.newLayer().setupSpecialModel(helmet, helmet.extractArgument(stack));
        } else if (state.wornHeadType != null) {
            resolver.updateForLiving(state.headItem, stack, ItemDisplayContext.HEAD, entity);
        }
    }

    @Override
    public void submit(
        final PoseStack poses, final SubmitNodeCollector collector, final int light,
        final S state, final float yaw, final float pitch
    ) {
        if (state.headItem.isEmpty()) {
            return;
        }
        poses.pushPose();
        getParentModel().root().translateAndRotate(poses);
        body.translateAndRotate(poses);
        if (head != null) {
            head.translateAndRotate(poses);
        }
        poses.translate(0, fit.y / 16, fit.z / 16);
        poses.scale(fit.width, fit.height, fit.depth);
        CustomHeadLayer.translateToHead(poses, CustomHeadLayer.Transforms.DEFAULT);
        state.headItem.submit(poses, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
        poses.popPose();
    }

    /** Keep a separate armor snapshot per extracted head item, including dyes, trims and glint. */
    private static final class Helmet implements SpecialModelRenderer<AvatarRenderState> {
        private final PlayerModel model;
        private final EquipmentLayerRenderer equipment;

        Helmet(final EntityRendererProvider.Context context) {
            model = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_ARMOR.head()), false);
            equipment = context.getEquipmentRenderer();
        }

        @Override
        public AvatarRenderState extractArgument(final ItemStack stack) {
            final AvatarRenderState armor = new AvatarRenderState();
            armor.headEquipment = stack.copy();
            return armor;
        }

        @Override
        public void submit(
            final AvatarRenderState armor, final PoseStack poses, final SubmitNodeCollector collector,
            final int light, final int overlay, final boolean foil, final int outline
        ) {
            // CustomHeadLayer fits one item cube over ten helmet pixels. Its neck is one pixel above the base.
            poses.translate(0.5F, 0.1F, 0.5F);
            poses.scale(-1.6F, -1.6F, 1.6F);
            armor.outlineColor = outline;
            final var asset = armor.headEquipment.get(DataComponents.EQUIPPABLE).assetId().orElseThrow();
            final var shape = PlayerOutfit.select(armor, EquipmentSlot.HEAD, model, poses, collector);
            equipment.renderLayers(EquipmentClientInfo.LayerType.HUMANOID, asset, shape, armor,
                armor.headEquipment, poses, collector, light, outline);
        }

        @Override
        public void getExtents(final Consumer<Vector3fc> consumer) {
            model.root().getExtentsForGui(new PoseStack(), consumer);
        }
    }
}
