package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.item.UtilityDecision;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;

public final class BeastSpeechCharmItem extends Item {
    private final boolean infernal;

    public BeastSpeechCharmItem(final Properties properties, final boolean infernal) {
        super(properties.stacksTo(1).durability(BeastSpeechRules.DURABILITY).rarity(Rarity.UNCOMMON));
        this.infernal = infernal;
    }

    public static InteractionResult dispatch(final Player player, final Entity target, final InteractionHand hand) {
        final ItemStack held = player.getItemInHand(hand);
        if (hand == InteractionHand.MAIN_HAND && held.isEmpty() && player.getOffhandItem().getItem() instanceof BeastSpeechCharmItem) {
            return dispatch(player, target, InteractionHand.OFF_HAND);
        }
        if (!(held.getItem() instanceof BeastSpeechCharmItem charm) || !(target instanceof LivingEntity living)
            || player.isSpectator()) return InteractionResult.PASS;
        return charm.interactLivingEntity(held, player, living, hand);
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final var start = player.getEyePosition();
        final var ray = player.getLookAngle().scale(5);
        final var hit = ProjectileUtil.getEntityHitResult(player, start, start.add(ray),
            player.getBoundingBox().expandTowards(ray).inflate(1), e -> e.isPickable() && !e.isSpectator(), 25.0D);
        return hit == null ? InteractionResult.PASS : dispatch(player, hit.getEntity(), hand);
    }

    public static boolean holdsSilverTongue(final LivingEntity target) {
        return target.getMainHandItem().getItem() instanceof BeastSpeechCharmItem first && first.infernal
            || target.getOffhandItem().getItem() instanceof BeastSpeechCharmItem second && second.infernal;
    }

    public static InteractionResult demonShop(final Player player, final Mob demon, final InteractionHand hand) {
        if (player.isSpectator() || demon.isBaby() || !demon.isAlive() || SpiritWorldRuntime.isSpiritWorld(demon.level())) {
            return InteractionResult.PASS;
        }
        final boolean discounted = player.getItemInHand(hand).getItem() instanceof BeastSpeechCharmItem charm && charm.infernal;
        if (player instanceof ServerPlayer buyer && !BeastSpeechMerchant.open(demon, buyer, hand, true, discounted)) {
            return InteractionResult.FAIL;
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean canSpeak(final Mob mob, final Player player) {
        final var type = mob.getType();
        final var partner = BeastSpeechTradeCatalog.partner(mob);
        final var chest = player.getItemBySlot(EquipmentSlot.CHEST);
        final boolean excluded = type == ModEntities.ALL.get("spectral_familiar").get()
            || type == ModEntities.ALL.get("circle_mage").get() || partner == BeastSpeechTradeCatalog.Partner.DEMON;
        final boolean beast = partner != BeastSpeechTradeCatalog.Partner.INVALID
            || type == ModEntities.ALL.get("owl").get() || type == ModEntities.ALL.get("toad").get()
            || type == ModEntities.ALL.get("familiar_cat").get() || type == ModEntities.ALL.get("storm_simian").get();
        return BeastSpeechRules.animalEligible(!mob.isBaby(), mob.getTarget() == null, excluded, beast,
            type == EntityTypes.CREEPER, mob.typeHolder().is(EntityTypeTags.UNDEAD),
            chest.is(ModItems.ALL.get("warlockrobe").get()), chest.is(ModItems.ALL.get("necromancerrobe").get()));
    }

    @Override
    public InteractionResult interactLivingEntity(
        final ItemStack charm,
        final Player player,
        final LivingEntity target,
        final InteractionHand hand
    ) {
        if (!(target instanceof Mob mob) || !mob.isAlive() || player.isSpectator() || player.level() != mob.level()
            || mob.getBoundingBox().distanceToSqr(player.getEyePosition()) > 25.0D || !player.hasLineOfSight(mob)) {
            return InteractionResult.FAIL;
        }
        if (!player.isSecondaryUseActive()) {
            if (mob.getType() == ModEntities.ALL.get("demon").get()) return demonShop(player, mob, hand);
            if (player instanceof ServerPlayer buyer) {
                if (!canSpeak(mob, player) || !BeastSpeechMerchant.open(mob, buyer, hand, false, false)) {
                    show(player, UtilityDecision.failure("cannot_understand"));
                    return InteractionResult.FAIL;
                }
                charm.hurtAndBreak(1, buyer.level(), buyer, _ -> {});
            }
            return InteractionResult.SUCCESS;
        }
        return offerGift(charm, player, target, hand);
    }

    private InteractionResult offerGift(final ItemStack charm, final Player player, final LivingEntity target,
                                        final InteractionHand hand) {
        final ItemStack offering = player.getItemInHand(
            hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND
        );
        final BeastSpeechTradeCatalog.Partner partner = BeastSpeechTradeCatalog.partner(target);
        if (partner == BeastSpeechTradeCatalog.Partner.INVALID
            || partner == BeastSpeechTradeCatalog.Partner.DEMON && !infernal) {
            show(player, UtilityDecision.failure("cannot_understand"));
            return InteractionResult.FAIL;
        }
        if (!BeastSpeechTradeCatalog.acceptsOffering(target, offering)) {
            show(player, UtilityDecision.failure("wrong_offering"));
            return InteractionResult.FAIL;
        }
        if (player.level() instanceof ServerLevel level && player instanceof ServerPlayer serverPlayer) {
            if (!player.hasInfiniteMaterials()) {
                offering.shrink(1);
            }
            final long seed = BeastSpeechTradeSeed.next(level, serverPlayer, target);
            final ItemStack reward = BeastSpeechTradeCatalog.exchange(partner, true, seed).orElseThrow();
            if (!player.getInventory().add(reward)) {
                player.drop(reward, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
            charm.hurtAndBreak(1, level, serverPlayer, _ -> { });
            if (target instanceof Mob mob) {
                mob.setTarget(null);
            }
            show(player, UtilityDecision.success("trade_complete"));
        }
        return InteractionResult.SUCCESS;
    }

    public static boolean pacifiesDemon(final Player player, final Mob demon) {
        final boolean carried = player.getInventory().contains(stack ->
            stack.getItem() instanceof BeastSpeechCharmItem charm && charm.infernal
        );
        return carried && Math.floorMod(demon.tickCount + demon.getId(), 4) != 0;
    }

    private static void show(final Player player, final UtilityDecision decision) {
        if (!player.level().isClientSide()) {
            if ("cannot_understand".equals(decision.diagnostic())) {
                player.playSound(SoundEvents.NOTE_BLOCK_SNARE.value(), 1.0F, 1.0F);
            }
            final String messageKey = switch (decision.diagnostic()) {
                case "trade_complete" -> "message.warlockery.beast_speech.trade_complete";
                case "wrong_offering" -> "message.warlockery.beast_speech.wrong_offering";
                default -> "message.warlockery.beast_speech.no_voice";
            };
            player.sendOverlayMessage(Component.translatable(messageKey).withStyle(
                decision.success() ? ChatFormatting.GREEN : ChatFormatting.RED
            ));
        }
    }
}
