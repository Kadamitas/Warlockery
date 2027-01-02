package com.kadamitas.warlockery.item.replication;

import com.kadamitas.warlockery.item.UtilityDecision;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public final class ReplicationStaffItem extends Item {
    public ReplicationStaffItem(final Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (!player.isSecondaryUseActive() || player.pick(6.0, 1.0F, true).getType() == HitResult.Type.BLOCK) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer server) {
            final ItemStack stack = player.getItemInHand(hand);
            ReplicationSelection.clear(stack);
            CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
                data.remove(ReplicationTemplate.KEY);
                data.remove(ReplicationTemplate.TURN);
            });
            level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6F, 1.0F);
            return show(server, UtilityDecision.success("cleared"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.FAIL;
        final ItemStack stack = context.getItemInHand();
        final var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        final var dimension = level.dimension().identifier();
        final ReplicationTemplate template;
        if (data.contains(ReplicationTemplate.KEY)) {
            final var saved = ReplicationTemplate.read(data.getCompoundOrEmpty(ReplicationTemplate.KEY));
            if (saved.isEmpty()) return show(player, UtilityDecision.failure("unreadable"));
            template = saved.orElseThrow();
        } else {
            final var current = ReplicationSelection.read(data);
            if (current.isEmpty()) {
                new ReplicationSelection(dimension, context.getClickedPos().immutable(), Optional.empty()).write(stack);
                markerFeedback(level, context, true);
                return show(player, UtilityDecision.success("missing_second_corner"));
            }
            final ReplicationSelection selected = current.orElseThrow();
            if (!selected.dimension().equals(dimension)) return show(player, UtilityDecision.failure("wrong_dimension"));
            // Pre-template staffs carried both inclusive corners. Capture once at their first use.
            final boolean migrating = selected.second().isPresent();
            final var region = migrating ? current : selected.interior(context.getClickedPos());
            if (region.isEmpty()) {
                markerFeedback(level, context, false);
                return show(player, UtilityDecision.failure("empty_interior"));
            }
            final ReplicationSelection bounds = region.orElseThrow();
            final UtilityDecision decision = bounds.diagnose(dimension);
            if (!decision.success()) return show(player, decision);
            final var captured = ReplicationTemplate.capture(level, player, bounds);
            if (captured.isEmpty()) return show(player, UtilityDecision.failure("capture_failed"));
            template = captured.orElseThrow();
            if (!template.save(stack)) {
                markerFeedback(level, context, false);
                return show(player, UtilityDecision.failure("too_complex"));
            }
            if (!migrating) {
                markerFeedback(level, context, true);
                return show(player, decision);
            }
        }
        final int turn = player.isSecondaryUseActive() ? 0 : (data.getIntOr(ReplicationTemplate.TURN, 0) + 1) & 3;
        final int copied = template.place(level, player, context.getClickedPos().above(), turn);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(ReplicationTemplate.TURN, turn));
        if (copied == 0) return show(player, UtilityDecision.failure("unchanged"));
        return show(player, UtilityDecision.success("copied"));
    }

    private static void markerFeedback(final ServerLevel level, final UseOnContext context, final boolean valid) {
        final var pos = context.getClickedPos();
        level.sendParticles(valid ? SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFFFF, 1.0F) : ParticleTypes.SMOKE,
            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 16, 0.35, 0.35, 0.35, 0.01);
        level.playSound(null, pos, valid ? SoundEvents.ITEM_PICKUP : SoundEvents.NOTE_BLOCK_SNARE.value(),
            SoundSource.PLAYERS, 0.7F, 1.0F);
    }

    private static InteractionResult show(final ServerPlayer player, final UtilityDecision decision) {
        player.sendOverlayMessage(Component.translatable(decision.messageKey("replication_staff"))
            .withStyle(decision.success() ? ChatFormatting.GREEN : ChatFormatting.RED));
        return decision.success() ? InteractionResult.SUCCESS : InteractionResult.FAIL;
    }
}
