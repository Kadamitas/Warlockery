package com.kadamitas.warlockery.item;

import java.util.Optional;
import java.util.stream.StreamSupport;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;

public final class BitingBeltItem extends Item {
    public BitingBeltItem(final Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack belt = player.getItemInHand(hand);
        final ItemStack source = player.getItemInHand(hand == InteractionHand.MAIN_HAND
            ? InteractionHand.OFF_HAND
            : InteractionHand.MAIN_HAND);
        final PotionContents contents = source.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        final var effects = StreamSupport.stream(contents.getAllEffects().spliterator(), false).toList();
        if (effects.isEmpty()) return super.use(level, player, hand);
        // Keep the existing two save keys. Either pocket can hold any single dose.
        final BitingBeltState state = BitingBeltState.read(belt);
        if (state.helpful().isPresent() && state.harmful().isPresent()) {
            show(player, UtilityDecision.failure("full"));
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            final var effect = Optional.of(store(effects.getFirst()));
            if (state.helpful().isEmpty()) new BitingBeltState(effect, state.harmful()).write(belt);
            else new BitingBeltState(state.helpful(), effect).write(belt);
            if (!player.hasInfiniteMaterials()) {
                source.shrink(1);
                player.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE), net.minecraft.util.Prediction.SERVER_ONLY);
            }
            show(player, UtilityDecision.success("effects_stored"));
        }
        return InteractionResult.SUCCESS;
    }

    static boolean aggressive(final MobEffectInstance effect) {
        final var type = effect.getEffect();
        return type == MobEffects.MINING_FATIGUE || type == MobEffects.SLOWNESS || type == MobEffects.POISON
            || type == MobEffects.WITHER || type == MobEffects.WEAKNESS || type == MobEffects.HUNGER;
    }

    static boolean discharge(final Player wearer, final LivingEntity attacker, final boolean regeneration) {
        final ItemStack belt = wearer.getItemBySlot(EquipmentSlot.LEGS);
        if (!(belt.getItem() instanceof BitingBeltItem)) return false;
        final var state = BitingBeltState.read(belt);
        if (release(state.helpful(), wearer, attacker, regeneration)) {
            new BitingBeltState(Optional.empty(), state.harmful()).write(belt);
            return true;
        }
        if (release(state.harmful(), wearer, attacker, regeneration)) {
            new BitingBeltState(state.helpful(), Optional.empty()).write(belt);
            return true;
        }
        return false;
    }

    private static boolean release(final Optional<BitingBeltState.StoredEffect> stored, final Player wearer,
                                   final LivingEntity attacker, final boolean regeneration) {
        final var effect = stored.flatMap(BitingBeltState.StoredEffect::resolve).orElse(null);
        if (effect == null || wearer.hasEffect(effect.getEffect())
            || (effect.getEffect() == MobEffects.REGENERATION) != regeneration) return false;
        (aggressive(effect) ? attacker : wearer).addEffect(effect);
        return true;
    }

    private static BitingBeltState.StoredEffect store(final MobEffectInstance effect) {
        return new BitingBeltState.StoredEffect(
            BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value()),
            effect.getDuration(),
            effect.getAmplifier()
        );
    }

    private static void show(final Player player, final UtilityDecision decision) {
        if (!player.level().isClientSide()) {
            player.sendOverlayMessage(Component.translatable(decision.messageKey("biting_belt"))
                .withStyle(decision.success() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
    }
}
