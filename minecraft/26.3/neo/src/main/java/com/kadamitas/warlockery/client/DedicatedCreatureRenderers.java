package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.client.model.*;
import com.kadamitas.warlockery.client.model.AbyssalRegentModel;
import com.kadamitas.warlockery.client.model.BansheeModel;
import com.kadamitas.warlockery.client.model.BloodThrallModel;
import com.kadamitas.warlockery.client.model.BrambleColossusModel;
import com.kadamitas.warlockery.client.model.CircleMageModel;
import com.kadamitas.warlockery.client.model.CorpseModel;
import com.kadamitas.warlockery.client.model.DeathModel;
import com.kadamitas.warlockery.client.model.DemonModel;
import com.kadamitas.warlockery.client.model.DreamrootModel;
import com.kadamitas.warlockery.client.model.EchoShadeModel;
import com.kadamitas.warlockery.client.model.EldritchWatcherModel;
import com.kadamitas.warlockery.client.model.EmberhornArchfiendModel;
import com.kadamitas.warlockery.client.model.EntModel;
import com.kadamitas.warlockery.client.model.FamiliarCatModel;
import com.kadamitas.warlockery.client.model.FeralLycanModel;
import com.kadamitas.warlockery.client.model.ForgewardenModel;
import com.kadamitas.warlockery.client.model.GoblinModel;
import com.kadamitas.warlockery.client.model.HedgeCroneModel;
import com.kadamitas.warlockery.client.model.HellhoundModel;
import com.kadamitas.warlockery.client.model.HexBatModel;
import com.kadamitas.warlockery.client.model.HobgoblinModel;
import com.kadamitas.warlockery.client.model.IllusionCreeperModel;
import com.kadamitas.warlockery.client.model.IllusionSpiderModel;
import com.kadamitas.warlockery.client.model.ImpModel;
import com.kadamitas.warlockery.client.model.IronboundSentinelModel;
import com.kadamitas.warlockery.client.model.LostSoulModel;
import com.kadamitas.warlockery.client.model.LycanVillagerModel;
import com.kadamitas.warlockery.client.model.MandrakeModel;
import com.kadamitas.warlockery.client.model.NaamahModel;
import com.kadamitas.warlockery.client.model.NightmareModel;
import com.kadamitas.warlockery.client.model.OwlModel;
import com.kadamitas.warlockery.client.model.PaleSteedModel;
import com.kadamitas.warlockery.client.model.ParasyticLouseModel;
import com.kadamitas.warlockery.client.model.PoltergeistModel;
import com.kadamitas.warlockery.client.model.SpectralFamiliarModel;
import com.kadamitas.warlockery.client.model.SpectreModel;
import com.kadamitas.warlockery.client.model.SpiritModel;
import com.kadamitas.warlockery.client.model.StonebrokerModel;
import com.kadamitas.warlockery.client.model.StormSimianModel;
import com.kadamitas.warlockery.client.model.ThornedPursuerModel;
import com.kadamitas.warlockery.client.model.ToadModel;
import com.kadamitas.warlockery.client.model.UmbralSigilModel;
import com.kadamitas.warlockery.client.model.VampireModel;
import com.kadamitas.warlockery.client.model.WerewolfHunterModel;
import com.kadamitas.warlockery.client.model.WerewolfModel;
import com.kadamitas.warlockery.client.model.WerewolfVillagerClothingModel;
import com.kadamitas.warlockery.entity.CreatureVisualProfile;
import com.kadamitas.warlockery.entity.coven.CircleMageEntity;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity;
import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import com.kadamitas.warlockery.entity.goblin.HobgoblinEntity;
import com.kadamitas.warlockery.entity.lycan.LycanVillagerEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.entity.plant.DreamrootEntity;
import com.kadamitas.warlockery.entity.plant.EntEntity;
import com.kadamitas.warlockery.entity.plant.MandrakeEntity;
import com.kadamitas.warlockery.entity.spirit.SpiritEntity;
import com.kadamitas.warlockery.entity.vampire.VampireCourtEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Arrays;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Explicit species-to-model routing. Geometry and animation remain owned by each model class. */
public final class DedicatedCreatureRenderers {
    private static final Identifier CIRCLE_MAGE = texture("circle_mage");
    private static final Identifier SPIRIT = texture("spirit");
    private static final Identifier[] ENT_TEXTURES = Arrays.stream(EntEntity.EntVariant.values())
        .map(variant -> texture(variant == EntEntity.EntVariant.OAK ? "ent" : "ent_" + variant.serializedName()))
        .toArray(Identifier[]::new);

    private DedicatedCreatureRenderers() {
    }

    public static void registerAll(final EntityRenderersEvent.RegisterRenderers event) {
        register(event, "abyssal_regent", context -> standard(
            context,
            ignored -> new AbyssalRegentModel(AbyssalRegentModel.createBodyLayer().bakeRoot()),
            AbyssalRegentModel.State::new,
            "abyssal_regent",
            AbyssalRegentModel::extractRenderState
        ));
        register(event, "banshee", context -> standard(
            context,
            ignored -> new BansheeModel(BansheeModel.createBodyLayer().bakeRoot()),
            BansheeModel.State::new,
            "banshee",
            BansheeModel::extractRenderState
        ));
        register(event, "blood_thrall", context -> standard(
            context,
            ignored -> new BloodThrallModel(BloodThrallModel.createBodyLayer().bakeRoot()),
            BloodThrallModel.State::new,
            "blood_thrall",
            BloodThrallModel::extractRenderState
        ));
        register(event, "bramble_colossus", context -> standard(
            context,
            ignored -> new BrambleColossusModel(BrambleColossusModel.createBodyLayer().bakeRoot()),
            BrambleColossusModel.State::new,
            "bramble_colossus",
            BrambleColossusModel::extractRenderState
        ));
        register(event, "circle_mage", CircleMageRenderer::new);
        register(event, "corpse", context -> standard(
            context,
            ignored -> new CorpseModel(CorpseModel.createBodyLayer().bakeRoot()),
            CorpseModel.State::new,
            "corpse",
            CorpseModel::extractRenderState
        ));
        register(event, "death", context -> armed(
            context,
            ignored -> new DeathModel(DeathModel.createBodyLayer().bakeRoot()),
            DeathModel.State::new,
            "death",
            DeathModel::extractRenderState
        ));
        register(event, "demon", context -> standard(
            context,
            ignored -> new DemonModel(DemonModel.createBodyLayer().bakeRoot()),
            DemonModel.State::new,
            "demon",
            DemonModel::extractRenderState
        ));
        register(event, "dreamroot", context -> armed(
            context,
            ignored -> new DreamrootModel(DreamrootModel.createBodyLayer().bakeRoot()),
            DreamrootModel.State::new,
            "dreamroot",
            (DreamrootEntity entity, DreamrootModel.State state, float partialTicks) -> { }
        ));
        register(event, "echo_shade", context -> standard(
            context,
            ignored -> new EchoShadeModel(EchoShadeModel.createBodyLayer().bakeRoot()),
            EchoShadeModel.State::new,
            "echo_shade",
            EchoShadeModel::extractRenderState
        ));
        register(event, "eldritch_watcher", context -> standard(
            context,
            ignored -> new EldritchWatcherModel(EldritchWatcherModel.createBodyLayer().bakeRoot()),
            EldritchWatcherModel.State::new,
            "eldritch_watcher",
            EldritchWatcherModel::extractRenderState
        ));
        register(event, "emberhorn_archfiend", context -> standard(
            context,
            ignored -> new EmberhornArchfiendModel(EmberhornArchfiendModel.createBodyLayer().bakeRoot()),
            EmberhornArchfiendModel.State::new,
            "emberhorn_archfiend",
            EmberhornArchfiendModel::extractRenderState
        ));
        register(event, "ent", context -> ent(context));
        register(event, "familiar_cat", context -> standard(
            context,
            ignored -> new FamiliarCatModel(FamiliarCatModel.createBodyLayer().bakeRoot()),
            FamiliarCatModel.State::new,
            "familiar_cat",
            FamiliarCatModel::extractRenderState
        ));
        register(event, "feral_lycan", context -> standard(
            context,
            ignored -> new FeralLycanModel(FeralLycanModel.createBodyLayer().bakeRoot()),
            FeralLycanModel.State::new,
            "feral_lycan",
            FeralLycanModel::extractRenderState,
            state -> LycanTextures.FERAL.textureFor(state.wolfVariant)
        ));
        register(event, "forgewarden", context -> armed(
            context,
            ignored -> new ForgewardenModel(ForgewardenModel.createBodyLayer().bakeRoot()),
            ForgewardenModel.State::new,
            "forgewarden",
            ForgewardenModel::extractRenderState
        ));
        register(event, "goblin", context -> goblin(context));
        register(event, "hedge_crone", context -> standard(
            context,
            ignored -> new HedgeCroneModel(HedgeCroneModel.createBodyLayer().bakeRoot()),
            HedgeCroneModel.State::new,
            "hedge_crone",
            HedgeCroneModel::extractRenderState
        ));
        register(event, "hellhound", context -> standard(
            context,
            ignored -> new HellhoundModel(HellhoundModel.createBodyLayer().bakeRoot()),
            HellhoundModel.State::new,
            "hellhound",
            HellhoundModel::extractRenderState
        ));
        register(event, "hex_bat", context -> standard(
            context,
            ignored -> new HexBatModel(HexBatModel.createBodyLayer().bakeRoot()),
            HexBatModel.State::new,
            "hex_bat",
            HexBatModel::extractRenderState
        ));
        register(event, "hobgoblin", context -> hobgoblin(context));
        register(event, "illusion_creeper", context -> DedicatedCreatureRenderer.create(
            context,
            new IllusionCreeperModel(IllusionCreeperModel.createBodyLayer().bakeRoot()),
            IllusionCreeperModel.State::new,
            shadowRadius("illusion_creeper"),
            state -> IllusionCreeperModel.SKIN,
            IllusionCreeperModel::extractRenderState,
            state -> IllusionCreeperModel.TINT,
            (state, poseStack) -> { },
            (state, baseRadius) -> baseRadius
        ));
        register(event, "illusion_spider", context -> standard(
            context,
            ignored -> new IllusionSpiderModel(IllusionSpiderModel.createBodyLayer().bakeRoot()),
            IllusionSpiderModel.State::new,
            "illusion_spider",
            IllusionSpiderModel::extractRenderState
        ));
        register(event, "illusion_zombie", IllusionZombieRenderer::new);
        register(event, "imp", context -> armed(
            context,
            ignored -> new ImpModel(ImpModel.createBodyLayer().bakeRoot()),
            ImpModel.State::new,
            "imp",
            ImpModel::extractRenderState
        ));
        register(event, "ironbound_sentinel", context -> standard(
            context,
            ignored -> new IronboundSentinelModel(IronboundSentinelModel.createBodyLayer().bakeRoot()),
            IronboundSentinelModel.State::new,
            "ironbound_sentinel",
            IronboundSentinelModel::extractRenderState
        ));
        register(event, "lost_soul", context -> standard(
            context,
            ignored -> new LostSoulModel(LostSoulModel.createBodyLayer().bakeRoot()),
            LostSoulModel.State::new,
            "lost_soul",
            LostSoulModel::extractRenderState
        ));
        register(event, "lycan_villager", DedicatedCreatureRenderers::lycanVillager);
        register(event, "mandrake", context -> armed(
            context,
            ignored -> new MandrakeModel(MandrakeModel.createBodyLayer().bakeRoot()),
            MandrakeModel.State::new,
            "mandrake",
            (MandrakeEntity entity, MandrakeModel.State state, float partialTicks) -> {
                float age = entity.wailAge(partialTicks);
                state.wail = entity.wail(partialTicks);
                state.windup = age >= 0 && age < 2 ? 1 - state.wail : entity.windup(partialTicks);
            }
        ));
        register(event, "naamah", context -> standard(
            context,
            ignored -> new NaamahModel(NaamahModel.createBodyLayer().bakeRoot()),
            NaamahModel.State::new,
            "naamah",
            NaamahModel::extractRenderState
        ));
        register(event, "nightmare", context -> standard(
            context,
            ignored -> new NightmareModel(NightmareModel.createBodyLayer().bakeRoot()),
            NightmareModel.State::new,
            "nightmare",
            NightmareModel::extractRenderState
        ));
        register(event, "owl", context -> standard(
            context,
            ignored -> new OwlModel(OwlModel.createBodyLayer().bakeRoot()),
            OwlModel.State::new,
            "owl",
            OwlModel::extractRenderState
        ));
        register(event, "pale_steed", context -> standard(
            context,
            ignored -> new PaleSteedModel(PaleSteedModel.createBodyLayer().bakeRoot()),
            PaleSteedModel.State::new,
            "pale_steed",
            PaleSteedModel::extractRenderState
        ));
        register(event, "parasytic_louse", context -> standard(
            context,
            ignored -> new ParasyticLouseModel(ParasyticLouseModel.createBodyLayer().bakeRoot()),
            ParasyticLouseModel.State::new,
            "parasytic_louse",
            ParasyticLouseModel::extractRenderState
        ));
        register(event, "poltergeist", context -> standard(
            context,
            ignored -> new PoltergeistModel(PoltergeistModel.createBodyLayer().bakeRoot()),
            PoltergeistModel.State::new,
            "poltergeist",
            PoltergeistModel::extractRenderState
        ));
        register(event, "spectral_familiar", context -> standard(
            context,
            ignored -> new SpectralFamiliarModel(SpectralFamiliarModel.createBodyLayer().bakeRoot()),
            SpectralFamiliarModel.State::new,
            "spectral_familiar",
            SpectralFamiliarModel::extractRenderState
        ));
        register(event, "spectre", context -> standard(
            context,
            ignored -> new SpectreModel(SpectreModel.createBodyLayer().bakeRoot()),
            SpectreModel.State::new,
            "spectre",
            SpectreModel::extractRenderState
        ));
        register(event, "spirit", TranslucentSpiritRenderer::new);
        register(event, "stonebroker", context -> standard(
            context,
            ignored -> new StonebrokerModel(StonebrokerModel.createBodyLayer().bakeRoot()),
            StonebrokerModel.State::new,
            "stonebroker",
            StonebrokerModel::extractRenderState
        ));
        register(event, "storm_simian", context -> standard(
            context,
            ignored -> new StormSimianModel(StormSimianModel.createBodyLayer().bakeRoot()),
            StormSimianModel.State::new,
            "storm_simian",
            StormSimianModel::extractRenderState
        ));
        register(event, "thorned_pursuer", context -> standard(
            context,
            ignored -> new ThornedPursuerModel(ThornedPursuerModel.createBodyLayer().bakeRoot()),
            ThornedPursuerModel.State::new,
            "thorned_pursuer",
            ThornedPursuerModel::extractRenderState
        ));
        register(event, "toad", context -> standard(
            context,
            ignored -> new ToadModel(ToadModel.createBodyLayer().bakeRoot()),
            ToadModel.State::new,
            "toad",
            ToadModel::extractRenderState
        ));
        register(event, "umbral_sigil", context -> standard(
            context,
            ignored -> new UmbralSigilModel(UmbralSigilModel.createBodyLayer().bakeRoot()),
            UmbralSigilModel.State::new,
            "umbral_sigil",
            UmbralSigilModel::extractRenderState
        ));
        register(event, "vampire", context -> vampire(context));
        register(event, "werewolf", DedicatedCreatureRenderers::werewolf);
        register(event, "werewolf_hunter", context -> armed(
            context,
            ignored -> new WerewolfHunterModel(WerewolfHunterModel.createBodyLayer().bakeRoot()),
            WerewolfHunterModel.State::new,
            "werewolf_hunter",
            WerewolfHunterModel::extractRenderState
        ));
    }

    private static DedicatedCreatureRenderer<EntEntity, EntModel.State, EntModel> ent(
        final EntityRendererProvider.Context context
    ) {
        final EntModel model = new EntModel(EntModel.createBodyLayer().bakeRoot());
        final float displayScale = CreatureDisplayScale.factor("ent", model.root());
        return DedicatedCreatureRenderer.create(
            context,
            model,
            EntModel.State::new,
            shadowRadius("ent"),
            state -> ENT_TEXTURES[state.variant.ordinal()],
            EntModel::extractRenderState,
            state -> state.tint,
            (state, poseStack) -> scale(poseStack, displayScale),
            (state, baseRadius) -> baseRadius
        );
    }

    /** Robed scholar that holds the Circle Magic book whenever its focus is out or it is reading/casting. */
    private static final class CircleMageRenderer
        extends MobRenderer<CircleMageEntity, CircleMageModel.State, CircleMageModel> {
        private static final String BOOK_ITEM_ID = "ingredient_book_circle_magic";
        private final float displayScale;

        private CircleMageRenderer(final EntityRendererProvider.Context context) {
            super(
                context,
                new CircleMageModel(CircleMageModel.createBodyLayer().bakeRoot()),
                shadowRadius("circle_mage")
            );
            displayScale = CreatureDisplayScale.factor("circle_mage", model.root());
            addLayer(new ItemInHandLayer<>(this));
        }

        @Override
        public Identifier getTextureLocation(final CircleMageModel.State state) {
            return CIRCLE_MAGE;
        }

        @Override
        public CircleMageModel.State createRenderState() {
            return new CircleMageModel.State();
        }

        @Override
        public void extractRenderState(
            final CircleMageEntity entity,
            final CircleMageModel.State state,
            final float partialTicks
        ) {
            super.extractRenderState(entity, state, partialTicks);
            ArmedEntityRenderState.extractArmedEntityRenderState(entity, state, itemModelResolver, partialTicks);
            CircleMageModel.extractRenderState(entity, state, partialTicks);
            final boolean showsBook = state.focusPrepared
                || state.activity == CircleMageModel.Activity.STUDYING
                || state.activity == CircleMageModel.Activity.DEFENDING;
            if (showsBook) {
                final ItemStack book = new ItemStack(ModItems.ALL.get(BOOK_ITEM_ID).get());
                itemModelResolver.updateForLiving(
                    state.leftHandItemState,
                    book,
                    ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                    entity
                );
                state.leftHandItemStack = book;
            }
        }

        @Override
        protected void scale(final CircleMageModel.State state, final PoseStack poseStack) {
            DedicatedCreatureRenderers.scale(poseStack, displayScale);
        }
    }

    private static final class TranslucentSpiritRenderer
        extends MobRenderer<SpiritEntity, SpiritModel.State, SpiritModel> {
        private final float displayScale;

        private TranslucentSpiritRenderer(final EntityRendererProvider.Context context) {
            super(
                context,
                new SpiritModel(SpiritModel.createBodyLayer().bakeRoot()),
                shadowRadius("spirit")
            );
            displayScale = CreatureDisplayScale.factor("spirit", model.root());
        }

        @Override
        public Identifier getTextureLocation(final SpiritModel.State state) {
            return SPIRIT;
        }

        @Override
        public SpiritModel.State createRenderState() {
            return new SpiritModel.State();
        }

        @Override
        public void extractRenderState(
            final SpiritEntity entity,
            final SpiritModel.State state,
            final float partialTicks
        ) {
            super.extractRenderState(entity, state, partialTicks);
            SpiritModel.extractRenderState(entity, state, partialTicks);
        }

        @Override
        protected RenderType getRenderType(
            final SpiritModel.State state,
            final boolean isBodyVisible,
            final boolean forceTransparent,
            final boolean appearsGlowing
        ) {
            return isBodyVisible
                ? RenderTypes.entityTranslucent(getTextureLocation(state))
                : super.getRenderType(state, false, forceTransparent, appearsGlowing);
        }

        @Override
        protected void scale(final SpiritModel.State state, final PoseStack poseStack) {
            DedicatedCreatureRenderers.scale(poseStack, displayScale);
        }
    }

    private static DedicatedCreatureRenderer<GoblinEntity, GoblinModel.State, GoblinModel> goblin(
        final EntityRendererProvider.Context context
    ) {
        final GoblinModel model = new GoblinModel(GoblinModel.createBodyLayer().bakeRoot());
        final float displayScale = CreatureDisplayScale.factor("goblin", model.root());
        return DedicatedCreatureRenderer.createWithItemLayer(
            context,
            model,
            GoblinModel.State::new,
            shadowRadius("goblin"),
            fixedTexture("goblin"),
            GoblinModel::extractRenderState,
            state -> -1,
            (state, poseStack) -> {
                scale(poseStack, displayScale);
                scaleBaby(state, poseStack);
            },
            DedicatedCreatureRenderers::babyShadow
        );
    }

    private static DedicatedCreatureRenderer<HobgoblinEntity, HobgoblinModel.State, HobgoblinModel> hobgoblin(
        final EntityRendererProvider.Context context
    ) {
        final HobgoblinModel model = new HobgoblinModel(HobgoblinModel.createBodyLayer().bakeRoot());
        final float displayScale = CreatureDisplayScale.factor("hobgoblin", model.root());
        return DedicatedCreatureRenderer.createWithItemLayer(
            context,
            model,
            HobgoblinModel.State::new,
            shadowRadius("hobgoblin"),
            fixedTexture("hobgoblin"),
            HobgoblinModel::extractRenderState,
            state -> -1,
            (state, poseStack) -> {
                scale(poseStack, displayScale);
                scaleBaby(state, poseStack);
            },
            DedicatedCreatureRenderers::babyShadow
        );
    }

    private static DedicatedCreatureRenderer<LycanVillagerEntity, LycanVillagerModel.State, LycanVillagerModel>
        lycanVillager(final EntityRendererProvider.Context context) {
        final DedicatedCreatureRenderer<LycanVillagerEntity, LycanVillagerModel.State, LycanVillagerModel> renderer =
            standard(
                context,
                ignored -> new LycanVillagerModel(LycanVillagerModel.createBodyLayer().bakeRoot()),
                LycanVillagerModel.State::new,
                "lycan_villager",
                LycanVillagerModel::extractRenderState,
                state -> LycanTextures.VILLAGER.textureFor(state.wolfVariant)
            );
        renderer.addLayer(new LycanVillagerModel.NativeBodyLayer(renderer, context.getResourceManager()));
        return renderer;
    }

    private static DedicatedCreatureRenderer<VampireCourtEntity, VampireModel.State, VampireModel> vampire(
        final EntityRendererProvider.Context context
    ) {
        final VampireModel model = new VampireModel(VampireModel.createBodyLayer().bakeRoot());
        final float displayScale = CreatureDisplayScale.factor("vampire", model.root());
        return DedicatedCreatureRenderer.create(
            context,
            model,
            VampireModel.State::new,
            shadowRadius("vampire"),
            state -> VampireModel.textureFor(state.variant),
            VampireModel::extractRenderState,
            state -> -1,
            (state, poseStack) -> scale(poseStack, displayScale),
            (state, baseRadius) -> baseRadius
        );
    }

    private static DedicatedCreatureRenderer<WerewolfEntity, WerewolfModel.State, WerewolfModel> werewolf(
        final EntityRendererProvider.Context context
    ) {
        final DedicatedCreatureRenderer<WerewolfEntity, WerewolfModel.State, WerewolfModel> renderer = standard(
            context,
            ignored -> new WerewolfModel(WerewolfModel.createBodyLayer().bakeRoot()),
            WerewolfModel.State::new,
            "werewolf",
            WerewolfModel::extractRenderState,
            state -> LycanTextures.WEREWOLF.textureFor(state.wolfVariant)
        );
        renderer.addLayer(new NativeVillagerClothingLayer<>(
            renderer,
            context.getResourceManager(),
            new WerewolfVillagerClothingModel(
                WerewolfVillagerClothingModel.createBodyLayer(false).bakeRoot()
            ),
            new WerewolfVillagerClothingModel(
                WerewolfVillagerClothingModel.createBodyLayer(true).bakeRoot()
            )
        ));
        return renderer;
    }

    private static <
        T extends Mob,
        S extends LivingEntityRenderState,
        M extends EntityModel<? super S>
    > DedicatedCreatureRenderer<T, S, M> standard(
        final EntityRendererProvider.Context context,
        final Function<EntityRendererProvider.Context, M> modelFactory,
        final Supplier<S> stateFactory,
        final String id,
        final DedicatedCreatureRenderer.StateExtractor<T, S> stateExtractor
    ) {
        return standard(context, modelFactory, stateFactory, id, stateExtractor, fixedTexture(id));
    }

    private static <
        T extends Mob,
        S extends LivingEntityRenderState,
        M extends EntityModel<? super S>
    > DedicatedCreatureRenderer<T, S, M> standard(
        final EntityRendererProvider.Context context,
        final Function<EntityRendererProvider.Context, M> modelFactory,
        final Supplier<S> stateFactory,
        final String id,
        final DedicatedCreatureRenderer.StateExtractor<T, S> stateExtractor,
        final Function<S, Identifier> textureSelector
    ) {
        final M model = modelFactory.apply(context);
        final float displayScale = CreatureDisplayScale.factor(id, model.root());
        return DedicatedCreatureRenderer.create(
            context,
            model,
            stateFactory,
            shadowRadius(id),
            textureSelector,
            stateExtractor,
            state -> -1,
            (state, poseStack) -> scale(poseStack, displayScale),
            (state, baseRadius) -> baseRadius
        );
    }

    private static <
        T extends Mob,
        S extends ArmedEntityRenderState,
        M extends EntityModel<S> & ArmedModel<S>
    > DedicatedCreatureRenderer<T, S, M> armed(
        final EntityRendererProvider.Context context,
        final Function<EntityRendererProvider.Context, M> modelFactory,
        final Supplier<S> stateFactory,
        final String id,
        final DedicatedCreatureRenderer.StateExtractor<T, S> stateExtractor
    ) {
        final M model = modelFactory.apply(context);
        final float displayScale = CreatureDisplayScale.factor(id, model.root());
        return DedicatedCreatureRenderer.createWithItemLayer(
            context,
            model,
            stateFactory,
            shadowRadius(id),
            fixedTexture(id),
            stateExtractor,
            state -> -1,
            (state, poseStack) -> scale(poseStack, displayScale),
            (state, baseRadius) -> baseRadius
        );
    }

    private static void scaleBaby(final LivingEntityRenderState state, final PoseStack poseStack) {
        if (state.isBaby) {
            poseStack.scale(
                AbstractGoblinMerchantEntity.BABY_RENDER_SCALE,
                AbstractGoblinMerchantEntity.BABY_RENDER_SCALE,
                AbstractGoblinMerchantEntity.BABY_RENDER_SCALE
            );
        }
    }

    private static void scale(final PoseStack poseStack, final float factor) {
        poseStack.scale(factor, factor, factor);
    }

    private static float babyShadow(final LivingEntityRenderState state, final float baseRadius) {
        return state.isBaby ? baseRadius * AbstractGoblinMerchantEntity.BABY_RENDER_SCALE : baseRadius;
    }

    private static float shadowRadius(final String id) {
        final CreatureVisualProfile visual = CreatureVisualProfile.forKind(ModEntities.kindFor(id));
        return Mth.clamp(visual.width() * 0.45F, 0.2F, 0.85F);
    }

    private static <S> Function<S, Identifier> fixedTexture(final String id) {
        final Identifier location = texture(id);
        return state -> location;
    }

    private static Identifier texture(final String id) {
        return Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "textures/entity/" + id + ".png");
    }

    @SuppressWarnings("unchecked")
    private static <T extends Mob> EntityType<T> type(final String id) {
        return (EntityType<T>) ModEntities.ALL.get(id).get();
    }

    private static <T extends Mob> void register(
        final EntityRenderersEvent.RegisterRenderers event,
        final String id,
        final EntityRendererProvider<T> provider
    ) {
        event.registerEntityRenderer(type(id), provider);
    }
}
