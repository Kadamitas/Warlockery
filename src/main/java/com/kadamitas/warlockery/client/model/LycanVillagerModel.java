package com.kadamitas.warlockery.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.kadamitas.warlockery.entity.lycan.LycanVillagerEntity;
import com.kadamitas.warlockery.entity.lycan.LycanVillagerRules;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.VillagerLikeModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.npc.BabyVillagerModel;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.animal.wolf.WolfVariants;

/** A wolf head and ruff over Minecraft's own villager body, skin and clothing layers. */
public final class LycanVillagerModel extends EntityModel<LycanVillagerModel.State>
    implements VillagerLikeModel<LycanVillagerModel.State> {
    /** The wolf head and collar use the mod texture. */
    public static final int TEXTURE_WIDTH = 384;
    /** Native clothing textures are the vanilla 64x64 sheets, so the clothing meshes keep the vanilla size. */
    public static final int CLOTHING_TEXTURE_WIDTH = 64;
    public static final int TEXTURE_HEIGHT = 64;

    private static final PoseBlend MOON = new PoseBlend(9.0F);
    private static final PoseBlend WARN = new PoseBlend(5.0F);
    private static final PoseBlend DEFEND = new PoseBlend(5.0F);
    private static final PoseBlend WITHDRAW = new PoseBlend(6.0F);
    private static final PoseBlend GREET = new PoseBlend(5.0F);

    private final ModelPart head;
    private final ModelPart ears;
    private final ModelPart jaw;
    private final boolean wolfHead;
    private final ModelPart collar;
    private final ModelPart body;
    private final ModelPart arms;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public LycanVillagerModel(final ModelPart root) {
        super(root);
        head = root.getChild("head");
        ears = head.getChild("ears");
        body = root.getChild("body");
        collar = root.getChild("collar");
        jaw = head.getChild("lower_jaw");
        arms = root.getChild("arms");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        // The main model keeps full body bounds for display scaling. Its visible geometry uses
        // the fur texture. NativeBodyLayer draws the matching body once with Minecraft's skin.
        wolfHead = !head.isEmpty();
        if (wolfHead) {
            body.visible = false;
            arms.visible = false;
            rightLeg.visible = false;
            leftLeg.visible = false;
        }
    }

    public static LayerDefinition createBodyLayer() {
        return createLayer(false, true, false);
    }

    public static LayerDefinition createBodyLayerNoHat() {
        return createBodyLayer();
    }

    public static LayerDefinition createClothingLayer() {
        return createLayer(true, false, false);
    }

    public static LayerDefinition createClothingLayerNoHat() {
        return createLayer(false, false, false);
    }

    public static LayerDefinition createBabyClothingLayer(final boolean includeHat) {
        return createLayer(includeHat, false, true);
    }

    private static LayerDefinition createLayer(final boolean includeHat, final boolean includeWolfHead, final boolean baby) {
        final MeshDefinition mesh = baby ? BabyVillagerModel.createBodyModel() : VillagerModel.createBodyModel();
        final PartDefinition root = mesh.getRoot();
        // Clearing the native face preserves the age-specific head pivot and the hat and rim
        // beneath it, so each resource pack can use Minecraft's own hat metadata.
        final PartDefinition head = root.clearChild("head");
        if (includeHat) {
            head.clearChild("nose");
        } else {
            // The baby hat and rim are siblings, while the adult rim sits under the hat.
            head.clearRecursively();
        }
        if (includeWolfHead) {
            root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(64, 0)
                .addBox(-4.0F, -9.0F, -4.0F, 8.0F, 8.0F, 8.0F), PartPose.ZERO);
        }
        // The robe opening belongs to the torso. It stays covered even while the head turns.
        final PartDefinition collar = root.addOrReplaceChild("collar", CubeListBuilder.create(), PartPose.ZERO);
        if (includeWolfHead) {
            collar.addOrReplaceChild("neck_fur", CubeListBuilder.create().texOffs(128, 0)
                .addBox(-2.75F, -1.9F, -3.2F, 5.5F, 2.0F, 6.0F), PartPose.ZERO);
            collar.addOrReplaceChild("bib", CubeListBuilder.create().texOffs(192, 0)
                .addBox(-2.4F, -1.28F, -3.95F, 4.8F, 2.5F, 2.0F), PartPose.ZERO);
            collar.addOrReplaceChild("tuft", CubeListBuilder.create().texOffs(192, 0)
                .addBox(-1.35F, 1.05F, -3.84F, 2.7F, 1.28F, 1.0F), PartPose.ZERO);
        }
        final PartDefinition face = root.getChild("head");
        // The clothing layers share every animated pivot, but only the base layer has a wolf face.
        final PartDefinition ears = face.addOrReplaceChild("ears", CubeListBuilder.create(),
            PartPose.offset(0.0F, -9.0F, 0.0F));
        face.addOrReplaceChild("lower_jaw",
            includeWolfHead ? CubeListBuilder.create().texOffs(256, 0)
                .addBox(-2.0F, 0.0F, -4.0F, 4.0F, 1.0F, 5.0F) : CubeListBuilder.create(),
            new PartPose(0.0F, -2.55F, -3.58F, 0.09F, 0.0F, 0.0F, 0.92F, 1.18F, 1.0F));
        if (includeWolfHead) {
            face.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(128, 0)
                .addBox(-2.5F, -1.5F, -2.0F, 5.0F, 3.0F, 4.0F), PartPose.offset(0.0F, -0.45F, 0.0F));
            face.addOrReplaceChild("bridge", CubeListBuilder.create().texOffs(64, 0)
                .addBox(-1.5F, -1.0F, -3.0F, 3.0F, 2.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, -4.54F, -3.78F, 0.22F, 0.0F, 0.0F));
            face.addOrReplaceChild("muzzle", CubeListBuilder.create().texOffs(256, 0)
                .addBox(-2.0F, -1.0F, -4.0F, 4.0F, 2.0F, 5.0F),
                new PartPose(0.0F, -3.67F, -3.86F, 0.0F, 0.0F, 0.0F, 1.09F, 0.88F, 1.0F));
            face.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(0, 32)
                .addBox(-1.5F, -1.0F, -1.0F, 3.0F, 2.0F, 2.0F),
                new PartPose(0.0F, -4.34F, -7.36F, 0.13F, 0.0F, 0.0F, 0.9F, 0.72F, 0.98F));
            face.addOrReplaceChild("mouth", CubeListBuilder.create().texOffs(256, 32)
                .addBox(-2.0F, -0.5F, -4.0F, 4.0F, 1.0F, 5.0F),
                new PartPose(0.0F, -2.61F, -3.72F, 0.0F, 0.0F, 0.0F, 0.96F, 0.71F, 1.0F));
            for (final int side : new int[] {-1, 1}) {
                final String prefix = side > 0 ? "left_" : "right_";
                final PartDefinition ear = ears.addOrReplaceChild(prefix + "ear", CubeListBuilder.create().texOffs(128, 0)
                    .addBox(-1.5F, -2.0F, -1.0F, 3.0F, 3.0F, 2.0F),
                    PartPose.offsetAndRotation(side * 2.78F, 0.1F, -0.71F, -0.10F, -side * 0.10F, side * 0.10F));
                ear.addOrReplaceChild("point", CubeListBuilder.create().texOffs(0, 0)
                    .addBox(-1.0F, -1.5F, -1.0F, 2.0F, 2.0F, 2.0F),
                    new PartPose(0.0F, -2.13F, 0.0F, 0.0F, 0.0F, 0.0F, 1.46F, 0.46F, 0.96F));
                ear.addOrReplaceChild("inner_ear", CubeListBuilder.create().texOffs(192, 32)
                    .addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F),
                    new PartPose(0.0F, -0.89F, -0.98F, 0.0F, 0.0F, 0.0F, 0.81F, 0.89F, 0.36F));
                face.addOrReplaceChild(prefix + "brow", CubeListBuilder.create().texOffs(128, 0)
                    .addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F),
                    PartPose.offsetAndRotation(side * 2.13F, -6.83F, -4.04F, 0.0F, 0.0F, -side * 0.11F));
                final PartDefinition eye = face.addOrReplaceChild(prefix + "eye", CubeListBuilder.create().texOffs(64, 32)
                    .addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F),
                    new PartPose(side * 2.2F, -5.66F, -4.04F, 0.0F, -side * 0.09F, 0.0F, 0.99F, 0.77F, 0.74F));
                eye.addOrReplaceChild("pupil", CubeListBuilder.create().texOffs(128, 32)
                    .addBox(-0.5F, -1.0F, -0.5F, 1.0F, 2.0F, 1.0F),
                    new PartPose(-side * 0.19F, 0.0F, -0.42F, 0.0F, 0.0F, 0.0F, 1.08F, 0.98F, 0.57F));
                face.addOrReplaceChild(prefix + "cheek", CubeListBuilder.create().texOffs(192, 0)
                    .addBox(-1.0F, -1.5F, -2.0F, 2.0F, 3.0F, 4.0F),
                    PartPose.offsetAndRotation(side * 3.08F, -3.16F, -2.49F, 0.06F, side * 0.15F, -side * 0.17F));
                face.addOrReplaceChild(prefix + "ruff", CubeListBuilder.create().texOffs(64, 0)
                    .addBox(-1.0F, -1.5F, -2.0F, 2.0F, 3.0F, 4.0F),
                    PartPose.offsetAndRotation(side * 3.39F, -3.65F, -0.73F, -0.15F, side * 0.12F, -side * 0.09F));
                face.addOrReplaceChild(prefix + "fang", CubeListBuilder.create().texOffs(320, 32)
                    .addBox(-0.5F, 0.0F, -0.5F, 1.0F, 1.0F, 1.0F),
                    new PartPose(side * 1.86F, -2.94F, -7.14F, 0.15F, 0.0F, 0.0F, 0.67F, 1.11F, 0.77F));
            }
        }

        return LayerDefinition.create(mesh, includeWolfHead ? TEXTURE_WIDTH : CLOTHING_TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    /** Order zero is the native skin. VillagerProfessionLayer uses one through three for
     * biome clothing, the current job, and the trading level respectively. */
    public static final class NativeBodyLayer extends RenderLayer<State, LycanVillagerModel> {
        private static final Identifier ADULT = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");
        private static final Identifier BABY = Identifier.withDefaultNamespace("textures/entity/villager/villager_baby.png");
        private final LycanVillagerModel adult = new LycanVillagerModel(createClothingLayerNoHat().bakeRoot());
        private final LycanVillagerModel baby = new LycanVillagerModel(createBabyClothingLayer(false).bakeRoot());
        private final VillagerProfessionLayer<State, LycanVillagerModel> adultClothing;
        private final VillagerProfessionLayer<State, LycanVillagerModel> babyClothing;

        public NativeBodyLayer(final RenderLayerParent<State, LycanVillagerModel> parent, final ResourceManager resources) {
            super(parent);
            final LycanVillagerModel adultHat = new LycanVillagerModel(createClothingLayer().bakeRoot());
            final LycanVillagerModel babyHat = new LycanVillagerModel(createBabyClothingLayer(true).bakeRoot());
            adultClothing = new VillagerProfessionLayer<>(() -> adultHat, resources, "villager", adult, baby);
            babyClothing = new VillagerProfessionLayer<>(() -> babyHat, resources, "villager", adult, baby);
        }

        @Override
        public void submit(final PoseStack poseStack, final SubmitNodeCollector collector, final int light,
                           final State state, final float yRot, final float xRot) {
            final LycanVillagerModel skin = state.isBaby ? baby : adult;
            final Identifier texture = state.isBaby ? BABY : ADULT;
            // The skin is part of the creature. Match the main head's visibility even when
            // vanilla suppresses clothes for a translucent ally or a glowing outline.
            if (state.isInvisible) {
                if (!state.isInvisibleToPlayer || state.appearsGlowing()) {
                    collector.submitModel(skin, state, poseStack, state.isInvisibleToPlayer
                            ? RenderTypes.outline(texture) : RenderTypes.entityTranslucentCullItemTarget(texture),
                        light, LivingEntityRenderer.getOverlayCoords(state, 0.0F),
                        state.isInvisibleToPlayer ? -1 : 0x26FFFFFF, null, state.outlineColor, null);
                }
                return;
            }
            renderColoredCutoutModel(skin, texture, poseStack, collector, light, state, -1, 0);
            if (state.getVillagerData() != null) {
                (state.isBaby ? babyClothing : adultClothing).submit(poseStack, collector, light, state, yRot, xRot);
            }
        }
    }

    public static void extractRenderState(
        final LycanVillagerEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.villagerData = entity.getVillagerData();
        state.wolfVariant = entity.wolfVariant().unwrapKey().orElse(WolfVariants.DEFAULT);
        state.isUnhappy = entity.getUnhappyCounter() > 0;
        state.activity = activityFor(entity.presentationIntent());
        state.moon = MOON.sample(entity, partialTicks, state.activity == Activity.MOON_WATCH);
        state.warn = WARN.sample(entity, partialTicks, state.activity == Activity.WARNING);
        state.defend = DEFEND.sample(entity, partialTicks, state.activity == Activity.DEFENDING);
        state.withdraw = WITHDRAW.sample(entity, partialTicks, state.activity == Activity.WITHDRAWING);
        state.greet = GREET.sample(entity, partialTicks, state.activity == Activity.GREETING);
    }

    private static Activity activityFor(final LycanVillagerRules.Intent intent) {
        return switch (intent) {
            case ROUTINE -> Activity.ROUTINE;
            case BOUNDARY_WATCH -> Activity.BOUNDARY_WATCH;
            case MOON_WATCH -> Activity.MOON_WATCH;
            case GREETING -> Activity.GREETING;
            case RESERVE -> Activity.RESERVE;
            case WARNING -> Activity.WARNING;
            case INTERCEPT -> Activity.INTERCEPTING;
            case DEFEND -> Activity.DEFENDING;
            case WITHDRAW -> Activity.WITHDRAWING;
            case RETURN -> Activity.RETURNING;
        };
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float idle = Mth.sin(state.ageInTicks * 0.095F);
        final float pace = state.walkAnimationPos * 0.6662F;
        final float stride = Mth.clamp(state.walkAnimationSpeed, 0.0F, 1.0F);
        rightLeg.xRot = Mth.cos(pace) * 0.7F * stride;
        leftLeg.xRot = -rightLeg.xRot;
        final float legLength = state.isBaby ? 2.5F : 12.0F;
        final float footDepth = state.isBaby ? 1.0F : 2.0F;
        final float groundOffset = legLength * (Mth.cos(rightLeg.xRot) - 1.0F) + footDepth * Math.abs(Mth.sin(rightLeg.xRot));
        rightLeg.y -= Math.max(groundOffset, 0.0F);
        leftLeg.y = rightLeg.y;
        arms.y += idle * 0.14F;
        arms.xRot -= 0.25F * state.warn + 0.47F * state.defend;
        if (!state.isBaby) {
            body.xRot += 0.09F * state.defend + 0.12F * state.withdraw;
            collar.xRot = body.xRot;
        } else if (wolfHead) {
            collar.y = 16.0F;
            collar.xScale = collar.yScale = collar.zScale = 0.55F;
            head.y = 16.0F;
            head.zScale = 0.875F;
        }
        head.yRot = Mth.clamp(state.yRot * Mth.DEG_TO_RAD, -1.15F, 1.15F)
            + Mth.sin(state.ageInTicks * 0.05F) * state.moon * 0.15F;
        head.xRot = Mth.clamp(state.xRot * Mth.DEG_TO_RAD, -0.8F, 0.56F)
            - state.moon * 0.42F - state.warn * 0.18F - state.defend * 0.14F;
        if (state.isUnhappy) {
            head.zRot = 0.24F * Mth.sin(0.45F * state.ageInTicks);
            head.xRot += 0.32F;
        }
        final float nod = Mth.sin(state.ageInTicks * 0.27F) * state.greet;
        head.xRot += nod * 0.11F;
        ears.zRot = idle * 0.036F + nod * 0.09F;
        ears.xRot = -state.moon * 0.12F - state.warn * 0.35F - state.defend * 0.5F - state.withdraw * 0.3F;
        jaw.xRot += state.warn * 0.22F + state.defend * 0.12F;
    }

    @Override
    public void translateToArms(final State state, final PoseStack poseStack) {
        root().translateAndRotate(poseStack);
        arms.translateAndRotate(poseStack);
    }

    public enum Activity {
        ROUTINE,
        BOUNDARY_WATCH,
        MOON_WATCH,
        GREETING,
        RESERVE,
        WARNING,
        INTERCEPTING,
        DEFENDING,
        WITHDRAWING,
        RETURNING
    }

    public static final class State extends VillagerRenderState {
        public ResourceKey<WolfVariant> wolfVariant = WolfVariants.DEFAULT;
        public float moon, warn, defend, withdraw, greet;
        public Activity activity = Activity.ROUTINE;
    }
}
