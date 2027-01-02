package com.kadamitas.warlockery.fabric;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.block.StatueWardData;
import com.kadamitas.warlockery.block.VoidBrambleOwnershipData;
import com.kadamitas.warlockery.block.dreamweaver.DreamWeaverRuntime;
import com.kadamitas.warlockery.brew.BrewPersistentRuntime;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.brew.custom.CustomBrewDefinitionManager;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewTriggerData;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.dream.SpiritManifestationState;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.dream.SpiritWorldState;
import com.kadamitas.warlockery.entity.CreatureCombat;
import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.entity.plant.EntRuntime;
import com.kadamitas.warlockery.fabric.event.BlockBreakContext;
import com.kadamitas.warlockery.fabric.event.BreakSpeedContext;
import com.kadamitas.warlockery.fabric.event.LivingDamageContext;
import com.kadamitas.warlockery.fabric.event.LivingDropsContext;
import com.kadamitas.warlockery.fabric.event.PlayerCloneContext;
import com.kadamitas.warlockery.fabric.event.ProjectileImpactContext;
import com.kadamitas.warlockery.fabric.event.ProjectileSelectionContext;
import com.kadamitas.warlockery.item.divination.FortuneEncounters;
import com.kadamitas.warlockery.item.divination.Fortunes;
import com.kadamitas.warlockery.item.DollItem;
import com.kadamitas.warlockery.item.EquipmentSetEffects;
import com.kadamitas.warlockery.item.FancifulCharmRuntime;
import com.kadamitas.warlockery.item.FlyingBroomItem;
import com.kadamitas.warlockery.item.InfernalPactEffects;
import com.kadamitas.warlockery.item.HandOfDeathItem;
import com.kadamitas.warlockery.item.HomewardSlippersItem;
import com.kadamitas.warlockery.item.ResourceInteractionEvents;
import com.kadamitas.warlockery.item.divination.SeerCovenRuntime;
import com.kadamitas.warlockery.magic.ImpContractRuntime;
import com.kadamitas.warlockery.magic.BranchDrawing;
import com.kadamitas.warlockery.magic.MagicPathRuntime;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.magic.BranchDomination;
import com.kadamitas.warlockery.magic.BranchSouls;
import com.kadamitas.warlockery.ritual.HellRiftData;
import com.kadamitas.warlockery.ritual.PriorIncarnationRuntime;
import com.kadamitas.warlockery.ritual.RitualEclipseData;
import com.kadamitas.warlockery.ritual.RitualManager;
import com.kadamitas.warlockery.ritual.RitualSessionData;
import com.kadamitas.warlockery.ritual.RitualWardData;
import com.kadamitas.warlockery.ritual.hex.HexRuntime;
import com.kadamitas.warlockery.ritual.hex.HexState;
import com.kadamitas.warlockery.ritual.marriage.MarriageRuntime;
import com.kadamitas.warlockery.transformation.PlayerWolfVisualSync;
import com.kadamitas.warlockery.transformation.SupernaturalProgressionRuntime;
import com.kadamitas.warlockery.transformation.SupernaturalState;
import com.kadamitas.warlockery.transformation.WerewolfPreyDriveRuntime;
import com.kadamitas.warlockery.world.CreatureWorldIntegration;
import com.kadamitas.warlockery.world.VillageAssaultRuntime;
import com.kadamitas.warlockery.world.VillageGuardRuntime;
import com.kadamitas.warlockery.world.WarlockVillagerFarming;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

public final class WarlockeryFabricEvents {
    private static boolean initialized;

    private WarlockeryFabricEvents() {
    }

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        PlayerWolfVisualSync.registerEvents();
        EntityPresence.registerEvents();
        WarlockeryFabricItemEvents.initialize();
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, world, hand, target, hit) ->
            hand == net.minecraft.world.InteractionHand.MAIN_HAND && HandOfDeathItem.attack(player, target)
                ? net.minecraft.world.InteractionResult.SUCCESS : net.minecraft.world.InteractionResult.PASS);
        net.fabricmc.fabric.api.message.v1.ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) ->
            HomewardSlippersItem.chant(sender, message.signedContent()));
        WarlockeryFabricLoot.initialize();
        registerReloadListeners();
        ServerTickEvents.END_LEVEL_TICK.register(WarlockeryFabricEvents::tickLevel);
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            BrewPersistentRuntime.snapshotBeforeDeath(entity);
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(WarlockeryFabricEvents::afterDeath);
        ServerPlayerEvents.COPY_FROM.register(WarlockeryFabricEvents::copyPlayerData);
        ServerPlayerEvents.JOIN.register(FlyingBroomItem::handleLogin);
        ServerPlayerEvents.LEAVE.register(player -> {
            FlyingBroomItem.handleLogout(player);
            WerewolfPreyDriveRuntime.release(player);
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            EquipmentSetEffects.handleEntityJoinLevel(entity, level, entity.tickCount > 0);
            if (VillageAssaultRuntime.handleEntityJoin(entity, level)) {
                entity.discard();
            }
        });
        EntitySleepEvents.STOP_SLEEPING.register((entity, position) -> {
            if (entity instanceof ServerPlayer player) {
                DreamWeaverRuntime.handleWake(player, position, player.getSleepTimer() < 100);
            }
        });
        PlayerBlockBreakEvents.BEFORE.register(WarlockeryFabricEvents::beforeBlockBreak);
        UseEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            final var focusResult = com.kadamitas.warlockery.item.ArcaneFocusEntityInteraction.dispatch(player, target, hand);
            if (focusResult != InteractionResult.PASS) return focusResult;
            final var charmResult = com.kadamitas.warlockery.item.divination.BeastSpeechCharmItem.dispatch(player, target, hand);
            if (charmResult != InteractionResult.PASS) return charmResult;
            if (!(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            final ItemStack heldItem = player.getItemInHand(hand);
            if (VillageAssaultRuntime.handleVillagerInteraction(serverPlayer, target)) {
                return InteractionResult.FAIL;
            }
            if ((target instanceof VillageGuardEntity || target instanceof Villager)
                && hand == InteractionHand.OFF_HAND && heldItem.isEmpty()) {
                return InteractionResult.PASS;
            }
            if (SupernaturalProgressionRuntime.handleInteract(serverPlayer, target, heldItem)
                || VillageGuardRuntime.handleInteract(serverPlayer, target, heldItem)) {
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, face) -> {
            DollItem.protectHeldTool(player);
            return InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register((player, level, hand) -> {
            DollItem.protectHeldTool(player);
            com.kadamitas.warlockery.brew.BrewRitualDelivery.onItemUse(player, player.getItemInHand(hand));
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!player.isSpectator() && player.getItemInHand(hand).getItem() instanceof
                com.kadamitas.warlockery.item.MutatingSprigItem sprig) {
                final var result = sprig.useBeforeBlock(new net.minecraft.world.item.context.UseOnContext(player, hand, hit));
                if (result != InteractionResult.PASS) return result;
            }
            if (!player.isSpectator() && com.kadamitas.warlockery.item.SympatheticVialItem.sampleBed(
                    player, player.getItemInHand(hand), hit.getBlockPos())) return InteractionResult.SUCCESS;
            DollItem.protectHeldTool(player);
            com.kadamitas.warlockery.brew.BrewRitualDelivery.onItemUse(player, player.getItemInHand(hand));
            if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
                CustomBrewTriggerData.handleBlockUse(serverLevel, hit.getBlockPos(), serverPlayer);
            }
            return InteractionResult.PASS;
        });
    }

    private static void registerReloadListeners() {
        final ResourceLoader loader = ResourceLoader.get(PackType.SERVER_DATA);
        loader.registerReloadListener(id("rituals"), RitualManager.INSTANCE);
        loader.registerReloadListener(id("machine_recipes"), MachineRecipeManager.INSTANCE);
        loader.registerReloadListener(id("custom_brews"), CustomBrewDefinitionManager.INSTANCE);
    }

    private static Identifier id(final String path) {
        return Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, path);
    }

    private static void tickLevel(final ServerLevel level) {
        SpiritWorldRuntime.tickLevel(level);
        MagicPathRuntime.tickLevel(level);
        BranchSouls.tick(level);
        BrewPersistentRuntime.tickLevel(level);
        RitualSessionData.get(level).tick(level);
        RitualWardData.get(level).tick(level);
        RitualEclipseData.get(level).tick(level);
        HellRiftData.get(level).tick(level);
        BoundStatueData.get(level).tick(level);
        StatueWardData.get(level).tick(level);
        CreatureWorldIntegration.tick(level);
    }

    public static void dispatchLivingTick(final LivingEntity living) {
        if (!(living.level() instanceof ServerLevel)) {
            return;
        }
        BranchDomination.tick((ServerLevel) living.level(), living);
        FortuneEncounters.tick((ServerLevel) living.level(), living);
        BrewPersistentRuntime.tick(living);
        HexRuntime.tick(living);
        if (living instanceof net.minecraft.world.entity.npc.villager.Villager villager) {
            WarlockVillagerFarming.handleTick(villager);
        }
        if (living instanceof ServerPlayer player) {
            SpiritWorldRuntime.tickPlayer(player);
            MagicPathRuntime.tick(player);
            SupernaturalProgressionRuntime.tick(player);
            EquipmentSetEffects.tick(player);
            InfernalPactEffects.tick(player);
            MarriageRuntime.tick(player);
            ImpContractRuntime.tick(player);
            Fortunes.tick(player);
        }
    }

    private static void afterDeath(final LivingEntity entity, final DamageSource source) {
        SpiritWorldRuntime.releaseBodyEquipment(entity);
        SpiritWorldRuntime.nightmareKilled(entity, source);
        if (entity instanceof ServerPlayer player) {
            WerewolfPreyDriveRuntime.release(player);
        }
        FlyingBroomItem.handleDeath(entity);
        BrewPersistentRuntime.handleDeath(entity, source);
        MagicPathRuntime.handleDeath(entity, source);
        SupernaturalProgressionRuntime.handleDeath(entity, source);
        VillageAssaultRuntime.handleDeath(entity, source);
        SeerCovenRuntime.handleDeath(entity);
    }

    private static void copyPlayerData(
        final ServerPlayer original,
        final ServerPlayer player,
        final boolean alive
    ) {
        WerewolfPreyDriveRuntime.release(original);
        WerewolfPreyDriveRuntime.release(player);
        final PlayerCloneContext context = new PlayerCloneContext(original, player, !alive);
        SpiritWorldState.copyAfterClone(context);
        SpiritManifestationState.copyAfterClone(context);
        MagicPathState.copyAfterClone(context);
        SupernaturalProgressionRuntime.copyAfterClone(context);
        HexState.copyAfterClone(context);
        Fortunes.copyAfterClone(original, player);
        BrewPersistentRuntime.handleClone(context);
    }

    private static boolean beforeBlockBreak(
        final net.minecraft.world.level.Level level,
        final Player player,
        final net.minecraft.core.BlockPos position,
        final BlockState state,
        final net.minecraft.world.level.block.entity.BlockEntity blockEntity
    ) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return true;
        }
        final BlockBreakContext context = new BlockBreakContext(serverLevel, serverPlayer, position, state);
        if (!context.isCanceled()) {
            SupernaturalProgressionRuntime.handleBlockBreak(context);
            EntRuntime.handleLogBreak(context);
            VoidBrambleOwnershipData.handleBreak(context);
        }
        return !context.isCanceled();
    }

    public static LivingDamageContext dispatchDamage(
        final LivingEntity entity,
        final DamageSource source,
        final float amount
    ) {
        final LivingDamageContext context = new LivingDamageContext(entity, source,
            BranchDrawing.guardedDamage(entity, source, amount));
        SupernaturalProgressionRuntime.handleHurt(context);
        BrewPersistentRuntime.handleDamage(context);
        if (context.isCanceled()) {
            return context;
        }
        SpiritWorldRuntime.handleDamage(context);
        EquipmentSetEffects.applyOffensiveEquipment(context);
        if (context.isCanceled()) return context;
        if (!context.isCanceled() && context.getAmount() > 0 && entity instanceof ServerPlayer player) {
            com.kadamitas.warlockery.item.BatBallItem.dropOnHit(player);
        }
        MagicPathRuntime.handleDamage(context);
        SupernaturalState.handleDamage(context);
        SupernaturalProgressionRuntime.handleDamage(context);
        VillageAssaultRuntime.handleDamage(context);
        VillageGuardRuntime.handleSettlementAttack(context);
        CreatureCombat.handleDamage(context);
        EquipmentSetEffects.handleDamage(context);
        FancifulCharmRuntime.handleDamage(context);
        RitualWardData.handleDamage(context);
        if (!context.isCanceled()) DollItem.protectWornArmor(entity, source, context.getAmount());
        DollItem.handleDamage(context);
        return context;
    }

    public static void dispatchDrops(
        final LivingEntity entity,
        final DamageSource source,
        final List<ItemEntity> drops
    ) {
        final LivingDropsContext context = new LivingDropsContext(entity, source, drops);
        ResourceInteractionEvents.handleDrops(context);
        HexRuntime.handleDrops(context);
        PriorIncarnationRuntime.handleDrops(context);
        BrewPersistentRuntime.handleDrops(context);
    }

    public static boolean dispatchProjectileImpact(final Projectile projectile, final HitResult hitResult) {
        final ProjectileImpactContext context = new ProjectileImpactContext(projectile, hitResult);
        ResourceInteractionEvents.handleProjectileImpact(context);
        return context.shouldSkipEntity();
    }

    public static float dispatchBreakSpeed(final Player player, final BlockState state, final float speed) {
        final BreakSpeedContext context = new BreakSpeedContext(player, state, speed);
        SupernaturalProgressionRuntime.handleBreakSpeed(context);
        return context.getNewSpeed();
    }

    public static ItemStack dispatchProjectileSelection(final LivingEntity entity, final ItemStack weapon, final ItemStack projectile) {
        final ProjectileSelectionContext context = new ProjectileSelectionContext(entity, weapon, projectile);
        EquipmentSetEffects.handleGetProjectile(context);
        return context.getProjectileItemStack();
    }

    public static void dispatchFinishedItemUse(final LivingEntity entity, final ItemStack consumedItem) {
        CustomBrewRuntime.handleFinishUse(entity, consumedItem);
    }

    public static boolean blocksTeleport(final LivingEntity entity) {
        return BrewPersistentRuntime.cancelTeleport(entity);
    }
}
