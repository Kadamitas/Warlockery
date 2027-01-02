package com.kadamitas.warlockery.client;

import com.kadamitas.warlockery.client.DedicatedCreatureRenderer.StateExtractor;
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
import com.kadamitas.warlockery.client.model.CircleMageModel.Activity;
import com.kadamitas.warlockery.client.model.LycanVillagerModel.NativeBodyLayer;
import com.kadamitas.warlockery.client.model.LycanVillagerModel.State;
import com.kadamitas.warlockery.entity.CreatureVisualProfile;
import com.kadamitas.warlockery.entity.coven.CircleMageEntity;
import com.kadamitas.warlockery.entity.goblin.GoblinEntity;
import com.kadamitas.warlockery.entity.goblin.HobgoblinEntity;
import com.kadamitas.warlockery.entity.lycan.LycanVillagerEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.entity.plant.EntEntity;
import com.kadamitas.warlockery.entity.plant.EntEntity.EntVariant;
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
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

public final class DedicatedCreatureRenderers {
    private static final Identifier CIRCLE_MAGE = texture("circle_mage");
    private static final Identifier SPIRIT = texture("spirit");
    private static final Identifier[] ENT_TEXTURES = Arrays.stream(EntVariant.values())
        .map(variant -> texture(variant == EntVariant.OAK ? "ent" : "ent_" + variant.serializedName()))
        .toArray(Identifier[]::new);

    private DedicatedCreatureRenderers() {
    }

    public static void registerAll(ClientRegistrations event) {
        register(
            event,
            "abyssal_regent",
            context -> standard(
                context,
                ignored -> new AbyssalRegentModel(AbyssalRegentModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.AbyssalRegentModel.State::new,
                "abyssal_regent",
                AbyssalRegentModel::extractRenderState
            )
        );
        register(
            event,
            "banshee",
            context -> standard(
                context,
                ignored -> new BansheeModel(BansheeModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.BansheeModel.State::new,
                "banshee",
                BansheeModel::extractRenderState
            )
        );
        register(
            event,
            "blood_thrall",
            context -> standard(
                context,
                ignored -> new BloodThrallModel(BloodThrallModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.BloodThrallModel.State::new,
                "blood_thrall",
                BloodThrallModel::extractRenderState
            )
        );
        register(
            event,
            "bramble_colossus",
            context -> standard(
                context,
                ignored -> new BrambleColossusModel(BrambleColossusModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.BrambleColossusModel.State::new,
                "bramble_colossus",
                BrambleColossusModel::extractRenderState
            )
        );
        register(event, "circle_mage", DedicatedCreatureRenderers.CircleMageRenderer::new);
        register(
            event,
            "corpse",
            context -> standard(
                context,
                ignored -> new CorpseModel(CorpseModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.CorpseModel.State::new,
                "corpse",
                CorpseModel::extractRenderState
            )
        );
        register(
            event,
            "death",
            context -> armed(
                context,
                ignored -> new DeathModel(DeathModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.DeathModel.State::new,
                "death",
                DeathModel::extractRenderState
            )
        );
        register(
            event,
            "demon",
            context -> standard(
                context,
                ignored -> new DemonModel(DemonModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.DemonModel.State::new,
                "demon",
                DemonModel::extractRenderState
            )
        );
        register(
            event,
            "dreamroot",
            context -> armed(
                context,
                ignored -> new DreamrootModel(DreamrootModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.DreamrootModel.State::new,
                "dreamroot",
                (entity, state, partialTicks) -> {}
            )
        );
        register(
            event,
            "echo_shade",
            context -> standard(
                context,
                ignored -> new EchoShadeModel(EchoShadeModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.EchoShadeModel.State::new,
                "echo_shade",
                EchoShadeModel::extractRenderState
            )
        );
        register(
            event,
            "eldritch_watcher",
            context -> standard(
                context,
                ignored -> new EldritchWatcherModel(EldritchWatcherModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.EldritchWatcherModel.State::new,
                "eldritch_watcher",
                EldritchWatcherModel::extractRenderState
            )
        );
        register(
            event,
            "emberhorn_archfiend",
            context -> standard(
                context,
                ignored -> new EmberhornArchfiendModel(EmberhornArchfiendModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.EmberhornArchfiendModel.State::new,
                "emberhorn_archfiend",
                EmberhornArchfiendModel::extractRenderState
            )
        );
        register(event, "ent", context -> ent(context));
        register(
            event,
            "familiar_cat",
            context -> standard(
                context,
                ignored -> new FamiliarCatModel(FamiliarCatModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.FamiliarCatModel.State::new,
                "familiar_cat",
                FamiliarCatModel::extractRenderState
            )
        );
        register(
            event,
            "feral_lycan",
            context -> standard(
                context,
                ignored -> new FeralLycanModel(FeralLycanModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.FeralLycanModel.State::new,
                "feral_lycan",
                FeralLycanModel::extractRenderState,
                state -> LycanTextures.FERAL.textureFor(state.wolfVariant)
            )
        );
        register(
            event,
            "forgewarden",
            context -> armed(
                context,
                ignored -> new ForgewardenModel(ForgewardenModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.ForgewardenModel.State::new,
                "forgewarden",
                ForgewardenModel::extractRenderState
            )
        );
        register(event, "goblin", context -> goblin(context));
        register(
            event,
            "hedge_crone",
            context -> standard(
                context,
                ignored -> new HedgeCroneModel(HedgeCroneModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.HedgeCroneModel.State::new,
                "hedge_crone",
                HedgeCroneModel::extractRenderState
            )
        );
        register(
            event,
            "hellhound",
            context -> standard(
                context,
                ignored -> new HellhoundModel(HellhoundModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.HellhoundModel.State::new,
                "hellhound",
                HellhoundModel::extractRenderState
            )
        );
        register(
            event,
            "hex_bat",
            context -> standard(
                context,
                ignored -> new HexBatModel(HexBatModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.HexBatModel.State::new,
                "hex_bat",
                HexBatModel::extractRenderState
            )
        );
        register(event, "hobgoblin", context -> hobgoblin(context));
        register(
            event,
            "illusion_creeper",
            context -> DedicatedCreatureRenderer.create(
                context,
                new IllusionCreeperModel(IllusionCreeperModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.IllusionCreeperModel.State::new,
                shadowRadius("illusion_creeper"),
                state -> IllusionCreeperModel.SKIN,
                IllusionCreeperModel::extractRenderState,
                state -> -11289089,
                (state, poseStack) -> {},
                (state, baseRadius) -> baseRadius
            )
        );
        register(
            event,
            "illusion_spider",
            context -> standard(
                context,
                ignored -> new IllusionSpiderModel(IllusionSpiderModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.IllusionSpiderModel.State::new,
                "illusion_spider",
                IllusionSpiderModel::extractRenderState
            )
        );
        register(event, "illusion_zombie", IllusionZombieRenderer::new);
        register(
            event,
            "imp",
            context -> armed(
                context,
                ignored -> new ImpModel(ImpModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.ImpModel.State::new,
                "imp",
                ImpModel::extractRenderState
            )
        );
        register(
            event,
            "ironbound_sentinel",
            context -> standard(
                context,
                ignored -> new IronboundSentinelModel(IronboundSentinelModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.IronboundSentinelModel.State::new,
                "ironbound_sentinel",
                IronboundSentinelModel::extractRenderState
            )
        );
        register(
            event,
            "lost_soul",
            context -> standard(
                context,
                ignored -> new LostSoulModel(LostSoulModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.LostSoulModel.State::new,
                "lost_soul",
                LostSoulModel::extractRenderState
            )
        );
        register(event, "lycan_villager", DedicatedCreatureRenderers::lycanVillager);
        register(
            event,
            "mandrake",
            context -> DedicatedCreatureRenderers.<com.kadamitas.warlockery.entity.plant.MandrakeEntity, MandrakeModel.State, MandrakeModel>armed(
                context,
                ignored -> new MandrakeModel(MandrakeModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.MandrakeModel.State::new,
                "mandrake",
                (entity, state, partialTicks) -> {
                    float age = entity.wailAge(partialTicks);
                    state.wail = entity.wail(partialTicks);
                    state.windup = age >= 0.0F && age < 2.0F ? 1.0F - state.wail : entity.windup(partialTicks);
                }
            )
        );
        register(
            event,
            "naamah",
            context -> standard(
                context,
                ignored -> new NaamahModel(NaamahModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.NaamahModel.State::new,
                "naamah",
                NaamahModel::extractRenderState
            )
        );
        register(
            event,
            "nightmare",
            context -> standard(
                context,
                ignored -> new NightmareModel(NightmareModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.NightmareModel.State::new,
                "nightmare",
                NightmareModel::extractRenderState
            )
        );
        register(
            event,
            "owl",
            context -> standard(
                context,
                ignored -> new OwlModel(OwlModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.OwlModel.State::new,
                "owl",
                OwlModel::extractRenderState
            )
        );
        register(
            event,
            "pale_steed",
            context -> standard(
                context,
                ignored -> new PaleSteedModel(PaleSteedModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.PaleSteedModel.State::new,
                "pale_steed",
                PaleSteedModel::extractRenderState
            )
        );
        register(
            event,
            "parasytic_louse",
            context -> standard(
                context,
                ignored -> new ParasyticLouseModel(ParasyticLouseModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.ParasyticLouseModel.State::new,
                "parasytic_louse",
                ParasyticLouseModel::extractRenderState
            )
        );
        register(
            event,
            "poltergeist",
            context -> standard(
                context,
                ignored -> new PoltergeistModel(PoltergeistModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.PoltergeistModel.State::new,
                "poltergeist",
                PoltergeistModel::extractRenderState
            )
        );
        register(
            event,
            "spectral_familiar",
            context -> standard(
                context,
                ignored -> new SpectralFamiliarModel(SpectralFamiliarModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.SpectralFamiliarModel.State::new,
                "spectral_familiar",
                SpectralFamiliarModel::extractRenderState
            )
        );
        register(
            event,
            "spectre",
            context -> standard(
                context,
                ignored -> new SpectreModel(SpectreModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.SpectreModel.State::new,
                "spectre",
                SpectreModel::extractRenderState
            )
        );
        register(event, "spirit", DedicatedCreatureRenderers.TranslucentSpiritRenderer::new);
        register(
            event,
            "stonebroker",
            context -> standard(
                context,
                ignored -> new StonebrokerModel(StonebrokerModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.StonebrokerModel.State::new,
                "stonebroker",
                StonebrokerModel::extractRenderState
            )
        );
        register(
            event,
            "storm_simian",
            context -> standard(
                context,
                ignored -> new StormSimianModel(StormSimianModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.StormSimianModel.State::new,
                "storm_simian",
                StormSimianModel::extractRenderState
            )
        );
        register(
            event,
            "thorned_pursuer",
            context -> standard(
                context,
                ignored -> new ThornedPursuerModel(ThornedPursuerModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.ThornedPursuerModel.State::new,
                "thorned_pursuer",
                ThornedPursuerModel::extractRenderState
            )
        );
        register(
            event,
            "toad",
            context -> standard(
                context,
                ignored -> new ToadModel(ToadModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.ToadModel.State::new,
                "toad",
                ToadModel::extractRenderState
            )
        );
        register(
            event,
            "umbral_sigil",
            context -> standard(
                context,
                ignored -> new UmbralSigilModel(UmbralSigilModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.UmbralSigilModel.State::new,
                "umbral_sigil",
                UmbralSigilModel::extractRenderState
            )
        );
        register(event, "vampire", context -> vampire(context));
        register(event, "werewolf", DedicatedCreatureRenderers::werewolf);
        register(
            event,
            "werewolf_hunter",
            context -> armed(
                context,
                ignored -> new WerewolfHunterModel(WerewolfHunterModel.createBodyLayer().bakeRoot()),
                com.kadamitas.warlockery.client.model.WerewolfHunterModel.State::new,
                "werewolf_hunter",
                WerewolfHunterModel::extractRenderState
            )
        );
    }

    private static DedicatedCreatureRenderer<EntEntity, com.kadamitas.warlockery.client.model.EntModel.State, EntModel> ent(Context context) {
        EntModel model = new EntModel(EntModel.createBodyLayer().bakeRoot());
        float displayScale = CreatureDisplayScale.factor("ent", model.root());
        return DedicatedCreatureRenderer.create(
            context,
            model,
            com.kadamitas.warlockery.client.model.EntModel.State::new,
            shadowRadius("ent"),
            state -> ENT_TEXTURES[state.variant.ordinal()],
            EntModel::extractRenderState,
            state -> state.tint,
            (state, poseStack) -> scale(poseStack, displayScale),
            (state, baseRadius) -> baseRadius
        );
    }

    private static DedicatedCreatureRenderer<GoblinEntity, com.kadamitas.warlockery.client.model.GoblinModel.State, GoblinModel> goblin(Context context) {
        GoblinModel model = new GoblinModel(GoblinModel.createBodyLayer().bakeRoot());
        float displayScale = CreatureDisplayScale.factor("goblin", model.root());
        return DedicatedCreatureRenderer.createWithItemLayer(
            context,
            model,
            com.kadamitas.warlockery.client.model.GoblinModel.State::new,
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

    private static DedicatedCreatureRenderer<HobgoblinEntity, com.kadamitas.warlockery.client.model.HobgoblinModel.State, HobgoblinModel> hobgoblin(
        Context context
    ) {
        HobgoblinModel model = new HobgoblinModel(HobgoblinModel.createBodyLayer().bakeRoot());
        float displayScale = CreatureDisplayScale.factor("hobgoblin", model.root());
        return DedicatedCreatureRenderer.createWithItemLayer(
            context,
            model,
            com.kadamitas.warlockery.client.model.HobgoblinModel.State::new,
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

    private static DedicatedCreatureRenderer<LycanVillagerEntity, State, LycanVillagerModel> lycanVillager(Context context) {
        DedicatedCreatureRenderer<LycanVillagerEntity, State, LycanVillagerModel> renderer = standard(
            context,
            ignored -> new LycanVillagerModel(LycanVillagerModel.createBodyLayer().bakeRoot()),
            State::new,
            "lycan_villager",
            LycanVillagerModel::extractRenderState,
            state -> LycanTextures.VILLAGER.textureFor(state.wolfVariant)
        );
        renderer.addLayer(new NativeBodyLayer(renderer, context.getResourceManager()));
        return renderer;
    }

    private static DedicatedCreatureRenderer<VampireCourtEntity, com.kadamitas.warlockery.client.model.VampireModel.State, VampireModel> vampire(Context context) {
        VampireModel model = new VampireModel(VampireModel.createBodyLayer().bakeRoot());
        float displayScale = CreatureDisplayScale.factor("vampire", model.root());
        return DedicatedCreatureRenderer.create(
            context,
            model,
            com.kadamitas.warlockery.client.model.VampireModel.State::new,
            shadowRadius("vampire"),
            state -> VampireModel.textureFor(state.variant),
            VampireModel::extractRenderState,
            state -> -1,
            (state, poseStack) -> scale(poseStack, displayScale),
            (state, baseRadius) -> baseRadius
        );
    }

    private static DedicatedCreatureRenderer<WerewolfEntity, com.kadamitas.warlockery.client.model.WerewolfModel.State, WerewolfModel> werewolf(Context context) {
        DedicatedCreatureRenderer<WerewolfEntity, com.kadamitas.warlockery.client.model.WerewolfModel.State, WerewolfModel> renderer = standard(
            context,
            ignored -> new WerewolfModel(WerewolfModel.createBodyLayer().bakeRoot()),
            com.kadamitas.warlockery.client.model.WerewolfModel.State::new,
            "werewolf",
            WerewolfModel::extractRenderState,
            state -> LycanTextures.WEREWOLF.textureFor(state.wolfVariant)
        );
        renderer.addLayer(
            new NativeVillagerClothingLayer<>(
                renderer,
                context.getResourceManager(),
                new WerewolfVillagerClothingModel(WerewolfVillagerClothingModel.createBodyLayer(false).bakeRoot()),
                new WerewolfVillagerClothingModel(WerewolfVillagerClothingModel.createBodyLayer(true).bakeRoot())
            )
        );
        return renderer;
    }

    private static <T extends Mob, S extends LivingEntityRenderState, M extends EntityModel<? super S>> DedicatedCreatureRenderer<T, S, M> standard(
        Context context, Function<Context, M> modelFactory, Supplier<S> stateFactory, String id, StateExtractor<T, S> stateExtractor
    ) {
        return standard(context, modelFactory, stateFactory, id, stateExtractor, fixedTexture(id));
    }

    private static <T extends Mob, S extends LivingEntityRenderState, M extends EntityModel<? super S>> DedicatedCreatureRenderer<T, S, M> standard(
        Context context,
        Function<Context, M> modelFactory,
        Supplier<S> stateFactory,
        String id,
        StateExtractor<T, S> stateExtractor,
        Function<S, Identifier> textureSelector
    ) {
        M model = (M)modelFactory.apply(context);
        float displayScale = CreatureDisplayScale.factor(id, model.root());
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

    private static <T extends Mob, S extends ArmedEntityRenderState, M extends EntityModel<S> & ArmedModel<S>> DedicatedCreatureRenderer<T, S, M> armed(
        Context context, Function<Context, M> modelFactory, Supplier<S> stateFactory, String id, StateExtractor<T, S> stateExtractor
    ) {
        M model = (M)modelFactory.apply(context);
        float displayScale = CreatureDisplayScale.factor(id, model.root());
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

    private static void scaleBaby(LivingEntityRenderState state, PoseStack poseStack) {
        if (state.isBaby) {
            poseStack.scale(0.62F, 0.62F, 0.62F);
        }
    }

    private static void scale(PoseStack poseStack, float factor) {
        poseStack.scale(factor, factor, factor);
    }

    private static float babyShadow(LivingEntityRenderState state, float baseRadius) {
        return state.isBaby ? baseRadius * 0.62F : baseRadius;
    }

    private static float shadowRadius(String id) {
        CreatureVisualProfile visual = CreatureVisualProfile.forKind(ModEntities.kindFor(id));
        return Math.clamp(visual.width() * 0.45F, 0.2F, 0.85F);
    }

    private static <S> Function<S, Identifier> fixedTexture(String id) {
        Identifier location = texture(id);
        return state -> location;
    }

    private static Identifier texture(String id) {
        return Identifier.fromNamespaceAndPath("warlockery", "textures/entity/" + id + ".png");
    }

    private static <T extends Mob> void register(ClientRegistrations event, String id, EntityRendererProvider<T> provider) {
        event.registerEntityRenderer(ModEntities.ALL.get(id).getId(), provider);
    }

    private static final class CircleMageRenderer
        extends MobRenderer<CircleMageEntity, com.kadamitas.warlockery.client.model.CircleMageModel.State, CircleMageModel> {
        private static final String BOOK_ITEM_ID = "ingredient_book_circle_magic";
        private final float displayScale = CreatureDisplayScale.factor("circle_mage", this.model.root());

        private CircleMageRenderer(Context context) {
            super(context, new CircleMageModel(CircleMageModel.createBodyLayer().bakeRoot()), DedicatedCreatureRenderers.shadowRadius("circle_mage"));
            this.addLayer(new ItemInHandLayer<>(this));
        }

        public Identifier getTextureLocation(com.kadamitas.warlockery.client.model.CircleMageModel.State state) {
            return DedicatedCreatureRenderers.CIRCLE_MAGE;
        }

        public com.kadamitas.warlockery.client.model.CircleMageModel.State createRenderState() {
            return new com.kadamitas.warlockery.client.model.CircleMageModel.State();
        }

        public void extractRenderState(CircleMageEntity entity, com.kadamitas.warlockery.client.model.CircleMageModel.State state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            ArmedEntityRenderState.extractArmedEntityRenderState(entity, state, this.itemModelResolver, partialTicks);
            CircleMageModel.extractRenderState(entity, state, partialTicks);
            boolean showsBook = state.focusPrepared || state.activity == Activity.STUDYING || state.activity == Activity.DEFENDING;
            if (showsBook) {
                ItemStack book = new ItemStack((ItemLike)ModItems.ALL.get("ingredient_book_circle_magic").get());
                this.itemModelResolver.updateForLiving(state.leftHandItemState, book, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, entity);
                state.leftHandItemStack = book;
            }
        }

        protected void scale(com.kadamitas.warlockery.client.model.CircleMageModel.State state, PoseStack poseStack) {
            DedicatedCreatureRenderers.scale(poseStack, this.displayScale);
        }
    }

    private static final class TranslucentSpiritRenderer extends MobRenderer<SpiritEntity, com.kadamitas.warlockery.client.model.SpiritModel.State, SpiritModel> {
        private final float displayScale = CreatureDisplayScale.factor("spirit", this.model.root());

        private TranslucentSpiritRenderer(Context context) {
            super(context, new SpiritModel(SpiritModel.createBodyLayer().bakeRoot()), DedicatedCreatureRenderers.shadowRadius("spirit"));
        }

        public Identifier getTextureLocation(com.kadamitas.warlockery.client.model.SpiritModel.State state) {
            return DedicatedCreatureRenderers.SPIRIT;
        }

        public com.kadamitas.warlockery.client.model.SpiritModel.State createRenderState() {
            return new com.kadamitas.warlockery.client.model.SpiritModel.State();
        }

        public void extractRenderState(SpiritEntity entity, com.kadamitas.warlockery.client.model.SpiritModel.State state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            SpiritModel.extractRenderState(entity, state, partialTicks);
        }

        protected RenderType getRenderType(
            com.kadamitas.warlockery.client.model.SpiritModel.State state, boolean isBodyVisible, boolean forceTransparent, boolean appearsGlowing
        ) {
            return isBodyVisible
                ? RenderTypes.entityTranslucent(this.getTextureLocation(state))
                : super.getRenderType(state, false, forceTransparent, appearsGlowing);
        }

        protected void scale(com.kadamitas.warlockery.client.model.SpiritModel.State state, PoseStack poseStack) {
            DedicatedCreatureRenderers.scale(poseStack, this.displayScale);
        }
    }
}
