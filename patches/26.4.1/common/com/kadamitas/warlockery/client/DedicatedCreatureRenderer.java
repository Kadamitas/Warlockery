package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

public final class DedicatedCreatureRenderer<
    T extends Mob,
    S extends LivingEntityRenderState,
    M extends EntityModel<? super S>
> extends MobRenderer<T, S, M> {
    private final Supplier<S> stateFactory;
    private final Function<S, Identifier> textureSelector;
    private final StateExtractor<T, S> stateExtractor;
    private final ToIntFunction<S> tintSelector;
    private final BiConsumer<S, PoseStack> scaleTransform;
    private final ShadowRadiusSelector<S> shadowRadiusSelector;
    private final boolean extractsArmedState;
    private final FamiliarHeadLayer<S, M> familiarHead;

    private DedicatedCreatureRenderer(
        final EntityRendererProvider.Context context,
        final M model,
        final Supplier<S> stateFactory,
        final float shadowRadius,
        final Function<S, Identifier> textureSelector,
        final StateExtractor<T, S> stateExtractor,
        final ToIntFunction<S> tintSelector,
        final BiConsumer<S, PoseStack> scaleTransform,
        final ShadowRadiusSelector<S> shadowRadiusSelector,
        final boolean extractsArmedState
    ) {
        super(context, model, shadowRadius);
        this.stateFactory = stateFactory;
        this.textureSelector = textureSelector;
        this.stateExtractor = stateExtractor;
        this.tintSelector = tintSelector;
        this.scaleTransform = scaleTransform;
        this.shadowRadiusSelector = shadowRadiusSelector;
        this.extractsArmedState = extractsArmedState;
        this.familiarHead = FamiliarHeadLayer.create(context, this);
        if (familiarHead != null) {
            addLayer(familiarHead);
        }
    }

    public static <
        T extends Mob,
        S extends LivingEntityRenderState,
        M extends EntityModel<? super S>
    > DedicatedCreatureRenderer<T, S, M> create(
        final EntityRendererProvider.Context context,
        final M model,
        final Supplier<S> stateFactory,
        final float shadowRadius,
        final Function<S, Identifier> textureSelector,
        final StateExtractor<T, S> stateExtractor,
        final ToIntFunction<S> tintSelector,
        final BiConsumer<S, PoseStack> scaleTransform,
        final ShadowRadiusSelector<S> shadowRadiusSelector
    ) {
        return new DedicatedCreatureRenderer<>(
            context,
            model,
            stateFactory,
            shadowRadius,
            textureSelector,
            stateExtractor,
            tintSelector,
            scaleTransform,
            shadowRadiusSelector,
            false
        );
    }

    public static <
        T extends Mob,
        S extends ArmedEntityRenderState,
        M extends EntityModel<S> & ArmedModel<S>
    > DedicatedCreatureRenderer<T, S, M> createWithItemLayer(
        final EntityRendererProvider.Context context,
        final M model,
        final Supplier<S> stateFactory,
        final float shadowRadius,
        final Function<S, Identifier> textureSelector,
        final StateExtractor<T, S> stateExtractor,
        final ToIntFunction<S> tintSelector,
        final BiConsumer<S, PoseStack> scaleTransform,
        final ShadowRadiusSelector<S> shadowRadiusSelector
    ) {
        final DedicatedCreatureRenderer<T, S, M> renderer = new DedicatedCreatureRenderer<>(
            context,
            model,
            stateFactory,
            shadowRadius,
            textureSelector,
            stateExtractor,
            tintSelector,
            scaleTransform,
            shadowRadiusSelector,
            true
        );
        renderer.addLayer(new ItemInHandLayer<S, M>(renderer));
        return renderer;
    }

    @Override
    public Identifier getTextureLocation(final S state) {
        return textureSelector.apply(state);
    }

    @Override
    public S createRenderState() {
        return stateFactory.get();
    }

    @Override
    public void extractRenderState(final T entity, final S state, final float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        if (extractsArmedState) {
            ArmedEntityRenderState.extractArmedEntityRenderState(
                entity,
                (ArmedEntityRenderState) state,
                itemModelResolver,
                partialTicks
            );
        }
        if (entity instanceof BossFighter fighter) {
            final var pose = fighter.bossAction().pose(partialTicks);
            if (pose.active()) {
                // A stationary mob's body normally trails its head by up to twenty ticks.
                // Settle onto the actual attack heading before the weapon accelerates.
                final float age = pose.move().windup() + pose.ticksFromRelease();
                final float t = Math.clamp(Math.min(age / 8, (pose.move().total() - age) / 6), 0F, 1F);
                final float lock = t * t * (3 - 2 * t);
                state.bodyRot = Mth.rotLerp(lock, state.bodyRot, entity.getYRot(partialTicks));
                state.yRot *= 1 - lock;
                state.xRot *= 1 - lock;
                state.walkAnimationSpeed *= 1 - lock;
            }
        }
        stateExtractor.extract(entity, state, partialTicks);
        if (familiarHead != null) {
            familiarHead.extract(entity, state, itemModelResolver);
        }
    }

    @Override
    protected int getModelTint(final S state) {
        return tintSelector.applyAsInt(state);
    }

    @Override
    protected void scale(final S state, final PoseStack poseStack) {
        scaleTransform.accept(state, poseStack);
        // These three rigs share one model across ages. Vanilla already applies the scale attribute.
        if (familiarHead != null && state.isBaby) {
            poseStack.scale(state.ageScale, state.ageScale, state.ageScale);
        }
    }

    @Override
    protected float getShadowRadius(final S state) {
        return shadowRadiusSelector.radius(state, super.getShadowRadius(state));
    }

    void addPresentationLayer(final RenderLayer<S, M> layer) {
        addLayer(layer);
    }

    @FunctionalInterface
    public interface StateExtractor<T, S> {
        void extract(T entity, S state, float partialTicks);
    }

    @FunctionalInterface
    public interface ShadowRadiusSelector<S> {
        float radius(S state, float baseRadius);
    }
}
