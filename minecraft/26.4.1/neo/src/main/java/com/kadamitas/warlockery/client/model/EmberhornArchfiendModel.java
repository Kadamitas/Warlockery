package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class EmberhornArchfiendModel extends EntityModel<EmberhornArchfiendModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 128;

    private static final PoseBlend GUARD = new PoseBlend(6.0F);

    private final ModelPart shell;
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart heart;
    private final Side right;
    private final Side left;

    public EmberhornArchfiendModel(final ModelPart root) {
        super(root);
        shell = root.getChild("shell");
        head = shell.getChild("head");
        jaw = head.getChild("jaw");
        heart = shell.getChild("heart");
        right = new Side(root, shell, "right_");
        left = new Side(root, shell, "left_");
    }

    public static LayerDefinition createBodyLayer() {
        // The upper atlas holds shell, coral and pearl swatches. Lower rows carry the face and fitted plates.
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition shell = root.addOrReplaceChild("shell", CubeListBuilder.create()
            .texOffs(96, 72).addBox(-7, -7, -4, 14, 10, 8)
            .texOffs(0, 0).addBox(-5, 2, -3.5F, 10, 6, 7)
            .texOffs(96, 0).addBox(-5.5F, 3.5F, -4, 11, 2, 8)
            .texOffs(144, 96).addBox(-5, 5, -4.15F, 10, 3, 1)
            .texOffs(48, 0).addBox(-5.5F, 5.5F, -4, 11, 2, 8),
            PartPose.offset(0, 5.5F, 0));
        shell.addOrReplaceChild("carapace", CubeListBuilder.create()
            .texOffs(144, 72).addBox(-7.08F, -5, 0, 14.16F, 10, 5)
            .texOffs(48, 0).addBox(-5, -6, -0.5F, 10, 12, 4)
            .texOffs(144, 0).addBox(-5.5F, 3.5F, 0, 11, 3, 3),
            PartPose.offsetAndRotation(0, -2.2F, 2, -0.13F, 0, 0));

        shell.addOrReplaceChild("heart", CubeListBuilder.create()
            .texOffs(0, 48).addBox(-2.5F, -2.5F, -1, 5, 5, 2)
            .texOffs(96, 48).addBox(-1.8F, -1.8F, -1.35F, 3.6F, 3.6F, 2)
            .texOffs(144, 48).addBox(-1, -1, -1.6F, 2, 2, 1),
            PartPose.offsetAndRotation(0, -0.8F, -4.8F, 0, 0, Mth.PI / 4));
        final PartDefinition head = shell.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(0, 72).addBox(-5, -7.5F, -4, 10, 8, 8)
            .texOffs(96, 0).addBox(-4, -8.4F, -3.5F, 8, 1, 7)
            .texOffs(48, 0).addBox(-1, -5, -4.45F, 2, 3.5F, 1),
            PartPose.offset(0, -6.6F, -2.25F));
        head.addOrReplaceChild("jaw", CubeListBuilder.create()
            .texOffs(96, 0).addBox(-3.5F, -0.5F, -4, 7, 2, 4)
            .texOffs(144, 0).addBox(-2.5F, 1.4F, -3.85F, 5, 1, 3)
            .texOffs(48, 24).addBox(-3, -1.55F, -4.3F, 1, 1.75F, 1)
            .texOffs(48, 24).addBox(2, -1.55F, -4.3F, 1, 1.75F, 1),
            PartPose.offset(0, 0.15F, -0.9F));
        addSide(root, shell, head, "left_", 1);
        addSide(root, shell, head, "right_", -1);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void addSide(
        final PartDefinition root, final PartDefinition shell, final PartDefinition head,
        final String name, final int sign
    ) {
        head.addOrReplaceChild(name + "brow", CubeListBuilder.create()
            .texOffs(144, 0).addBox(-2.5F, -1, -0.75F, 5, 1.4F, 2)
            .texOffs(0, 24).addBox(-2.5F, -1.15F, -0.8F, 5, 0.5F, 2),
            PartPose.offsetAndRotation(sign * 2.6F, -4.8F, -4, 0, 0, -sign * 0.32F));

        final PartDefinition horn = head.addOrReplaceChild(name + "horn", CubeListBuilder.create()
            .texOffs(144, 0).addBox(-1.5F, -6, -1.5F, 3, 6, 3)
            .texOffs(0, 24).addBox(-1.55F, -6, -1.55F, 3.1F, 2, 3.1F),
            PartPose.offsetAndRotation(sign * 4.0F, -5.2F, 0, -0.2F, 0, sign * 1.03F));
        final PartDefinition branch = horn.addOrReplaceChild("branch", CubeListBuilder.create()
            .texOffs(0, 48).addBox(-1.25F, -4, -1.25F, 2.5F, 5, 2.5F)
            .texOffs(48, 48).addBox(-1, -6, -1, 2, 3, 2)
            .texOffs(96, 48).addBox(-0.6F, -7.4F, -0.6F, 1.2F, 2, 1.2F),
            PartPose.offsetAndRotation(0, -5.4F, 0, -0.05F, 0, -sign * 0.67F));
        final PartDefinition fork = branch.addOrReplaceChild("fork", CubeListBuilder.create()
            .texOffs(48, 48).addBox(-0.9F, -3.5F, -0.9F, 1.8F, 4, 1.8F),
            PartPose.offsetAndRotation(-sign * 0.4F, -1.5F, -0.15F, 0.1F, 0, -sign * 1.18F));
        fork.addOrReplaceChild("tip", CubeListBuilder.create()
            .texOffs(48, 48).addBox(-0.8F, -2, -0.8F, 1.6F, 2.5F, 1.6F)
            .texOffs(96, 48).addBox(-0.5F, -3, -0.5F, 1, 1.25F, 1),
            PartPose.offsetAndRotation(0, -3, 0, 0, 0, sign * 1.05F));

        shell.addOrReplaceChild(name + "breastplate", CubeListBuilder.create().mirror(sign < 0)
            .texOffs(96, 96).addBox(-3, -3.5F, -1.5F, 6, 7, 3)
            .texOffs(0, 24).addBox(-3.05F, 3.43F, -1.56F, 6.1F, 0.79F, 3.12F),
            PartPose.offsetAndRotation(sign * 4.9F, -1.85F, -4.1F, 0, sign * -0.13F, sign * 0.28F));
        final PartDefinition arm = shell.addOrReplaceChild(name + "arm", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-2.5F, 0, -2.5F, 5, 9, 5)
            .texOffs(144, 0).addBox(-3.05F, 3.4F, -3.05F, 6.1F, 3, 6.1F),
            PartPose.offsetAndRotation(sign * 9.4F, -4.4F, 0, 0.08F, sign * 0.04F, -sign * 0.275F));
        arm.addOrReplaceChild("pauldron", CubeListBuilder.create().mirror(sign < 0)
            .texOffs(48, 72).addBox(-4, -3, -4, 8, 6, 8)
            .texOffs(96, 0).addBox(-3, -4, -3.5F, 6, 1, 7)
            .texOffs(0, 24).addBox(-4.05F, 2.95F, -4.05F, 8.1F, 0.76F, 8.1F),
            PartPose.offsetAndRotation(sign * 1.1F, 0, 0, 0, 0, sign * 0.445F));
        final PartDefinition claw = arm.addOrReplaceChild("claw", CubeListBuilder.create().mirror(sign < 0)
            .texOffs(0, 96).addBox(-4, -1, -3.5F, 8, 7, 6)
            .texOffs(144, 0).addBox(-3, -2, -3, 6, 1.1F, 5),
            PartPose.offsetAndRotation(0, 8, 0, -0.375F, 0, sign * 0.175F));
        claw.addOrReplaceChild("hook", CubeListBuilder.create()
            .texOffs(144, 0).addBox(-1.8F, -1, -2.6F, 3.6F, 5, 5.2F)
            .texOffs(0, 24).addBox(-1.6F - sign * 0.5F, 3.95F, -2.35F, 3.2F, 2, 4.6F)
            .texOffs(0, 24).addBox(-1.5F - sign * 1.5F, 5.85F, -2, 3, 1.5F, 4)
            .texOffs(96, 24).addBox(-1 - sign * 3.6F, 6.1F, -1.6F, 1.8F, 1.3F, 3)
            .texOffs(96, 24).addBox(-0.6F - sign * 2.1F, 1.5F, -1.8F, 1.2F, 1.4F, 3),
            PartPose.offsetAndRotation(sign * 2.65F, 5.7F, -0.5F, -0.13F, 0, -sign * 0.24F));
        claw.addOrReplaceChild("thumb", CubeListBuilder.create()
            .texOffs(144, 0).addBox(-1.5F, -0.5F, -2, 3, 3.7F, 4)
            .texOffs(0, 24).addBox(-1.3F + sign * 0.45F, 3.1F, -1.8F, 2.6F, 1.8F, 3.6F)
            .texOffs(96, 24).addBox(-1.2F + sign * 1.6F, 4.7F, -1.6F, 2.4F, 1.3F, 3),
            PartPose.offsetAndRotation(-sign * 2.5F, 5.7F, -0.5F, 0.02F, 0, sign * 0.49F));

        final PartDefinition leg = root.addOrReplaceChild(name + "leg", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-2.75F, 0, -2.5F, 5.5F, 7, 5),
            PartPose.offset(sign * 3.8F, 12, 0));
        final PartDefinition shin = leg.addOrReplaceChild("shin", CubeListBuilder.create()
            .texOffs(48, 96).addBox(-3, -0.6F, -2.65F, 6, 5, 5),
            PartPose.offset(0, 5, 0));
        shin.addOrReplaceChild("foot", CubeListBuilder.create()
            .texOffs(48, 0).addBox(-3.3F, -0.8F, -4, 6.6F, 2.8F, 7)
            .texOffs(0, 24).addBox(-2.4F, 0, -5.2F, 2, 2, 2)
            .texOffs(0, 24).addBox(0.4F, 0, -5.2F, 2, 2, 2),
            PartPose.offsetAndRotation(0, 5, 0, 0, -sign * 0.13F, 0));
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        // Set the rear foot first. The front foot lands with the pincers and is the first to recover.
        final boolean crash = state.pose.active();
        final var rear = BossFootwork.step(state.pose, -19, -11, 25, 39);
        final var front = crash ? BossFootwork.step(state.pose, -10, 0, 11, 24)
            : BossFootwork.step(state.swing, 0, 0.4F, 0.62F, 1);
        final float planted = Math.max(state.pose.weight(), Math.max(rear.plant(), front.plant()));
        final float speed = Math.clamp(state.walkAnimationSpeed, 0, 1) * (1 - planted);
        final float phase = state.walkAnimationPos * 0.56F;
        final float breath = Mth.sin(state.ageInTicks * 0.115F);
        final float lift = TideMotion.gather(state.pose);
        final float slam = TideMotion.impact(state.pose);
        final float recoil = TideMotion.settle(state.pose);
        final float cast = lift + slam + 0.44F * recoil;
        final float strike = state.attack * (1 - cast);
        shell.y += 0.17F * breath + Mth.cos(phase * 2) * speed * 0.23F;
        shell.y += 2.2F * slam + 0.85F * recoil - 0.48F * lift;
        shell.x += 0.84F * rear.lift() - 0.76F * front.lift() + 0.56F * slam;
        shell.z -= 2.92F * slam + 1.52F * recoil + 0.88F * strike - 0.82F * lift;
        shell.xRot += 0.035F + state.guard * 0.06F + strike * 0.14F - lift * 0.18F + 0.42F * slam + 0.24F * recoil;
        shell.yRot += speed * Mth.cos(phase) * 0.07F - strike * 0.21F;
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.46F, 0.42F) - shell.xRot;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.9F, 0.9F) - shell.yRot * 0.6F;
        jaw.xRot += 0.04F + breath * 0.025F + cast * 0.35F + 0.24F * slam + strike * 0.24F;
        head.xRot += 0.24F * slam + 0.21F * recoil;
        final float pulse = Mth.sin(state.ageInTicks * 0.20F);
        heart.xScale = heart.yScale = 1 + 0.055F * pulse + 0.24F * cast;
        heart.z -= 0.12F * pulse + 0.42F * cast;
        right.step(-1, phase, speed, rear, 2.15F, 1.65F, lift, slam, recoil);
        left.step(1, phase + Mth.PI, speed, front, crash ? -3.65F : -1.86F, crash ? 2.5F : 1.12F,
            lift, slam, recoil);
        right.pose(-1, phase, speed, breath, state.guard, strike, lift, slam, recoil);
        left.pose(1, phase + Mth.PI, speed, breath, state.guard, 0, lift, slam, recoil);
    }

    private static final class Side {
        private final ModelPart arm, claw, thumb, hook, plate, leg, shin, foot;

        Side(final ModelPart root, final ModelPart shell, final String name) {
            arm = shell.getChild(name + "arm");
            claw = arm.getChild("claw");
            thumb = claw.getChild("thumb");
            hook = claw.getChild("hook");
            plate = shell.getChild(name + "breastplate");
            leg = root.getChild(name + "leg");
            shin = leg.getChild("shin");
            foot = shin.getChild("foot");
        }

        void step(final int sign, final float phase, final float speed, final BossFootwork.Step step,
                  final float reach, final float height, final float raise, final float slam, final float recoil) {
            final float swing = Math.max(0, Mth.sin(phase)) * speed;
            final float back = 5.6F * speed * Mth.cos(phase) + reach * step.plant();
            final float lift = height * step.lift() + 1.65F * swing;
            final float fold = 0.24F * raise + 0.61F * slam + 0.34F * recoil + 0.16F * lift;
            // Two equal five-unit links. Fold into the impact without moving the planted ankle.
            final float extension = 10 * Mth.cos(fold);
            final float pitch = (float) Math.asin(Math.clamp(back / extension, -1, 1));
            leg.x += sign * height * 0.53F * step.plant();
            leg.y += 10 - extension * Mth.cos(pitch) - lift;
            leg.xRot = pitch - fold;
            shin.xRot = 2 * fold;
            final var orientation = new Quaternionf().rotationX(-pitch - fold).rotateY(foot.yRot)
                .rotateX(-0.08F * lift).getEulerAnglesZYX(new Vector3f());
            foot.setRotation(orientation.x, orientation.y, orientation.z);
        }

        void pose(final int sign, final float phase, final float speed, final float breath,
                  final float guard, final float strike, final float raise, final float slam, final float recoil) {
            final float stride = speed * Mth.cos(phase);
            plate.x += sign * (raise * 0.95F + slam * 1.15F);
            plate.yRot -= sign * (raise * 0.33F + slam * 0.46F);
            // Open the pincers over the shoulders, drive both down and snap the hooks shut on contact.
            arm.xRot -= stride * 0.28F * (1 - strike) + guard * 0.19F + strike * 1.08F
                + raise * 2.09F + slam * 0.86F + recoil * 0.98F;
            arm.zRot -= sign * (0.03F * breath + 0.21F * raise - 0.16F * slam);
            arm.yRot += sign * (0.07F * guard - 0.08F * strike - 0.78F * raise + 0.23F * slam);
            claw.xRot += 0.05F * breath + 0.11F * Mth.sin(phase) * speed + strike * 0.19F
                + 0.28F * raise + 0.19F * slam - 0.24F * recoil;
            final float snap = 0.032F * breath + 0.36F * strike + guard * 0.065F - 0.29F * raise
                + 0.38F * slam + 0.24F * recoil;
            thumb.zRot -= sign * snap;
            hook.zRot += sign * snap * 0.67F;
        }
    }

    public static void extractRenderState(
        final InfernalHierarchyEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.pose = entity.bossAction().pose(partialTicks);
        state.aggressive = entity.isAggressive();
        state.guard = GUARD.sample(entity, partialTicks, state.aggressive);
        state.swing = entity.getSwingAnimation(partialTicks);
        state.attack = Mth.sin(state.swing * Mth.PI);
    }

    public static final class State extends LivingEntityRenderState {
        public BossPose pose = BossPose.IDLE;
        public float guard;
        public float swing;
        public float attack;
        public boolean aggressive;
    }
}
