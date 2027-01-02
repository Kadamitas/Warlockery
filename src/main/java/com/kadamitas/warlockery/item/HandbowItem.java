package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.WerewolfShape;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;

/** A single-shot pistol. Ordinary crossbows keep their own loading and multishot rules. */
public final class HandbowItem extends Item {
    private static final int DRAW = 72_000;
    private static final String PREFERRED = "PreferredBolt";
    private static final List<String> TIPS = List.of("stake", "anti_magic", "holy", "splitting", "silver");

    public HandbowItem(final Properties properties) {
        super(properties.durability(768).enchantable(1)
            .component(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY));
    }

    static ItemStack loaded(final ItemStack bow) {
        return bow.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY)
            .itemCopies().findFirst().orElse(ItemStack.EMPTY);
    }

    private static int index(final ItemStack bolt) {
        for (int i = 0; i < TIPS.size(); i++) {
            if (bolt.is(ModItems.ALL.get("ingredient_bolt_" + TIPS.get(i)).get())) return i;
        }
        return -1;
    }

    static ItemStack nextBolt(final Player player, final ItemStack bow) {
        final int current = index(loaded(bow));
        final int preferred = bow.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .copyTag().getIntOr(PREFERRED, 0);
        final int first = current < 0 ? Math.floorMod(preferred, TIPS.size()) : current + 1;
        final var inventory = player.getInventory();
        for (int offset = 0; offset < TIPS.size(); offset++) {
            final int n = (first + offset) % TIPS.size();
            if (n == current) break;
            final var tip = ModItems.ALL.get("ingredient_bolt_" + TIPS.get(n)).get();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                final var candidate = inventory.getItem(slot);
                if (candidate.is(tip)) return candidate;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (SupernaturalProgression.werewolfShape(player) != WerewolfShape.HUMAN
            || !player.isShiftKeyDown() && loaded(player.getItemInHand(hand)).isEmpty()) return InteractionResult.PASS;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack stack) { return ItemUseAnimation.BOW; }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) { return DRAW; }

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack stack, final int remaining) {
        final int elapsed = DRAW - remaining;
        if (level instanceof ServerLevel server && user instanceof Player player && player.isShiftKeyDown()
            && (elapsed == 5 || elapsed == 10 || elapsed == 15) && !nextBolt(player, stack).isEmpty()) {
            server.playSound(null, player.blockPosition(), SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.PLAYERS, 0.5F, 1.0F);
        }
    }

    @Override
    public boolean releaseUsing(final ItemStack bow, final Level level, final LivingEntity user, final int remaining) {
        if (!(level instanceof ServerLevel server) || !(user instanceof Player player)) return false;
        final int elapsed = DRAW - remaining;
        final var old = loaded(bow);
        if (player.isShiftKeyDown() && elapsed >= 10) {
            final ItemStack source = nextBolt(player, bow);
            if (source.isEmpty()) return false;
            final var bolt = source.copyWithCount(1);
            if (player.hasInfiniteMaterials()) {
                bolt.set(DataComponents.INTANGIBLE_PROJECTILE, net.minecraft.util.Unit.INSTANCE);
            } else {
                source.shrink(1);
                if (!old.isEmpty() && !old.has(DataComponents.INTANGIBLE_PROJECTILE)) {
                    player.getInventory().placeItemBackInInventory(old, Prediction.SERVER_ONLY);
                }
            }
            if (!old.isEmpty()) CustomData.update(DataComponents.CUSTOM_DATA, bow,
                tag -> tag.putInt(PREFERRED, index(bolt)));
            bow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(List.of(bolt)));
            server.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.PLAYERS, 1, 1);
            return true;
        }
        if (index(old) < 0 || !(old.getItem() instanceof ArrowItem tip)) return false;
        final var enchants = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        final boolean repeat = EnchantmentHelper.getItemEnchantmentLevel(enchants.getOrThrow(Enchantments.INFINITY), bow) > 0
            && server.getRandom().nextInt(4) == 0;
        final boolean draining = old.is(ModItems.ALL.get("ingredient_bolt_anti_magic").get());
        final var arrow = tip.createArrow(server, old, player, draining ? null : bow);
        if (repeat || player.hasInfiniteMaterials() || old.has(DataComponents.INTANGIBLE_PROJECTILE)) {
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        }
        final float pull = elapsed >= 20 ? 1.0F : (0.95F * 0.95F + 1.9F) / 3.0F;
        final var direction = player.getLookAngle();
        arrow.setCritArrow(elapsed >= 20);
        arrow.shoot(direction.x, direction.y, direction.z, 3.0F * pull, 1.0F);
        if (!server.addFreshEntity(arrow)) return false;
        if (!repeat) bow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
        bow.hurtAndBreak(2, player, player.getUsedItemHand().asEquipmentSlot());
        server.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1, 1);
        return true;
    }
}
