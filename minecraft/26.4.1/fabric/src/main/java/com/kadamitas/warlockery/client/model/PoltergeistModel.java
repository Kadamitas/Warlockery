package com.kadamitas.warlockery.client.model;

import com.kadamitas.warlockery.client.CreatureDisplayScale;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.spirit.PoltergeistDebris;
import com.kadamitas.warlockery.entity.spirit.PoltergeistEntity;
import com.kadamitas.warlockery.entity.spirit.PoltergeistRules.Phase;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/** A fully independent embodied household apparition with detached kinetic hands. */
public final class PoltergeistModel extends EntityModel<PoltergeistModel.State> {
    public static final int TEXTURE_WIDTH = 192;
    public static final int TEXTURE_HEIGHT = 64;

    // Two rows of 32-pixel material tiles, in atlas order.
    private enum Tile {
        JADE, ECTOPLASM, MINT, WISP, HOLLOW, GRIN,
        WOOD, LEATHER, PAGES, GLASS, STONE, SHADOW;

        final int u = (ordinal() % 6) * 32;
        final int v = (ordinal() / 6) * 32;
    }

    private static final PoseBlend FLING = new PoseBlend(5.0F);
    private static final PoseBlend REFORM = new PoseBlend(8.0F);
    private static final FollowMotion FOLLOW = new FollowMotion(4.0F);
    private static final Map<PoltergeistEntity, Windup> WINDUPS = new WeakHashMap<>();
    private final float releaseY;

    private final ModelPart head;
    private final ModelPart wisp;
    private final ModelPart hollowFace;
    private final ModelPart shoulderArch;
    private final ModelPart torso;
    private final ModelPart innerRightArm;
    private final ModelPart innerLeftArm;
    private final ModelPart leftHand;
    private final ModelPart rightHand;
    private final ModelPart tail;
    private final ModelPart orbit;
    private final ModelPart[] props;
    private final ModelPart leftFingers;
    private final ModelPart rightFingers;
    private final ModelPart tailTip;

    public PoltergeistModel(final ModelPart root) {
        super(root);
        head = root.getChild("apparition_head");
        wisp = head.getChild("wisp");
        hollowFace = head.getChild("hollow_face");
        shoulderArch = root.getChild("shoulder_arch");
        torso = root.getChild("ectoplasm_torso");
        innerRightArm = root.getChild("inner_right_spectral_arm");
        innerLeftArm = root.getChild("inner_left_spectral_arm");
        leftHand = root.getChild("left_force_hand");
        rightHand = root.getChild("right_force_hand");
        tail = root.getChild("spiral_tail");
        orbit = root.getChild("object_orbit");
        props = propsOf(root);
        final float scale = CreatureDisplayScale.factor(CreatureKind.POLTERGEIST, root);
        releaseY = 24.0F - (float) PoltergeistDebris.LAUNCH_HEIGHT * 16.0F / scale;
        leftFingers = leftHand.getChild("fingers");
        rightFingers = rightHand.getChild("fingers");
        tailTip = tail.getChild("tail_tip");
    }

    /** The projectile uses the exact same geometry and atlas as the orbiting objects. */
    public static ModelPart[] propsOf(final ModelPart root) {
        final ModelPart orbit = root.getChild("object_orbit");
        return new ModelPart[] {
            orbit.getChild("chair"), orbit.getChild("book"), orbit.getChild("bottle"), orbit.getChild("pebble")
        };
    }

    public static LayerDefinition createBodyLayer() {
        final MeshDefinition mesh = new MeshDefinition();
        final PartDefinition root = mesh.getRoot();
        final PartDefinition head = root.addOrReplaceChild(
            "apparition_head",
            CubeListBuilder.create()
                .texOffs(Tile.JADE.u, Tile.JADE.v).addBox(-4.0F, -4.5F, -3.5F, 8.0F, 7.0F, 7.0F)
                .texOffs(Tile.JADE.u, Tile.JADE.v).addBox(-3.5F, -2.8F, -3.75F, 7.0F, 5.0F, 1.0F)
                .texOffs(Tile.WISP.u, Tile.WISP.v).addBox(-3.0F, -5.5F, -2.5F, 3.0F, 2.0F, 5.0F)
                .texOffs(Tile.WISP.u, Tile.WISP.v).addBox(0.5F, -5.0F, -2.5F, 3.0F, 2.0F, 5.0F),
            PartPose.offsetAndRotation(0.0F, 5.2F, -1.0F, -0.06F, 0.0F, 0.0F)
        );
        head.addOrReplaceChild(
            "hollow_face",
            CubeListBuilder.create()
                .texOffs(Tile.HOLLOW.u, Tile.HOLLOW.v).addBox(-2.5F, -2.0F, -0.35F, 2.0F, 2.0F, 1.0F)
                .texOffs(Tile.HOLLOW.u, Tile.HOLLOW.v).addBox(0.5F, -2.0F, -0.35F, 2.0F, 2.0F, 1.0F)
                .texOffs(Tile.HOLLOW.u, Tile.HOLLOW.v).addBox(-2.0F, 0.7F, -0.35F, 4.0F, 1.0F, 1.0F)
                .texOffs(Tile.HOLLOW.u, Tile.HOLLOW.v).addBox(-3.0F, 0.1F, -0.35F, 1.0F, 1.0F, 1.0F)
                .texOffs(Tile.HOLLOW.u, Tile.HOLLOW.v).addBox(2.0F, 0.1F, -0.35F, 1.0F, 1.0F, 1.0F),
            PartPose.offset(0.0F, 0.0F, -3.83F)
        );
        head.addOrReplaceChild(
            "right_brow",
            CubeListBuilder.create()
                .texOffs(Tile.SHADOW.u, Tile.SHADOW.v).addBox(-1.5F, -0.5F, -0.55F, 3.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(-1.7F, -2.2F, -3.8F, 0.0F, 0.0F, 0.34F)
        );
        head.addOrReplaceChild(
            "left_brow",
            CubeListBuilder.create()
                .texOffs(Tile.SHADOW.u, Tile.SHADOW.v).addBox(-1.5F, -0.5F, -0.55F, 3.0F, 1.0F, 1.0F),
            PartPose.offsetAndRotation(1.7F, -2.3F, -3.8F, 0.0F, 0.0F, -0.34F)
        );
        head.addOrReplaceChild(
            "wisp",
            CubeListBuilder.create()
                .texOffs(Tile.WISP.u, Tile.WISP.v)
                    .addBox(-1.5F, -2.12F, -2.5F, 3.0F, 2.0F, 5.0F, new CubeDeformation(0.07F))
                .texOffs(Tile.MINT.u, Tile.MINT.v).addBox(-0.5F, -4.0F, -1.0F, 1.0F, 2.0F, 2.0F),
            PartPose.offsetAndRotation(0.0F, -5.0F, 0.0F, -0.55F, 0.0F, -0.34F)
        );
        root.addOrReplaceChild(
            "shoulder_arch",
            CubeListBuilder.create()
                .texOffs(Tile.SHADOW.u, Tile.SHADOW.v).addBox(-5.0F, -1.7F, -2.5F, 10.0F, 2.0F, 5.0F)
                .texOffs(Tile.SHADOW.u, Tile.SHADOW.v).addBox(-5.6F, -0.7F, -2.0F, 2.0F, 3.0F, 4.0F)
                .texOffs(Tile.SHADOW.u, Tile.SHADOW.v).addBox(3.6F, -0.7F, -2.0F, 2.0F, 3.0F, 4.0F),
            PartPose.offset(0.0F, 8.6F, 0.0F)
        );
        root.addOrReplaceChild(
            "ectoplasm_torso",
            CubeListBuilder.create()
                .texOffs(Tile.ECTOPLASM.u, Tile.ECTOPLASM.v)
                    .addBox(-3.0F, -1.0F, -2.5F, 6.0F, 7.0F, 5.0F, new CubeDeformation(-0.15F))
                .texOffs(Tile.ECTOPLASM.u, Tile.ECTOPLASM.v).addBox(-2.0F, 5.0F, -1.5F, 4.0F, 3.0F, 3.0F),
            PartPose.offset(0.0F, 9.0F, 0.0F)
        );
        root.addOrReplaceChild(
            "inner_right_spectral_arm",
            CubeListBuilder.create()
                .texOffs(Tile.JADE.u, Tile.JADE.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                .texOffs(Tile.MINT.u, Tile.MINT.v)
                    .addBox(-1.0F, 5.0F, -1.3F, 2.0F, 3.0F, 2.0F, new CubeDeformation(-0.12F)),
            PartPose.offsetAndRotation(-3.8F, 9.6F, -0.4F, -0.53F, 0.0F, 0.2F)
        );
        root.addOrReplaceChild(
            "inner_left_spectral_arm",
            CubeListBuilder.create()
                .texOffs(Tile.JADE.u, Tile.JADE.v).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F)
                .texOffs(Tile.MINT.u, Tile.MINT.v)
                    .addBox(-1.0F, 5.0F, -1.3F, 2.0F, 3.0F, 2.0F, new CubeDeformation(-0.12F)),
            PartPose.offsetAndRotation(3.8F, 9.6F, -0.4F, -0.53F, 0.0F, -0.2F)
        );

        addHand(root, "left_force_hand", -1.0F);
        addHand(root, "right_force_hand", 1.0F);

        final PartDefinition tail = root.addOrReplaceChild(
            "spiral_tail",
            CubeListBuilder.create()
                .texOffs(Tile.ECTOPLASM.u, Tile.ECTOPLASM.v).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F),
            PartPose.offsetAndRotation(0.0F, 14.2F, 0.15F, 0.48F, 0.0F, 0.63F)
        );
        tail.addOrReplaceChild(
            "tail_tip",
            CubeListBuilder.create()
                .texOffs(Tile.WISP.u, Tile.WISP.v).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 4.0F, 3.0F)
                .texOffs(Tile.MINT.u, Tile.MINT.v).addBox(-0.5F, 3.0F, -0.5F, 1.0F, 2.0F, 1.0F),
            PartPose.offsetAndRotation(0.0F, 5.0F, 0.0F, 0.3F, 0.0F, -1.35F)
        );
        final PartDefinition orbit = root.addOrReplaceChild(
            "object_orbit",
            CubeListBuilder.create(),
            PartPose.offset(0.0F, 12.5F, 0.0F)
        );
        orbit.addOrReplaceChild(
            "chair",
            CubeListBuilder.create()
                .texOffs(Tile.WOOD.u, Tile.WOOD.v)
                    .addBox(-2.5F, -0.5F, -1.5F, 5.0F, 1.0F, 3.0F, new CubeDeformation(0.08F))
                .texOffs(Tile.WOOD.u, Tile.WOOD.v).addBox(-2.4F, -4.0F, 1.0F, 1.0F, 7.0F, 1.0F)
                .texOffs(Tile.WOOD.u, Tile.WOOD.v).addBox(1.4F, -4.0F, 1.0F, 1.0F, 7.0F, 1.0F)
                .texOffs(Tile.WOOD.u, Tile.WOOD.v).addBox(-2.0F, -4.0F, 1.1F, 4.0F, 1.0F, 1.0F)
                .texOffs(Tile.WOOD.u, Tile.WOOD.v).addBox(-2.4F, 0.4F, -1.5F, 1.0F, 3.0F, 1.0F)
                .texOffs(Tile.WOOD.u, Tile.WOOD.v).addBox(1.4F, 0.4F, -1.5F, 1.0F, 3.0F, 1.0F),
            PartPose.offsetAndRotation(-12.0F, -13.0F, 1.0F, 0.3F, 0.7F, -0.25F)
        );
        orbit.addOrReplaceChild(
            "book",
            CubeListBuilder.create()
                .texOffs(Tile.LEATHER.u, Tile.LEATHER.v)
                    .addBox(-3.0F, -1.0F, -2.0F, 6.0F, 1.0F, 4.0F, new CubeDeformation(0.0F, -0.21F, 0.0F))
                .texOffs(Tile.LEATHER.u, Tile.LEATHER.v)
                    .addBox(-3.0F, 0.0F, -2.0F, 6.0F, 1.0F, 4.0F, new CubeDeformation(0.0F, -0.21F, 0.0F))
                .texOffs(Tile.PAGES.u, Tile.PAGES.v)
                    .addBox(-2.1F, -0.5F, -2.0F, 5.0F, 1.0F, 4.0F, new CubeDeformation(-0.1F))
                .texOffs(Tile.LEATHER.u, Tile.LEATHER.v)
                    .addBox(-3.1F, -1.25F, -2.0F, 1.0F, 2.0F, 4.0F, new CubeDeformation(0.08F)),
            PartPose.offsetAndRotation(12.0F, -13.0F, -1.0F, 0.42F, 0.25F, 0.3F)
        );
        orbit.addOrReplaceChild(
            "bottle",
            CubeListBuilder.create()
                .texOffs(Tile.GLASS.u, Tile.GLASS.v).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                .texOffs(Tile.GLASS.u, Tile.GLASS.v).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 2.0F, 1.0F)
                .texOffs(Tile.WOOD.u, Tile.WOOD.v).addBox(-1.0F, -3.0F, -1.0F, 2.0F, 1.0F, 2.0F),
            PartPose.offsetAndRotation(-10.0F, 7.0F, 0.0F, -0.3F, 0.0F, 0.4F)
        );
        orbit.addOrReplaceChild(
            "pebble",
            CubeListBuilder.create()
                .texOffs(Tile.STONE.u, Tile.STONE.v).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F),
            PartPose.offsetAndRotation(10.0F, 8.0F, 0.0F, 0.3F, 0.5F, 0.6F)
        );
        head.addOrReplaceChild(
            "grin",
            CubeListBuilder.create()
                .texOffs(Tile.GRIN.u, Tile.GRIN.v)
                    .addBox(-1.5F, -0.35F, -0.2F, 3.0F, 1.0F, 1.0F, new CubeDeformation(-0.12F)),
            PartPose.offset(0.0F, 0.7F, -4.2F)
        );
        return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
    }


    private static void addHand(final PartDefinition root, final String name, final float sign) {
        final PartDefinition hand = root.addOrReplaceChild(
            name,
            CubeListBuilder.create()
                .texOffs(Tile.MINT.u, Tile.MINT.v).addBox(-3.0F, -2.5F, -2.0F, 6.0F, 5.0F, 4.0F),
            PartPose.offsetAndRotation(10.7F * sign, 12.0F, -2.0F, 0.12F, -0.36F * sign, 0.14F * sign)
        );
        hand.addOrReplaceChild(
            "thumb",
            CubeListBuilder.create()
                .texOffs(Tile.MINT.u, Tile.MINT.v).addBox(-1.0F, -2.0F, -1.5F, 2.0F, 3.0F, 3.0F),
            PartPose.offsetAndRotation(-2.45F * sign, 1.0F, -1.65F, 0.46F, 0.0F, -0.54F * sign)
        );
        hand.addOrReplaceChild(
            "fingers",
            CubeListBuilder.create()
                .texOffs(Tile.MINT.u, Tile.MINT.v)
                    .addBox(-3.2F, -3.2F, -1.5F, 2.0F, 3.0F, 3.0F, new CubeDeformation(-0.13F))
                .texOffs(Tile.MINT.u, Tile.MINT.v).addBox(-1.0F, -3.9F, -1.5F, 2.0F, 3.0F, 3.0F)
                .texOffs(Tile.MINT.u, Tile.MINT.v)
                    .addBox(1.2F, -3.3F, -1.5F, 2.0F, 3.0F, 3.0F, new CubeDeformation(-0.13F)),
            PartPose.offsetAndRotation(0.0F, -1.45F, 0.0F, 0.27F, 0.0F, 0.0F)
        );
    }

    @Override
    public void setupAnim(final State state) {
        super.setupAnim(state);
        final float time = state.ageInTicks;
        final float whirl = time * 0.055F;
        final float lift = state.actionWeight;
        final float sway = Mth.sin(time * 0.16F);
        root().y += sway * 0.32F;
        // Brace under the raised object, keeping the crest below the chair legs.
        head.y += lift;
        wisp.y += 2.5F * lift;
        head.yRot += Math.clamp(state.yRot * Mth.DEG_TO_RAD, -0.87F, 0.87F);
        head.xRot += Math.clamp(state.xRot * Mth.DEG_TO_RAD, -0.45F, 0.45F) - lift * 0.16F;
        head.zRot += 0.11F * Mth.sin(time * 0.12F);
        hollowFace.xScale = 1.0F + lift * 0.12F;
        shoulderArch.zRot -= 0.045F * sway;
        torso.y += 0.15F * sway;
        tail.zRot += 0.19F * Mth.sin(time * 0.11F);
        tailTip.zRot += 0.24F * Mth.sin(time * 0.11F - 0.8F);
        final float swing = Mth.cos(state.walkAnimationPos * 0.45F) * state.walkAnimationSpeed * 0.22F;
        innerRightArm.xRot += swing - lift * 0.84F;
        innerLeftArm.xRot -= swing + lift * 0.84F;

        leftHand.y += 0.72F * sway - lift * 1.2F;
        rightHand.y -= 0.72F * sway + lift * 1.2F;
        leftHand.z -= lift * 4.5F;
        rightHand.z -= lift * 4.5F;
        leftHand.xRot += 0.18F * Mth.cos(time * 0.16F) - lift * 0.4F;
        rightHand.xRot -= 0.18F * Mth.cos(time * 0.16F) + lift * 0.4F;
        leftFingers.xRot += 0.12F * sway - lift * 0.26F;
        rightFingers.xRot -= 0.12F * sway + lift * 0.26F;

        final FollowMotion.Offset lag = state.follow;
        orbit.x += Math.clamp(lag.x(), -3.5F, 3.5F);
        orbit.y += Math.clamp(lag.y(), -1.7F, 1.7F);
        orbit.z += Math.clamp(lag.z(), -3.5F, 3.5F);
        orbit.yRot += whirl + 0.54F * lift + lag.yaw();
        for (int i = 0; i < props.length; i++) {
            final ModelPart prop = props[i];
            final boolean selected = i == state.propIndex;
            prop.visible = !selected || !state.propHidden;
            if (!prop.visible) continue;
            final float phase = time * 0.115F + i * 1.9F;
            prop.y += 0.73F * Mth.sin(phase) - (i < 2 ? 1.7F : 0.6F) * lift;
            prop.x += Math.copySign(1.8F + 0.65F * Mth.cos(phase) + lift, prop.x);
            // Keep the lower pair in a different lane so they can rise past the chair and book.
            prop.z += (i < 2 ? 0 : Math.copySign(8.0F, prop.x)) + Mth.sin(phase * 0.8F);
            prop.xRot += 0.19F * Mth.cos(phase);
            prop.zRot += 0.24F * Mth.sin(phase - 0.7F);
            prop.yRot += i == 3 ? whirl : 0.32F * Mth.sin(phase * 0.7F);
            if (selected) prepareThrow(prop, state);
        }
    }

    private void prepareThrow(final ModelPart prop, final State state) {
        // Rise clear of the head before pulling in to the server's launch point.
        final float rise = smooth(state.throwProgress / 0.68F);
        final float gather = smooth((state.throwProgress - 0.49F) / 0.51F);
        final float sin = Mth.sin(orbit.yRot);
        final float cos = Mth.cos(orbit.yRot);
        if (state.propIndex >= 2) {
            // The bottle and stone must swing clear of the wrists on the way up.
            final float sweep = 5.0F * smooth(state.throwProgress / 0.15F)
                * (1 - smooth((state.throwProgress - 0.48F) / 0.2F));
            final float factor = 1 + sweep / (float) Math.hypot(prop.x, prop.z);
            prop.x *= factor;
            prop.z *= factor;
        }
        prop.y = Mth.lerp(rise, prop.y, releaseY - root().y - orbit.y);
        prop.x = Mth.lerp(gather, prop.x, -orbit.x * cos + orbit.z * sin);
        prop.z = Mth.lerp(gather, prop.z, -orbit.x * sin - orbit.z * cos);
        prop.yRot += rise * Mth.TWO_PI;
        prop.xScale = prop.yScale = prop.zScale = state.propGrowth;
    }

    private static float smooth(final float t) {
        final float p = Math.clamp(t, 0, 1);
        return p * p * (3 - 2 * p);
    }

    // A real drop can take priority all the way up to release. Reverse the lift of the
    // unused object without changing the server's choice or creating a second projectile.
    private record Windup(int slot, double time, float progress) {}

    private static void sampleWindup(final PoltergeistEntity entity, final State state, final float partialTicks) {
        final double now = (double) entity.tickCount + partialTicks;
        if (state.propHidden) {
            WINDUPS.remove(entity);
        } else if (state.throwProgress > 0.0F) {
            final Windup last = WINDUPS.get(entity);
            if (last != null && now >= last.time()) {
                // If the player picked the item back up, bring the substitute up from its orbit.
                state.throwProgress = Math.min(state.throwProgress,
                    last.progress() + 0.15F * (float) (now - last.time()));
            }
            WINDUPS.put(entity, new Windup(state.propIndex, now, state.throwProgress));
        } else {
            final Windup last = WINDUPS.get(entity);
            if (last == null || last.slot() < 0) {
                if (state.hauntingPhase == Phase.LIFT) WINDUPS.put(entity, new Windup(-1, now, 0));
                else WINDUPS.remove(entity);
                return;
            }
            final float elapsed = (float) (now - last.time());
            if (elapsed < 0 || elapsed >= 8.0F) {
                WINDUPS.remove(entity);
                return;
            }
            state.propIndex = last.slot();
            state.throwProgress = last.progress() * (1 - smooth(elapsed / 8.0F));
        }
    }

    public static void extractRenderState(final PoltergeistEntity entity, final State state, final float partialTicks) {
        state.hauntingPhase = entity.presentationPhase();
        state.follow = FOLLOW.sample(entity, state, partialTicks);
        state.propIndex = entity.propIndex();
        state.propHidden = entity.propHidden();
        state.throwProgress = entity.throwProgress(partialTicks);
        sampleWindup(entity, state, partialTicks);
        state.propGrowth = REFORM.sample(entity, partialTicks, !state.propHidden);
        state.flinging = state.hauntingPhase == Phase.LIFT || state.hauntingPhase == Phase.THROW;
        state.actionWeight = FLING.sample(entity, partialTicks, state.flinging);
    }

    public static final class State extends LivingEntityRenderState {
        public FollowMotion.Offset follow = FollowMotion.Offset.ZERO;
        public int propIndex = -1;
        public boolean propHidden;
        public float throwProgress;
        public float propGrowth = 1.0F;
        public Phase hauntingPhase = Phase.LURK;
        public boolean flinging;
        public float actionWeight;
    }
}
