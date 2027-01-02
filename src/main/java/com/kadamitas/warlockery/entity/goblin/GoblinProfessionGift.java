package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.DropChances;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import org.jspecify.annotations.Nullable;

/** A free merchant takes one gift only when changing professions. */
public final class GoblinProfessionGift {
    private GoblinProfessionGift() { }

    /** Let the merchant handle an offered Mystic Branch before the focus starts casting. */
    public static boolean acceptsBranch(final LivingEntity target, final Player player) {
        return target instanceof AbstractGoblinMerchantEntity merchant
            && (merchant instanceof GoblinEntity || merchant instanceof HobgoblinEntity)
            && current(merchant) != GoblinProfession.SHAMAN && willing(merchant, player);
    }

    static InteractionResult offer(final AbstractGoblinMerchantEntity merchant, final Player player, final ItemStack gift) {
        if (gift.isEmpty() || player.isSecondaryUseActive()) return InteractionResult.PASS;
        final GoblinProfession next = profession(merchant, gift);
        if (next == null || next == current(merchant) || !willing(merchant, player)) return InteractionResult.PASS;
        if (!(merchant.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;

        final ItemStack held = merchant.getMainHandItem();
        final boolean workTool = merchant instanceof GoblinEntity
            ? held.is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS) : held.is(ItemTags.AXES);
        if (next == GoblinProfession.MINER && !held.isEmpty() && !workTool) {
            return InteractionResult.CONSUME.withoutItem();
        }

        if (merchant instanceof GoblinEntity goblin) GoblinEnclaveRuntime.cancelAction(goblin, level, "profession");
        if (merchant instanceof HobgoblinEntity traveler) HobgoblinJourneyRuntime.cancelJob(traveler, level, "profession");

        // A tool equipped by a player has a guaranteed drop. Never pay out default gear.
        if (workTool && (merchant.goblinProfession() == GoblinProfession.MINER || next == GoblinProfession.MINER)) {
            final boolean returnTool = merchant.getDropChances().isPreserved(EquipmentSlot.MAINHAND);
            merchant.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            merchant.setDropChance(EquipmentSlot.MAINHAND, DropChances.DEFAULT_EQUIPMENT_DROP_CHANCE);
            if (returnTool) merchant.spawnAtLocation(level, held);
        }

        merchant.setGoblinProfession(next);
        if (next == GoblinProfession.MINER) {
            merchant.equipToolSlot(gift.consumeAndReturn(1, player));
        } else {
            gift.consume(1, player);
        }
        merchant.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        return InteractionResult.SUCCESS;
    }

    private static GoblinProfession current(final AbstractGoblinMerchantEntity merchant) {
        return merchant.level().isClientSide() ? merchant.presentationProfession() : merchant.goblinProfession();
    }

    private static boolean willing(final AbstractGoblinMerchantEntity merchant, final Player player) {
        if (player.isSpectator() || player.isSecondaryUseActive() || !merchant.isAlive() || merchant.isBaby()
            || merchant.isTrading() || merchant.isWorshipping() || merchant.colony().assigned()
            || merchant.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.SERVITUDE_COLLARS)) return false;
        if (merchant.level().isClientSide()) return true;
        if (!merchant.safeToTrade() || merchant.canAttack(player) || CreatureBehaviorState.owner(merchant).isPresent()) {
            return false;
        }
        return !(merchant instanceof HobgoblinEntity traveler)
            || !HobgoblinJourneyRules.tradeRefused(traveler.journeyState().relationScore(player.getUUID()));
    }

    private static @Nullable GoblinProfession profession(final AbstractGoblinMerchantEntity merchant, final ItemStack gift) {
        if (gift.is(Items.COMPASS)) return GoblinProfession.PROSPECTOR;
        if (gift.is(ModItems.ALL.get("ingredient_delvealloyingot").get())) return GoblinProfession.SMITH;
        if (gift.is(ModItems.ALL.get("mysticbranch").get())) return GoblinProfession.SHAMAN;
        if (merchant instanceof GoblinEntity && gift.is(ModItems.ALL.get("delvealloypickaxe").get())
            || merchant instanceof HobgoblinEntity && gift.is(ModItems.ALL.get("delvealloyaxe").get())) {
            return GoblinProfession.MINER;
        }
        return null;
    }
}
