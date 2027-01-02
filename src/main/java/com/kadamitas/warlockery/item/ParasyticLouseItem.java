package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.StreamSupport;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

public final class ParasyticLouseItem extends Item {
    private static final String EFFECT = "WarlockeryLouseEffect";
    private static final String DURATION = "WarlockeryLouseDuration";
    private static final String AMPLIFIER = "WarlockeryLouseAmplifier";

    public ParasyticLouseItem(final Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final TooltipDisplay display,
                                final Consumer<Component> builder, final TooltipFlag flag) {
        storedEffect(stack).flatMap(ParasyticLouseItem::resolve).ifPresent(effect -> {
            final var name = PotionContents.getPotionDescription(effect.getEffect(), effect.getAmplifier());
            builder.accept((effect.endsWithin(20) ? name : Component.translatable(
                "potion.withDuration", name, MobEffectUtil.formatDuration(effect, 1.0F, context.tickRate())
            )).withStyle(ChatFormatting.GOLD));
        });
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack louse = player.getItemInHand(hand);
        final ItemStack potion = player.getItemInHand(hand == InteractionHand.MAIN_HAND
            ? InteractionHand.OFF_HAND
            : InteractionHand.MAIN_HAND);
        final Optional<MobEffectInstance> effect = firstEffect(potion);
        if (effect.isEmpty()) {
            final var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
            final BlockPos pos = hit.getBlockPos();
            if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(pos).is(FluidTags.WATER)
                || !level.getFluidState(pos).isSource()) return InteractionResult.PASS;
            return release(level, player, louse, pos, hit.getDirection(), false);
        }
        if (storedEffect(louse).isPresent()) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.warlockery.louse.already_loaded"));
            }
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            storeEffect(louse, effect.orElseThrow());
            consumePotion(player, potion);
            player.sendOverlayMessage(Component.translatable("message.warlockery.louse.loaded"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final Direction face = context.getClickedFace();
        return release(context.getLevel(), context.getPlayer(), context.getItemInHand(),
            context.getClickedPos().relative(face), face, face == Direction.UP);
    }

    private static InteractionResult release(final Level world, final @Nullable Player player, final ItemStack stack,
                                             final BlockPos pos, final Direction face, final boolean onTop) {
        if (!(world instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)
            || (player != null && (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, face, stack)))
            || !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
            return InteractionResult.FAIL;
        }
        // Use vanilla spawn alignment for slabs and the raised collision surface of fences.
        final Entity created = ModEntities.ALL.get("parasytic_louse").get()
            .create(level, null, pos, EntitySpawnReason.SPAWN_ITEM_USE, onTop, onTop);
        if (!(created instanceof Mob louse)) return InteractionResult.FAIL;
        if (!level.noCollision(louse)) {
            louse.discard();
            return InteractionResult.FAIL;
        }
        louse.setPersistenceRequired();
        louse.setCustomName(stack.getCustomName());
        storedEffect(stack).ifPresent(effect -> CreatureBehaviorState.storeEffect(louse, effect));
        if (!level.addFreshEntity(louse)) return InteractionResult.FAIL;
        if (player == null || !player.hasInfiniteMaterials()) stack.shrink(1);
        level.gameEvent(player, GameEvent.ENTITY_PLACE, louse.position());
        return InteractionResult.SUCCESS;
    }

    public static void consumePotion(final Player player, final ItemStack potion) {
        if (player.hasInfiniteMaterials()) return;
        potion.shrink(1);
        player.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE), Prediction.SERVER_ONLY);
    }

    public static void writeFromCreature(final ItemStack stack, final Mob creature) {
        stack.set(DataComponents.CUSTOM_NAME, creature.getCustomName());
        CreatureBehaviorState.storedEffect(creature).flatMap(ParasyticLouseItem::resolve)
            .ifPresent(effect -> storeEffect(stack, effect));
    }

    private static Optional<MobEffectInstance> resolve(final CreatureBehaviorState.StoredEffect effect) {
        return BuiltInRegistries.MOB_EFFECT.get(effect.effectId()).map(holder -> new MobEffectInstance(
            holder, holder.value().isInstantaneous() ? 1 : effect.durationTicks(), effect.amplifier()
        ));
    }

    static boolean discharge(final Player wearer, final LivingEntity attacker) {
        ItemStack fallback = ItemStack.EMPTY;
        for (int slot = 0; slot < 9; slot++) {
            final ItemStack stack = wearer.getInventory().getItem(slot);
            if (!(stack.getItem() instanceof ParasyticLouseItem)) continue;
            final var stored = storedEffect(stack).orElse(null);
            if (stored == null) continue;
            final var holder = BuiltInRegistries.MOB_EFFECT.get(stored.effectId()).orElse(null);
            if (holder == null) {
                clearEffect(stack);
                continue;
            }
            final var effect = new MobEffectInstance(holder, stored.durationTicks(), stored.amplifier());
            if (BitingBeltItem.aggressive(effect)) {
                attacker.addEffect(effect);
            } else if (holder == MobEffects.REGENERATION) {
                wearer.addEffect(effect);
            } else {
                if (fallback.isEmpty()) fallback = stack;
                continue;
            }
            clearEffect(stack);
            return true;
        }
        // A non-combat potion is still lost on a bite, but only after the belt has had its turn.
        final boolean belt = BitingBeltItem.discharge(wearer, attacker, false);
        if (!fallback.isEmpty()) {
            clearEffect(fallback);
            return true;
        }
        return belt || BitingBeltItem.discharge(wearer, attacker, true);
    }

    static void storeEffect(final ItemStack stack, final MobEffectInstance effect) {
        final Identifier id = BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.putString(EFFECT, id.toString());
            data.putInt(DURATION, Math.max(1, effect.getDuration()));
            data.putInt(AMPLIFIER, Math.max(0, effect.getAmplifier()));
        });
    }

    static Optional<CreatureBehaviorState.StoredEffect> storedEffect(final ItemStack stack) {
        final var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        final String encoded = data.getStringOr(EFFECT, "");
        if (encoded.isBlank()) {
            return Optional.empty();
        }
        final Identifier id = Identifier.tryParse(encoded);
        return id == null || id.getPath().isEmpty() ? Optional.empty() : Optional.of(new CreatureBehaviorState.StoredEffect(
            id,
            Math.max(1, data.getIntOr(DURATION, 200)),
            Math.max(0, data.getIntOr(AMPLIFIER, 0))
        ));
    }

    private static void clearEffect(final ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> {
            data.remove(EFFECT);
            data.remove(DURATION);
            data.remove(AMPLIFIER);
        });
    }

    private static Optional<MobEffectInstance> firstEffect(final ItemStack stack) {
        final PotionContents potion = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        return StreamSupport.stream(potion.getAllEffects().spliterator(), false).findFirst();
    }
}
