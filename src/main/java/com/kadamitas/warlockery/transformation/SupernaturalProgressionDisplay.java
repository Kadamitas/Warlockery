package com.kadamitas.warlockery.transformation;

import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.network.ModNetwork;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

final class SupernaturalProgressionDisplay {
    private static final SupernaturalProgression.Path VAMPIRE = SupernaturalProgression.Path.VAMPIRE;
    private static final SupernaturalProgression.Path WEREWOLF = SupernaturalProgression.Path.WEREWOLF;

    private SupernaturalProgressionDisplay() {
    }

    static ModNetwork.SupernaturalSnapshot snapshot(final ServerPlayer player) {
        SupernaturalProgression.reconcileSanguine(player);
        final SupernaturalForm form = SupernaturalState.getForm(player);
        final Optional<SupernaturalProgression.Path> path = SupernaturalProgression.Path.forForm(form);
        final MagicDisplay magic = magicDisplay(player);
        if (path.isEmpty()) {
            return new ModNetwork.SupernaturalSnapshot(
                "", 0, 0, 0, "", "", "", "", -1, 0,
                magic.path(), magic.resource(), magic.maximum(), false, -1
            );
        }
        final SupernaturalProgression.Path active = path.orElseThrow();
        final int level = SupernaturalProgression.level(player, active);
        final SupernaturalPower power = SupernaturalProgression.selectedPower(player);
        final QuestDisplay quest = active == VAMPIRE ? vampireQuest(player) : werewolfQuest(player);
        return new ModNetwork.SupernaturalSnapshot(
            "path.warlockery." + active.id(),
            level,
            SupernaturalProgression.resource(player, active),
            SupernaturalProgression.maximumResource(active, level),
            power == null ? "" : power.translationKey(),
            active == WEREWOLF
                ? "shape.warlockery." + SupernaturalProgression.werewolfShape(player).name().toLowerCase(Locale.ROOT)
                : "",
            quest.titleKey(),
            quest.progress(),
            powerCharges(player, power),
            powerCooldown(player, power),
            magic.path(),
            magic.resource(),
            magic.maximum(),
            SupernaturalProgression.sanguine(player),
            WerewolfPreyDriveRuntime.targetEntityId(player)
        );
    }

    private static MagicDisplay magicDisplay(final ServerPlayer player) {
        return MagicPathState.selected(player)
            .map(path -> new MagicDisplay(path.id(), MagicPathState.reserve(player, path), MagicPathState.maximumReserve(player, path)))
            .orElseGet(() -> new MagicDisplay("", 0, 0));
    }

    private static int powerCharges(final ServerPlayer player, final SupernaturalPower power) {
        if (power == null || !SupernaturalAbilityRules.bloodPowers().contains(power)) {
            return -1;
        }
        return (int) Math.min(
            Integer.MAX_VALUE,
            SupernaturalProgression.value(player, VAMPIRE, "charges_" + power.id())
        );
    }

    private static int powerCooldown(final ServerPlayer player, final SupernaturalPower power) {
        if (power == null) {
            return 0;
        }
        return (int) Math.min(
            Integer.MAX_VALUE,
            Math.max(0L, SupernaturalProgression.cooldown(player, power) - player.level().getGameTime())
        );
    }

    private static QuestDisplay vampireQuest(final Player player) {
        final var evaluation = VampireProgressionRules.evaluate(SupernaturalAdvancement.vampireProgress(player));
        return evaluation.quest().map(quest -> {
            final VampireProgressionRules.RequirementStatus focus = evaluation.requirements().stream()
                .filter(status -> !status.satisfied())
                .findFirst()
                .orElse(evaluation.requirements().getLast());
            return new QuestDisplay(
                "quest.warlockery.vampire." + quest.id(),
                focus.current() + " / " + focus.requirement().required()
            );
        }).orElse(new QuestDisplay("message.warlockery.progression.path_complete", ""));
    }

    private static QuestDisplay werewolfQuest(final Player player) {
        final var evaluation = WerewolfProgressionRules.evaluate(SupernaturalAdvancement.werewolfProgress(player));
        return evaluation.quest().map(quest -> {
            final WerewolfProgressionRules.RequirementStatus focus = evaluation.requirements().stream()
                .filter(status -> !status.satisfied())
                .findFirst()
                .orElse(evaluation.requirements().getLast());
            return new QuestDisplay(
                "quest.warlockery.werewolf." + quest.id(),
                focus.current() + " / " + focus.requirement().required()
            );
        }).orElse(new QuestDisplay("message.warlockery.progression.path_complete", ""));
    }

    static void sync(final ServerPlayer player) {
        ModNetwork.sendSupernaturalSnapshot(player, snapshot(player));
        PlayerWolfVisualSync.refresh(player);
    }

    static void showError(final ServerPlayer player, final String key) {
        player.sendOverlayMessage(Component.translatable(key).withStyle(ChatFormatting.RED));
    }

    private record QuestDisplay(String titleKey, String progress) {
    }

    private record MagicDisplay(String path, int resource, int maximum) {
    }
}
