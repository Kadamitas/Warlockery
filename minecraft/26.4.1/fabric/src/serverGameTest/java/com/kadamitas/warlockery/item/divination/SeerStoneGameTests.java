package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.dream.SpiritManifestationState;
import com.kadamitas.warlockery.magic.SymbolMagicRuntime;
import com.kadamitas.warlockery.magic.SymbolSpell;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.ritual.hex.HexKind;
import com.kadamitas.warlockery.ritual.hex.HexState;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

public final class SeerStoneGameTests {
    private SeerStoneGameTests() {}

    public static void readsLearnedMagic(final GameTestHelper helper) {
        final var subject = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        SymbolMagicRuntime.learnSoul(subject, SymbolSpell.SOULFIRE_LANCE.soulIngredient().orElseThrow());
        SpiritManifestationState.storeRitualTime(subject, 460);
        HexState.apply(subject, HexKind.MISFORTUNE, 200);
        final var reading = SeerStoneItem.reading(subject);
        helper.assertValueEqual(spells(reading), List.of(SymbolSpell.SOULFIRE_LANCE.translationKey()),
            "the subject keeps learned magic without a focus");
        helper.assertValueEqual(((TranslatableContents) reading.get(1).getContents()).getArgs()[0], 23,
            "the reading shows the subject's remaining manifestation seconds");
        helper.assertValueEqual(((TranslatableContents) reading.get(2).getContents()).getKey(),
            HexKind.MISFORTUNE.ritualTitleKey(), "the subject's hex is named");
        helper.assertTrue(reading.get(2).getString().endsWith("(1)"), "the reading includes the hex rank");

        final var focus = new ItemStack(ModItems.ALL.get("arcane_focus").get());
        SymbolSpell.SOULFIRE_LANCE.unlock(focus);
        SymbolSpell.DREAD_SIGIL.unlock(focus);
        subject.getInventory().setItem(0, focus);
        helper.assertValueEqual(spells(SeerStoneItem.reading(subject)),
            List.of(SymbolSpell.SOULFIRE_LANCE.translationKey(), SymbolSpell.DREAD_SIGIL.translationKey()),
            "focus unlocks and personal knowledge are combined without duplicates or unlearned signs");
        helper.assertValueEqual(SpiritManifestationState.remaining(subject), 460, "reading must not spend time");
        helper.succeed();
    }

    private static List<String> spells(final List<Component> lines) {
        final var summary = (TranslatableContents) lines.getFirst().getContents();
        final var spells = (Component) summary.getArgs()[3];
        return spells.getSiblings().stream().map(Component::getContents)
            .filter(TranslatableContents.class::isInstance).map(TranslatableContents.class::cast)
            .map(TranslatableContents::getKey).toList();
    }
}
