package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.item.CaneSwordItem;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Server-authoritative drawing. Pending strokes never become part of an item or a player save. */
public final class BranchDrawing {
    // Accessed only on the server thread. An interrupted use is replaced at the next press.
    private static final Map<ServerPlayer, BranchDrawing> ACTIVE = new WeakHashMap<>();
    private static final float STEP = 7.0F;
    private final InteractionHand hand;
    private float pitch;
    private float yaw;
    private String strokes = "";
    private boolean invalid;
    private BranchGestures.@Nullable Sign sign;

    private BranchDrawing(final ServerPlayer player, final InteractionHand hand) {
        this.hand = hand;
        pitch = player.getXRot();
        yaw = player.getYRot();
    }

    /** Old blocking softened an ordinary hit before armor, in any direction. */
    public static float guardedDamage(final LivingEntity target, final DamageSource source, final float amount) {
        if (target instanceof Player player && player.isUsingItem()
                && amount > 0 && !source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            final ItemStack held = player.getUseItem();
            if (held.is(ModItems.ALL.get("mysticbranch").get())
                    || held.getItem() instanceof CaneSwordItem && CaneSwordItem.isDrawn(held)) {
                return (amount + 1.0F) * 0.5F;
            }
        }
        return amount;
    }

    public static InteractionResult begin(final Player player, final InteractionHand hand) {
        if (player.isSecondaryUseActive()) {
            return player instanceof ServerPlayer server
                ? SymbolMagicRuntime.cycle(server, player.getItemInHand(hand)) : InteractionResult.SUCCESS;
        }
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer server && server.isUsingItem()) {
            ACTIVE.put(server, new BranchDrawing(server, hand));
        }
        return InteractionResult.CONSUME;
    }

    public static Optional<BranchGestures.Sign> prepared(final ServerPlayer player) {
        final BranchDrawing drawing = ACTIVE.get(player);
        if (drawing == null || !player.isUsingItem() || player.getUsedItemHand() != drawing.hand
                || !player.getUseItem().is(ModItems.ALL.get("mysticbranch").get())) {
            ACTIVE.remove(player);
            return Optional.empty();
        }
        return Optional.ofNullable(drawing.sign);
    }

    public static void tick(final ServerPlayer player, final ItemStack stack) {
        final BranchDrawing drawing = ACTIVE.get(player);
        if (drawing != null && player.getItemInHand(drawing.hand) == stack && player.getUseItem() == stack) {
            drawing.sample(player);
        }
    }

    private void sample(final ServerPlayer player) {
        // A completed sign locks. The player can now aim without adding another stroke.
        if (sign != null || invalid) return;
        final float vertical = player.getXRot() - pitch;
        final float horizontal = Mth.wrapDegrees(player.getYRot() - yaw);
        if (Math.abs(vertical) < STEP && Math.abs(horizontal) < STEP) return;
        strokes += Math.abs(vertical) >= STEP ? (vertical < 0 ? 'U' : 'D') : (horizontal < 0 ? 'L' : 'R');
        pitch = player.getXRot();
        yaw = player.getYRot();
        sign = BranchGestures.patterns().get(strokes);
        invalid = sign == null && !BranchGestures.unfinished(strokes);
        final var line = Component.literal(strokes).withStyle(invalid ? ChatFormatting.RED : ChatFormatting.GOLD);
        if (sign != null) {
            final int rank = sign.rank() <= BranchWorship.rank(player) ? sign.rank() : 1;
            line.append("  ").append(Component.translatable(sign.spell().translationKey())
                .append(" " + rank).withStyle(ChatFormatting.GREEN));
        }
        player.sendOverlayMessage(line);
    }

    public static boolean release(final ServerPlayer player, final ItemStack stack) {
        final BranchDrawing drawing = ACTIVE.remove(player);
        if (drawing == null || !player.isAlive() || player.getItemInHand(drawing.hand) != stack
                || player.getUseItem() != stack) return false;
        drawing.sample(player);
        if (drawing.sign != null) return BranchCasting.cast(player, stack, drawing.sign);
        if (!drawing.strokes.isEmpty()) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.symbol.failure.incomplete",
                drawing.strokes).withStyle(ChatFormatting.RED));
            return false;
        }
        return BranchCasting.cast(player, stack, new BranchGestures.Sign(SymbolSpell.selected(stack), 1));
    }
}
