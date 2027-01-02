package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.vampire.VampireCourtEntity;
import com.kadamitas.warlockery.entity.vampire.VampireCourtRules;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** The first 64 columns follow a slim player skin. The rest hold the court's fins, fangs and capes. */
public final class VampireModel extends EntityModel<VampireModel.State> {
    public static final int TEXTURE_WIDTH = 96;
    public static final int TEXTURE_HEIGHT = 64;
    public static final Identifier MASCULINE_TEXTURE = Identifier.fromNamespaceAndPath(
        "warlockery", "textures/entity/vampire_masculine.png"
    );
    public static final Identifier FEMININE_TEXTURE = Identifier.fromNamespaceAndPath(
        "warlockery", "textures/entity/vampire_feminine.png"
    );
    private static final CubeDeformation OUTER_LAYER = new CubeDeformation(0.25F);

    private static final PoseBlend STALK = new PoseBlend(6.0F);
    private static final PoseBlend FEED = new PoseBlend(4.0F);
    private static final PoseBlend LEAD = new PoseBlend(5.0F);
    private static final PoseBlend RECOVER = new PoseBlend(8.0F);

    private static final PoseBlend DIVE = new PoseBlend(8.0F);

    private final ModelPart fangs;
    private final ModelPart rightCloak;
    private final ModelPart leftCloak;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public VampireModel(final ModelPart root) {
        super(root);
        head = root.getChild("head");
        fangs = head.getChild("fangs");
        rightCloak = root.getChild("right_cloak");
        leftCloak = root.getChild("left_cloak");
        body = root.getChild("body");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition head = root.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F),
            PartPose.ZERO
        );
        head.addOrReplaceChild(
            "hat",
            CubeListBuilder.create().texOffs(32, 0)
                .addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.5F)),
            PartPose.ZERO
        );
        head.addOrReplaceChild(
            "fangs",
            CubeListBuilder.create()
                .texOffs(64, 32).addBox(-1.5F, -0.4F, -0.2F, 3.0F, 0.8F, 1.0F)
                .texOffs(72, 32).addBox(-1.5F, -0.3F, -0.35F, 0.8F, 1.0F, 1.0F)
                .texOffs(72, 32).addBox(0.7F, -0.3F, -0.35F, 0.8F, 1.0F, 1.0F),
            PartPose.offset(0.0F, -1.35F, -4.05F)
        );
        final PartDefinition body = root.addOrReplaceChild(
            "body",
            CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F),
            PartPose.ZERO
        );
        body.addOrReplaceChild(
            "jacket",
            CubeListBuilder.create().texOffs(16, 32).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, OUTER_LAYER),
            PartPose.ZERO
        );
        body.addOrReplaceChild(
            "collar",
            CubeListBuilder.create().texOffs(64, 0).addBox(-4.0F, -3.0F, 0.0F, 8.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 0.0F, 3.3F, -0.48F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild("locks", CubeListBuilder.create()
            .texOffs(80, 52).addBox(-4.35F, -5.0F, -3.82F, 1, 8, 2)
            .texOffs(80, 52).addBox(3.35F, -5.0F, -3.82F, 1, 7, 2)
            .texOffs(80, 52).addBox(-3.0F, -4.0F, 3.0F, 6, 8, 1),
            PartPose.offset(0, 0, -0.45F));
        addFin(head, "right_fin", -1);
        addFin(head, "left_fin", 1);
        body.addOrReplaceChild("pendant", CubeListBuilder.create()
            .texOffs(80, 32).addBox(-1.0F, -1.0F, -0.5F, 2, 2, 1, new CubeDeformation(-0.12F))
            .texOffs(88, 32).addBox(-0.5F, -0.5F, -0.65F, 1, 1, 1),
            PartPose.offsetAndRotation(0, 3.15F, -2.25F, 0, 0, Mth.PI * 0.25F));
        addCloak(root, body, "right", -1);
        addCloak(root, body, "left", 1);
        final PartDefinition rightArm = root.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create().texOffs(40, 16).addBox(-2.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F),
            PartPose.offset(-5.0F, 2.5F, 0.0F)
        );
        rightArm.addOrReplaceChild(
            "right_sleeve",
            CubeListBuilder.create().texOffs(40, 32).addBox(-2.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, OUTER_LAYER),
            PartPose.ZERO
        );
        final PartDefinition leftArm = root.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create().texOffs(32, 48).addBox(-1.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F),
            PartPose.offset(5.0F, 2.5F, 0.0F)
        );
        leftArm.addOrReplaceChild(
            "left_sleeve",
            CubeListBuilder.create().texOffs(48, 48).addBox(-1.0F, -2.0F, -2.0F, 3.0F, 12.0F, 4.0F, OUTER_LAYER),
            PartPose.ZERO
        );
        final PartDefinition rightLeg = root.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
            PartPose.offset(-1.9F, 12.0F, 0.0F)
        );
        rightLeg.addOrReplaceChild(
            "right_pants",
            CubeListBuilder.create().texOffs(0, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, OUTER_LAYER),
            PartPose.ZERO
        );
        final PartDefinition leftLeg = root.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create().texOffs(16, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
            PartPose.offset(1.9F, 12.0F, 0.0F)
        );
        leftLeg.addOrReplaceChild(
            "left_pants",
            CubeListBuilder.create().texOffs(0, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, OUTER_LAYER),
            PartPose.ZERO
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addFin(final PartDefinition head, final String name, final int side) {
        head.addOrReplaceChild(name, CubeListBuilder.create()
            .texOffs(64, 40).addBox(-0.5F, -1.0F, -1, 1, 3, 4, new CubeDeformation(-0.08F))
            .texOffs(80, 40).addBox(-0.5F, -1.6F, -1, 1, 1, 4, new CubeDeformation(-0.1F))
            .texOffs(80, 40).addBox(-0.5F, -0.1F, 1, 1, 1, 3, new CubeDeformation(-0.17F))
            .texOffs(80, 32).addBox(-0.5F, 1.52F, -0.98F, 1, 1, 1),
            PartPose.offsetAndRotation(side * 4.12F, -3.0F, -0.56F, 0.39F, side * 0.56F, 0));
    }

    private static void addCloak(
        final PartDefinition root, final PartDefinition body, final String side, final int sign
    ) {
        final boolean mirror = sign > 0;
        body.addOrReplaceChild(
            side + "_collar",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(64, 0).addBox(-2.0F, -4.0F, -0.5F, 4.0F, 5.0F, 1.0F)
                .texOffs(64, 16).addBox(-1.0F, -3.8F, -0.8F, 2.0F, 4.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 4.25F, 0.5F, 2.2F, -0.28F, sign * 0.85F, sign * 0.5F)
        );
        final PartDefinition cloak = root.addOrReplaceChild(
            side + "_cloak",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(64, 0).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 9.0F, 1.0F)
                .texOffs(64, 16).addBox(-1.5F, 0.5F, -0.75F, 3.0F, 7.0F, 1.0F),
            PartPose.offsetAndRotation(sign * 2.45F, 0.0F, 2.5F, 0.14F, 0.0F, -sign * 0.07F)
        );
        cloak.addOrReplaceChild(
            "coat_tail",
            CubeListBuilder.create().mirror(mirror)
                .texOffs(64, 0).addBox(-2.5F, -0.4F, -0.5F, 5.0F, 9.0F, 1.0F)
                .texOffs(80, 16).addBox(-1.5F, 8.5F, -0.45F, 3.0F, 2.0F, 0.9F)
                .texOffs(64, 16).addBox(-1.5F, 0.0F, -0.75F, 3.0F, 7.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 8.8F, 0.05F, 0.06F, 0.0F, -sign * 0.13F)
        );
    }

    public static Variant variantFor(final UUID entityId) {
        Objects.requireNonNull(entityId, "entityId");
        return (entityId.getLeastSignificantBits() & 1L) == 0L ? Variant.MASCULINE : Variant.FEMININE;
    }

    public static Identifier textureFor(final Variant variant) {
        return Objects.requireNonNull(variant, "variant") == Variant.FEMININE
            ? FEMININE_TEXTURE : MASCULINE_TEXTURE;
    }

    public static void extractRenderState(
        final VampireCourtEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.variant = variantFor(entity.getUUID());
        state.activity = activityFor(entity.presentationIntent());
        state.stalk = STALK.sample(entity, partialTicks, state.activity == Activity.STALKING);
        state.feed = FEED.sample(entity, partialTicks, state.activity == Activity.FEEDING);
        state.lead = LEAD.sample(entity, partialTicks, state.activity == Activity.ASSAULT_LEAD);
        state.recover = RECOVER.sample(entity, partialTicks, state.activity == Activity.RECOVERING);
        state.dive = DIVE.sample(entity, partialTicks, entity.isInWater());
        state.attack = Mth.sin(entity.getSwingAnimation(partialTicks) * Mth.PI);
    }

    private static Activity activityFor(final VampireCourtRules.Intent intent) {
        return switch (intent) {
            case UNBOUND, ROOST, VEILED_REST -> Activity.ROOSTING;
            case WATCH, THRESHOLD_GUARD -> Activity.WATCHING;
            case STALK, INTERCEPT -> Activity.STALKING;
            case FEED -> Activity.FEEDING;
            case ASSAULT_LEAD -> Activity.ASSAULT_LEAD;
            case SEEK_SHELTER, WAVERING, RETREAT, RECOVER -> Activity.RECOVERING;
        };
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pace = state.walkAnimationPos * 0.6662F;
        final float stride = Math.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        final float step = Mth.cos(pace) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.09F);
        final float lean = 0.12F * state.stalk + 0.18F * state.recover + 0.10F * state.feed;
        final float reach = state.feed + state.lead;
        final float arms = step * (0.78F - 0.55F * Math.min(1.0F, reach));
        // Tip the shoulders about the belt, keeping the legs fixed under the hips.
        body.xRot = lean;
        body.z = -Mth.sin(lean) * 12.0F;
        head.z = rightArm.z = leftArm.z = body.z;
        head.yRot = Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.25F, 1.25F);
        head.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.73F, 0.73F)
            + 0.52F * state.feed + 0.18F * state.recover - 0.15F * state.stalk - 0.12F * state.lead;
        // The two skins place the eyes on adjacent rows.
        fangs.y += state.variant == Variant.FEMININE ? 0.52F : 0.0F;
        fangs.yScale += state.feed * 0.45F;
        rightLeg.xRot = step * 1.12F;
        leftLeg.xRot = -step * 1.12F;
        rightArm.xRot = -arms - state.stalk * 0.3F - state.feed * 1.05F - state.lead * 1.35F - state.attack * 0.65F;
        leftArm.xRot = arms - state.stalk * 0.3F - state.feed * 1.05F - state.lead * 0.7F;
        rightArm.zRot = 0.09F + breath * 0.04F;
        leftArm.zRot = -rightArm.zRot;
        rightArm.yRot = -0.35F * state.feed - 0.55F * state.lead;
        leftArm.yRot = 0.35F * state.feed + 0.42F * state.lead;

        head.getChild("locks").visible = state.variant == Variant.FEMININE;
        final float tide = Mth.sin(state.ageInTicks * 0.17F);
        final float fin = 0.045F * breath + state.dive * (0.20F + tide * 0.10F);
        head.getChild("right_fin").yRot -= fin;
        head.getChild("left_fin").yRot += fin;
        rightCloak.getChild("coat_tail").xRot += state.dive * (0.32F + 0.13F * tide);
        leftCloak.getChild("coat_tail").xRot += state.dive * (0.32F + 0.13F * Mth.sin(state.ageInTicks * 0.17F - 0.65F));
        final float lift = state.dive * 0.24F + lean + stride * 0.38F + breath * 0.025F;
        final float ripple = Mth.cos(pace - 0.6F) * stride * 0.15F;
        rightCloak.z += body.z;
        leftCloak.z += body.z;
        rightCloak.xRot += lift + ripple;
        leftCloak.xRot += lift - ripple;
        rightCloak.zRot -= 0.05F * stride + 0.11F * state.lead;
        leftCloak.zRot += 0.05F * stride + 0.11F * state.lead;
    }

    public enum Variant {
        MASCULINE,
        FEMININE
    }

    public enum Activity {
        ROOSTING,
        WATCHING,
        STALKING,
        FEEDING,
        ASSAULT_LEAD,
        RECOVERING
    }

    public static final class State extends LivingEntityRenderState {
        public Variant variant = Variant.MASCULINE;
        public Activity activity = Activity.ROOSTING;
        public float stalk;
        public float feed;
        public float lead;
        public float recover;
        public float attack;
        public float dive;
    }
}
