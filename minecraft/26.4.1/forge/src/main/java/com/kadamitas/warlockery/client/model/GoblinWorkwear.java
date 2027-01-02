package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkGesture;
import com.kadamitas.warlockery.entity.goblin.GoblinProfession;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;

/** Both penguin rigs share the same trades. All costume pieces are cosmetic. */
final class GoblinWorkwear {
    private static final int LEATHER = 0, HIDE = 1, BRASS = 2, IRON = 3, STEEL = 4, EMBER = 5;
    private static final int INDIGO = 6, VIOLET = 7, CRYSTAL = 8, TEAL = 9, CANVAS = 10, PAPER = 11;
    private static final int SHAFT = 12, LENS = 13, RED = 14, BARK = 16;
    private static final int PATINA = -3, JADE = -2, MINT = -1;

    private final ModelPart collar;
    private final ModelPart lamp;
    private final ModelPart goggles;
    private final ModelPart apron;
    private final ModelPart hammer;
    private final ModelPart headdress;
    private final ModelPart shawl;
    private final ModelPart staff;
    private final ModelPart gem;
    private final ModelPart sunhat;
    private final ModelPart charts;
    private final ModelPart spyglass;
    private final ModelPart earth;
    private final ModelPart timber;
    private final ModelPart parcel;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart right;
    private final ModelPart tip;
    private final ModelPart left;
    private final ModelPart leftTip;

    GoblinWorkwear(final ModelPart root, final ModelPart body) {
        this.body = body;
        head = body.getChild("head");
        right = root.getChild("right_flipper");
        tip = right.getChild("right_flipper_tip");
        left = root.getChild("left_flipper");
        leftTip = left.getChild("left_flipper_tip");
        collar = body.getChild("servitude_collar");
        lamp = head.getChild("lamp_cap");
        goggles = head.getChild("smith_goggles");
        apron = body.getChild("smith_apron");
        hammer = tip.getChild("hammer");
        headdress = head.getChild("shaman_cowl");
        shawl = body.getChild("shaman_mantle");
        staff = tip.getChild("staff");
        gem = staff.getChild("crystal");
        sunhat = head.getChild("survey_hat");
        charts = body.getChild("chart_case");
        spyglass = tip.getChild("spyglass");
        earth = leftTip.getChild("earth");
        timber = leftTip.getChild("timber");
        parcel = leftTip.getChild("parcel");
    }

    /** Material cells begin below the original body atlas. */
    private static final class Piece {
        final CubeListBuilder cubes = CubeListBuilder.create();

        Piece box(int material, float x, float y, float z, float w, float h, float d) {
            int u = material < 0 ? (material + 3) * 40 + 2 : material % 3 * 42;
            int v = material < 0 ? 82 : 128 + material / 3 * 20;
            cubes.texOffs(u, v).addBox(x, y, z, w, h, d);
            return this;
        }

        PartDefinition mount(PartDefinition parent, String name, PartPose pose) {
            return parent.addOrReplaceChild(name, cubes, pose);
        }
    }

    static void add(final PartDefinition body, final PartDefinition head, final PartDefinition rightTip,
                    final PartDefinition leftTip, final boolean traveler) {
        final float brow = traveler ? -5.05F : -4.24F;
        final float front = traveler ? -4.85F : -4.24F;
        final float width = traveler ? 9 : 8;

        // The band follows the shoulders, keeping the lock below the moving beak.
        final float span = width + 0.5F;
        new Piece().box(IRON, -span / 2, -0.68F, 0, span, 1.36F, traveler ? 11 : 10)
            .box(STEEL, -3.52F, -0.38F, -0.18F, 0.8F, 0.8F, 0.52F)
            .box(STEEL, 2.72F, -0.38F, -0.18F, 0.8F, 0.8F, 0.52F)
            .box(STEEL, -0.72F, -0.48F, -0.35F, 1.44F, 1.45F, 0.7F)
            .box(BRASS, -1.1F, 0.12F, -0.74F, 2.2F, 1.96F, 1.28F)
            .box(IRON, -0.25F, 0.68F, -0.84F, 0.5F, 0.82F, 0.45F)
            .mount(body, "servitude_collar", PartPose.offset(0, -1.08F, front - 1.32F));

        if (traveler) {
            new Piece().box(PATINA, -2, -1, -1, 4, 3, 2)
                .box(BRASS, -1.5F, -0.95F, -1.42F, 3, 2.7F, 1)
                .box(PAPER, -1, -0.65F, -1.67F, 2, 2, 1)
                .mount(head, "lamp_cap", PartPose.offset(0, brow, -4));
        }

        // Riveted visor, split leather apron and short square-faced forging hammer.
        final Piece visor = new Piece().box(LEATHER, -width / 2, -0.72F, -3.86F, width, 2, 8)
            .box(IRON, -1.5F, -0.37F, -4.83F, 3, 1, 2);
        for (int side : new int[]{-1, 1}) {
            final float x = side * 2.14F;
            visor.box(IRON, x - 1.72F, -1.53F, -4.72F, 3.44F, 3.44F, 2)
                .box(BRASS, x - 1.4F, -1.24F, -4.94F, 2.8F, 2.8F, 1)
                .box(EMBER, x - 1, -0.82F, -5.16F, 2, 2, 1)
                .box(PAPER, x - 0.81F, -0.7F, -5.28F, 0.95F, 0.91F, 1);
        }
        visor.mount(head, "smith_goggles", PartPose.offsetAndRotation(0, brow, 0, -0.08F, 0, -0.045F));
        final Piece bib = new Piece().box(LEATHER, -3, -1.25F, -0.84F, 6, 8.5F, 1.26F)
            .box(HIDE, -2.5F, -0.92F, -1.13F, 5, 4, 1)
            .box(SHAFT, -3.5F, 2.87F, -1.32F, 7, 1.4F, 1)
            .box(JADE, -1.5F, 2.48F, -1.56F, 3, 2, 1)
            .box(MINT, -0.5F, 2.88F, -1.73F, 1, 1, 1)
            .box(HIDE, -2.89F, 4.31F, -1.01F, 2.58F, 3, 1)
            .box(HIDE, 0.31F, 4.31F, -1.01F, 2.58F, 3, 1);
        for (int side : new int[]{-1, 1}) {
            float x = side * 2.27F;
            bib.box(LEATHER, x - 0.7F, -2.85F, -1.12F, 1.4F, 3, 1.6F)
               .box(BRASS, x - 0.5F, -0.85F, -1.27F, 1, 1, 1)
               .box(LEATHER, x - 0.67F, -3, -0.22F - 2 * front, 1.34F, 6, 1.3F);
        }
        bib.box(LEATHER, -3.58F, 2.42F, -0.25F - 2 * front, 7.16F, 1.55F, 1.42F)
            .box(HIDE, -2.91F, -0.72F, 0.97F - 2 * front, 5.82F, 1.43F, 0.76F)
            .box(BRASS, -0.76F, -0.83F, 1.21F - 2 * front, 1.52F, 1.65F, 0.69F)
            .mount(body, "smith_apron", PartPose.offsetAndRotation(0, 0, front, -0.04F, 0, 0));
        new Piece().box(SHAFT, -0.65F, -6, -0.65F, 1.3F, 8.8F, 1.3F)
            .box(BRASS, -0.78F, 1.99F, -0.78F, 1.56F, 1, 1.56F)
            .box(IRON, -1.7F, -7.62F, -2.72F, 3.4F, 3.32F, 5.44F)
            .box(STEEL, -1.88F, -7.81F, -3.59F, 3.76F, 3.7F, 1)
            .box(STEEL, -1.52F, -7.48F, 2.69F, 3.04F, 3, 1.23F)
            .box(JADE, -1.8F, -7.73F, -0.98F, 3.6F, 3.53F, 1.96F)
            .mount(rightTip, "hammer", PartPose.offset(-0.5F, 3.7F, -1.1F));

        // A short stepped cowl exposes the beak and both eyes even when looking down.
        new Piece().box(INDIGO, -width / 2, -1, -3.91F, width, 2.6F, 8)
            .box(VIOLET, -3, -1.7F, -3.17F, 6, 1, 6)
            .box(JADE, -4.15F, 0.5F, -4.19F, 8.3F, 1, 1)
            .box(BRASS, -1.5F, -0.48F, -4.35F, 3, 2, 1)
            .box(CRYSTAL, -0.65F, -0.87F, -4.54F, 1.3F, 2.82F, 1)
            .box(INDIGO, -width / 2 - 0.62F, 1, -2.57F, 1.43F, 5.22F, 6.18F)
            .box(INDIGO, width / 2 - 0.81F, 1, -2.57F, 1.43F, 5.22F, 6.18F)
            .mount(head, "shaman_cowl", PartPose.offset(0, brow, 0));
        final Piece robe = new Piece().box(INDIGO, -width / 2, -2.84F, -0.3F, width, 3.2F, 1.57F)
            .box(VIOLET, -3.5F, -1.78F, -0.57F, 7, 2.22F, 1)
            .box(INDIGO, -2, -1, -0.56F, 4, 7.83F, 1)
            .box(VIOLET, -1.3F, 1, -0.77F, 2.6F, 4, 1)
            .box(BRASS, -2, 5.35F, -0.78F, 4, 0.82F, 1)
            .box(MINT, -0.54F, 2.5F, -0.97F, 1.08F, 1, 1)
            .box(INDIGO, -width / 2, -2.6F, -0.65F - 2 * front, width, 8.2F, 1.83F)
            .box(VIOLET, -2, -2.3F, 0.9F - 2 * front, 4, 9, 0.98F)
            .box(JADE, -1, 0, 1.19F - 2 * front, 2, 3, 1);
        for (int side : new int[]{-1, 1}) {
            robe.box(BRASS, side * 2.68F - 0.5F, -0.89F, -0.81F, 1, 1, 1)
                .box(JADE, side * 1.48F - 0.65F, -0.26F, -0.86F, 1.3F, 1.3F, 1);
        }
        robe.box(CRYSTAL, -0.7F, 0.18F, -1.13F, 1.4F, 1.91F, 1)
            .mount(body, "shaman_mantle", PartPose.offsetAndRotation(0, 0, front, -0.055F, 0, 0));
        final PartDefinition staff = new Piece().box(SHAFT, -0.62F, -6.8F, -0.62F, 1.24F, 13.2F, 1.24F)
            .box(JADE, -0.79F, 5.4F, -0.79F, 1.58F, 1.38F, 1.58F)
            .box(BRASS, -0.9F, -5.9F, -0.9F, 1.8F, 1, 1.8F)
            .box(JADE, -2, -7, -0.81F, 4, 1.37F, 1.62F)
            .box(MINT, -2.34F, -8.93F, -0.64F, 1, 2.4F, 1.28F)
            .box(MINT, 1.34F, -8.93F, -0.64F, 1, 2.4F, 1.28F)
            .mount(rightTip, "staff", PartPose.offset(-0.5F, 1, -1.1F));
        new Piece().box(VIOLET, -1, -1, -1, 2, 2, 2)
            .box(CRYSTAL, -0.77F, -2.16F, -0.77F, 1.54F, 3.56F, 1.54F)
            .box(CRYSTAL, -0.53F, -0.94F, -1.06F, 1.06F, 1.44F, 2.12F)
            .mount(staff, "crystal", PartPose.offset(0, -8.93F, 0));

        // The prospector carries a compass, a capped chart roll and a telescoping brass scope.
        new Piece().box(LEATHER, -5.5F, 0.69F, -4.94F, 11, 1, 9.94F)
            .box(CANVAS, -4, -1.38F, -3.58F, 8, 2.85F, 7.16F)
            .box(TEAL, -4.12F, -0.31F, -3.74F, 8.24F, 1.02F, 7.48F)
            .box(JADE, 1.9F, -0.91F, -3.9F, 1.83F, 1.73F, 1)
            .box(MINT, 2.35F, -0.47F, -4.09F, 1, 1, 1)
            .mount(head, "survey_hat", PartPose.offsetAndRotation(0, brow - 0.3F, 0, -0.03F, 0, -0.06F));
        final PartDefinition casePart = new Piece().box(TEAL, -width / 2, -2.4F, -0.53F, width, 2.2F, 1.63F)
            .box(TEAL, 1.9F, -1.5F, -0.81F, 1.88F, 4.64F, 1)
            .box(LEATHER, -0.56F, -1.52F, -0.56F, 1.12F, 3.5F, 1)
            .box(BRASS, -1.92F, 0.69F, -0.92F, 3.84F, 3.81F, 1)
            .box(PAPER, -1.5F, 1.07F, -1.06F, 3, 3, 1)
            .mount(body, "chart_case", PartPose.offsetAndRotation(0, 0, front, -0.05F, 0, 0));
        new Piece().box(RED, -0.54F, -1.54F, -0.51F, 1.08F, 1.54F, 1)
            .box(IRON, -0.54F, 0, -0.51F, 1.08F, 1.5F, 1)
            .mount(casePart, "needle", PartPose.offsetAndRotation(0, 2.57F, -0.74F, 0, 0, 0.68F));
        new Piece().box(LEATHER, -1.4F, -3.44F, -1.4F, 2.8F, 7.86F, 2.8F)
            .box(BRASS, -1.56F, -3.71F, -1.56F, 3.12F, 1, 3.12F)
            .box(BRASS, -1.53F, 3.8F, -1.53F, 3.06F, 1, 3.06F)
            .box(PAPER, -1, -5.44F, -1, 2, 2, 2)
            .mount(casePart, "scroll", PartPose.offsetAndRotation(traveler ? 4.1F : 0, 1,
                traveler ? 11.3F : 9.5F, 0, 0, traveler ? -0.19F : 0.92F));
        new Piece().box(TEAL, -1.11F, -1.11F, -3.95F, 2.22F, 2.22F, 6)
            .box(BRASS, -1.28F, -1.28F, 1.25F, 2.56F, 2.56F, 1.12F)
            .box(BRASS, -1.37F, -1.37F, -5.55F, 2.74F, 2.74F, 3.23F)
            .box(PATINA, -1.6F, -1.6F, -6.36F, 3.2F, 3.2F, 1.09F)
            .box(LENS, -1.12F, -1.12F, -6.53F, 2.24F, 2.24F, 1)
            .mount(rightTip, "spyglass", PartPose.offset(-0.5F, 3.71F, -1.17F));

        new Piece().box(HIDE, -2, -2, -2, 4, 4, 4)
            .box(LEATHER, -2.06F, -1.4F, -2.06F, 4.12F, 1.19F, 4.12F)
            .mount(leftTip, "earth", PartPose.offset(0.5F, 3.37F, -1.65F));
        new Piece().box(BARK, -3, -1.55F, -1.55F, 6, 3.1F, 3.1F)
            .box(CANVAS, -3.14F, -1.44F, -1.44F, 6.28F, 2.88F, 2.88F)
            .box(LEATHER, -2.9F, -0.48F, -1.66F, 5.8F, 0.64F, 3.32F)
            .mount(leftTip, "timber", PartPose.offset(0.5F, 3.36F, -1.65F));
        new Piece().box(CANVAS, -1.75F, -1.38F, -1.5F, 3.5F, 2.76F, 3)
            .box(RED, -0.55F, -1.5F, -1.65F, 1.1F, 3, 3.3F)
            .mount(leftTip, "parcel", PartPose.offset(0.5F, 3.35F, -1.62F));
    }

    static class State extends ArmedEntityRenderState {
        final MinerPose mining = new MinerPose();
        GoblinProfession profession = GoblinProfession.FALLBACK;
        WorkGesture gesture = WorkGesture.NONE;
        float phase;
        float slope;
        boolean collared;
        boolean emptyMain;
        boolean emptyHands;

        void extractWorkwear(final AbstractGoblinMerchantEntity entity, final float partialTicks) {
            collared = entity.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.SERVITUDE_COLLARS);
            profession = entity.presentationProfession();
            emptyMain = entity.getMainHandItem().isEmpty();
            emptyHands = emptyMain && entity.getOffhandItem().isEmpty();
            mining.extract(entity, this, partialTicks);
            gesture = entity.workGesture();
            phase = entity.workAge(partialTicks);
            final BlockPos target = entity.workTarget();
            if (phase < 0 || target == null || entity.miningAge(partialTicks) >= 0) {
                gesture = WorkGesture.NONE;
                return;
            }
            final double dx = target.getX() + 0.5 - entity.getX();
            final double dz = target.getZ() + 0.5 - entity.getZ();
            final double dy = entity.getY() + 0.65 * entity.getBbHeight() - target.getY() - 0.5;
            slope = Math.clamp((float) Math.atan2(dy, Math.max(0.5, Math.hypot(dx, dz))), -0.72F, 0.57F);
            if (dx * dx + dz * dz > 0.02) {
                final float aim = smooth(phase / 3) * smooth((10 - phase) / 3);
                bodyRot += aim * Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - bodyRot);
                yRot *= 1 - aim;
            }
        }

        boolean miner() {
            return !isBaby && profession == GoblinProfession.MINER;
        }

        boolean surveyor() {
            return !isBaby && profession == GoblinProfession.PROSPECTOR;
        }
    }

    void animate(final State state, final float available) {
        collar.visible = state.collared;
        lamp.visible = state.miner();
        goggles.visible = apron.visible = !state.isBaby && state.profession == GoblinProfession.SMITH;
        headdress.visible = shawl.visible = !state.isBaby && state.profession == GoblinProfession.SHAMAN;
        sunhat.visible = charts.visible = state.surveyor();
        final boolean displayTool = state.emptyHands && available > 0.5F
            && state.gesture == WorkGesture.NONE;
        hammer.visible = displayTool && apron.visible;
        staff.visible = displayTool && shawl.visible;
        spyglass.visible = displayTool && charts.visible;
        staff.y = 3.75F;
        final float step = Mth.sin(state.walkAnimationPos * 0.74F) * Math.min(1, state.walkAnimationSpeed);
        final float breath = Mth.sin(0.105F * state.ageInTicks);
        if (hammer.visible || staff.visible || spyglass.visible) {
            final float carry = staff.visible ? -1.04F : hammer.visible ? -0.8F : -0.7F;
            right.xRot = carry + step * 0.13F + breath * 0.034F;
            right.zRot = staff.visible ? 0.61F : 0.31F;
            right.yRot = 0.065F;
            tip.xRot = -0.13F;
            tip.zRot = -0.15F;
            hammer.xRot = 0.69F + 0.13F * step;
            hammer.yRot = 0.29F;
            staff.xRot = -right.xRot + 0.19F;
            staff.zRot = -0.91F;
            gem.y += 0.18F * Mth.sin(0.18F * state.ageInTicks);
            gem.yRot = 0.06F * state.ageInTicks;
            spyglass.xRot = 0.52F - 0.07F * breath;
            spyglass.yRot = -0.7F;
        }
        final boolean showLoad = state.emptyHands && state.phase >= 0 && state.phase < 5.9F;
        earth.visible = showLoad && state.gesture == WorkGesture.EARTH;
        timber.visible = showLoad && state.gesture == WorkGesture.TIMBER;
        parcel.visible = showLoad && state.gesture == WorkGesture.PASS;
        if (state.gesture != WorkGesture.NONE) {
            work(state);
        }
    }

    private void work(final State state) {
        final float t = state.phase;
        final float raise = smooth(t / 2.5F) * smooth((10 - t) / 3);
        if (state.gesture == WorkGesture.GREET) {
            left.zRot -= raise * (1.84F + 0.24F * Mth.sin(t * 1.48F));
            left.xRot -= 0.44F * raise;
            leftTip.zRot += raise * 0.44F * Mth.sin(t * 1.48F - 0.8F);
            head.zRot += 0.18F * raise;
            return;
        }
        final float reach = smooth((t - 2) / 3.3F) * smooth((9.3F - t) / 3.5F);
        final boolean passing = state.gesture == WorkGesture.PASS;
        final float angle = -0.71F + (state.slope - 0.74F) * reach;
        body.xRot += (passing ? 0.1F : 0.24F) * reach;
        body.z -= reach;
        body.y += 0.56F * reach;
        head.xRot += (0.05F + state.slope * 0.42F) * raise - reach * 0.16F;
        left.xRot = Mth.lerp(raise, left.xRot, angle);
        left.zRot = Mth.lerp(raise, left.zRot, 0.19F);
        leftTip.zRot += 0.26F * raise;
        leftTip.xRot -= 0.49F * (raise - reach);
        right.xRot = Mth.lerp(raise, right.xRot, angle - (passing ? 0.04F : 0.41F) * (1 - reach));
        right.zRot = Mth.lerp(raise, right.zRot, -0.22F);
        tip.zRot -= 0.26F * raise;
        tip.xRot -= 0.55F * (raise - reach);
        final float scale = smooth(t / 2) * smooth((5.9F - t) / 1.2F);
        final ModelPart load = passing ? parcel : state.gesture == WorkGesture.TIMBER ? timber : earth;
        load.xScale = load.yScale = load.zScale = scale;
    }

    private static float smooth(final float t) {
        final float x = Math.clamp(t, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
