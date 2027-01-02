package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.item.CaneSwordItem;
import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.world.WerewolfVillagerInfectionRuntime;
import java.lang.reflect.Field;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class SupernaturalProgressionRuntime {
    public static final String NAAMAH_TRIAL_OWNER = "WarlockeryNaamahTrialOwner";
    private static final SupernaturalProgression.Path VAMPIRE = SupernaturalProgression.Path.VAMPIRE;
    private static final SupernaturalProgression.Path WEREWOLF = SupernaturalProgression.Path.WEREWOLF;
    private static boolean registered;
    private static final Field FOOD_EXHAUSTION = foodExhaustionField();

    private SupernaturalProgressionRuntime() {
    }

    public static void registerEvents() {
        if (registered) {
            return;
        }
        registered = true;
        PlayerWolfVisualSync.registerEvents();
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Pre event) -> prepareVampireFood(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> tick(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event) -> SupernaturalState.handleDamage(event));
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Pre event) -> handleDamage(event));
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent event) -> handleHurt(event));
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> handleDeath(event));
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> handleInteract(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.BreakSpeed event) -> handleBreakSpeed(event));
        NeoForge.EVENT_BUS.addListener((BreakBlockEvent event) -> handleBlockBreak(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> copyAfterClone(event));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone event) -> {
            WerewolfPreyDriveRuntime.release(event.getOriginal());
            WerewolfPreyDriveRuntime.release(event.getEntity());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
            WerewolfPreyDriveRuntime.release(event.getEntity()));
    }

    public static void cyclePower(final ServerPlayer player) {
        SupernaturalPowerRuntime.cyclePower(player);
    }

    public static void activateSelectedPower(final ServerPlayer player) {
        SupernaturalPowerRuntime.activateSelectedPower(player);
    }

    public static void recordSunGrenadeBurn(final ServerPlayer player) {
        recordSunGrenadeBurn(player, false);
    }

    /** The final flash counts for any nearby level-four vampire. Keep the original saved metric. */
    public static boolean recordSunGrenadeBurn(final ServerPlayer player, final boolean finalFlash) {
        if (player.isSpectator() || SupernaturalState.getForm(player) != SupernaturalForm.VAMPIRE
            || SupernaturalProgression.level(player, VAMPIRE) != 4
            || (!finalFlash && !player.level().isDarkOutside())) {
            return false;
        }
        SupernaturalAdvancement.recordVampire(
            player,
            VampireProgressionRules.Metric.NIGHTTIME_SUN_GRENADE_BURNS,
            1
        );
        SupernaturalProgressionDisplay.sync(player);
        return true;
    }

    public static void recordNaamahAudience(final ServerPlayer player) {
        if (SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE
            && SupernaturalProgression.level(player, VAMPIRE) == 6) {
            SupernaturalAdvancement.recordVampire(
                player,
                VampireProgressionRules.Metric.NAAMAH_AUDIENCE_COMPLETED,
                1
            );
        }
    }

    public static void recordNaamahDefeat(final ServerPlayer player) {
        if (SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE
            && SupernaturalProgression.level(player, VAMPIRE) == 6) {
            SupernaturalAdvancement.recordVampire(
                player,
                VampireProgressionRules.Metric.NAAMAH_DEFEATED,
                1
            );
            SupernaturalProgressionDisplay.sync(player);
        }
    }

    public static void recordPoppyOffering(final ServerPlayer player) {
        if (SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE
            && SupernaturalProgression.level(player, VAMPIRE) == 6
            && SupernaturalProgression.counter(
                player,
                VAMPIRE,
                VampireProgressionRules.Metric.NAAMAH_DEFEATED
            ) > 0) {
            SupernaturalAdvancement.recordVampire(
                player,
                VampireProgressionRules.Metric.POPPY_OFFERED_TO_NAAMAH,
                1
            );
            SupernaturalProgressionDisplay.sync(player);
        }
    }

    public static boolean tryCreateVampire(
        final ServerPlayer creator,
        final LivingEntity target,
        final ItemStack goblet
    ) {
        return VampireProgressionRuntime.tryCreateVampire(creator, target, goblet);
    }

    public static boolean chargeBloodPower(final ServerPlayer player, final ItemStack ingredient) {
        return SupernaturalPowerRuntime.chargeBloodPower(player, ingredient);
    }

    public static ModNetwork.SupernaturalSnapshot snapshot(final ServerPlayer player) {
        return SupernaturalProgressionDisplay.snapshot(player);
    }

    private static void tick(final Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        SupernaturalState.tick(serverPlayer);
        tickVampireSustenance(serverPlayer);
        WerewolfPreyDriveRuntime.tick(serverPlayer);
        SupernaturalSummons.tick(serverPlayer);
        if (serverPlayer.tickCount % 20 == 0) {
            VampireProgressionRuntime.tick(serverPlayer);
        }
        if (serverPlayer.tickCount % 5 == 0) {
            SupernaturalProgressionDisplay.sync(serverPlayer);
        }
    }

    private static void handleInteract(final PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
            || !(event.getTarget() instanceof LivingEntity target)
            || !event.getItemStack().isEmpty()) {
            return;
        }
        if (SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE && player.isShiftKeyDown()) {
            final boolean feeding = target instanceof VillageGuardEntity || target instanceof Villager;
            if (feeding && event.getHand() != InteractionHand.MAIN_HAND) return;
            VampireProgressionRuntime.drinkBlood(player, target);
            if (feeding) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
            return;
        }
        final int level = SupernaturalProgression.level(player, WEREWOLF);
        if (SupernaturalState.getForm(player) == SupernaturalForm.WEREWOLF
            && level == 7
            && SupernaturalProgression.werewolfShape(player) == WerewolfShape.WOLF
            && target instanceof Wolf wolf
            && !wolf.isTame()) {
            if (player.getRandom().nextInt(3) == 0) {
                wolf.tame(player);
                SupernaturalAdvancement.recordUniqueWerewolf(
                    player,
                    WerewolfProgressionRules.Metric.WOLVES_BEFRIENDED_IN_WOLF_FORM,
                    wolf.getUUID().hashCode()
                );
            } else if (player.getRandom().nextInt(10) == 0) {
                wolf.setPersistentAngerTarget(EntityReference.of(player.getUUID()));
            }
            SupernaturalProgressionDisplay.sync(player);
        }
    }

    static void prepareVampireFood(final Player player) {
        if (player.level().isClientSide() || SupernaturalState.getForm(player) != SupernaturalForm.VAMPIRE) {
            return;
        }
        player.getFoodData().setFoodLevel(VampireSustenanceRules.NEUTRAL_FOOD_LEVEL);
        player.getFoodData().setSaturation(0.0F);
        try {
            FOOD_EXHAUSTION.setFloat(player.getFoodData(), 0.0F);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("Unable to neutralize vampire hunger exhaustion", exception);
        }
    }

    static void tickVampireSustenance(final ServerPlayer player) {
        final boolean vampire = SupernaturalState.getForm(player) == SupernaturalForm.VAMPIRE;
        if (!vampire) {
            if (SupernaturalProgression.sanguine(player)) {
                SupernaturalProgression.setSanguine(player, false);
            }
            return;
        }
        final boolean sanguine = SupernaturalProgression.reconcileSanguine(player);
        prepareVampireFood(player);
        if (!VampireSustenanceRules.shouldRegenerate(
            player.level().getGameRules().get(GameRules.NATURAL_HEALTH_REGENERATION),
            sanguine,
            player.canHealNaturally(),
            player.tickCount
        )) {
            return;
        }
        final int level = SupernaturalProgression.level(player, VAMPIRE);
        final int maximum = SupernaturalProgression.maximumResource(VAMPIRE, level);
        final int cost = VampireSustenanceRules.regenerationBloodCost(maximum);
        if (SupernaturalProgression.resource(player, VAMPIRE) >= cost) {
            final float health = player.getHealth();
            player.heal(1.0F);
            if (player.getHealth() > health) {
                SupernaturalProgression.spend(player, VAMPIRE, cost);
            }
        }
    }

    private static Field foodExhaustionField() {
        try {
            final Field field = FoodData.class.getDeclaredField("exhaustionLevel");
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException | RuntimeException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static void handleDamage(final LivingDamageEvent.Pre event) {
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            final SupernaturalForm form = SupernaturalState.getForm(attacker);
            final int level = SupernaturalProgression.Path.forForm(form)
                .map(path -> SupernaturalProgression.level(attacker, path))
                .orElse(0);
            final boolean directMeleeAttack = event.getSource().getDirectEntity() == attacker;
            if (form == SupernaturalForm.VAMPIRE && directMeleeAttack) {
                event.setNewDamage(event.getNewDamage() + (level >= 7 ? 3.0F : level >= 4 ? 2.0F : 1.0F));
                if (SupernaturalAbilityRules.vampireKnockbackActive(
                    level,
                    attacker.isShiftKeyDown(),
                    directMeleeAttack
                )) {
                    event.getEntity().push(attacker.getLookAngle().x * 1.2, 0.3, attacker.getLookAngle().z * 1.2);
                }
            }
            if (form == SupernaturalForm.WEREWOLF
                && SupernaturalProgression.werewolfShape(attacker) != WerewolfShape.HUMAN) {
                final WerewolfShape shape = SupernaturalProgression.werewolfShape(attacker);
                event.setNewDamage(event.getNewDamage() + SupernaturalAbilityRules.sprintingDamageBonus(
                    level,
                    shape,
                    attacker.isSprinting(),
                    directMeleeAttack
                ));
                if (event.getNewDamage() > 0) {
                    final LivingEntity victim = event.getEntity();
                    WerewolfCombat.onHit(victim, event.getSource(), victim.getHealth() - event.getNewDamage());
                }
            }
        }
    }

    private static void handleHurt(final LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)
            || event.getSource().getDirectEntity() != attacker
            || SupernaturalState.getForm(attacker) != SupernaturalForm.WEREWOLF) {
            return;
        }
        final int level = SupernaturalProgression.level(attacker, WEREWOLF);
        final WerewolfShape shape = SupernaturalProgression.werewolfShape(attacker);
        if (!SupernaturalAbilityRules.armorRendingActive(level, shape)) {
            return;
        }
        final LivingEntity target = event.getEntity();
        final float intendedDamage = event.getAmount();
        final double piercingDamage = SupernaturalAbilityRules.armorPiercingInputDamage(
            intendedDamage,
            input -> CombatRules.getDamageAfterAbsorb(
                target,
                (float) input,
                event.getSource(),
                target.getArmorValue(),
                (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS)
            )
        );
        event.setAmount((float) piercingDamage);
    }

    private static void handleDeath(final LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer dyingPlayer) {
            WerewolfPreyDriveRuntime.release(dyingPlayer);
        }
        if (!(event.getSource().getEntity() instanceof ServerPlayer killer)) {
            return;
        }
        final LivingEntity victim = event.getEntity();
        if (SupernaturalState.getForm(killer) == SupernaturalForm.VAMPIRE) {
            if (victim != killer && !victim.entityTags().contains(CreatureBehaviorState.NO_DROPS)) {
                final int remaining = switch (victim) {
                    case VillageGuardEntity guard -> guard.getBlood();
                    case net.minecraft.world.entity.npc.villager.Villager villager -> VampireVillagerBlood.remaining(villager);
                    case ServerPlayer other -> VampireProgressionRuntime.remainingHumanBlood(other);
                    default -> 0;
                };
                if (remaining > 0) CaneSwordItem.storeBlood(killer, remaining);
            }
            final int level = SupernaturalProgression.level(killer, VAMPIRE);
            if (level == 5 && victim instanceof Blaze) {
                SupernaturalAdvancement.recordVampire(killer, VampireProgressionRules.Metric.BLAZES_DEFEATED, 1);
            }
            if (level == 6 && victim instanceof ArcaneCreature arcane
                && arcane.creatureKind() == ArcaneCreature.CreatureKind.NAAMAH) {
                recordNaamahDefeat(killer);
            }
        }
        if (SupernaturalState.getForm(killer) != SupernaturalForm.WEREWOLF
            || SupernaturalProgression.werewolfShape(killer) == WerewolfShape.HUMAN) {
            return;
        }
        final int level = SupernaturalProgression.level(killer, WEREWOLF);
        if (level >= 4 && !victim.typeHolder().is(EntityTypeTags.UNDEAD)) {
            killer.getFoodData().eat(8, 0.8F);
        }
        if (level == 4 && victim instanceof ArcaneCreature arcane
            && arcane.creatureKind() == ArcaneCreature.CreatureKind.THORNED_PURSUER) {
            SupernaturalAdvancement.recordWerewolf(
                killer,
                WerewolfProgressionRules.Metric.HORNED_HUNTSMEN_DEFEATED,
                1
            );
        } else if (level == 5 && victim instanceof Enemy && !killer.onGround()) {
            SupernaturalAdvancement.recordWerewolf(
                killer,
                WerewolfProgressionRules.Metric.HOSTILES_DEFEATED_WHILE_AIRBORNE,
                1
            );
        } else if (level == 8
            && victim instanceof ZombifiedPiglin
            && killer.level().dimension() == Level.NETHER
            && SupernaturalProgression.werewolfShape(killer) == WerewolfShape.WOLFMAN) {
            SupernaturalAdvancement.recordWerewolf(
                killer,
                WerewolfProgressionRules.Metric.ZOMBIFIED_PIGLINS_DEFEATED_IN_NETHER,
                1
            );
        } else if (level == 9 && (victim instanceof Villager || victim instanceof Player)) {
            SupernaturalAdvancement.recordWerewolf(
                killer,
                WerewolfProgressionRules.Metric.TRUSTED_PREY_DEFEATED_WHILE_TRANSFORMED,
                1
            );
        }
        SupernaturalProgressionDisplay.sync(killer);
    }

    static void handleBreakSpeed(final PlayerEvent.BreakSpeed event) {
        final Player player = event.getEntity();
        if (player.level().isClientSide()
            || SupernaturalState.getForm(player) != SupernaturalForm.WEREWOLF) {
            return;
        }
        final int werewolfLevel = SupernaturalProgression.level(player, WEREWOLF);
        final WerewolfShape shape = SupernaturalProgression.werewolfShape(player);
        final boolean emptyHand = player.getMainHandItem().isEmpty();
        event.setNewSpeed(SupernaturalAbilityRules.wolfDiggingSpeed(
            event.getNewSpeed(),
            werewolfLevel,
            shape,
            emptyHand,
            isLooseEarth(event.getState()),
            player.isShiftKeyDown(),
            isEarth(event.getState())
        ));
    }

    private static void handleBlockBreak(final BreakBlockEvent event) {
        if (MagicBlockProtection.checking(event.getPlayer(), event.getPos())) return;
        final Player player = event.getPlayer();
        if (!(player instanceof ServerPlayer serverPlayer)
            || SupernaturalState.getForm(player) != SupernaturalForm.WEREWOLF
            || SupernaturalProgression.level(player, WEREWOLF) < 3
            || SupernaturalProgression.werewolfShape(player) == WerewolfShape.HUMAN
            || !isEarth(event.getState())) {
            return;
        }
        final long ready = SupernaturalProgression.value(player, WEREWOLF, "bone_finding_ready");
        if (player.level().getGameTime() >= ready && player.getRandom().nextInt(20) == 0) {
            final ItemStack bones = new ItemStack(Items.BONE, player.getRandom().nextIntBetweenInclusive(1, 2));
            if (!player.getInventory().add(bones)) {
                player.drop(bones, false, Prediction.SERVER_ONLY);
            }
            SupernaturalProgression.setValue(player, WEREWOLF, "bone_finding_ready",
                player.level().getGameTime() + 1_200L);
        }
    }

    private static boolean isEarth(final BlockState state) {
        return state.is(BlockTags.DIRT)
            || state.is(BlockTags.SAND)
            || state.is(Blocks.GRAVEL)
            || state.is(Blocks.CLAY);
    }

    private static boolean isLooseEarth(final BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND);
    }

    static void spreadWerewolfCurse(final ServerPlayer attacker, final LivingEntity target) {
        if (WerewolfCombat.silveredSuit(target)) {
            return;
        }
        if (target instanceof Player player) {
            SupernaturalAdvancement.beginWerewolf(player, SupernaturalProgression.wolfVariant(attacker));
        } else if (target instanceof Villager villager
            && WerewolfVillagerInfectionRuntime.markInfected(villager, SupernaturalProgression.wolfVariant(attacker))) {
            target.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 12_000, 1));
            target.addEffect(new MobEffectInstance(MobEffects.SPEED, 12_000, 1));
        }
    }

    public static boolean protectedByHunterArmor(final LivingEntity target) {
        return List.of(
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
        ).stream().map(target::getItemBySlot).anyMatch(stack ->
            stack.is(WarlockeryTags.Items.WARLOCK_HUNTER_ARMOR)
                || stack.is(WarlockeryTags.Items.SILVERED_HUNTER_ARMOR)
                || stack.is(WarlockeryTags.Items.DAWN_HUNTER_ARMOR)
        );
    }

    private static void copyAfterClone(final PlayerEvent.Clone event) {
        SupernaturalState.copyAfterClone(event);
        if (event.isWasDeath()
            && SupernaturalState.getForm(event.getEntity()) == SupernaturalForm.VAMPIRE
            && SupernaturalProgression.level(event.getEntity(), VAMPIRE) == 3) {
            SupernaturalProgression.setCounter(
                event.getEntity(),
                VAMPIRE,
                VampireProgressionRules.Metric.CONSECUTIVE_FULL_NIGHTS_SURVIVED,
                0
            );
            SupernaturalProgression.setValue(event.getEntity(), VAMPIRE, "night_in_progress", -1L);
        }
    }
}
