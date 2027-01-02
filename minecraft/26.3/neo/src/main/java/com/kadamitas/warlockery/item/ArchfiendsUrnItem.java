package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.brew.BrewItem;
import com.kadamitas.warlockery.brew.custom.CustomBrewFormula;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.magic.BranchWorship;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

public final class ArchfiendsUrnItem extends Item {
    public ArchfiendsUrnItem(final Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack urn = player.getItemInHand(hand);
        final InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        final ItemStack offered = player.getItemInHand(other);
        if (player.isSecondaryUseActive() && !offered.isEmpty()) {
            return store(player, urn, offered);
        }
        if (player instanceof ServerPlayer server) {
            server.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
                new ArchfiendsUrnMenu(id, inventory, hand, urn), urn.getHoverName()));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return true;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final TooltipDisplay display,
                                final Consumer<Component> builder, final TooltipFlag flag) {
        final List<ItemStack> slots = ArchfiendsUrnState.read(stack);
        builder.accept(Component.translatable("tooltip.warlockery.urn.capacity", slots.size()).withStyle(ChatFormatting.GRAY));
        for (int i = 0; i < slots.size(); i++) {
            final ItemStack bottle = slots.get(i);
            if (!bottle.isEmpty()) {
                builder.accept(Component.literal((i + 1) + ". ").append(bottle.getHoverName())
                    .withStyle(ChatFormatting.DARK_PURPLE));
            }
        }
    }

    /** Quick load from either hand. A refusal must not fall through to drinking or throwing the bottle. */
    public static InteractionResult store(final Player player, final ItemStack urn, final ItemStack offered) {
        final List<ItemStack> slots = ArchfiendsUrnState.read(urn);
        final int index = slots.indexOf(ItemStack.EMPTY);
        final boolean accepted = urn.getItem() instanceof ArchfiendsUrnItem && index >= 0
            && ArchfiendsUrnState.accepts(offered);
        if (!player.level().isClientSide()) {
            final Component name = offered.getHoverName();
            if (accepted) {
                slots.set(index, offered.copyWithCount(1));
                ArchfiendsUrnState.write(urn, slots);
                offered.consume(1, player);
            }
            player.sendOverlayMessage(Component.literal(accepted ? "✓ " : "✗ ").append(name)
                .withStyle(accepted ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        return accepted ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    private static ItemStack bottle(final Player player, final int slot) {
        if (slot < 0 || slot >= ArchfiendsUrnState.CAPACITY) return ItemStack.EMPTY;
        // A second urn cannot supply a missing seal on the first one.
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            final ItemStack urn = player.getInventory().getItem(i);
            if (urn.getItem() instanceof ArchfiendsUrnItem) {
                final var sockets = ArchfiendsUrnState.read(urn);
                return slot < sockets.size() ? sockets.get(slot) : ItemStack.EMPTY;
            }
        }
        return ItemStack.EMPTY;
    }

    public static int chargeCost(final Player player, final int slot) {
        final ItemStack bottle = bottle(player, slot);
        if (!(bottle.getItem() instanceof BrewItem)) return 5;
        final int used = CustomBrewRuntime.read(bottle).map(CustomBrewFormula::capacityCost).orElse(0);
        final int rank = player instanceof ServerPlayer server ? BranchWorship.rank(server) : 1;
        return Math.max(4, rank >= 3 ? used : rank == 2 ? used + (used + 1) / 2 : used * 2);
    }

    public static boolean castSlot(final ServerLevel level, final Player player, final int slot) {
        final ItemStack bottle = bottle(player, slot);
        if (bottle.getItem() instanceof BrewItem brew && brew.launchFromUrn(level, player, bottle)) {
            return true;
        }
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(),
            SoundSource.PLAYERS, 1.0F, 1.0F);
        return false;
    }
}
