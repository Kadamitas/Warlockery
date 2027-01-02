package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronEntity;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.Action;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Vector3f;

/** A towering emperor-penguin forge patron built around the forge and a two-handed maul. */
public final class ForgewardenModel extends EntityModel<ForgewardenModel.State>
    implements ArmedModel<ForgewardenModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 160;

    // Three forged Goblinite finishes in the clear strip below the feet.
    private static final int PATINA = 2;
    private static final int JADE = 50;
    private static final int MINT = 98;
    private static final int METAL_V = 114;

    private static final PoseBlend HAMMER = new PoseBlend(4.0F);
    private static final PoseBlend SURGE = new PoseBlend(5.0F);
    private static final PoseBlend WARD = new PoseBlend(4.0F);
    private static final PoseBlend INSPECT = new PoseBlend(5.0F);
    private static final PoseBlend REST = new PoseBlend(5.0F);

    private final ModelPart furnaceBody;
    private final ModelPart head;
    private final ModelPart furnaceBrow;
    private final ModelPart heatedBellyPlate;
    private final ModelPart furnaceCore;
    private final ModelPart tailWedge;
    private final ModelPart shoulderYoke;
    private final ModelPart backBellows;
    private final ModelPart chimneyBank;
    private final ModelPart hangingTongs;
    private static final float HALF_GRIP = 5.4F;
    private static final float HEAD_OFFSET = 24.25F;
    private final ModelPart swing;
    private final ModelPart haft;
    private final Flipper right;
    private final Flipper left;
    private final PenguinLeg rightLeg;
    private final PenguinLeg leftLeg;

    public ForgewardenModel(final ModelPart root) {
        super(root);
        furnaceBody = root.getChild("furnace_body");
        head = furnaceBody.getChild("head");
        furnaceBrow = head.getChild("furnace_brow");
        heatedBellyPlate = furnaceBody.getChild("heated_belly_plate");
        furnaceCore = furnaceBody.getChild("furnace_core");
        tailWedge = furnaceBody.getChild("tail_wedge");
        shoulderYoke = furnaceBody.getChild("shoulder_yoke");
        backBellows = furnaceBody.getChild("back_bellows");
        chimneyBank = backBellows.getChild("chimney_bank");
        hangingTongs = furnaceBody.getChild("tool_belt").getChild("hanging_tongs");
        swing = root.getChild("hammer_swing");
        haft = swing.getChild("haft");
        right = new Flipper(root, "right");
        left = new Flipper(root, "left");
        rightLeg = PenguinLeg.create(root, "right_");
        leftLeg = PenguinLeg.create(root, "left_");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition body = root.addOrReplaceChild(
            "furnace_body",
            CubeListBuilder.create().texOffs(0, 0)
                .addBox(-7.5F, -11.0F, -5.5F, 15.0F, 21.0F, 11.0F),
            PartPose.offsetAndRotation(0.0F, 7.3F, 0.4F, 0.06F, 0.0F, 0.0F)
        );
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create().texOffs(54, 0)
                .addBox(-6.0F, -6.0F, -4.5F, 12.0F, 9.0F, 9.0F)
                .texOffs(74, 1).addBox(-4.5F, -4.0F, -4.7F, 2.0F, 2.0F, 1.0F)
                .texOffs(74, 1).addBox(2.5F, -4.0F, -4.7F, 2.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -9.65F, -2.9F, -0.07F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "beak",
            CubeListBuilder.create().texOffs(98, 0)
                .addBox(-3.5F, -1.5F, -5.0F, 7.0F, 3.0F, 5.0F)
                .texOffs(102, 4).addBox(-2.5F, -1.45F, -6.5F, 5.0F, 2.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 0.87F, -4.29F, 0.062F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "furnace_brow",
            CubeListBuilder.create().texOffs(130, 0)
                .addBox(-6.5F, -2.0F, -5.0F, 13.0F, 4.0F, 10.0F)
                .texOffs(140, 8).addBox(-6.0F, -0.15F, -5.58F, 12.0F, 1.0F, 1.0F)
                .texOffs(JADE - 1, METAL_V).addBox(-6.55F, -1.87F, -5.18F, 13.1F, 1.4F, 10.36F)
                .texOffs(PATINA, METAL_V).addBox(-1.76F, -1.65F, -6.0F, 3.52F, 2.65F, 1.15F)
                .texOffs(MINT, METAL_V).addBox(-0.98F, -1.3F, -6.31F, 1.96F, 1.98F, 1.0F),
            PartPose.offsetAndRotation(0.0F, -6.65F, -0.41F, 0.035F, 0.0F, 0.03F)
        );
        body.addOrReplaceChild(
            "heated_belly_plate",
            CubeListBuilder.create().texOffs(0, 24)
                .addBox(-5.5F, -9.0F, -1.0F, 11.0F, 18.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 0.75F, -5.65F, -0.04F, 0.0F, 0.0F)
        );
        body.addOrReplaceChild(
            "furnace_core",
            CubeListBuilder.create().texOffs(30, 24)
                .addBox(-3.0F, -3.5F, -1.0F, 6.0F, 7.0F, 2.0F)
                .texOffs(139, 9).addBox(-4.0F, -3.76F, -1.48F, 8.0F, 1.0F, 1.0F)
                .texOffs(139, 9).addBox(-4.0F, 2.95F, -1.49F, 8.0F, 1.0F, 1.0F)
                .texOffs(140, 2).addBox(-4.0F, -2.85F, -1.41F, 1.0F, 6.0F, 1.0F)
                .texOffs(140, 2).addBox(3.0F, -2.85F, -1.41F, 1.0F, 6.0F, 1.0F)
                .texOffs(13, 1).addBox(-3.0F, -1.37F, -1.35F, 6.0F, 1.0F, 1.0F)
                .texOffs(13, 1).addBox(-3.0F, 0.95F, -1.35F, 6.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 1.8F, -6.32F, -0.06F, 0.0F, 0.0F)
        );
        body.addOrReplaceChild(
            "tail_wedge",
            CubeListBuilder.create().texOffs(50, 24)
                .addBox(-3.5F, 0.0F, -1.0F, 7.0F, 6.0F, 8.0F),
            PartPose.offsetAndRotation(0.0F, 6.8F, 5.1F, 0.82F, 0.0F, 0.0F)
        );
        final PartDefinition yoke = body.addOrReplaceChild(
            "shoulder_yoke",
            CubeListBuilder.create().texOffs(82, 24)
                .addBox(-8.5F, -2.0F, -6.0F, 17.0F, 4.0F, 12.0F),
            PartPose.offsetAndRotation(0.0F, -5.9F, 0.3F, 0.04F, 0.02F, -0.06F)
        );
        createTorc(body);
        yoke.addOrReplaceChild(
            "right_yoke_plate",
            CubeListBuilder.create().texOffs(142, 24)
                .addBox(-5.0F, -2.0F, -3.5F, 6.0F, 5.0F, 7.0F)
                .texOffs(JADE, METAL_V).addBox(-5.12F, 1.5F, -3.63F, 6.24F, 1.28F, 7.26F)
                .texOffs(MINT, METAL_V).addBox(-3.0F, -0.5F, -3.93F, 2.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(-7.55F, -0.5F, -0.45F, 0.03F, 0.0F, -0.24F)
        );
        yoke.addOrReplaceChild(
            "left_yoke_plate",
            CubeListBuilder.create().texOffs(0, 46)
                .addBox(-1.0F, -2.0F, -3.5F, 6.0F, 5.0F, 7.0F)
                .texOffs(JADE, METAL_V).addBox(-1.12F, 1.5F, -3.63F, 6.24F, 1.28F, 7.26F)
                .texOffs(MINT, METAL_V).addBox(1.0F, -0.5F, -3.93F, 2.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(7.55F, -0.3F, -0.45F, 0.03F, 0.0F, 0.22F)
        );
        final PartDefinition bellows = body.addOrReplaceChild(
            "back_bellows",
            CubeListBuilder.create().texOffs(28, 46)
                .addBox(-6.0F, -5.0F, -1.5F, 12.0F, 10.0F, 4.0F)
                .texOffs(140, 1).addBox(-5.0F, -3.0F, 2.03F, 10.0F, 1.0F, 1.0F)
                .texOffs(140, 1).addBox(-5.0F, 0.0F, 2.03F, 10.0F, 1.0F, 1.0F)
                .texOffs(140, 1).addBox(-5.0F, 3.0F, 2.03F, 10.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 0.1F, 6.2F, -0.03F, 0.0F, 0.04F)
        );
        final PartDefinition chimneys = bellows.addOrReplaceChild(
            "chimney_bank",
            CubeListBuilder.create().texOffs(62, 46)
                .addBox(-5.0F, -2.0F, -1.5F, 10.0F, 4.0F, 3.0F),
            PartPose.offsetAndRotation(0.0F, -4.8F, 1.4F, 0.0F, 0.0F, 0.0F)
        );
        chimneys.addOrReplaceChild(
            "right_chimney",
            CubeListBuilder.create().texOffs(90, 46)
                .addBox(-1.5F, -6.0F, -1.5F, 3.0F, 7.0F, 3.0F)
                .texOffs(140, 2).addBox(-2.0F, -6.65F, -2.0F, 4.0F, 2.0F, 4.0F)
                .texOffs(17, 2).addBox(-1.0F, -6.82F, -1.0F, 2.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(-3.1F, -1.4F, 0.0F, -0.08F, 0.0F, -0.08F)
        );
        chimneys.addOrReplaceChild(
            "left_chimney",
            CubeListBuilder.create().texOffs(104, 46)
                .addBox(-1.5F, -5.0F, -1.5F, 3.0F, 6.0F, 3.0F)
                .texOffs(140, 2).addBox(-2.0F, -5.65F, -2.0F, 4.0F, 2.0F, 4.0F)
                .texOffs(17, 2).addBox(-1.0F, -5.82F, -1.0F, 2.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(3.1F, -1.4F, 0.0F, -0.08F, 0.0F, 0.1F)
        );
        final PartDefinition belt = body.addOrReplaceChild(
            "tool_belt",
            CubeListBuilder.create().texOffs(118, 46)
                .addBox(-8.0F, -1.5F, -5.5F, 16.0F, 3.0F, 11.0F),
            PartPose.offsetAndRotation(0.0F, 7.4F, -0.56F, 0.02F, 0.0F, 0.0F)
        );
        belt.addOrReplaceChild(
            "hanging_tongs",
            CubeListBuilder.create().texOffs(0, 68)
                .addBox(-1.0F, -1.0F, -1.0F, 2.0F, 9.0F, 2.0F),
            PartPose.offsetAndRotation(7.7F, 0.25F, -2.85F, 0.05F, 0.0F, -0.16F)
        );
        belt.addOrReplaceChild(
            "belt_buckle",
            CubeListBuilder.create().texOffs(12, 68)
                .addBox(-2.0F, -1.5F, -1.0F, 4.0F, 3.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, 0.0F, -5.99F, 0.0F, 0.0F, 0.0F)
        );

        createHammer(root);
        final PartDefinition rightLeg = root.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create().texOffs(0, 90)
                .addBox(-3.0F, -0.55F, -3.0F, 6.0F, 7.0F, 6.0F),
            PartPose.offset(-5.25F, 15.55F, -0.22F)
        );
        rightLeg.addOrReplaceChild(
            "right_webbed_foot",
            CubeListBuilder.create().texOffs(24, 90)
                .addBox(-3.5F, 0.0F, -6.0F, 7.0F, 2.0F, 8.0F)
                .texOffs(32, 94).addBox(-2.5F, 0.88F, -7.2F, 5.0F, 1.0F, 2.0F)
                .texOffs(32, 94).addBox(-1.5F, 0.84F, -8.03F, 3.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 6.45F, 0, 0, 0.14F, 0)
        );
        final PartDefinition leftLeg = root.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create().texOffs(62, 90)
                .addBox(-3.0F, -0.55F, -3.0F, 6.0F, 7.0F, 6.0F),
            PartPose.offset(5.25F, 15.55F, -0.22F)
        );
        leftLeg.addOrReplaceChild(
            "left_webbed_foot",
            CubeListBuilder.create().texOffs(86, 90)
                .addBox(-3.5F, 0.0F, -6.0F, 7.0F, 2.0F, 8.0F)
                .texOffs(32, 94).addBox(-2.5F, 0.88F, -7.2F, 5.0F, 1.0F, 2.0F)
                .texOffs(32, 94).addBox(-1.5F, 0.84F, -8.03F, 3.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 6.45F, 0, 0, -0.14F, 0)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    // Small contiguous swatches on the patron's own atlas. Scale the solid swatches rather
    // than letting large metal plates sample the next island on the texture.
    private enum Finish {
        LEATHER(49, 138, 6), WRAP(97, 138, 6), DARK(145, 138, 6), STEEL(140, 10, 2),
        EDGE(140, 0, 3), GOLD(1, 138, 4), COAL(32, 73, 1), FIRE(32, 26, 1),
        PATINATED(PATINA, METAL_V, 7), GREEN(JADE, METAL_V, 6), GLOW(MINT, METAL_V, 2);

        private final int u;
        private final int v;
        private final int size;

        Finish(final int u, final int v, final int size) {
            this.u = u;
            this.v = v;
            this.size = size;
        }
    }

    private static void block(final PartDefinition parent, final String name, final Finish finish,
                              final float x, final float y, final float z,
                              final float w, final float h, final float d) {
        final float n = finish.size;
        parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(finish.u, finish.v)
            .addBox(-n / 2, -n / 2, -n / 2, n, n, n), new PartPose(x, y, z, 0, 0, 0, w / n, h / n, d / n));
    }

    private static void createHammer(final PartDefinition root) {
        final var pivot = root.addOrReplaceChild("hammer_swing", CubeListBuilder.create(),
            PartPose.offset(0, 10.7F, -12.7F));
        final var haft = pivot.addOrReplaceChild("haft", CubeListBuilder.create(),
            PartPose.rotation(0, 0, 0.38F));
        block(haft, "oak", Finish.LEATHER, -5.6F, 0, 0, 30, 2.5F, 2.5F);
        block(haft, "grip", Finish.WRAP, 0, 0, 0, 16.86F, 2.75F, 2.75F);
        block(haft, "heel", Finish.PATINATED, 9.42F, 0, 0, 1.76F, 4, 4);
        block(haft, "butt", Finish.GOLD, 10.51F, 0, 0, 1, 3, 3);
        block(haft, "throat", Finish.PATINATED, -18.0F, 0, 0, 4.2F, 4.8F, 4.8F);
        block(haft, "knurl", Finish.WRAP, -12.52F, 0, 0, 3.81F, 2.64F, 2.64F);
        block(haft, "ferrule", Finish.GOLD, -16.17F, 0, 0, 1.15F, 5.1F, 5.1F);

        // A double-faced die, with bright forged striking plates at either end.
        final var head = haft.addOrReplaceChild("hammer_head", CubeListBuilder.create(),
            PartPose.offset(-HEAD_OFFSET, 0, 0));
        block(head, "billet", Finish.DARK, 0, 0, 0, 9.2F, 14.3F, 8.7F);
        block(head, "socket", Finish.PATINATED, 0, 0, 0, 10.8F, 8.6F, 10.3F);
        block(head, "keystone", Finish.STEEL, -5.72F, 0, 0, 1.3F, 4.9F, 5);
        block(head, "boss", Finish.GOLD, -6.29F, 0, 0, 1.1F, 2.6F, 2.6F);
        for (int sign : new int[]{-1, 1}) {
            final String side = sign < 0 ? "right" : "left";
            createFlipper(root, side, sign);
            block(haft, side + "_glove", Finish.COAL, sign * HALF_GRIP, 0, 0, 4.8F, 4.4F, 4.8F);
            block(haft, side + "_knuckle", Finish.STEEL, sign * HALF_GRIP, 0, -2.25F, 4, 3.3F, 1);
            block(haft, side + "_collar", Finish.GOLD, sign * 8.42F, 0, 0, 1, 3.1F, 3.1F);

            block(head, side + "_binding", Finish.GOLD, 0, sign * 4.46F, 0, 10.1F, 1.22F, 9.8F);
            block(head, side + "_die", Finish.STEEL, 0, sign * 7.78F, 0, 10.5F, 1.93F, 9.8F);
            block(head, side + "_face", Finish.EDGE, 0, sign * 9.12F, 0, 9.64F, 1.1F, 9);
            block(head, side + "_cheek", Finish.GREEN, 0, 0, sign * 5.1F, 9.35F, 6.52F, 1.14F);
            final var seal = head.addOrReplaceChild(side + "_seal", CubeListBuilder.create(),
                PartPose.offsetAndRotation(0, 0, sign * 5.73F, 0, 0, Mth.PI / 4));
            block(seal, "rim", Finish.DARK, 0, 0, 0, 5.75F, 5.75F, 1);
            block(seal, "gold", Finish.GOLD, 0, 0, sign * 0.36F, 4.35F, 4.35F, 1);
            block(seal, "hearth", Finish.FIRE, 0, 0, sign * 0.67F, 2.89F, 2.89F, 1);
            for (int end : new int[]{-1, 1}) {
                block(head, side + "_stud_" + end, Finish.GLOW, end * 4, 0, sign * 5.74F, 1, 1.55F, 1);
            }
        }
    }

    private static void createFlipper(final PartDefinition root, final String side, final int sign) {
        root.addOrReplaceChild(side + "_flipper", CubeListBuilder.create()
            .texOffs(28, 68).addBox(-2, -0.85F, -2, 4, 10, 4), PartPose.offset(sign * 9.5F, 2, 0));
        final var cuff = root.addOrReplaceChild(side + "_bracer", CubeListBuilder.create(),
            PartPose.offset(sign * 9.5F, 10, 0));
        block(cuff, "arm", Finish.DARK, 0, 3.93F, 0, 4.5F, 8.75F, 4.5F);
        block(cuff, "rim", Finish.GREEN, 0, 1, 0, 5.1F, 1.4F, 5.1F);
        block(cuff, "brace", Finish.STEEL, 0, 3.4F, 0, 4.85F, 3.8F, 4.85F);
        block(cuff, "clasp", Finish.GOLD, 0, 5.46F, 0, 4.97F, 1, 4.97F);
        if (sign > 0) {
            block(cuff, "ward_plate", Finish.PATINATED, 2.47F, 3.21F, 0, 1.6F, 7.62F, 6.1F);
            block(cuff, "ward_rune", Finish.GLOW, 3.41F, 3.21F, 0, 1, 2.6F, 2.6F);
        }
    }

    private static void createTorc(final PartDefinition body) {
        for (int sign : new int[]{-1, 1}) {
            body.addOrReplaceChild(
                sign < 0 ? "right_torc" : "left_torc",
                CubeListBuilder.create()
                    .texOffs(PATINA, METAL_V).addBox(-3.65F, -1.06F, -0.96F, 7.3F, 2.12F, 2.34F)
                    .texOffs(JADE, METAL_V).addBox(-3.52F, -0.69F, -1.23F, 7.04F, 1.38F, 1)
                    .texOffs(MINT, METAL_V).addBox(-0.43F, -1, -1.42F, 0.86F, 2, 2),
                PartPose.offsetAndRotation(sign * 4.72F, -5.01F, -6.33F, 0, 0, sign * -0.36F)
            );
            body.addOrReplaceChild(
                sign < 0 ? "right_torc_finial" : "left_torc_finial",
                CubeListBuilder.create()
                    .texOffs(JADE, METAL_V).addBox(-1.26F, -1.26F, -1, 2.52F, 2.52F, 2)
                    .texOffs(MINT, METAL_V).addBox(-0.71F, -0.71F, -1.36F, 1.42F, 1.42F, 1),
                PartPose.offsetAndRotation(sign * 1.94F, -3.85F, -7.33F, 0, 0, Mth.PI / 4)
            );
        }
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.12F, 1.12F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.55F, 0.46F);
        final float pace = state.walkAnimationPos * 0.52F;
        final float stride = Math.min(state.walkAnimationSpeed, 1.0F);
        final float waddle = Mth.sin(pace) * stride;
        final float step = Mth.cos(pace) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.094F);
        final float bob = -0.31F * step * step - 0.08F * breath;
        furnaceBody.y += bob;
        furnaceBody.zRot += waddle * 0.095F;
        head.zRot -= waddle * 0.045F;
        head.xRot += 0.022F * breath;
        tailWedge.yRot += Mth.sin(state.ageInTicks * 0.085F) * 0.065F;
        hangingTongs.zRot += Mth.sin(state.ageInTicks * 0.13F) * 0.08F - waddle * 0.1F;
        backBellows.zScale += 0.045F * breath + 0.15F * state.surge;
        chimneyBank.xRot += Mth.sin(state.ageInTicks * 0.055F) * 0.012F;
        furnaceCore.zScale += Mth.sin(state.ageInTicks * 0.22F) * 0.035F + 0.18F * state.surge;
        // Let both ends of the ordinary swing meet the held pose at zero velocity.
        final float hit = ease(1 - Math.abs(2 * state.swingAnimation - 1));
        final float raised = (1 - hit) * Math.max(state.actionProgress, state.surge);
        final float guard = (1 - raised) * (1 - hit) * state.ward;
        // Keep sampling the underlying activity while braced. On release it must match
        // the next idle, walk or inspection frame even if that activity is mid-cycle.
        final float free = state.pose.active() ? 1 - special(state.pose) : 1;
        final float available = (1 - raised) * (1 - hit) * (1 - guard) * (1 - stride);
        final float t = state.ageInTicks % 20;
        final float work = available * Math.max(state.inspect,
            state.rest * ((state.ageInTicks + 120) % 180 < 20 ? 1 : 0));
        final float drop = ease((t - 6) / 6);
        final float lift = work * (ease(t / 6) - drop);
        final float tap = work * (drop - ease((t - 12) / 7));
        furnaceBody.xRot += free * (-0.1F * raised + 0.21F * hit - 0.06F * lift + 0.12F * tap);
        head.xRot += free * (0.1F * raised - 0.17F * hit + 0.16F * tap);
        heatedBellyPlate.zScale += free * state.surge * 0.08F;
        furnaceBrow.xRot -= free * state.surge * 0.12F;
        furnaceBody.yRot -= free * 0.55F * hit;
        head.yRot += free * 0.48F * hit;
        swing.x += free * (-2.8F * raised + 5 * hit + 1.4F * step);
        swing.y += free * (bob + 0.22F * breath - 6.2F * raised + 1.9F * hit - 4 * guard - 3 * lift + 1.8F * tap);
        swing.z -= free * 2.38F * hit;
        swing.yRot += free * (0.11F + 0.08F * step - 0.48F * raised - 1.36F * hit - 0.22F * lift - 0.48F * tap);
        haft.zRot += free * (0.03F * breath + 0.045F * waddle + 0.39F * raised - 0.36F * hit
            - 0.21F * guard + 0.28F * lift - 0.31F * tap);
        haft.xRot += free * (-0.15F - 0.11F * raised + 0.15F * hit + 0.15F * tap);
        footwork(state, free, hit, step, waddle);
        right.reach(furnaceBody, swing, haft, -1);
        left.reach(furnaceBody, swing, haft, 1);
    }

    private void footwork(final State state, final float free, final float hit,
                          final float step, final float waddle) {
        // Set the back foot first, then stride into the blow. Recover in reverse
        // order, keeping the support foot fixed through the other foot's arc.
        final BossPose pose = state.pose;
        final boolean sweep = pose.move() == BossMove.FORGE_SWEEP;
        final var back = sweep ? BossFootwork.step(pose, -16, -10, 18, 26)
            : BossFootwork.step(pose, -23, -16, 19, 28);
        final var lead = sweep ? BossFootwork.step(pose, -9, -3, 9, 17)
            : BossFootwork.step(pose, -15, -4, 8, 18);
        // Either the remaining tell or the swing holds the shorter ordinary
        // step. This also lets a cancelled tell unwind without a second stomp.
        final float commit = state.actionProgress + hit * (1 - state.actionProgress);
        final var shortStep = BossFootwork.step(commit, 0, 0.78F, 1, 2);
        final float ordinary = free * (1 - Math.clamp(state.walkAnimationSpeed, 0, 1));
        final float press = ordinary * shortStep.plant();
        final float rise = ordinary * shortStep.lift();
        final float walk = 1 - Math.max(press, Math.max(lead.plant(), back.plant()));
        final float across = sweep ? 1.95F * pose.strike() : 0;
        final float hipX = 1.36F * (lead.lift() - back.lift()) + (across - 1.22F) * lead.plant()
            + 0.86F * rise - 0.87F * press * hit;
        final float hipZ = 0.72F * back.plant() - 2.15F * lead.plant() - 1.18F * press * hit;
        furnaceBody.x += hipX;
        furnaceBody.z += hipZ;
        swing.x += hipX;
        swing.z += hipZ;
        rightLeg.place(hipX, hipZ, (sweep ? -1.35F : -1.8F) * lead.plant() - press,
            2.95F * step * walk - (sweep ? 3.6F : 4.5F) * lead.plant() - 2.9F * press,
            Math.max(0, waddle) * walk + 2.65F * lead.lift() + 1.72F * rise,
            (sweep ? -0.42F : -0.18F) * lead.plant() - 0.15F * press);
        leftLeg.place(hipX, hipZ, (sweep ? 2.85F : 1.48F) * back.plant(),
            -2.95F * step * walk + (sweep ? 1.32F : 2.15F) * back.plant(),
            Math.max(0, -waddle) * walk + 1.82F * back.lift(),
            (sweep ? -0.62F : -0.3F) * back.plant());
    }

    private float special(final BossPose pose) {
        // Coil, accelerate through the last part of the windup, then let the weight settle.
        final float drive = ease((pose.windup() - 0.38F) / 0.62F);
        final float ready = ease(pose.windup() / 0.47F) - drive;
        final float contact = drive * (1 - pose.recovery());
        final float brace = ready + contact;
        final float rebound = Mth.sin(Mth.PI * pose.strike());
        furnaceBody.y += 1.38F * contact - 0.62F * ready - 0.44F * rebound;
        backBellows.zScale += 0.32F * ready - 0.14F * contact;
        chimneyBank.xRot -= 0.16F * rebound;
        furnaceCore.zScale += 0.36F * ready + 0.2F * rebound;
        shoulderYoke.zRot += 0.12F * ready - 0.09F * contact;
        furnaceBrow.xRot -= 0.2F * brace;
        hangingTongs.y -= 1.5F * contact;
        if (pose.move() == BossMove.FORGE_SLAM) {
            furnaceBody.xRot += -0.13F * ready + 0.32F * contact - 0.06F * rebound;
            head.xRot += 0.12F * ready - 0.15F * contact;
            furnaceBody.yRot -= 0.66F * contact;
            head.yRot += 0.58F * contact;
            swing.x = -5.6F * ready + 6.5F * contact;
            // Bottom striking plate sits at Y=24 on release. The haft springs back before the lift.
            swing.y += -9.1F * ready + 3.61F * contact - 0.8F * rebound;
            swing.z -= 2.78F * contact;
            swing.yRot -= 0.58F * ready + 1.30F * contact;
            haft.zRot += 0.82F * ready - 0.38F * contact + 0.13F * rebound;
            hangingTongs.xRot += 0.24F * contact - 0.38F * rebound;
        } else if (pose.move() == BossMove.FORGE_SWEEP) {
            final float through = pose.strike() * contact;
            final float twist = 0.46F * ready - 0.69F * contact - 0.79F * through;
            furnaceBody.yRot += twist;
            head.yRot -= 0.82F * twist;
            // Carry the rear hand around the waist in torso space. A straight interpolation
            // between world-space endpoints would pull the butt through the apron on return.
            final float across = -1.64F * ready + 0.82F * contact + 1.06F * through;
            final float forward = swing.z - 1.72F * contact - 0.64F * through;
            swing.x = across * Mth.cos(twist) + forward * Mth.sin(twist);
            swing.y -= 2.7F * ready + 1.43F * contact;
            swing.z = forward * Mth.cos(twist) - across * Mth.sin(twist);
            swing.yRot += 0.49F * ready - 1.14F * contact - 1.04F * through;
            haft.zRot += -0.21F * ready - 0.36F * contact + 0.22F * through;
            // Turn the die flat for the horizontal strike, leading with its broad face.
            haft.xRot -= Mth.HALF_PI * brace;
            hangingTongs.zRot -= 0.42F * twist + 0.24F * rebound;
            tailWedge.yRot -= twist;
        }
        return brace;
    }

    private record Flipper(ModelPart upper, ModelPart cuff) {
        Flipper(final ModelPart root, final String side) {
            this(root.getChild(side + "_flipper"), root.getChild(side + "_bracer"));
        }

        // The grips belong to the haft. Each elbow bends outward between its grip and the
        // moving shoulder, so both flippers stay attached through elevation, roll and yaw.
        void reach(final ModelPart body, final ModelPart swing, final ModelPart haft, final int side) {
            final Vector3f shoulder = new Vector3f(side * 9.52F, -5.55F, -0.48F)
                .rotateX(body.xRot).rotateY(body.yRot).rotateZ(body.zRot).add(body.x, body.y, body.z);
            final Vector3f hand = new Vector3f(side * HALF_GRIP, 0, 0)
                .rotateZ(haft.zRot).rotateY(swing.yRot).add(swing.x, swing.y, swing.z);
            final Vector3f axis = new Vector3f(hand).sub(shoulder);
            final float distance = Math.max(0.001F, axis.length());
            axis.div(distance);
            final Vector3f elbow = new Vector3f(side, 0.84F, 0.34F);
            elbow.fma(-elbow.dot(axis), axis);
            // Soften the last bit of extension so the elbow never snaps into lockout.
            final float slack = 8.6F * 8.6F - distance * distance / 4;
            final float bend = (float) Math.sqrt(0.5 * (slack + Math.hypot(slack, 14.0)));
            elbow.normalize(bend).add(shoulder).fma(distance / 2, axis);
            aim(upper, shoulder, elbow);
            aim(cuff, elbow, hand);
        }

        private static void aim(final ModelPart joint, final Vector3f start, final Vector3f end) {
            final float dx = end.x - start.x;
            final float dy = end.y - start.y;
            final float dz = end.z - start.z;
            joint.x = start.x;
            joint.y = start.y;
            joint.z = start.z;
            // Use yaw for heading. A forward-pointing forearm has almost no XY
            // projection, so solving for roll there made the cuff spin at full reach.
            joint.yRot = (float) Math.atan2(-dx, -dz);
            joint.xRot = (float) Math.atan2(-Math.hypot(dx, dz), dy);
            joint.yScale = start.distance(end) / 8;
        }
    }

    private static float ease(final float t) {
        final float x = Math.clamp(t, 0, 1);
        return x * x * (3 - 2 * x);
    }

    @Override
    public void translateToHand(final State state, final HumanoidArm arm, final PoseStack poseStack) {
        swing.translateAndRotate(poseStack);
        haft.translateAndRotate(poseStack);
        poseStack.translate((arm == HumanoidArm.LEFT ? HALF_GRIP : -HALF_GRIP) / 16, 0, 0);
    }

    public static void extractRenderState(
        final GoblinPatronEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.pose = entity.bossAction().pose(partialTicks);
        state.action = entity.presentationAction();
        state.actionProgress = HAMMER.sample(entity, partialTicks, state.action == Action.HAMMER_COMMIT);
        state.surge = SURGE.sample(entity, partialTicks, state.action == Action.FORGE_SURGE);
        state.ward = WARD.sample(entity, partialTicks, state.action == Action.WARD_STANCE || state.action == Action.INTERPOSE);
        state.inspect = INSPECT.sample(entity, partialTicks,
            state.action == Action.INSPECT_FORGE || state.action == Action.COMMISSION);
        state.rest = REST.sample(entity, partialTicks, state.action == Action.IDLE);
    }

    public static final class State extends ArmedEntityRenderState {
        public BossPose pose = BossPose.IDLE;
        public Action action = Action.IDLE;
        public float actionProgress;
        public float surge;
        public float ward;
        public float inspect;
        public float rest;
    }
}
