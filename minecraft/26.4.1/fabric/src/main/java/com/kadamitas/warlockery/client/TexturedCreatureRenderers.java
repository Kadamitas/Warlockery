package com.kadamitas.warlockery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.entity.spirit.BansheeEntity;
import com.kadamitas.warlockery.entity.plant.EntEntity;
import com.kadamitas.warlockery.entity.ArcaneMob;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity;
import com.kadamitas.warlockery.entity.court.NamiEntity;
import com.kadamitas.warlockery.client.model.NamiModel;
import com.kadamitas.warlockery.client.model.PoseBlend;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

final class TexturedCreatureRenderers {
    private TexturedCreatureRenderers() {
    }

    static Identifier texture(final String name) {
        return Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "textures/entity/" + name + ".png");
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static void registerArcane(
        final net.minecraft.world.entity.EntityType<?> type,
        final CreatureModelProfile profile
    ) {
        if (profile.variant() == CreatureModelProfile.Variant.GLASS_DOPPELGANGER) {
            EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, (net.minecraft.world.entity.EntityType) type, GlassDoppelgangerRenderer::new);
            return;
        }
        EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
            (net.minecraft.world.entity.EntityType) type,
            context -> new Arcane(context, profile)
        );
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static void registerNami(final net.minecraft.world.entity.EntityType<?> type) {
        EntityRenderers.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
            (net.minecraft.world.entity.EntityType) type,
            Nami::new
        );
    }

    static final class Nami extends HumanoidMobRenderer<NamiEntity, NamiModel.State, NamiModel> {
        private final Identifier skin = texture("nami");
        private final PoseBlend water = new PoseBlend(7.0F);

        Nami(final EntityRendererProvider.Context context) {
            super(context, new NamiModel(NamiModel.createBodyLayer().bakeRoot()), 0.4F);
        }

        @Override
        public Identifier getTextureLocation(final NamiModel.State state) {
            return skin;
        }

        @Override
        public NamiModel.State createRenderState() {
            return new NamiModel.State();
        }

        @Override
        public void extractRenderState(final NamiEntity entity, final NamiModel.State state, final float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.water = water.sample(entity, partialTicks, entity.isInWater());
        }
    }

    static final class Arcane extends MobRenderer<Mob, ArcaneState, ArcaneCreatureModel> {
        private final Identifier texture;
        private final boolean hasBabyModel;

        Arcane(final EntityRendererProvider.Context context, final CreatureModelProfile profile) {
            super(
                context,
                ArcaneCreatureModel.create(profile),
                Math.clamp(profile.visual().width() * 0.45F, 0.2F, 0.85F)
            );
            texture = texture(profile.entityId());
            addLayer(new ItemInHandLayer<>(this));
            hasBabyModel = profile.variant() == CreatureModelProfile.Variant.GOBLIN
                || profile.variant() == CreatureModelProfile.Variant.HOBGOBLIN;
        }

        @Override
        public Identifier getTextureLocation(final ArcaneState state) {
            return texture;
        }

        @Override
        public ArcaneState createRenderState() {
            return new ArcaneState();
        }

        @Override
        public void extractRenderState(final Mob entity, final ArcaneState state, final float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            ArmedEntityRenderState.extractArmedEntityRenderState(
                entity, state, this.itemModelResolver, partialTicks
            );
            if (entity instanceof BansheeEntity banshee) {
                state.bansheeActivity = banshee.presentationActivity();
                state.bansheePulseSequence = banshee.presentationPulseSequence();
            } else {
                state.bansheeActivity = null;
                state.bansheePulseSequence = 0;
            }
            state.hobgoblinAssaultVariant = entity instanceof ArcaneMob arcane
                && arcane.isHobgoblinAssaultVariant();
            state.tint = entity instanceof EntEntity ent
                ? ent.variant().tint()
                : state.hobgoblinAssaultVariant
                    ? 0xFF76964F
                    : -1;
            state.hexBatRoosting = entity instanceof com.kadamitas.warlockery.entity.wildlife.HexBatEntity bat
                && bat.isRoosting();
            state.hexBatSwooping = entity instanceof com.kadamitas.warlockery.entity.wildlife.HexBatEntity bat
                && bat.isSwooping();
            if (entity instanceof com.kadamitas.warlockery.entity.coven.HedgeCroneEntity crone) {
                state.hedgeCroneActivity = crone.presentationActivity();
                state.hedgeCroneWardPrepared = crone.presentationWardPrepared();
            } else {
                state.hedgeCroneActivity = null;
                state.hedgeCroneWardPrepared = false;
            }
            if (entity instanceof com.kadamitas.warlockery.entity.coven.CircleMageEntity mage) {
                state.circleMageActivity = mage.presentationActivity();
                state.circleMageFocusPrepared = mage.presentationFocusPrepared();
            } else {
                state.circleMageActivity = null;
                state.circleMageFocusPrepared = false;
            }
        }

        @Override
        protected int getModelTint(final ArcaneState state) {
            return state.tint;
        }

        @Override
        protected void scale(final ArcaneState state, final PoseStack poseStack) {
            if (state.hobgoblinAssaultVariant) {
                poseStack.scale(0.68F, 0.68F, 0.68F);
            }
            if (hasBabyModel && state.isBaby) {
                poseStack.scale(
                    AbstractGoblinMerchantEntity.BABY_RENDER_SCALE,
                    AbstractGoblinMerchantEntity.BABY_RENDER_SCALE,
                    AbstractGoblinMerchantEntity.BABY_RENDER_SCALE
                );
            }
        }

        @Override
        protected float getShadowRadius(final ArcaneState state) {
            final float radius = super.getShadowRadius(state);
            final float variantRadius = state.hobgoblinAssaultVariant ? radius * 0.68F : radius;
            return hasBabyModel && state.isBaby
                ? variantRadius * AbstractGoblinMerchantEntity.BABY_RENDER_SCALE
                : variantRadius;
        }
    }

    static final class ArcaneState extends ArmedEntityRenderState {
        private int tint = -1;
        private boolean hobgoblinAssaultVariant;
        boolean hexBatRoosting;
        boolean hexBatSwooping;
        com.kadamitas.warlockery.entity.spirit.BansheeRules.Mode bansheeActivity;
        int bansheePulseSequence;
        com.kadamitas.warlockery.entity.coven.HedgeCroneRules.Mode hedgeCroneActivity;
        boolean hedgeCroneWardPrepared;
        com.kadamitas.warlockery.entity.coven.CircleMageRules.Mode circleMageActivity;
        boolean circleMageFocusPrepared;
    }
}
