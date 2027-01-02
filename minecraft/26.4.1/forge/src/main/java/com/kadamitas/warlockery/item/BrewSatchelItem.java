package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.brew.BrewItem;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/** Pockets are displayed in gesture order but retain their saved compass positions. */
public final class BrewSatchelItem extends Item {
    private static final int[] CLOCKWISE = {1, 2, 5, 8, 7, 6, 3, 0};
    private static final Map<ServerPlayer, Draw> ACTIVE = new WeakHashMap<>();

    public BrewSatchelItem(final Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    static boolean throwable(final ItemStack stack) {
        return stack.is(WarlockeryTags.Items.BREWS) && stack.getItem() instanceof ProjectileItem
            && (!(stack.getItem() instanceof BrewItem brew) || brew.canThrowFromBag(stack));
    }

    static int direction(final float yaw, final float pitch) {
        final float dx = Mth.wrapDegrees(yaw);
        if (Math.abs(dx) >= 3.5F && Math.abs(pitch) >= 3.5F) {
            return (pitch < 0 ? 0 : 6) + (dx > 0 ? 2 : 0);
        }
        if (Math.abs(pitch) >= 7) return pitch < 0 ? 1 : 7;
        if (Math.abs(dx) >= 7) return dx > 0 ? 5 : 3;
        return -1;
    }

    private static SimpleContainer pockets(final ItemStack bag) {
        final SimpleContainer result = new SimpleContainer(9) {
            @Override
            public void setChanged() {
                super.setChanged();
                save(bag, this);
            }
        };
        bag.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(result.getItems());
        return result;
    }

    private static void save(final ItemStack bag, final SimpleContainer contents) {
        bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents.getItems()));
    }

    private static void unpackLegacy(final ServerPlayer player, final ItemStack bag) {
        final BundleContents bundle = bag.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle == null) return;
        final SimpleContainer contents = pockets(bag);
        final var old = bundle.itemCopies().iterator();
        for (int index : CLOCKWISE) {
            if (old.hasNext() && contents.getItem(index).isEmpty()) contents.setItem(index, old.next());
        }
        bag.remove(DataComponents.BUNDLE_CONTENTS);
        save(bag, contents);
        // A pre-upgrade bundle may hold more than eight distinct stacks.
        old.forEachRemaining(stack -> player.getInventory().placeItemBackInInventory(
            stack, net.minecraft.util.Prediction.SERVER_ONLY));
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack bag = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            ACTIVE.remove(server);
            unpackLegacy(server, bag);
            if (player.isShiftKeyDown()) {
                server.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
                    new BagMenu(id, inventory, hand, bag, pockets(bag)), bag.getHoverName()));
            } else {
                ACTIVE.put(server, new Draw(hand, player.getYRot(), player.getXRot(), -1));
            }
        }
        if (!player.isShiftKeyDown()) player.startUsingItem(hand);
        return InteractionResult.SUCCESS;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return 36_000;
    }

    private record Draw(InteractionHand hand, float yaw, float pitch, int slot) {}

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack bag, final int remaining) {
        if (!(user instanceof ServerPlayer player)) return;
        final Draw draw = ACTIVE.get(player);
        if (draw == null || draw.slot() >= 0 || player.getItemInHand(draw.hand()) != bag) return;
        final int slot = direction(player.getYRot() - draw.yaw(), player.getXRot() - draw.pitch());
        if (slot < 0) return;
        final ItemStack chosen = pockets(bag).getItem(slot);
        final boolean ready = throwable(chosen);
        ACTIVE.put(player, new Draw(draw.hand(), player.getYRot(), player.getXRot(), ready ? slot : -1));
        player.sendOverlayMessage(ready ? chosen.getHoverName() : Component.translatable(chosen.isEmpty()
            ? "message.warlockery.brew_satchel.empty" : "message.warlockery.brew_satchel.invalid"));
    }

    @Override
    public boolean releaseUsing(final ItemStack bag, final Level level, final LivingEntity user, final int remaining) {
        if (!(user instanceof ServerPlayer player)) return false;
        onUseTick(level, user, bag, remaining);
        final Draw draw = ACTIVE.remove(player);
        if (draw == null || player.isShiftKeyDown() || draw.slot() < 0
            || player.getItemInHand(draw.hand()) != bag || player.getUseItem() != bag) return false;
        final SimpleContainer contents = pockets(bag);
        final ItemStack chosen = contents.getItem(draw.slot());
        if (!throwable(chosen)) return false;
        final ItemStack brew = chosen.copyWithCount(1);
        final Projectile projectile = ((ProjectileItem) brew.getItem()).asProjectile(
            player.level(), player.getEyePosition().add(0, -0.1, 0), brew, player.getDirection());
        projectile.setOwner(player);
        Projectile.spawnProjectile(projectile, player.level(), brew, launched ->
            launched.shootFromRotation(player, player.getXRot(), player.getYRot(), -20.0F, 0.5F, 1.0F));
        if (!player.hasInfiniteMaterials()) {
            chosen.shrink(1);
            save(bag, contents);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS,
            0.5F, 0.8F + player.getRandom().nextFloat() * 0.4F);
        player.awardStat(Stats.ITEM_USED.get(this));
        return true;
    }

    // Up, down, right, left, up-right, down-left, up-left, down-right.
    private static final int[] DISPLAY_POCKETS = {1, 7, 5, 3, 2, 6, 0, 8, 4};

    static int pocketAt(final int slot) {
        return DISPLAY_POCKETS[slot];
    }

    private static final class BagMenu extends ChestMenu {
        private final ItemStack bag;
        private final InteractionHand hand;

        BagMenu(final int id, final Inventory inventory, final InteractionHand hand,
                final ItemStack bag, final SimpleContainer contents) {
            super(MenuType.GENERIC_9x1, id, inventory, contents, 1);
            this.bag = bag;
            this.hand = hand;
            for (int i = 0; i < 9; i++) {
                final boolean pocket = i < 8;
                final Slot original = slots.get(i);
                final Slot replacement = new Slot(contents, pocketAt(i), original.x, original.y, Slot.Section.CONTAINER) {
                    @Override
                    public boolean mayPlace(final ItemStack stack) {
                        return pocket && throwable(stack);
                    }

                    @Override
                    public boolean isActive() {
                        return pocket;
                    }
                };
                replacement.index = i;
                slots.set(i, replacement);
            }
        }

        @Override
        public boolean stillValid(final Player player) {
            return player.getItemInHand(hand) == bag && super.stillValid(player);
        }

        @Override
        public void clicked(final int index, final int button, final ContainerInput input, final Player player) {
            if (!stillValid(player) || index == 8
                || index >= 0 && index < slots.size() && slots.get(index).getItem() == bag
                || input == ContainerInput.SWAP && button == (hand == InteractionHand.OFF_HAND
                    ? 40 : player.getInventory().getSelectedSlot())) return;
            super.clicked(index, button, input, player);
        }

        @Override
        public ItemStack quickMoveStack(final Player player, final int index) {
            if (!stillValid(player) || index == 8 || index >= 9 && !throwable(slots.get(index).getItem())) return ItemStack.EMPTY;
            return super.quickMoveStack(player, index);
        }
    }
}
