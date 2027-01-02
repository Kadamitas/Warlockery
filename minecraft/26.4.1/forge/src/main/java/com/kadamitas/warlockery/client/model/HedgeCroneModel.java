package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.coven.HedgeCroneEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

public final class HedgeCroneModel extends EntityModel<HedgeCroneModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 64;

    private static final PoseBlend WARN = new PoseBlend(4.0F);
    private static final PoseBlend PREPARE = new PoseBlend(6.0F);
    private static final PoseBlend WITHDRAW = new PoseBlend(5.0F);

    private final ModelPart pelvis;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart hatTip;
    private final ModelPart rightFork;
    private final ModelPart leftFork;
    private final ModelPart rightBrow;
    private final ModelPart leftBrow;
    private final ModelPart book;
    private final ModelPart rightLeaf;
    private final ModelPart leftLeaf;
    private final ModelPart staff;
    private final ModelPart stone;
    private final ModelPart ward;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;

    public HedgeCroneModel(final ModelPart root) {
        super(root);
        pelvis = root.getChild("hunched_pelvis");
        body = pelvis.getChild("body");
        head = body.getChild("head");
        hatTip = head.getChild("brim").getChild("crown").getChild("fold").getChild("tip");
        rightFork = head.getChild("right_fork");
        leftFork = head.getChild("left_fork");
        rightBrow = head.getChild("right_brow");
        leftBrow = head.getChild("left_brow");
        rightArm = pelvis.getChild("right_arm");
        leftArm = pelvis.getChild("left_arm");
        book = leftArm.getChild("grimoire");
        rightLeaf = book.getChild("right_leaf");
        leftLeaf = book.getChild("left_leaf");
        staff = rightArm.getChild("staff");
        stone = staff.getChild("stone");
        ward = staff.getChild("ward");
        rightLeg = pelvis.getChild("right_bent_leg");
        leftLeg = pelvis.getChild("left_bent_leg");
    }

    private static final int SKIN = 0, BLUSH = 64, SILVER = 128, GRAY = 192, FELT = 256, HEM = 320;
    private static final int GARNET = 0, WINE = 64, HIDE = 128, BRASS = 192, INK = 320;

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition pelvis = mesh.getRoot().addOrReplaceChild(
            "hunched_pelvis",
            CubeListBuilder.create().texOffs(FELT, 0)
                .addBox(-4.5F, -2.0F, -2.9F, 9.0F, 6.0F, 5.8F)
                .addBox(-5.0F, 3.9F, -3.25F, 10.0F, 5.0F, 6.5F)
                .texOffs(HEM, 0).addBox(-5.1F, 7.9F, -3.35F, 10.2F, 1.2F, 6.7F)
                .texOffs(WINE, 32).addBox(-1.65F, -1.0F, -3.41F, 3.3F, 9.55F, 0.6F)
                .texOffs(BRASS, 32).addBox(-1.8F, -0.5F, -3.48F, 0.38F, 9.0F, 0.6F)
                .addBox(1.42F, -0.5F, -3.48F, 0.38F, 9.0F, 0.6F)
                .addBox(-5.06F, 7.5F, -3.29F, 10.12F, 0.47F, 6.58F)
                .texOffs(HIDE, 32).addBox(-4.7F, -1.65F, -3.6F, 9.4F, 1.45F, 6.7F)
                .texOffs(BRASS, 32).addBox(-0.95F, -1.78F, -3.8F, 1.9F, 1.7F, 0.6F)
                .texOffs(HIDE, 32).addBox(-0.49F, -1.36F, -3.88F, 1.0F, 0.85F, 0.4F),
            PartPose.offset(0.0F, 12.0F, 0.55F)
        );
        final PartDefinition body = pelvis.addOrReplaceChild(
            "body",
            CubeListBuilder.create().texOffs(FELT, 0)
                .addBox(-4.0F, 0.0F, -2.5F, 8.0F, 10.0F, 5.0F)
                .texOffs(HEM, 0).addBox(-5.4F, -0.6F, -3.0F, 10.8F, 3.4F, 6.6F)
                .texOffs(BRASS, 32).addBox(-5.44F, 2.44F, -3.08F, 10.88F, 0.44F, 6.76F)
                .texOffs(WINE, 32).addBox(-2.0F, 2.8F, -2.61F, 4.0F, 6.8F, 0.77F)
                .addBox(-4.9F, -3.9F, 2.6F, 9.8F, 5.5F, 1.1F)
                .texOffs(HEM, 0).addBox(-4.65F, 2.7F, 2.2F, 9.3F, 6.65F, 1.25F)
                .texOffs(WINE, 32).addBox(-1.54F, 2.9F, 3.38F, 3.08F, 6.2F, 0.32F)
                .texOffs(BRASS, 32).addBox(-0.21F, 2.79F, 3.58F, 0.42F, 3.0F, 0.34F),
            PartPose.offsetAndRotation(0.0F, -10.9F, -2.0F, 0.21F, 0.0F, 0.0F)
        );
        body.addOrReplaceChild("seal", CubeListBuilder.create().texOffs(BRASS, 32)
            .addBox(-0.99F, -0.99F, -0.34F, 1.98F, 1.98F, 0.68F)
            .texOffs(WINE, 32).addBox(-0.59F, -0.59F, 0.21F, 1.18F, 1.18F, 0.22F),
            PartPose.offsetAndRotation(0.0F, 6.2F, 3.76F, 0.0F, 0.0F, Mth.PI * 0.25F));
        body.addOrReplaceChild("ruby_clasp", CubeListBuilder.create().texOffs(BRASS, 32)
            .addBox(-1.08F, -1.08F, -0.5F, 2.16F, 2.16F, 1.0F)
            .texOffs(GARNET, 32).addBox(-0.75F, -0.75F, -0.73F, 1.5F, 1.5F, 0.5F),
            PartPose.offsetAndRotation(0.0F, 5.8F, -2.8F, 0.0F, 0.0F, Mth.PI * 0.25F));
        addHead(body);
        for (final int side : new int[] {-1, 1}) {
            addArm(pelvis, side);
            body.addOrReplaceChild(side < 0 ? "right_collar" : "left_collar",
                CubeListBuilder.create().texOffs(WINE, 32)
                    .addBox(-0.45F, -4.6F, -1.6F, 0.9F, 5.4F, 4.6F)
                    .texOffs(BRASS, 32).addBox(-0.5F, -4.66F, -1.65F, 1.0F, 0.46F, 4.74F),
                PartPose.offsetAndRotation(side * 4.48F, 0.0F, 0.7F, -0.45F, 0.0F, side * 0.27F));
            body.addOrReplaceChild(side < 0 ? "right_lapel" : "left_lapel",
                CubeListBuilder.create().texOffs(WINE, 32)
                    .addBox(-0.81F, -0.6F, -0.5F, 1.62F, 6.9F, 1.1F)
                    .texOffs(BRASS, 32).addBox(side * 0.6F - 0.19F, -0.65F, -0.56F, 0.38F, 7.0F, 1.14F),
                PartPose.offsetAndRotation(side * 4.23F, 0.2F, -3.08F, 0.03F, 0.0F, side * 0.61F));
            pelvis.addOrReplaceChild(side < 0 ? "right_bent_leg" : "left_bent_leg",
                CubeListBuilder.create().texOffs(HIDE, 32)
                    .addBox(-1.5F, -0.5F, -1.5F, 3.0F, 4.1F, 3.0F)
                    .addBox(-1.5F, 2.0F, -3.1F, 3.0F, 1.6F, 1.7F)
                    .texOffs(INK, 32).addBox(-1.6F, 3.35F, -3.1F, 3.2F, 0.65F, 4.6F),
                PartPose.offset(side * 2.0F, 8.0F, 0.0F));
        }
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addHead(final PartDefinition body) {
        final PartDefinition head = body.addOrReplaceChild("head",
            CubeListBuilder.create().texOffs(SKIN, 0)
                .addBox(-3.5F, -7.0F, -3.5F, 7.0F, 6.7F, 7.0F)
                .texOffs(SILVER, 0).addBox(-3.55F, -2.35F, -3.74F, 7.1F, 2.87F, 3.05F)
                .texOffs(GRAY, 0).addBox(-2.5F, -1.47F, -4.23F, 5.0F, 3.44F, 2.75F)
                .texOffs(INK, 32).addBox(-1.05F, -1.42F, -4.4F, 2.1F, 0.34F, 0.5F)
                .texOffs(GRAY, 0).addBox(-4.0F, -6.8F, 1.7F, 8.0F, 7.5F, 2.65F)
                .addBox(-4.15F, -6.5F, -2.5F, 8.3F, 5.6F, 5.8F)
                .texOffs(SILVER, 0).addBox(-2.1F, -5.2F, 3.6F, 4.2F, 7.8F, 1.3F),
            PartPose.offsetAndRotation(0.0F, 0.0F, -1.0F, -0.19F, 0.0F, 0.0F));
        head.addOrReplaceChild("hooked_nose",
            CubeListBuilder.create().texOffs(SKIN, 0)
                .addBox(-0.77F, -0.25F, -1.4F, 1.54F, 2.3F, 1.8F)
                .texOffs(BLUSH, 0).addBox(-0.78F, 1.73F, -1.53F, 1.56F, 0.55F, 1.55F),
            PartPose.offsetAndRotation(0.0F, -3.9F, -3.35F, -0.44F, 0.0F, 0.0F));
        for (final int side : new int[] {-1, 1}) {
            final String prefix = side < 0 ? "right" : "left";
            head.addOrReplaceChild(prefix + "_eye",
                CubeListBuilder.create().texOffs(BLUSH, 0)
                    .addBox(-1.03F, -0.2F, -0.24F, 2.06F, 1.08F, 0.5F)
                    .texOffs(SILVER, 0).addBox(-0.9F, -0.65F, -0.29F, 1.8F, 1.21F, 0.5F)
                    .texOffs(GARNET, 32).addBox(-0.57F - side * 0.19F, -0.64F, -0.36F, 1.14F, 1.2F, 0.5F)
                    .texOffs(INK, 32).addBox(-0.33F - side * 0.19F, -0.67F, -0.4F, 0.66F, 0.91F, 0.45F)
                    .addBox(-1.0F, -0.72F, -0.43F, 2.0F, 0.25F, 0.5F),
                PartPose.offset(side * 1.85F, -3.62F, -3.46F));
            head.addOrReplaceChild(prefix + "_brow",
                CubeListBuilder.create().texOffs(SILVER, 0)
                    .addBox(-1.16F, -0.33F, -0.5F, 2.32F, 0.66F, 1.0F),
                PartPose.offsetAndRotation(side * 1.9F, -4.36F, -3.72F, 0.0F, 0.0F, -side * 0.32F));
            head.addOrReplaceChild(prefix + "_sideburn",
                CubeListBuilder.create().texOffs(SILVER, 0)
                    .addBox(-0.65F, -0.3F, -0.71F, 1.3F, 5.3F, 1.42F),
                PartPose.offsetAndRotation(side * 3.48F, -6.0F, -2.61F, -0.11F, 0.0F, 0.0F));
            head.addOrReplaceChild(prefix + "_whisker",
                CubeListBuilder.create().texOffs(SILVER, 0)
                    .addBox(-1.61F, -0.55F, -0.62F, 3.22F, 1.1F, 1.24F),
                PartPose.offsetAndRotation(side * 1.45F, -1.65F, -4.25F, 0.0F, -side * 0.16F, side * 0.27F));
            head.addOrReplaceChild(prefix + "_fork",
                CubeListBuilder.create().texOffs(SILVER, 0)
                    .addBox(-1.26F, -0.1F, -0.8F, 2.52F, 3.55F, 2.44F)
                    .addBox(-0.92F, 3.36F, -0.67F, 1.84F, 1.97F, 1.92F)
                    .texOffs(GRAY, 0).addBox(-0.48F, 5.21F, -0.5F, 0.96F, 1.4F, 1.18F),
                PartPose.offsetAndRotation(side * 1.32F, -0.75F, -3.65F, -0.06F, 0.0F, -side * 0.12F));
        }
        addHat(head);
    }

    private static void addHat(final PartDefinition head) {
        // The crown curves back above the high collar. Both wings sweep up at the ears.
        final PartDefinition brim = head.addOrReplaceChild("brim",
            CubeListBuilder.create().texOffs(FELT, 0)
                .addBox(-5.3F, -0.92F, -6.55F, 10.6F, 1.2F, 13.1F)
                .texOffs(HEM, 0).addBox(-5.2F, 0.2F, -6.45F, 10.4F, 0.35F, 12.9F)
                .texOffs(FELT, 0).addBox(-4.7F, -3.63F, -4.6F, 9.4F, 3.0F, 9.2F)
                .texOffs(WINE, 32).addBox(-4.82F, -3.12F, -4.72F, 9.64F, 2.08F, 9.44F)
                .texOffs(BRASS, 32).addBox(-4.86F, -3.26F, -4.76F, 9.72F, 0.36F, 9.52F),
            PartPose.offsetAndRotation(0.0F, -6.38F, 0.0F, 0.055F, 0.0F, 0.0F));
        brim.addOrReplaceChild("garnet",
            CubeListBuilder.create().texOffs(BRASS, 32)
                .addBox(-1.32F, -1.32F, -0.55F, 2.64F, 2.64F, 1.1F)
                .addBox(-2.51F, -0.16F, -0.06F, 1.43F, 1.04F, 0.69F)
                .addBox(-0.16F, -2.51F, -0.06F, 1.04F, 1.43F, 0.69F)
                .texOffs(GARNET, 32).addBox(-0.98F, -0.98F, -0.92F, 1.96F, 1.96F, 0.75F)
                .texOffs(SILVER, 0).addBox(-0.72F, -0.72F, -0.95F, 0.48F, 0.48F, 0.32F),
            PartPose.offsetAndRotation(0.0F, -2.8F, -4.81F, 0.0F, 0.0F, Mth.PI * 0.25F));
        for (final int side : new int[] {-1, 1}) {
            brim.addOrReplaceChild(side < 0 ? "right_point" : "left_point",
                CubeListBuilder.create().texOffs(BRASS, 32)
                    .addBox(-0.68F, -1.53F, -0.39F, 1.36F, 1.58F, 0.78F)
                    .addBox(-0.36F, -2.7F, -0.3F, 0.72F, 1.29F, 0.6F),
                PartPose.offsetAndRotation(side * 3.96F, -3.14F, -4.39F, -0.14F, 0.0F, side * 0.26F));
            brim.addOrReplaceChild(side < 0 ? "right_edge" : "left_edge",
                CubeListBuilder.create().texOffs(FELT, 0)
                    .addBox(side * 1.16F - 1.56F, -0.6F, -5.2F, 3.12F, 1.2F, 10.4F)
                    .texOffs(HEM, 0).addBox(side * 1.14F - 1.49F, 0.5F, -5.1F, 2.98F, 0.35F, 10.2F),
                PartPose.offsetAndRotation(side * 5.22F, -0.31F, 0.0F, 0.0F, 0.0F, -side * 0.26F));
        }
        final PartDefinition crown = brim.addOrReplaceChild("crown",
            CubeListBuilder.create().texOffs(FELT, 0)
                .addBox(-3.55F, -3.14F, -3.55F, 7.1F, 4.05F, 7.1F)
                .texOffs(HEM, 0).addBox(-3.66F, -2.48F, -3.66F, 7.32F, 0.6F, 7.32F),
            PartPose.offsetAndRotation(0.0F, -3.42F, 0.0F, -0.12F, 0.0F, 0.0F));
        final PartDefinition fold = crown.addOrReplaceChild("fold",
            CubeListBuilder.create().texOffs(FELT, 0)
                .addBox(-2.3F, -3.33F, -2.36F, 4.6F, 4.84F, 4.72F),
            PartPose.offsetAndRotation(0.0F, -2.93F, 0.3F, -0.26F, 0.0F, -0.08F));
        fold.addOrReplaceChild("tip",
            CubeListBuilder.create().texOffs(FELT, 0)
                .addBox(-1.42F, -3.53F, -1.37F, 2.84F, 4.57F, 2.74F)
                .texOffs(HEM, 0).addBox(-0.83F, -5.44F, -0.94F, 1.66F, 2.0F, 1.88F),
            PartPose.offsetAndRotation(0.0F, -3.1F, 0.0F, -0.58F, 0.0F, 0.12F));
    }

    private static void addArm(final PartDefinition pelvis, final int side) {
        final PartDefinition arm = pelvis.addOrReplaceChild(side < 0 ? "right_arm" : "left_arm",
            CubeListBuilder.create().texOffs(FELT, 0)
                .addBox(-1.61F, 0.0F, -1.65F, 3.22F, 8.02F, 3.3F)
                .texOffs(HEM, 0).addBox(-2.03F, -1.35F, -2.1F, 4.06F, 3.3F, 4.2F)
                .addBox(-2.05F, 6.72F, -2.03F, 4.1F, 2.72F, 4.06F)
                .texOffs(WINE, 32).addBox(-2.1F, 7.21F, -2.12F, 4.2F, 1.25F, 4.24F)
                .texOffs(BRASS, 32).addBox(-2.13F, 8.42F, -2.14F, 4.26F, 0.41F, 4.28F)
                .addBox(-2.09F, 1.6F, -2.17F, 4.18F, 0.42F, 4.34F)
                .texOffs(SKIN, 0).addBox(-1.26F, 9.22F, -1.26F, 2.52F, 2.46F, 2.52F),
            PartPose.offsetAndRotation(side * 5.82F, -9.75F, -1.83F, side < 0 ? -0.62F : -0.94F, 0.0F, 0.0F));
        if (side < 0) {
            final PartDefinition staff = arm.addOrReplaceChild("staff",
                CubeListBuilder.create().texOffs(INK, 32)
                    .addBox(-0.59F, -14.5F, -0.59F, 1.18F, 27.0F, 1.18F)
                    .texOffs(BRASS, 32).addBox(-0.83F, -14.9F, -0.83F, 1.66F, 2.15F, 1.66F)
                    .addBox(-0.73F, 11.0F, -0.73F, 1.46F, 1.8F, 1.46F)
                    .addBox(-1.85F, -15.17F, -1.04F, 3.7F, 1.0F, 2.08F)
                    .addBox(-1.95F, -17.56F, -0.62F, 0.78F, 2.8F, 1.24F)
                    .addBox(1.17F, -17.56F, -0.62F, 0.78F, 2.8F, 1.24F),
                PartPose.offset(0.0F, 10.48F, -0.92F));
            staff.addOrReplaceChild("stone", CubeListBuilder.create().texOffs(GARNET, 32)
                .addBox(-1.18F, -1.18F, -1.18F, 2.36F, 2.36F, 2.36F)
                .texOffs(SILVER, 0).addBox(-0.92F, -0.98F, -1.24F, 0.58F, 0.58F, 0.55F),
                PartPose.offsetAndRotation(0.0F, -16.69F, 0.0F, 0.0F, 0.0F, Mth.PI * 0.25F));
            staff.addOrReplaceChild("ward", CubeListBuilder.create().texOffs(BRASS, 32)
                .addBox(-0.87F, -0.87F, -0.87F, 1.74F, 1.74F, 1.74F),
                PartPose.offsetAndRotation(0.0F, -20.5F, 0.0F, 0.0F, 0.0F, Mth.PI * 0.25F));
        } else {
            final PartDefinition book = arm.addOrReplaceChild("grimoire",
                CubeListBuilder.create().texOffs(HIDE, 32).addBox(-0.62F, -0.55F, -2.57F, 1.24F, 1.1F, 5.14F),
                PartPose.offset(-0.92F, 10.88F, -1.8F));
            for (final int page : new int[] {-1, 1}) {
                book.addOrReplaceChild(page < 0 ? "right_leaf" : "left_leaf",
                    CubeListBuilder.create().texOffs(WINE, 32)
                        .addBox(-1.74F, -0.28F, -2.56F, 3.48F, 0.56F, 5.12F)
                        .texOffs(SILVER, 0).addBox(-1.58F, -1.0F, -2.35F, 3.16F, 0.75F, 4.7F)
                        .texOffs(HIDE, 32).addBox(-1.08F, -1.08F, -1.4F, 2.16F, 0.2F, 0.35F)
                        .addBox(-1.08F, -1.08F, -0.48F, 2.16F, 0.2F, 0.35F)
                        .addBox(-1.08F, -1.08F, 0.5F, 1.65F, 0.2F, 0.35F)
                        .texOffs(BRASS, 32).addBox(1.5F * page - 0.34F, -0.38F, -2.64F, 0.68F, 0.76F, 0.83F),
                    PartPose.offsetAndRotation(1.7F * page, -0.36F, 0.0F, 0.0F, 0.0F, -page * 0.22F));
            }
        }
    }

    public static void extractRenderState(
        final HedgeCroneEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.activity = Activity.valueOf(entity.presentationActivity().name());
        state.wardPrepared = entity.presentationWardPrepared();
        state.warn = WARN.sample(entity, partialTicks, state.activity == Activity.WARNING);
        state.pose = entity.bossAction().pose(partialTicks);
        state.attackTime = entity.getSwingAnimation(partialTicks);
        state.prepare = PREPARE.sample(entity, partialTicks, state.activity == Activity.PREPARING);
        state.withdraw = WITHDRAW.sample(entity, partialTicks, state.activity == Activity.WITHDRAWING);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pace = state.walkAnimationPos * 0.62F;
        final BossPose pose = state.pose;
        final boolean seal = pose.move() == BossMove.KOSHAY_SIGIL;
        // Widen the stance under the book, then stamp the staff-side boot. The lance
        // and the short defensive jab instead take one direct step at the target.
        final var brace = BossFootwork.step(seal ? pose : BossPose.IDLE, -22, -13, 12, 21);
        final var advance = switch (pose.move()) {
            case KOSHAY_SIGIL -> BossFootwork.step(pose, -10, -1, 4, 12);
            case KOSHAY_LANCE -> BossFootwork.step(pose, -14, -5, 8, 18);
            default -> BossFootwork.step(state.attackTime, 0, 0.34F, 0.56F, 1);
        };
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F)
            * (1 - Math.max(brace.plant(), advance.plant()));
        final float step = Mth.cos(pace) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.071F);
        final float shimmer = state.ageInTicks * 0.34F;
        head.yRot = Mth.lerp(state.prepare, Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.02F, 1.02F), -0.17F)
            + Mth.sin(state.ageInTicks * 0.27F) * 0.12F * state.warn;
        head.xRot += Mth.lerp(state.prepare, Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.42F, 0.48F), 0.44F);
        body.xRot += 0.021F * breath + 0.1F * state.withdraw;
        body.yRot += 0.055F * step;
        final float swing = Mth.sin(pace) * stride;
        final float distance = seal ? 1.55F : pose.active() ? 3.85F : 1.85F;
        final float forward = distance * advance.plant();
        final float shift = 0.76F * brace.plant() - 0.88F * advance.plant() + 0.38F * advance.lift();
        final float sink = 0.39F * advance.plant() - 0.23F * (brace.lift() + advance.lift());
        pelvis.x += shift;
        pelvis.z -= 0.4F * forward;
        pelvis.y += sink;
        // The staff is planted on the seal while his knees bend.
        if (seal) rightArm.y -= 0.4F * advance.plant();
        body.zRot += 0.052F * shift;
        // The robe moves over the feet. Undo that translation on both boot pivots so
        // a planted sole cannot slide or sink while the caster shifts his weight.
        rightLeg.x -= shift + (seal ? 1.52F : 0.68F) * advance.plant();
        leftLeg.x += 1.65F * brace.plant() - shift;
        rightLeg.z -= 0.6F * forward;
        leftLeg.z += 0.4F * forward + 0.88F * brace.plant();
        rightLeg.yRot += (seal ? 0.31F : 0.11F) * advance.plant();
        leftLeg.yRot -= 0.32F * brace.plant();
        boot(rightLeg, 0.52F * step - 0.16F * advance.lift(),
            sink + 0.6F * Math.max(0, swing) + (pose.active() ? 1.85F : 0.96F) * advance.lift());
        boot(leftLeg, -0.52F * step + 0.12F * brace.lift(),
            sink + 0.6F * Math.max(0, -swing) + 1.48F * brace.lift());
        final float sway = 0.045F * Mth.sin(state.ageInTicks * 0.078F) + 0.07F * swing;
        hatTip.xRot += sway;
        // Keep the beard hanging clear of the chest while he looks down at the pages.
        final float hang = -0.85F * (head.xRot + 0.19F);
        rightFork.xRot += sway + hang;
        leftFork.xRot += 0.8F * sway + hang;
        rightBrow.zRot += 0.17F * state.warn;
        leftBrow.y -= 0.29F * state.warn;
        rightArm.xRot -= 0.13F * step + 0.3F * state.warn;
        leftArm.xRot += 0.085F * step + 0.028F * breath - 0.23F * state.prepare;
        leftArm.yRot = 0.19F + 0.18F * state.prepare;
        final float jab = pose.active() ? 0 : advance.plant();
        rightArm.xRot -= 0.39F * jab;
        rightArm.z -= 0.75F * jab;
        body.yRot -= 0.15F * jab;
        float staffTilt = 0.13F + 0.31F * jab;
        float bookTilt = -0.33F - 0.23F * state.prepare;
        staff.zRot = -0.17F + 0.028F * swing;
        if (pose.active()) {
            final float draw = (float) Mth.smoothstep(Math.min(1.0F, pose.windup() / 0.71F));
            final float release = Math.clamp((pose.windup() - 0.79F) / 0.21F, 0.0F, 1.0F);
            final float cast = release * release;
            final float charge = draw * (1.0F - cast);
            final float impact = cast * (1.0F - pose.recovery());
            final float recoil = pose.strike() * impact;
            final float accent = charge + impact;
            final float snap = impact - recoil;
            if (pose.move() == BossMove.KOSHAY_LANCE) {
                // Draw the staff back alongside the shoulder, level it, then recoil at the elbow.
                body.yRot += 0.32F * charge - 0.25F * impact;
                body.xRot += -0.16F * charge + 0.23F * impact - 0.16F * recoil;
                head.yRot -= body.yRot * accent;
                head.xRot -= 0.14F * impact;
                rightArm.xRot -= 0.49F * charge + 0.98F * impact - 0.37F * recoil;
                rightArm.yRot += 0.48F * charge - 0.065F * impact;
                rightArm.z += 1.32F * charge - 1.1F * snap;
                staffTilt += 0.33F * charge + 1.43F * impact - 0.18F * recoil;
                staff.zRot += 0.17F * impact;
                leftArm.xRot += 0.32F * accent;
                leftArm.zRot -= 0.24F * impact;
                bookTilt += 0.3F * accent;
                foldBook(0.46F * accent);
            } else {
                // Read from the open book while tracing the seal, then bring the staff down.
                final float circle = Mth.TWO_PI * pose.windup();
                leftArm.xRot -= 0.46F * charge + 0.17F * impact;
                leftArm.yRot -= 0.18F * charge + 0.09F * impact;
                bookTilt -= 0.29F * charge;
                foldBook(-0.18F * charge + 0.39F * snap);
                head.xRot += 0.23F * charge - 0.15F * impact;
                head.yRot -= 0.31F * charge;
                body.xRot += -0.12F * charge + 0.19F * impact;
                rightArm.xRot -= (1.18F + 0.25F * Mth.sin(circle)) * charge - 0.15F * impact;
                rightArm.yRot += (0.31F + 0.22F * Mth.cos(circle)) * charge + 0.24F * impact;
                staffTilt += (0.24F + 0.22F * Mth.sin(circle)) * charge - 0.13F * impact;
                staff.zRot += 0.28F * Mth.cos(circle) * charge + 0.025F * impact;
            }
            stone.y -= 2.37F * charge;
            stone.yRot += Mth.TWO_PI * pose.windup();
            stone.xScale = stone.yScale = stone.zScale = 1.0F + 0.27F * charge;
            ward.y -= 2.37F * charge;
            rightBrow.zRot += 0.17F * accent;
            leftBrow.zRot -= 0.17F * accent;
            hatTip.xRot += 0.23F * charge - 0.38F * snap + 0.12F * recoil;
            rightFork.xRot += -0.14F * charge - 0.45F * snap + 0.12F * recoil;
            leftFork.xRot += -0.12F * charge - 0.37F * snap + 0.09F * recoil;
        }
        book.xRot = -leftArm.xRot + bookTilt;
        staff.xRot = -rightArm.xRot + staffTilt;
        ward.visible = state.wardPrepared;
        ward.y += 0.48F * Mth.sin(shimmer * 0.62F);
        ward.yRot += shimmer * 0.4F;
    }

    // The toe reaches 3.1 units ahead of the ankle, the heel 1.5 behind it.
    private static void boot(final ModelPart leg, final float pitch, final float lift) {
        leg.xRot += pitch;
        final float toe = Mth.sin(pitch);
        leg.y += 4.0F * (1.0F - Mth.cos(pitch)) - Math.max(3.1F * toe, -1.5F * toe) - lift;
    }

    // The leaf pivots sit in the middle of each page. Move them along an arc to keep the spine closed.
    private void foldBook(final float amount) {
        final float angle = rightLeaf.zRot;
        final float dx = 1.7F * (Mth.cos(angle + amount) - Mth.cos(angle));
        final float rise = 1.7F * (Mth.sin(angle + amount) - Mth.sin(angle));
        rightLeaf.zRot += amount;
        leftLeaf.zRot -= amount;
        rightLeaf.x -= dx;
        leftLeaf.x += dx;
        rightLeaf.y -= rise;
        leftLeaf.y -= rise;
    }

    public enum Activity {
        IDLE,
        WARNING,
        CASTING,
        PREPARING,
        WITHDRAWING,
        RETURNING
    }

    public static final class State extends LivingEntityRenderState {
        public Activity activity = Activity.IDLE;
        public boolean wardPrepared;
        public float warn;
        public BossPose pose = BossPose.IDLE;
        public float attackTime;
        public float prepare;
        public float withdraw;
    }
}
