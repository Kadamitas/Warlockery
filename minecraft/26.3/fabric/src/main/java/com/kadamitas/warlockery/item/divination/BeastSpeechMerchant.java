package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.jspecify.annotations.Nullable;

/** Per-customer prices over a mob's saved stock. A purchase invalidates other customers' stale menus. */
final class BeastSpeechMerchant implements Merchant {
    private static final String STOCK = "WarlockeryBeastSpeechStock";
    private final Mob mob;
    private final InteractionHand hand;
    private final ItemStack discountCharm;
    private final MerchantOffers offers;
    private @Nullable Player customer;
    private @Nullable Tag snapshot;

    private BeastSpeechMerchant(final Mob mob, final ServerPlayer player, final InteractionHand hand,
                                final boolean demon, final boolean discounted) {
        this.mob = mob;
        this.hand = hand;
        this.customer = player;
        this.discountCharm = discounted ? player.getItemInHand(hand) : ItemStack.EMPTY;
        final CompoundTag data = data();
        this.offers = data.read(STOCK, MerchantOffers.CODEC, mob.registryAccess().createSerializationContext(NbtOps.INSTANCE))
            .orElseGet(() -> demon ? BeastSpeechOffers.demon(mob) : BeastSpeechOffers.animal(mob));
        if (!data.contains(STOCK)) save();
        snapshot = data.get(STOCK);
        if (discounted) offers.forEach(BeastSpeechOffers::discount);
    }

    private CompoundTag data() {
        return WarlockeryEntityData.get(mob);
    }

    private void save() {
        final MerchantOffers base = offers.copy();
        base.forEach(MerchantOffer::resetSpecialPriceDiff);
        data().store(STOCK, MerchantOffers.CODEC, mob.registryAccess().createSerializationContext(NbtOps.INSTANCE), base);
        snapshot = data().get(STOCK);
    }

    static boolean open(final Mob mob, final ServerPlayer player, final InteractionHand hand,
                        final boolean demon, final boolean discounted) {
        final BeastSpeechMerchant trader = new BeastSpeechMerchant(mob, player, hand, demon, discounted);
        if (trader.offers.isEmpty()) return false;
        final var id = player.openMenu(new SimpleMenuProvider((containerId, inventory, viewer) ->
            new MerchantMenu(containerId, inventory, trader) {
                @Override
                public ItemStack quickMoveStack(final Player actor, final int slotIndex) {
                    if (slotIndex != 2) return super.quickMoveStack(actor, slotIndex);
                    // Vanilla casts a server-side merchant to Entity when playing the shift-trade sound.
                    // This merchant is a menu adapter. Play the sound on the actual mob in notifyTrade.
                    final var result = getSlot(slotIndex);
                    if (!stillValid(actor) || !result.hasItem() || !result.mayPickup(actor)) return ItemStack.EMPTY;
                    final ItemStack stack = result.getItem();
                    final ItemStack before = stack.copy();
                    if (!moveItemStackTo(stack, 3, 39, true)) return ItemStack.EMPTY;
                    result.onQuickCraft(stack, before);
                    if (stack.isEmpty()) result.setByPlayer(ItemStack.EMPTY);
                    else result.setChanged();
                    result.onTake(actor, stack);
                    return before;
                }
            }, mob.getDisplayName()));
        if (id.isEmpty()) return false;
        mob.playAmbientSound();
        player.sendMerchantOffers(id.getAsInt(), trader.offers, 0, 0, false, false);
        return true;
    }

    @Override
    public boolean stillValid(final Player player) {
        return player == customer && mob.isAlive() && mob.level() == player.level() && mob.distanceToSqr(player) <= 64
            && snapshot == data().get(STOCK)
            && (discountCharm == ItemStack.EMPTY || !discountCharm.isEmpty() && player.getItemInHand(hand) == discountCharm);
    }

    @Override
    public void notifyTrade(final MerchantOffer offer) {
        offer.increaseUses();
        save();
        if (!discountCharm.isEmpty() && customer instanceof ServerPlayer buyer) {
            discountCharm.hurtAndBreak(BeastSpeechRules.DEMON_TRADE_WEAR, buyer.level(), buyer, _ -> {});
            if (discountCharm.isEmpty()) offers.forEach(MerchantOffer::setToOutOfStock);
        }
        mob.playAmbientSound();
    }

    @Override public @Nullable Player getTradingPlayer() { return customer; }
    @Override public void setTradingPlayer(final @Nullable Player player) { customer = player; }
    @Override public MerchantOffers getOffers() { return offers; }
    @Override public void overrideOffers(final MerchantOffers replacement) {}
    @Override public void notifyTradeUpdated(final ItemStack itemStack) {}
    @Override public int getVillagerXp() { return 0; }
    @Override public void overrideXp(final int xp) {}
    @Override public boolean showProgressBar() { return false; }
    @Override public SoundEvent getNotifyTradeSound() { return SoundEvents.VILLAGER_YES; }
    @Override public boolean isClientSide() { return false; }
}
