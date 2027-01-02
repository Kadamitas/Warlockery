package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.guardian.UmbralSigilEntity;
import com.kadamitas.warlockery.entity.guardian.UmbralSigilRules;
import com.kadamitas.warlockery.entity.guardian.UmbralSigilRules.Phase;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

public final class UmbralSigilModel extends EntityModel<UmbralSigilModel.State> {
    public static final int TEXTURE_WIDTH = 384;
    public static final int TEXTURE_HEIGHT = 128;

    // Two rows of 64-pixel material tiles, in atlas order.
    private enum Tile {
        SHADOW, SLATE, BASALT, AMETHYST, EDGE, INK,
        RUNE, CORE, GLINT, BRONZE, GOLD, PALE_GOLD;

        final int u = (ordinal() % 6) * 64;
        final int v = (ordinal() / 6) * 64;
    }

    private static final PoseBlend SEAL = new PoseBlend(7.0F);

    private final ModelPart core;
    private final ModelPart innerRing;
    private final ModelPart outerRing;
    private final ModelPart leftProng;
    private final ModelPart centerProng;
    private final ModelPart rightProng;

    public UmbralSigilModel(final ModelPart root) {
        super(root);
        core = root.getChild("faceted_core");
        innerRing = root.getChild("inner_ring");
        outerRing = root.getChild("outer_ring");
        leftProng = root.getChild("left_prong");
        centerProng = root.getChild("center_prong");
        rightProng = root.getChild("right_prong");
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();

        // A square cut on point gives the stone a diamond profile from either side.
        final PartDefinition core = root.addOrReplaceChild(
            "faceted_core",
            CubeListBuilder.create(),
            PartPose.offset(0.0F, 9.5F, 0.0F)
        );
        core.addOrReplaceChild(
            "lodestone",
            CubeListBuilder.create()
                .texOffs(Tile.BASALT.u, Tile.BASALT.v).addBox(-3.0F, -3.0F, -2.0F, 6.0F, 6.0F, 4.0F)
                .texOffs(Tile.AMETHYST.u, Tile.AMETHYST.v).addBox(-2.0F, -2.0F, -2.5F, 4.0F, 4.0F, 1.0F)
                .texOffs(Tile.AMETHYST.u, Tile.AMETHYST.v).addBox(-2.0F, -2.0F, 1.5F, 4.0F, 4.0F, 1.0F)
                .texOffs(Tile.INK.u, Tile.INK.v).addBox(-1.5F, -1.5F, -2.72F, 3.0F, 3.0F, 1.0F)
                .texOffs(Tile.INK.u, Tile.INK.v).addBox(-1.5F, -1.5F, 1.72F, 3.0F, 3.0F, 1.0F)
                .texOffs(Tile.CORE.u, Tile.CORE.v).addBox(-1.0F, -1.0F, -3.0F, 2.0F, 2.0F, 1.0F)
                .texOffs(Tile.CORE.u, Tile.CORE.v).addBox(-1.0F, -1.0F, 1.99F, 2.0F, 2.0F, 1.0F),
            PartPose.rotation(0.0F, 0.0F, Mth.PI * 0.25F)
        );

        final PartDefinition inner = root.addOrReplaceChild(
            "inner_ring", CubeListBuilder.create(), PartPose.offset(0.0F, 9.5F, 0.0F)
        );
        final PartDefinition outer = root.addOrReplaceChild(
            "outer_ring", CubeListBuilder.create(), PartPose.offset(0.0F, 9.5F, 0.0F)
        );
        // The two wheels have different tooth counts and enough radial clearance to counter-rotate.
        for (int i = 0; i < 4; i++) {
            inner.addOrReplaceChild(
                "inner_arc_" + i,
                CubeListBuilder.create()
                    .texOffs(Tile.SLATE.u, Tile.SLATE.v).addBox(-3.0F, -6.9F, -1.0F, 6.0F, 2.0F, 2.0F)
                    .texOffs(Tile.RUNE.u, Tile.RUNE.v).addBox(-1.0F, -6.5F, 0.45F, 2.0F, 1.0F, 1.0F)
                    .texOffs(Tile.RUNE.u, Tile.RUNE.v).addBox(-1.0F, -6.5F, -1.45F, 2.0F, 1.0F, 1.0F),
                PartPose.rotation(0.0F, 0.0F, i * Mth.HALF_PI)
            );
        }
        for (int i = 0; i < 6; i++) {
            outer.addOrReplaceChild(
                "outer_rune_" + i,
                CubeListBuilder.create()
                    .texOffs(Tile.BASALT.u, Tile.BASALT.v).addBox(-4.0F, -10.0F, -1.0F, 8.0F, 2.0F, 2.0F)
                    .texOffs(Tile.AMETHYST.u, Tile.AMETHYST.v).addBox(-1.5F, -10.5F, -1.5F, 3.0F, 3.0F, 3.0F)
                    .texOffs(Tile.RUNE.u, Tile.RUNE.v).addBox(-0.5F, -10.0F, 0.9F, 1.0F, 2.0F, 1.0F)
                    .texOffs(Tile.RUNE.u, Tile.RUNE.v).addBox(-0.5F, -10.0F, -1.9F, 1.0F, 2.0F, 1.0F),
                PartPose.rotation(0.0F, 0.0F, i * Mth.PI / 3.0F)
            );
        }

        root.addOrReplaceChild(
            "left_prong",
            CubeListBuilder.create()
                .texOffs(Tile.SLATE.u, Tile.SLATE.v).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 3.0F, 3.0F)
                .texOffs(Tile.RUNE.u, Tile.RUNE.v).addBox(-0.5F, 3.0F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(-5.2F, 19.5F, 0.0F, 0.0F, 0.0F, 0.25F)
        );
        root.addOrReplaceChild(
            "center_prong",
            CubeListBuilder.create()
                .texOffs(Tile.SLATE.u, Tile.SLATE.v).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                .texOffs(Tile.RUNE.u, Tile.RUNE.v).addBox(-1.0F, 2.0F, -1.0F, 2.0F, 2.0F, 2.0F),
            PartPose.offset(0.0F, 20.2F, 0.0F)
        );
        root.addOrReplaceChild(
            "right_prong",
            CubeListBuilder.create()
                .texOffs(Tile.SLATE.u, Tile.SLATE.v).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 3.0F, 3.0F)
                .texOffs(Tile.RUNE.u, Tile.RUNE.v).addBox(-0.5F, 3.0F, -0.5F, 1.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(5.2F, 19.5F, 0.0F, 0.0F, 0.0F, -0.25F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float age = state.ageInTicks;
        final float seal = state.actionWeight;
        final float drift = Mth.sin(age * 0.09F);
        root().y += 0.24F * drift - 0.65F;
        core.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.6F, 0.6F) + 0.14F * drift;
        core.xRot += 0.08F * Mth.cos(age * 0.09F);
        core.z += 0.4F * drift - 1.4F * seal;
        innerRing.zRot += age * 0.025F + seal * 0.6F;
        outerRing.zRot -= age * 0.018F + seal * 0.48F;
        innerRing.yRot += (1.0F - seal) * Mth.sin(age * 0.04F) * 0.31F;
        outerRing.xRot += (1.0F - seal) * Mth.cos(age * 0.05F) * 0.22F;

        final float spread = seal * 0.65F + 0.06F * Mth.sin(age * 0.09F - 0.8F);
        leftProng.zRot += spread;
        rightProng.zRot -= spread;
        centerProng.xRot += 0.34F * seal + 0.1F * Mth.cos(age * 0.09F - 1.3F);
    }

    public static void extractRenderState(final UmbralSigilEntity entity, final State state, final float partialTicks) {
        state.sealPhase = entity.presentationPhase();
        state.sealing = UmbralSigilRules.sealing(state.sealPhase);
        state.actionWeight = SEAL.sample(entity, partialTicks, state.sealing);
    }

    public static final class State extends LivingEntityRenderState {
        public Phase sealPhase = Phase.DORMANT;
        public boolean sealing;
        public float actionWeight;
    }
}
