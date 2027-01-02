package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.goblin.GoblinPatronRules.Action;
import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.entity.boss.BossPose;
import com.kadamitas.warlockery.entity.goblin.GoblinPatronEntity;
import java.util.WeakHashMap;
import org.joml.Vector3f;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/** A penguin gem merchant with a jeweller's loupe, an assay pick and a travelling sample case. */
public final class StonebrokerModel extends EntityModel<StonebrokerModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 64;

    // Keep each unfolded box within a single 64 x 32 material swatch.
    private record Tile(int u, int v) {}

    private static final Tile INK = new Tile(3, 3);
    private static final Tile SLATE = new Tile(67, 3);
    private static final Tile IVORY = new Tile(131, 3);
    private static final Tile WHITE = new Tile(195, 3);
    private static final Tile PUPIL = new Tile(259, 3);
    private static final Tile AMBER = new Tile(323, 3);
    private static final Tile COPPER = new Tile(3, 35);
    private static final Tile HIDE = new Tile(67, 35);
    private static final Tile LEATHER = new Tile(131, 35);
    private static final Tile GOLD = new Tile(195, 35);
    private static final Tile TEAL = new Tile(259, 35);
    private static final Tile GEM = new Tile(323, 35);

    private static final PoseBlend VOLLEY = new PoseBlend(10.0F);
    private static final PoseBlend APPRAISE = new PoseBlend(6.0F);
    private static final PoseBlend REST = new PoseBlend(5.0F);

    private static final WeakHashMap<GoblinPatronEntity, Release> RELEASES = new WeakHashMap<>();
    private record Release(int sequence, int tick) {}
    private final ModelPart bow;
    private final ModelPart brokerBody;
    private final ModelPart head;
    private final ModelPart appraisalLens;
    private final ModelPart brow;
    private final ModelPart tailWedge;
    private final ModelPart sampleCase;
    private final ModelPart ledger;
    private final ModelPart pendant;
    private final ModelPart assayPick;
    private final Side right;
    private final Side left;

    private static final class Side {
        final ModelPart flipper;
        final ModelPart fan;
        final PenguinLeg leg;

        Side(final ModelPart root, final String prefix) {
            flipper = root.getChild(prefix + "flipper");
            fan = flipper.getChild(prefix + "feather_fan");
            leg = PenguinLeg.create(root, prefix);
        }
    }

    public StonebrokerModel(final ModelPart root) {
        super(root);
        bow = root.getChild("recurve");
        brokerBody = root.getChild("broker_body");
        head = brokerBody.getChild("head");
        appraisalLens = head.getChild("appraisal_lens");
        brow = head.getChild("brow");
        tailWedge = brokerBody.getChild("tail_wedge");
        sampleCase = brokerBody.getChild("sample_case");
        ledger = brokerBody.getChild("ledger");
        pendant = brokerBody.getChild("clasp");
        right = new Side(root, "right_");
        left = new Side(root, "left_");
        assayPick = right.fan.getChild("assay_pick");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition body = root.addOrReplaceChild(
            "broker_body",
            CubeListBuilder.create()
                .texOffs(INK.u, INK.v).addBox(-7, -6, -5.5F, 14, 15, 11)
                .texOffs(INK.u, INK.v).addBox(-6, -8.5F, -5, 12, 19.5F, 9)
                .texOffs(INK.u, INK.v).addBox(-4.5F, -11, -4.8F, 9, 4, 8)
                .texOffs(SLATE.u, SLATE.v).addBox(-6, -4, 4.7F, 12, 11, 2)
                .texOffs(IVORY.u, IVORY.v).addBox(-5, -4, -6.6F, 10, 12, 2)
                .texOffs(IVORY.u, IVORY.v).addBox(-4, 7.5F, -5.95F, 8, 2, 2)
                .texOffs(WHITE.u, WHITE.v).addBox(-4, -6.8F, -6.2F, 8, 4, 2),
            PartPose.offsetAndRotation(0, 10, 0.5F, 0.025F, 0, 0)
        );
        body.addOrReplaceChild(
            "tail_wedge",
            CubeListBuilder.create()
                .texOffs(INK.u, INK.v).addBox(-3.5F, -1, -1, 7, 6, 4)
                .texOffs(SLATE.u, SLATE.v).addBox(-2, 4.6F, -0.7F, 4, 2, 3),
            PartPose.offsetAndRotation(0, 6.5F, 4, 1.04F, 0, 0)
        );
        body.addOrReplaceChild(
            "collar",
            CubeListBuilder.create()
                .texOffs(TEAL.u, TEAL.v).addBox(-7.2F, -1, -6.5F, 14.4F, 2, 12.25F)
                .texOffs(HIDE.u, HIDE.v).addBox(-7.1F, 0.6F, -6.4F, 14.2F, 1, 12),
            PartPose.offset(0, -5.9F, 0)
        );
        createNecklace(body);
        createHead(body);
        createTradeGear(body);
        createBow(root);
        createSide(root, "right_", -1);
        createSide(root, "left_", 1);
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    private static void createNecklace(final PartDefinition body) {
        for (int sign : new int[]{-1, 1}) {
            body.addOrReplaceChild(
                sign < 0 ? "right_chain" : "left_chain",
                CubeListBuilder.create()
                    .texOffs(GOLD.u, GOLD.v).addBox(-0.42F, 0, -0.4F, 0.84F, 6.3F, 0.88F)
                    .texOffs(TEAL.u, TEAL.v).addBox(-0.7F, 0, -0.64F, 1.4F, 2.35F, 1.2F)
                    .texOffs(TEAL.u, TEAL.v).addBox(-0.64F, 3, -0.65F, 1.28F, 1.65F, 1.2F),
                PartPose.offsetAndRotation(sign * 4.85F, -5.65F, -6.72F, 0, 0, sign * 0.83F)
            );
        }
        final PartDefinition clasp = body.addOrReplaceChild(
            "clasp",
            CubeListBuilder.create()
                .texOffs(GOLD.u, GOLD.v).addBox(-0.6F, -0.52F, -0.5F, 1.2F, 1.26F, 1)
                .texOffs(TEAL.u, TEAL.v).addBox(-0.5F, 3.38F, -0.55F, 1, 1.75F, 1)
                .texOffs(GOLD.u, GOLD.v).addBox(-0.45F, 4.96F, -0.5F, 0.9F, 0.73F, 1),
            PartPose.offset(0, -1.63F, -7.05F)
        );
        clasp.addOrReplaceChild(
            "goblinite_pendant",
            CubeListBuilder.create()
                .texOffs(GOLD.u, GOLD.v).addBox(-1.65F, -1.65F, -0.6F, 3.3F, 3.3F, 1)
                .texOffs(TEAL.u, TEAL.v).addBox(-1.37F, -1.37F, -1, 2.74F, 2.74F, 1)
                .texOffs(GEM.u, GEM.v).addBox(-0.84F, -0.84F, -1.38F, 1.68F, 1.68F, 1),
            PartPose.offsetAndRotation(0, 1.98F, 0, 0, 0, Mth.PI / 4)
        );
    }

    private static void createHead(final PartDefinition body) {
        final PartDefinition head = body.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(INK.u, INK.v).addBox(-6.5F, -7, -5, 13, 9, 10)
                .texOffs(INK.u, INK.v).addBox(-5.5F, -8, -4, 11, 2, 8)
                .texOffs(WHITE.u, WHITE.v).addBox(-5, -1.6F, -5.55F, 10, 4, 2)
                .texOffs(IVORY.u, IVORY.v).addBox(-4.5F, 1, -5.3F, 9, 2, 6),
            PartPose.offsetAndRotation(0, -9.6F, -1.5F, -0.045F, 0, -0.035F)
        );
        for (int sign : new int[]{-1, 1}) {
            head.addOrReplaceChild(
                sign < 0 ? "right_cheek" : "left_cheek",
                CubeListBuilder.create()
                    .texOffs(WHITE.u, WHITE.v).addBox(-2.44F, -2.6F, -0.66F, 4.88F, 6, 2)
                    .texOffs(WHITE.u, WHITE.v).addBox(sign * 1.18F - 1.5F, -1.6F, -0.4F, 3, 4.94F, 5)
                    .texOffs(PUPIL.u, PUPIL.v).addBox(-1 - sign * 0.4F, -1, -0.92F, 2, 2, 1)
                    .texOffs(WHITE.u, WHITE.v).addBox(-0.8F - sign * 0.4F, -0.85F, -1.02F, 0.64F, 0.64F, 0.5F),
                PartPose.offset(4 * sign, -1.8F, -5)
            );
        }
        head.addOrReplaceChild(
            "brow",
            CubeListBuilder.create()
                .texOffs(SLATE.u, SLATE.v).addBox(-1.6F, -0.5F, -0.5F, 3.2F, 0.69F, 1),
            PartPose.offsetAndRotation(-3.6F, -4.07F, -5.46F, 0, 0, 0.17F)
        );
        head.addOrReplaceChild(
            "beak",
            CubeListBuilder.create()
                .texOffs(AMBER.u, AMBER.v).addBox(-3, -1, -2.55F, 6, 2, 3)
                .texOffs(AMBER.u, AMBER.v).addBox(-2, -0.94F, -4.25F, 4, 1.8F, 2)
                .texOffs(COPPER.u, COPPER.v).addBox(-2.5F, 0.7F, -3.2F, 5, 1, 4),
            PartPose.offsetAndRotation(0, 0.52F, -5.32F, 0.11F, 0, 0)
        );
        head.addOrReplaceChild(
            "appraisal_lens",
            CubeListBuilder.create()
                .texOffs(GOLD.u, GOLD.v).addBox(-1.95F, -2.05F, -0.45F, 3.9F, 0.52F, 0.94F)
                .texOffs(GOLD.u, GOLD.v).addBox(-1.95F, 1.53F, -0.45F, 3.9F, 0.52F, 0.94F)
                .texOffs(GOLD.u, GOLD.v).addBox(-2, -1.54F, -0.45F, 0.52F, 3.08F, 0.9F)
                .texOffs(GOLD.u, GOLD.v).addBox(1.48F, -1.54F, -0.45F, 0.52F, 3.08F, 0.9F)
                .texOffs(GOLD.u, GOLD.v).addBox(1.82F, -0.15F, -0.38F, 1.3F, 0.8F, 0.8F)
                .texOffs(GOLD.u, GOLD.v).addBox(2.75F, -0.13F, -0.34F, 0.5F, 0.7F, 5),
            PartPose.offsetAndRotation(3.6F, -1.8F, -6.14F, 0, 0, -0.055F)
        );
        final PartDefinition cap = head.addOrReplaceChild(
            "merchant_cap",
            CubeListBuilder.create()
                .texOffs(HIDE.u, HIDE.v).addBox(-6.6F, -1, -5.25F, 13.2F, 2, 10.5F)
                .texOffs(TEAL.u, TEAL.v).addBox(-8, -3, -5.85F, 15, 3, 12)
                .texOffs(TEAL.u, TEAL.v).addBox(-7.4F, -4, -4.6F, 13, 1.5F, 10)
                .texOffs(GOLD.u, GOLD.v).addBox(-5.6F, -1.3F, -6.14F, 2, 2, 1),
            PartPose.offsetAndRotation(0, -6.45F, 0, -0.08F, 0, 0.12F)
        );
        cap.addOrReplaceChild(
            "quill",
            CubeListBuilder.create()
                .texOffs(IVORY.u, IVORY.v).addBox(-0.45F, -5, -0.5F, 1, 5, 1)
                .texOffs(WHITE.u, WHITE.v).addBox(-1.35F, -5.8F, -0.45F, 2, 3, 1)
                .texOffs(WHITE.u, WHITE.v).addBox(-1.1F, -6.75F, -0.35F, 1, 1, 1),
            PartPose.offsetAndRotation(-4.9F, -0.72F, -6, -0.035F, 0, -0.77F)
        );
    }

    private static void createTradeGear(final PartDefinition body) {
        final PartDefinition pack = body.addOrReplaceChild(
            "sample_case",
            CubeListBuilder.create()
                .texOffs(HIDE.u, HIDE.v).addBox(-3, 0, -2.4F, 6, 6, 5)
                .texOffs(LEATHER.u, LEATHER.v).addBox(-3.5F, -0.4F, -2.7F, 7, 2, 6)
                .texOffs(LEATHER.u, LEATHER.v).addBox(-1, 1.25F, -2.55F, 2, 4, 1)
                .texOffs(GOLD.u, GOLD.v).addBox(-1, 2.1F, -2.84F, 2, 1, 1),
            PartPose.offsetAndRotation(5.5F, 2.6F, -5.88F, 0, -0.33F, -0.08F)
        );
        for (int sign : new int[]{-1, 1}) {
            pack.addOrReplaceChild(
                sign < 0 ? "raw_stone" : "cut_stone",
                CubeListBuilder.create()
                    .texOffs(TEAL.u, TEAL.v).addBox(-1.48F, -3.9F, -1.48F, 2.96F, 5, 2.96F)
                    .texOffs(GEM.u, GEM.v).addBox(-1.43F, -3.88F, -1.52F, 2.86F, 4.2F, 1)
                    .texOffs(GEM.u, GEM.v).addBox(-1.16F, -5.05F, -1.16F, 2.32F, 1.2F, 2.32F)
                    .texOffs(GEM.u, GEM.v).addBox(-0.7F, -6.15F, -0.7F, 1.4F, 1.2F, 1.4F),
                PartPose.offsetAndRotation(sign * 1.3F, sign > 0 ? 0.3F : 1.48F, 0, 0.14F, sign * 0.68F, sign * 0.225F)
            );
        }
        body.addOrReplaceChild(
            "ledger",
            CubeListBuilder.create()
                .texOffs(IVORY.u, IVORY.v).addBox(-3, -0.6F, -0.5F, 6, 8, 2)
                .texOffs(LEATHER.u, LEATHER.v).addBox(-3.5F, -1, -1.4F, 7, 9, 1)
                .texOffs(LEATHER.u, LEATHER.v).addBox(-3.5F, -1, 1.4F, 7, 9, 1)
                .texOffs(HIDE.u, HIDE.v).addBox(2.25F, -1.05F, -1.6F, 1.5F, 9.1F, 4.2F)
                .texOffs(HIDE.u, HIDE.v).addBox(-3.8F, 2.5F, -1.7F, 3, 2, 4.4F)
                .texOffs(GOLD.u, GOLD.v).addBox(-2, 2.55F, 2.2F, 2, 2, 1),
            PartPose.offsetAndRotation(2.4F, -2.95F, 7.2F, 0.02F, 0.25F, 0.035F)
        );
        final PartDefinition quiver = body.addOrReplaceChild(
            "quiver",
            CubeListBuilder.create()
                .texOffs(HIDE.u, HIDE.v).addBox(-2, -4, -2, 4, 11, 4)
                .texOffs(LEATHER.u, LEATHER.v).addBox(-2.5F, -4.6F, -2.5F, 5, 2, 5)
                .texOffs(GOLD.u, GOLD.v).addBox(-2.2F, 5, -2.2F, 4.4F, 1, 4.4F),
            PartPose.offsetAndRotation(-4.3F, -2.45F, 6.95F, -0.12F, -0.05F, -0.44F)
        );
        for (int sign : new int[]{-1, 1}) {
            quiver.addOrReplaceChild(
                sign < 0 ? "outer_bolt" : "inner_bolt",
                CubeListBuilder.create()
                    .texOffs(LEATHER.u, LEATHER.v).addBox(-0.5F, -6, -0.5F, 1, 7, 1)
                    .texOffs(IVORY.u, IVORY.v).addBox(-1, -6.1F, -0.55F, 2, 3, 1.1F),
                PartPose.offsetAndRotation(sign, -4.3F, 0, 0, sign * 0.52F, sign * 0.105F)
            );
        }
    }

    private static void createSide(final PartDefinition root, final String prefix, final int sign) {
        final PartDefinition flipper = root.addOrReplaceChild(
            prefix + "flipper",
            CubeListBuilder.create()
                .texOffs(INK.u, INK.v).addBox(sign - 1.5F, -1.65F, -2.5F, 3, 10, 5)
                .texOffs(SLATE.u, SLATE.v).addBox(sign * 2.2F - 0.5F, -0.5F, -1.75F, 1, 7, 4),
            PartPose.offsetAndRotation(sign * 7.22F, 5, -0.13F, -0.12F, sign * -0.18F, sign * -0.36F)
        );
        flipper.addOrReplaceChild(
            prefix + "bracelet",
            CubeListBuilder.create()
                .texOffs(GOLD.u, GOLD.v).addBox(-1.88F, -1.14F, -2.74F, 3.76F, 2.28F, 5.48F)
                .texOffs(TEAL.u, TEAL.v).addBox(-2, -0.79F, -2.87F, 4, 1.58F, 5.74F)
                .texOffs(GEM.u, GEM.v).addBox(-0.68F, -0.59F, -3.18F, 1.36F, 1.18F, 1),
            PartPose.offset(sign * 1.1F, 6.94F, 0)
        );
        final PartDefinition fan = flipper.addOrReplaceChild(
            prefix + "feather_fan",
            CubeListBuilder.create()
                .texOffs(INK.u, INK.v).addBox(-1.25F, 0, -2, 2.5F, 6, 4)
                .texOffs(INK.u, INK.v).addBox(-1, 5.7F, -1.4F, 2, 2, 3)
                .texOffs(SLATE.u, SLATE.v).addBox(-0.6F, 7.6F, -0.6F, 1.2F, 1.2F, 2),
            PartPose.offsetAndRotation(sign * 1.2F, 7, 0.3F, 0.08F, 0, sign * 0.18F)
        );
        if (sign < 0) {
            createAssayPick(fan);
        }
        final PartDefinition leg = root.addOrReplaceChild(
            prefix + "leg",
            CubeListBuilder.create()
                .texOffs(INK.u, INK.v).addBox(-2.5F, 0, -2.5F, 5, 5.6F, 5),
            PartPose.offset(sign * 4.1F, 16.5F, 0.5F)
        );
        final PartDefinition foot = leg.addOrReplaceChild(
            prefix + "webbed_foot",
            CubeListBuilder.create(),
            PartPose.offset(0, 5.5F, 0)
        );
        foot.addOrReplaceChild(
            "toes",
            CubeListBuilder.create()
                .texOffs(COPPER.u, COPPER.v).addBox(-3, 0, -4.5F, 6, 2, 7)
                .texOffs(AMBER.u, AMBER.v).addBox(-3.5F, 0.5F, -6.25F, 7, 1.47F, 3)
                .texOffs(AMBER.u, AMBER.v).addBox(-1.5F, 0.65F, -7.2F, 3, 1.29F, 1),
            PartPose.offsetAndRotation(0, 0, 0, 0, sign * -0.2F, 0)
        );
    }

    private static void createAssayPick(final PartDefinition fan) {
        final PartDefinition pick = fan.addOrReplaceChild(
            "assay_pick",
            CubeListBuilder.create()
                .texOffs(LEATHER.u, LEATHER.v).addBox(-0.65F, -8.55F, -0.65F, 1.3F, 11.25F, 1.3F)
                .texOffs(HIDE.u, HIDE.v).addBox(-0.8F, -2.5F, -0.8F, 1.6F, 4.85F, 1.6F)
                .texOffs(GOLD.u, GOLD.v).addBox(-0.9F, 2.18F, -0.9F, 1.8F, 0.95F, 1.8F)
                .texOffs(GOLD.u, GOLD.v).addBox(-0.9F, -6.78F, -0.9F, 1.8F, 1, 1.8F)
                .texOffs(TEAL.u, TEAL.v).addBox(-2.85F, -8.8F, -1.08F, 6.32F, 2.12F, 2.16F)
                .texOffs(GEM.u, GEM.v).addBox(3.27F, -8.99F, -1.24F, 0.92F, 2.5F, 2.48F)
                .texOffs(GOLD.u, GOLD.v).addBox(-0.7F, -9.08F, -1.24F, 1.4F, 2.7F, 2.48F),
            PartPose.offsetAndRotation(-1.32F, 4.35F, -1.42F, 0.94F, -0.24F, -0.4F)
        );
        pick.addOrReplaceChild(
            "assay_point",
            CubeListBuilder.create()
                .texOffs(TEAL.u, TEAL.v).addBox(-2.57F, -0.88F, -0.86F, 2.95F, 1.76F, 1.72F)
                .texOffs(GEM.u, GEM.v).addBox(-4.28F, -0.42F, -0.54F, 1.96F, 1.04F, 1.08F),
            PartPose.offsetAndRotation(-2.53F, -7.79F, 0, 0, 0, -0.52F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float pace = state.walkAnimationPos * 0.56F;
        final float stride = Math.clamp(state.walkAnimationSpeed, 0, 1);
        final float waddle = Mth.sin(pace) * stride;
        final float step = Mth.cos(pace) * stride;
        final float breath = Mth.sin(state.ageInTicks * 0.094F);
        final float bob = -0.32F * step * step - 0.11F * breath;
        final float commit = state.pose.active() ? 0 : Math.clamp(state.actionProgress, 0, 1);
        // Inspecting a new claim can finish before the next sync. Keep a quiet tap in the
        // stationary routine, with the same 20-tick rhythm as an explicit appraisal.
        final float t = state.ageInTicks % 20;
        final float rest = (state.ageInTicks + 60) % 160;
        final float idle = state.rest * (1 - stride) * ease(rest / 5) * ease((20 - rest) / 5);
        final float inspect = state.archer || state.pose.active() ? 0 : Math.max(state.appraise, idle) * (1 - commit);
        final float release = ease((t - 7) / 4);
        final float rebound = ease((t - 11) / 3);
        final float raise = inspect * (ease(t / 7) - release);
        final float tap = inspect * (release - rebound);
        final float settle = inspect * (rebound - ease((t - 14) / 6));
        final float roll = waddle * 0.092F;
        brokerBody.y += bob;
        brokerBody.zRot += roll;
        brokerBody.xRot += commit * 0.09F + inspect * 0.045F + tap * 0.08F - raise * 0.04F;
        pendant.zRot += 0.52F * roll + 0.07F * raise - 0.1F * settle;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -1.12F, 1.12F) + 0.15F * inspect;
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.55F, 0.46F)
            + 0.022F * breath + 0.12F * inspect - 0.13F * commit;
        // Extend the neck on a downward glance so the loupe clears the collar.
        head.xRot = Math.min(head.xRot, 0.37F);
        final float nod = Math.max(0, head.xRot);
        head.y -= nod * 3.55F;
        head.z -= nod * 3.2F;
        head.zRot += 0.13F * inspect - 0.62F * roll;
        brow.y -= 0.32F * inspect;
        brow.zRot += 0.16F * inspect;
        appraisalLens.zRot -= 0.11F * inspect;
        tailWedge.yRot += 0.075F * breath - 0.1F * step;
        sampleCase.zRot -= 0.42F * roll;
        sampleCase.xRot -= 0.07F * step + 0.11F * inspect;
        ledger.zRot -= 0.46F * roll;
        ledger.xRot += 0.045F * step;
        footwork(state, step, waddle);
        animateSide(right, -1, step, waddle, bob, breath, inspect);
        animateSide(left, 1, step, waddle, bob, breath, inspect);
        right.flipper.xRot += -0.98F * raise + 0.08F * tap - 0.32F * settle;
        right.flipper.yRot += 0.36F * raise + 0.1F * settle - 0.1F * inspect;
        right.fan.xRot += -0.12F * raise + 0.24F * tap;
        assayPick.xRot += 0.95F * raise + 1.6F * tap + 0.93F * settle;
        assayPick.yRot += 0.28F * raise - 0.07F * tap;
        bow.visible = state.archer || state.pose.active();
        assayPick.visible = !bow.visible;
        if (bow.visible) aimBow(state, step, breath);
    }

    private static void createBow(final PartDefinition root) {
        final var bow = root.addOrReplaceChild("recurve", CubeListBuilder.create()
            .texOffs(HIDE.u, HIDE.v).addBox(-1, -3, -1, 2, 6, 2), PartPose.offset(3, 6, -12));
        for (int side : new int[]{-1, 1}) {
            final String name = side < 0 ? "upper" : "lower";
            bow.addOrReplaceChild(name + "_band", CubeListBuilder.create()
                .texOffs(GOLD.u, GOLD.v).addBox(-1.5F, -0.5F, -1.5F, 3, 1, 3),
                PartPose.offset(0, side * 2.8F, 0));
            final var limb = bow.addOrReplaceChild(name, CubeListBuilder.create()
                .texOffs(LEATHER.u, LEATHER.v).addBox(-1, side < 0 ? -7 : 0, -1, 2, 7, 2)
                .texOffs(TEAL.u, TEAL.v).addBox(-1.16F, side < 0 ? -5.6F : 0.6F, -1.26F, 2.32F, 5, 1.65F)
                .texOffs(GEM.u, GEM.v).addBox(-0.6F, side < 0 ? -4.4F : 1.4F, -1.48F, 1.2F, 3, 0.7F),
                PartPose.offset(0, side * 3, 0));
            final var tip = limb.addOrReplaceChild("tip", CubeListBuilder.create()
                .texOffs(HIDE.u, HIDE.v).addBox(-0.77F, side < 0 ? -4.35F : -0.15F, -0.77F, 1.54F, 4.5F, 1.54F)
                .texOffs(GOLD.u, GOLD.v).addBox(-1, side < 0 ? -4.5F : 3, -1, 2, 1.5F, 2),
                PartPose.offsetAndRotation(0, side * 6.5F, 0, side * 0.54F, 0, 0));
            tip.addOrReplaceChild("hook", CubeListBuilder.create()
                .texOffs(IVORY.u, IVORY.v).addBox(-0.5F, side < 0 ? -1.8F : 0, -0.54F, 1, 2, 1),
                PartPose.offsetAndRotation(0, side * 4, 0, -side * 1.23F, 0, 0));
            bow.addOrReplaceChild(name + "_string", CubeListBuilder.create()
                .texOffs(IVORY.u, IVORY.v).addBox(-0.2F, 0, -0.2F, 0.4F, 12, 0.4F), PartPose.ZERO);
        }
        for (int i = -1; i <= 1; i++) {
            bow.addOrReplaceChild("shaft_" + i, CubeListBuilder.create()
                .texOffs(LEATHER.u, LEATHER.v).addBox(-0.36F, -0.36F, -14, 0.72F, 0.72F, 14)
                .texOffs(IVORY.u, IVORY.v).addBox(-0.35F, -1, -4, 0.7F, 2, 3)
                .texOffs(AMBER.u, AMBER.v).addBox(-0.9F, -0.3F, -4, 1.8F, 0.6F, 3)
                .texOffs(GEM.u, GEM.v).addBox(-0.9F, -0.9F, -15.35F, 1.8F, 1.8F, 2)
                .texOffs(IVORY.u, IVORY.v).addBox(-0.45F, -0.45F, -16.76F, 0.9F, 0.9F, 1.6F),
                PartPose.offsetAndRotation(0, 0, 3, i * 0.36652F, 0, 0));
        }
    }

    private void footwork(final State state, final float step, final float waddle) {
        // Deadeye steps toward the shot. Fan opens a wider base under the
        // horizontal bow. Set the drawing-side heel before lifting the bow side.
        final BossPose pose = state.pose;
        final boolean spread = pose.move() == BossMove.BROKER_FAN;
        final var rear = spread ? BossFootwork.step(pose, -23, -15, 15, 22)
            : BossFootwork.step(pose, -21, -15, 18, 24);
        final var lead = spread ? BossFootwork.step(pose, -14, -6, 6, 14)
            : BossFootwork.step(pose, -14, -6, 8, 17);
        final var volley = BossFootwork.step(state.actionProgress, 0, 0.75F, 1, 2);
        final float ordinary = state.archer ? (1 - Math.max(rear.plant(), lead.plant()))
            * (1 - Math.clamp(state.walkAnimationSpeed, 0, 1)) : 0;
        final float press = ordinary * volley.plant();
        final float rise = ordinary * volley.lift();
        final float walk = 1 - Math.max(press, Math.max(rear.plant(), lead.plant()));
        final float recoil = pose.active() ? pose.strike() * lead.plant() : state.recoil * press;
        final float hipX = 1.08F * rear.lift() - 1.28F * lead.lift() - 0.78F * rise
            + (spread ? 0.48F : 1.12F) * lead.plant() + 0.74F * press - 0.5F * recoil;
        final float hipZ = 0.58F * rear.plant() - (spread ? 0.95F : 1.78F) * lead.plant()
            - 0.8F * press + 0.42F * recoil;
        // Clear the raised web with the hem before settling low into the shot.
        brokerBody.y -= 0.84F * (rear.lift() + lead.lift()) + 0.5F * rise;
        brokerBody.x += hipX;
        brokerBody.z += hipZ;
        right.leg.place(hipX, hipZ, (spread ? -2.68F : -1.18F) * rear.plant(),
            2.55F * step * walk + (spread ? 1.25F : 2.06F) * rear.plant(),
            1.1F * Math.max(0, waddle) * walk + 1.86F * rear.lift(),
            (spread ? 0.42F : 0.62F) * rear.plant());
        left.leg.place(hipX, hipZ, (spread ? 2.78F : 1.25F) * lead.plant() + 0.98F * press,
            -2.55F * step * walk - (spread ? 1.83F : 3.86F) * lead.plant() - 2.68F * press,
            1.1F * Math.max(0, -waddle) * walk + 2.26F * lead.lift() + 1.58F * rise,
            (spread ? -0.32F : 0.19F) * lead.plant() + 0.18F * press);
    }

    private void aimBow(final State state, final float step, final float breath) {
        final BossPose pose = state.pose;
        final boolean special = pose.active();
        final boolean spread = pose.move() == BossMove.BROKER_FAN;
        final float raised = special ? ease(pose.windup() * 1.9F) * (1 - pose.recovery()) : state.actionProgress;
        final float kick = special ? pose.strike() * (1 - pose.recovery()) : state.recoil;
        final float draw = special ? pose.windup() * (1 - ease(pose.strike() * 4))
            : state.actionProgress * state.tension;
        final float crouch = (spread ? 1.9F : 0.7F) * raised;
        brokerBody.y += crouch;
        brokerBody.yRot += 0.64F * raised;
        brokerBody.xRot += 0.08F * raised - 0.16F * kick;
        head.yRot -= 0.64F * raised;
        head.zRot += 0.14F * draw;
        sampleCase.z += 3.7F * raised;
        bow.x = brokerBody.x + 6.9F - 5.9F * raised;
        bow.y = 9.8F - 4.6F * raised + crouch + 0.29F * step + 0.13F * breath - 0.86F * kick;
        bow.z = brokerBody.z - 13.1F - 4.4F * raised - 0.78F * kick;
        bow.zRot = Mth.lerp(raised, 0.93F + 0.04F * step, spread ? 1.47F : 0.19F);
        bow.yRot = -0.46F * (1 - raised);
        bow.xRot = Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.34F, 0.32F) * raised;
        final float nock = 3.7F + 5.25F * draw;
        bend("upper", -1, draw, nock);
        bend("lower", 1, draw, nock);
        for (int i = -1; i <= 1; i++) {
            final ModelPart arrow = bow.getChild("shaft_" + i);
            arrow.z = nock;
            arrow.visible = (i == 0 || spread) && raised > 0.16F && draw > 0.035F
                && (special ? pose.windup() < 1 : state.action == Action.LEDGER_VOLLEY && kick < 0.76F);
        }
        final var grip = new Vector3f(bow.x, bow.y, bow.z);
        final var string = new Vector3f(0, 0, nock).rotateX(bow.xRot).rotateY(bow.yRot)
            .rotateZ(bow.zRot).add(grip);
        final var drawingHand = new Vector3f(-10, 14, -8).lerp(string, raised);
        drawingHand.x -= (special ? 5.2F : 2.5F) * kick;
        drawingHand.z += 2.3F * kick;
        reach(left, 1, grip);
        reach(right, -1, drawingHand);
    }

    private void bend(final String name, final int side, final float draw, final float nock) {
        final ModelPart limb = bow.getChild(name);
        limb.xRot = side * (0.15F + 0.26F * draw);
        final float endAngle = limb.xRot + limb.getChild("tip").xRot;
        // Both ends stay attached as the limbs flex and the nock springs forward.
        final float dy = side * (3 + 6.5F * Mth.cos(limb.xRot) + 3.9F * Mth.cos(endAngle));
        final float dz = side * (6.5F * Mth.sin(limb.xRot) + 3.9F * Mth.sin(endAngle)) - nock;
        final ModelPart string = bow.getChild(name + "_string");
        string.z = nock;
        string.xRot = (float) Math.atan2(dz, dy);
        string.yScale = (float) Math.hypot(dy, dz) / 12;
    }

    private void reach(final Side side, final int sign, final Vector3f hand) {
        final ModelPart arm = side.flipper;
        final ModelPart fan = side.fan;
        final var shoulder = new Vector3f(sign * 7.22F, -5, -0.63F).rotateY(brokerBody.yRot)
            .add(brokerBody.x, brokerBody.y, brokerBody.z);
        arm.setPos(shoulder.x, shoulder.y, shoulder.z);
        final var axis = new Vector3f(hand).sub(shoulder);
        final float length = Math.max(axis.length(), 0.01F);
        axis.div(length);
        final var elbow = new Vector3f(sign, 0.68F, 0.18F);
        elbow.fma(-elbow.dot(axis), axis);
        if (elbow.lengthSquared() < 1.0E-6F) elbow.set(0, 1, 0);
        final float slack = 7.4F * 7.4F - 0.25F * length * length;
        elbow.normalize((float) Math.sqrt(0.5 * (slack + Math.hypot(slack, 10.0))))
            .fma(length / 2, axis);
        arm.xRot = (float) Math.atan2(-Math.hypot(elbow.x, elbow.z), elbow.y);
        arm.yRot = (float) Math.atan2(-elbow.x, -elbow.z);
        arm.zRot = 0;
        final var local = new Vector3f(hand).sub(shoulder).sub(elbow).rotateY(-arm.yRot).rotateX(-arm.xRot);
        fan.setPos(0, elbow.length(), 0);
        fan.xRot = (float) Math.atan2(local.z, Math.hypot(local.x, local.y));
        fan.yRot = 0;
        fan.zRot = (float) Math.atan2(-local.x, local.y);
        fan.yScale = local.length() / 7.3F;
    }

    private static float ease(final float t) {
        final float x = Math.clamp(t, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static void animateSide(
        final Side side, final int sign, final float step, final float waddle, final float bob,
        final float breath, final float inspect
    ) {
        side.flipper.y += bob + sign * 0.66F * waddle;
        side.flipper.xRot += sign * 0.22F * step;
        side.flipper.zRot -= sign * 0.026F * breath;
        side.fan.zRot -= sign * 0.05F * waddle;
        if (sign < 0) {
            side.flipper.xRot = Mth.lerp(inspect, side.flipper.xRot, -0.52F);
            side.fan.xRot -= 0.16F * inspect;
        }
    }

    public static void extractRenderState(
        final GoblinPatronEntity entity,
        final State state,
        final float partialTicks
    ) {
        state.pose = entity.bossAction().pose(partialTicks);
        state.action = entity.presentationAction();
        state.archer = entity.isArcheryActive() || state.action == Action.LEDGER_VOLLEY;
        final int sequence = entity.arrowSequence();
        Release shot = RELEASES.get(entity);
        if (shot == null || shot.sequence != sequence) {
            shot = new Release(sequence, shot == null ? entity.tickCount - 8 : entity.tickCount);
            RELEASES.put(entity, shot);
        }
        // Loosen the string once per actual shot. Never jerk the flipper to full
        // recoil on the packet frame or draw a phantom arrow after the last shot.
        final float elapsed = entity.tickCount - shot.tick + partialTicks;
        final float loose = ease(elapsed / 1.45F);
        final float reload = ease((elapsed - 1.45F) / 2.55F);
        state.recoil = loose * (1 - reload);
        state.tension = 1 - loose + (state.action == Action.LEDGER_VOLLEY ? reload : 0);
        state.actionProgress = VOLLEY.sample(entity, partialTicks, state.action == Action.LEDGER_VOLLEY);
        state.appraise = APPRAISE.sample(entity, partialTicks,
            state.action == Action.QUIET_LEDGER || state.action == Action.APPRAISE_CONTEXT);
        state.rest = REST.sample(entity, partialTicks,
            state.action == Action.IDLE || state.action == Action.WATCH_CLAIM);
    }

    public static final class State extends LivingEntityRenderState {
        public BossPose pose = BossPose.IDLE;
        public Action action = Action.IDLE;
        public boolean archer;
        public float recoil;
        public float tension = 1;
        public float actionProgress;
        public float appraise;
        public float rest;
    }
}
