package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.brew.custom.CustomBrewBottling;
import com.kadamitas.warlockery.dream.SpiritManifestationState;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.item.ArcaneFocusItem;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.SymbolMagicRuntime;
import com.kadamitas.warlockery.magic.SymbolSpell;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.ritual.hex.HexState;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class SeerStoneItem extends Item {
    public SeerStoneItem(final Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        if (!SeerCovenRuntime.isGoldenCircleCenter(context.getLevel(), context.getClickedPos())) {
            return InteractionResult.PASS;
        }
        if (context.getLevel().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) {
            return InteractionResult.FAIL;
        }
        SeerCovenRuntime.call(level, context.getClickedPos(), context.getPlayer());
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return true;
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return 1_200;
    }

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack stack, final int remaining) {
        if (level instanceof ServerLevel server && user instanceof Player player) {
            final int elapsed = getUseDuration(stack, user) - remaining;
            if (elapsed > 0 && elapsed % 20 == 0) SeerCovenRuntime.callMember(server, player, elapsed / 20 - 1);
        }
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (player.isSecondaryUseActive()) {
            if (player instanceof ServerPlayer reader) inspect(reader, reader);
            return InteractionResult.SUCCESS;
        }
        player.startUsingItem(hand);
        if (level.isClientSide()) return InteractionResult.CONSUME;
        final InteractionHand otherHand = hand == InteractionHand.MAIN_HAND
            ? InteractionHand.OFF_HAND
            : InteractionHand.MAIN_HAND;
        final ItemStack catalyst = player.getItemInHand(otherHand);
        if (catalyst.is(WarlockeryTags.Items.DIVINATION_CATALYSTS)) {
            final DivinationRules.Prediction prediction = DivinationRuntime.predict(level, player.blockPosition());
            if (!player.hasInfiniteMaterials()) {
                catalyst.shrink(1);
            }
            player.sendSystemMessage(Component.translatable(
                "message.warlockery.divination.prediction." + prediction.name().toLowerCase(java.util.Locale.ROOT)
            ).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (player instanceof ServerPlayer reader) {
            reader.sendSystemMessage(manifestationTime(reader));
        }
        final DivinationRuntime.Progression progression = DivinationRuntime.progression(player);
        final Component paths = progression.paths().isEmpty()
            ? Component.translatable("message.warlockery.divination.no_paths")
            : pathList(progression.paths());
        player.sendSystemMessage(Component.translatable(
            "message.warlockery.divination.progression",
            Component.translatable(
                "supernatural_form.warlockery."
                    + progression.form().name().toLowerCase(java.util.Locale.ROOT)
            ),
            progression.supernaturalReserve(),
            paths,
            progression.totalPathReserve()
        ).withStyle(ChatFormatting.AQUA));
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResult interactLivingEntity(final ItemStack stack, final Player player,
                                                   final LivingEntity target, final InteractionHand hand) {
        if (!player.isSecondaryUseActive() || !(target instanceof Player) || player.distanceToSqr(target) > 9.0
                || !player.hasLineOfSight(target) || target.isSpectator()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer reader && target instanceof ServerPlayer subject) inspect(reader, subject);
        return InteractionResult.SUCCESS;
    }

    private static void inspect(final ServerPlayer reader, final ServerPlayer subject) {
        reading(subject).forEach(reader::sendSystemMessage);
    }

    private static Component manifestationTime(final ServerPlayer subject) {
        return Component.translatable("message.warlockery.manifestation.countdown",
            SpiritManifestationState.remaining(subject) / 20).withStyle(ChatFormatting.LIGHT_PURPLE);
    }

    static List<Component> reading(final ServerPlayer subject) {
        final var familiar = EntityPresence.familiarName(subject.level(), subject.getUUID())
            .orElse(Component.translatable("gui.none"));
        final var spells = EnumSet.noneOf(SymbolSpell.class);
        SymbolSpell.VALUES.stream().filter(spell -> spell.soulIngredient().isPresent()
            && SymbolMagicRuntime.knowsSoul(subject, spell)).forEach(spells::add);
        final var inventory = subject.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final ItemStack focus = inventory.getItem(slot);
            if (focus.getItem() instanceof ArcaneFocusItem) {
                SymbolSpell.VALUES.stream().filter(spell -> spell.unlocked(focus)).forEach(spells::add);
            }
        }
        // Keep the focus total, but name only learned signs. Basic signs need no soul.
        final var spellList = Component.literal(Integer.toString(spells.size()));
        final var learned = spells.stream().filter(spell -> spell.soulIngredient().isPresent()).toList();
        for (int index = 0; index < learned.size(); index++) {
            spellList.append(index == 0 ? " (" : ", ").append(Component.translatable(learned.get(index).translationKey()));
        }
        if (!learned.isEmpty()) spellList.append(")");
        final var hexes = HexState.active(subject);
        final List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("message.warlockery.divination.reading",
            subject.getDisplayName(), familiar, SeerCovenRuntime.countOwnedMages(subject.level(), subject),
            spellList, CustomBrewBottling.skill(subject), hexes.size()).withStyle(ChatFormatting.AQUA));
        lines.add(manifestationTime(subject));
        hexes.forEach(kind -> lines.add(Component.translatable(kind.ritualTitleKey())
            .append(" (" + HexState.rank(subject, kind) + ")").withStyle(ChatFormatting.DARK_PURPLE)));
        return lines;
    }

    private static Component pathList(final List<MagicPath> paths) {
        final var result = Component.empty();
        for (int index = 0; index < paths.size(); index++) {
            if (index > 0) {
                result.append(Component.literal(", "));
            }
            result.append(Component.translatable("magic_path.warlockery." + paths.get(index).id()));
        }
        return result;
    }
}
