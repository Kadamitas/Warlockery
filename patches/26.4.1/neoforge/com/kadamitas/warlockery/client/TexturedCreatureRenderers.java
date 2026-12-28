package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.client.CreatureModelProfile.Variant;
import com.kadamitas.warlockery.client.model.NamiModel;
import com.kadamitas.warlockery.client.model.PoseBlend;
import com.kadamitas.warlockery.client.model.NamiModel.State;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.court.NamiEntity;
import com.kadamitas.warlockery.entity.coven.CircleMageEntity;
import com.kadamitas.warlockery.entity.coven.HedgeCroneEntity;
import com.kadamitas.warlockery.entity.plant.EntEntity;
import com.kadamitas.warlockery.entity.spirit.BansheeEntity;
import com.kadamitas.warlockery.entity.spirit.BansheeRules.Mode;
import com.kadamitas.warlockery.entity.wildlife.HexBatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

final class TexturedCreatureRenderers {
    private TexturedCreatureRenderers() {
    }

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("warlockery", "textures/entity/" + name + ".png");
    }

    static void registerArcane(ClientRegistrations event, Identifier id, CreatureModelProfile profile) {
        if (profile.variant() == Variant.GLASS_DOPPELGANGER) {
            event.registerEntityRenderer(id, GlassDoppelgangerRenderer::new);
        } else {
            event.registerEntityRenderer(id, context -> new TexturedCreatureRenderers.Arcane(context, profile));
        }
    }

    static void registerNami(ClientRegistrations event, Identifier id) {
        event.registerEntityRenderer(id, TexturedCreatureRenderers.Nami::new);
    }

    static final class Arcane extends MobRenderer<Mob, TexturedCreatureRenderers.ArcaneState, ArcaneCreatureModel> {
        private final Identifier texture;
        private final boolean hasBabyModel;

        Arcane(Context context, CreatureModelProfile profile) {
            super(context, ArcaneCreatureModel.create(profile), Math.clamp(profile.visual().width() * 0.45F, 0.2F, 0.85F));
            this.texture = TexturedCreatureRenderers.texture(profile.entityId());
            this.addLayer(new ItemInHandLayer<>(this));
            this.hasBabyModel = profile.variant() == Variant.GOBLIN || profile.variant() == Variant.HOBGOBLIN;
        }

        public Identifier getTextureLocation(TexturedCreatureRenderers.ArcaneState state) {
            return this.texture;
        }

        public TexturedCreatureRenderers.ArcaneState createRenderState() {
            return new TexturedCreatureRenderers.ArcaneState();
        }

        public void extractRenderState(Mob entity, TexturedCreatureRenderers.ArcaneState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            ArmedEntityRenderState.extractArmedEntityRenderState(entity, state, this.itemModelResolver, partialTicks);
            if (entity instanceof BansheeEntity banshee) {
                state.bansheeActivity = banshee.presentationActivity();
                state.bansheePulseSequence = banshee.presentationPulseSequence();
            } else {
                state.bansheeActivity = null;
                state.bansheePulseSequence = 0;
            }

            state.hobgoblinAssaultVariant = entity instanceof ArcaneMob arcane && arcane.isHobgoblinAssaultVariant();
            state.tint = entity instanceof EntEntity ent ? ent.variant().tint() : (state.hobgoblinAssaultVariant ? -9005489 : -1);
            state.hexBatRoosting = entity instanceof HexBatEntity bat && bat.isRoosting();
            state.hexBatSwooping = entity instanceof HexBatEntity bat && bat.isSwooping();
            if (entity instanceof HedgeCroneEntity crone) {
                state.hedgeCroneActivity = crone.presentationActivity();
                state.hedgeCroneWardPrepared = crone.presentationWardPrepared();
            } else {
                state.hedgeCroneActivity = null;
                state.hedgeCroneWardPrepared = false;
            }

            if (entity instanceof CircleMageEntity mage) {
                state.circleMageActivity = mage.presentationActivity();
                state.circleMageFocusPrepared = mage.presentationFocusPrepared();
            } else {
                state.circleMageActivity = null;
                state.circleMageFocusPrepared = false;
            }
        }

        protected int getModelTint(TexturedCreatureRenderers.ArcaneState state) {
            return state.tint;
        }

        protected void scale(TexturedCreatureRenderers.ArcaneState state, PoseStack poseStack) {
            if (state.hobgoblinAssaultVariant) {
                poseStack.scale(0.68F, 0.68F, 0.68F);
            }

            if (this.hasBabyModel && state.isBaby) {
                poseStack.scale(0.62F, 0.62F, 0.62F);
            }
        }

        protected float getShadowRadius(TexturedCreatureRenderers.ArcaneState state) {
            float radius = super.getShadowRadius(state);
            float variantRadius = state.hobgoblinAssaultVariant ? radius * 0.68F : radius;
            return this.hasBabyModel && state.isBaby ? variantRadius * 0.62F : variantRadius;
        }
    }

    static final class ArcaneState extends ArmedEntityRenderState {
        private int tint = -1;
        private boolean hobgoblinAssaultVariant;
        boolean hexBatRoosting;
        boolean hexBatSwooping;
        Mode bansheeActivity;
        int bansheePulseSequence;
        com.kadamitas.warlockery.entity.coven.HedgeCroneRules.Mode hedgeCroneActivity;
        boolean hedgeCroneWardPrepared;
        com.kadamitas.warlockery.entity.coven.CircleMageRules.Mode circleMageActivity;
        boolean circleMageFocusPrepared;
    }

    static final class Nami extends HumanoidMobRenderer<NamiEntity, State, NamiModel> {
        private final Identifier skin = TexturedCreatureRenderers.texture("nami");
        private final PoseBlend water = new PoseBlend(7.0F);

        Nami(Context context) {
            super(context, new NamiModel(NamiModel.createBodyLayer().bakeRoot()), 0.4F);
        }

        public Identifier getTextureLocation(State state) {
            return this.skin;
        }

        public State createRenderState() {
            return new State();
        }

        public void extractRenderState(NamiEntity entity, State state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.water = this.water.sample(entity, partialTicks, entity.isInWater());
        }
    }
}
