package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.BlockSupport;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class SupernaturalPowerRuntime {
    private static final SupernaturalProgression.Path VAMPIRE = SupernaturalProgression.Path.VAMPIRE;
    private static final SupernaturalProgression.Path WEREWOLF = SupernaturalProgression.Path.WEREWOLF;

    private SupernaturalPowerRuntime() {
    }

    static void cyclePower(final ServerPlayer player) {
        final SupernaturalPower next = SupernaturalProgression.cyclePower(player);
        if (next == null) {
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.progression.no_active_power");
            SupernaturalProgressionDisplay.sync(player);
            return;
        }
        player.sendOverlayMessage(Component.translatable(
            "message.warlockery.progression.power_selected",
            Component.translatable(next.translationKey())
        ).withStyle(ChatFormatting.AQUA));
        SupernaturalProgressionDisplay.sync(player);
    }

    static void activateSelectedPower(final ServerPlayer player) {
        if (tryTrainingHowl(player)) {
            SupernaturalProgressionDisplay.sync(player);
            return;
        }
        final SupernaturalPower power = SupernaturalProgression.selectedPower(player);
        if (power == null) {
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.progression.no_active_power");
            SupernaturalProgressionDisplay.sync(player);
            return;
        }
        if (power == SupernaturalPower.BAT_SWARM && SupernaturalSummons.tryEndBatSwarm(player)) {
            SupernaturalProgressionDisplay.sync(player);
            return;
        }
        final int level = SupernaturalProgression.level(player, power.path());
        if (level < power.level()) {
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.progression.power_locked");
            return;
        }
        if (power == SupernaturalPower.SUMMON_BATS && SupernaturalSummons.batSwarmActive(player)) {
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.progression.invalid_target");
            return;
        }
        if (SupernaturalProgression.onCooldown(player, power)) {
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.progression.power_cooling_down");
            return;
        }
        if (SupernaturalProgression.resource(player, power.path()) < power.cost()) {
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.progression.not_enough_power");
            return;
        }
        final boolean chargedBloodPower = SupernaturalAbilityRules.bloodPowers().contains(power);
        if (chargedBloodPower && SupernaturalProgression.value(player, VAMPIRE, "charges_" + power.id()) <= 0L) {
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.vampire_progression.blood_power_empty");
            return;
        }
        if (!activate(player, power)) {
            SupernaturalProgressionDisplay.showError(player, "message.warlockery.progression.invalid_target");
            return;
        }
        if (power.cost() > 0) SupernaturalProgression.spend(player, power.path(), power.cost());
        if (chargedBloodPower && !(power == SupernaturalPower.SUMMON_BATS && player.hasInfiniteMaterials())) {
            final String key = "charges_" + power.id();
            SupernaturalProgression.setValue(
                player,
                VAMPIRE,
                key,
                Math.max(0L, SupernaturalProgression.value(player, VAMPIRE, key) - 1L)
            );
        }
        SupernaturalProgression.startCooldown(player, power);
        player.sendOverlayMessage(Component.translatable(
            "message.warlockery.progression.power_used",
            Component.translatable(power.translationKey())
        ).withStyle(ChatFormatting.GREEN));
        SupernaturalProgressionDisplay.sync(player);
    }

    static boolean chargeBloodPower(final ServerPlayer player, final ItemStack ingredient) {
        if (SupernaturalState.getForm(player) != SupernaturalForm.VAMPIRE
            || SupernaturalProgression.level(player, VAMPIRE) < 10
            || SupernaturalProgression.resource(player, VAMPIRE)
                < SupernaturalProgression.maximumResource(VAMPIRE, 10)) {
            return false;
        }
        final SupernaturalPower power;
        if (ingredient.is(Items.BONE)) {
            power = SupernaturalPower.TELEPORT;
        } else if (ingredient.is(ModItems.ALL.get("ingredient_artichoke").get())) {
            power = SupernaturalPower.CALL_STORM;
        } else if (ingredient.is(ModItems.ALL.get("ingredient_bat_wool").get())) {
            power = SupernaturalPower.SUMMON_BATS;
        } else {
            return false;
        }
        final Map<SupernaturalPower, Integer> currentCharges = SupernaturalAbilityRules.bloodPowers()
            .stream()
            .collect(Collectors.toMap(
                charged -> charged,
                charged -> (int) Math.clamp(
                    SupernaturalProgression.value(player, VAMPIRE, "charges_" + charged.id()),
                    0L,
                    Integer.MAX_VALUE
                )
            ));
        final SupernaturalAbilityRules.BloodPowerCharge charge = SupernaturalAbilityRules.replaceBloodPower(
            currentCharges,
            power
        );
        charge.charges().forEach((charged, charges) -> SupernaturalProgression.setValue(
            player,
            VAMPIRE,
            "charges_" + charged.id(),
            charges
        ));
        SupernaturalProgression.selectPower(player, power);
        SupernaturalProgression.setResource(player, VAMPIRE, 0);
        if (!player.hasInfiniteMaterials()) {
            ingredient.shrink(1);
        }
        player.sendOverlayMessage(Component.translatable(
            charge.replaced()
                ? "message.warlockery.vampire_progression.blood_power_replaced"
                : "message.warlockery.vampire_progression.blood_power_charged",
            Component.translatable(power.translationKey()),
            SupernaturalAbilityRules.BLOOD_POWER_CHARGES
        ).withStyle(ChatFormatting.DARK_RED));
        SupernaturalProgressionDisplay.sync(player);
        return true;
    }

    private static boolean activate(final ServerPlayer player, final SupernaturalPower power) {
        return switch (power) {
            case TRANSFIX -> SupernaturalTargeting.transfix(player, false);
            case BLOOD_RUSH -> bloodRush(player);
            case SMASH_STONE -> smashStone(player);
            case BAT_SWARM -> SupernaturalSummons.batSwarmForm(player);
            case MESMERIZE -> SupernaturalTargeting.transfix(player, true);
            case CREATE_VAMPIRE -> VampireProgressionRuntime.createVampire(player);
            case CALL_STORM -> callStorm(player);
            case TELEPORT -> teleport(player);
            case SUMMON_BATS -> SupernaturalSummons.summonBats(player);
            case WOLF_FORM -> changeWerewolfShape(player, WerewolfShape.WOLF);
            case FEAST -> feast(player);
            case WOLFMAN_FORM -> changeWerewolfShape(player, WerewolfShape.WOLFMAN);
            case STUN_HOWL -> stunHowl(player);
            case CALL_PACK -> callPack(player);
        };
    }

    private static boolean bloodRush(final ServerPlayer player) {
        final int level = SupernaturalProgression.level(player, VAMPIRE);
        final int currentAmplifier = Optional.ofNullable(player.getEffect(MobEffects.SPEED))
            .map(MobEffectInstance::getAmplifier)
            .orElse(-1);
        final int amplifier = SupernaturalAbilityRules.nextBloodRushAmplifier(level, currentAmplifier);
        final int duration = SupernaturalAbilityRules.bloodRushDurationTicks(amplifier);
        player.addEffect(new MobEffectInstance(MobEffects.SPEED, duration, amplifier));
        player.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, duration, amplifier));
        return true;
    }

    private static boolean smashStone(final ServerPlayer player) {
        final HitResult hit = player.pick(6.0, 0.0F, false);
        if (!(hit instanceof BlockHitResult blockHit)) {
            return false;
        }
        final BlockPos pos = blockHit.getBlockPos();
        final BlockState state = player.level().getBlockState(pos);
        if (!state.is(BlockTags.BASE_STONE_OVERWORLD)
            && !state.is(Blocks.COBBLESTONE)
            && !state.is(Blocks.DEEPSLATE)) {
            return false;
        }
        if (!player.level().mayInteract(player, pos)) {
            return false;
        }
        player.causeFoodExhaustion(10.0F);
        return player.level().destroyBlock(pos, true, player, 512);
    }

    private static boolean callStorm(final ServerPlayer player) {
        final var weather = player.level().getWeatherData();
        if (weather.isThundering()) return false;
        final int duration = player.getRandom().nextIntBetweenInclusive(6_000, 18_000);
        weather.setClearWeatherTime(0);
        weather.setRaining(true);
        weather.setRainTime(duration);
        weather.setThundering(true);
        weather.setThunderTime(duration);
        return true;
    }

    private static boolean teleport(final ServerPlayer player) {
        final Vec3 look = player.getLookAngle();
        for (int distance = 24; distance >= 4; distance -= 2) {
            final Vec3 destination = player.position().add(look.scale(distance));
            if (player.randomTeleport(
                destination.x, destination.y, destination.z, true, BlockSupport.NO_ADDITIONAL_TELEPORT_AVOIDANCE
            )) {
                return true;
            }
        }
        return false;
    }

    private static boolean changeWerewolfShape(final ServerPlayer player, final WerewolfShape requested) {
        final boolean hasCharm = IntStream.range(0, player.getInventory().getContainerSize())
            .mapToObj(player.getInventory()::getItem)
            .anyMatch(stack -> stack.is(ModItems.ALL.get("mooncharm").get()));
        if (!hasCharm || BrewMarkerState.preventsWolfShift(player, SupernaturalProgression.level(player, WEREWOLF))
            || requested == WerewolfShape.WOLFMAN
            && SupernaturalProgression.level(player, WEREWOLF) < 5) {
            return false;
        }
        final WerewolfShape current = SupernaturalProgression.werewolfShape(player);
        SupernaturalProgression.setWerewolfShape(player, current == requested ? WerewolfShape.HUMAN : requested);
        return true;
    }

    private static boolean feast(final ServerPlayer player) {
        if (SupernaturalProgression.werewolfShape(player) == WerewolfShape.HUMAN) {
            return false;
        }
        player.heal(6.0F);
        player.getFoodData().eat(8, 0.8F);
        return true;
    }

    private static boolean stunHowl(final ServerPlayer player) {
        if (SupernaturalProgression.werewolfShape(player) != WerewolfShape.WOLFMAN) {
            return false;
        }
        WerewolfCombat.howl(player, SupernaturalProgression.level(player, WEREWOLF));
        howlParticles(player);
        return true;
    }

    private static boolean callPack(final ServerPlayer player) {
        if (SupernaturalProgression.werewolfShape(player) != WerewolfShape.WOLF) {
            return false;
        }
        SupernaturalSummons.summonWolves(player);
        howlParticles(player);
        return true;
    }

    private static boolean tryTrainingHowl(final ServerPlayer player) {
        if (SupernaturalState.getForm(player) != SupernaturalForm.WEREWOLF
            || SupernaturalProgression.level(player, WEREWOLF) != 6
            || SupernaturalProgression.werewolfShape(player) == WerewolfShape.HUMAN
            || player.getXRot() > -75.0F
            || !player.level().isDarkOutside()) {
            return false;
        }
        final long marker = ChunkPos.pack(
            SectionPos.blockToSectionCoord(player.getBlockX()),
            SectionPos.blockToSectionCoord(player.getBlockZ())
        );
        SupernaturalAdvancement.recordUniqueWerewolf(
            player,
            WerewolfProgressionRules.Metric.DISTINCT_HOWL_REGIONS,
            marker
        );
        howlParticles(player);
        return true;
    }

    private static void howlParticles(final ServerPlayer player) {
        player.level().sendParticles(
            ParticleTypes.SONIC_BOOM,
            player.getX(),
            player.getEyeY(),
            player.getZ(),
            1,
            0.0,
            0.0,
            0.0,
            0.0
        );
    }
}
