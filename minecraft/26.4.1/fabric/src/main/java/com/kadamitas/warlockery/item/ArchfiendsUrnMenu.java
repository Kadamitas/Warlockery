package com.kadamitas.warlockery.item;

import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The four seals use the top, bottom, right and left sockets of a vanilla three-by-three screen. */
final class ArchfiendsUrnMenu extends DispenserMenu {
    private static final List<Integer> SOCKETS = List.of(1, 7, 5, 3);
    private final ItemStack urn;
    private final InteractionHand hand;

    ArchfiendsUrnMenu(final int id, final Inventory inventory, final InteractionHand hand, final ItemStack urn) {
        super(id, inventory, new Sockets(inventory.player, hand, urn));
        this.urn = urn;
        this.hand = hand;
    }

    private static final class Sockets extends SimpleContainer {
        private final Player owner;
        private final InteractionHand hand;
        private final ItemStack urn;
        private final List<Integer> open;

        Sockets(final Player owner, final InteractionHand hand, final ItemStack urn) {
            super(9);
            this.owner = owner;
            this.hand = hand;
            this.urn = urn;
            final List<ItemStack> bottles = ArchfiendsUrnState.read(urn);
            open = SOCKETS.subList(0, bottles.size());
            for (int i = 0; i < getContainerSize(); i++) {
                final int index = open.indexOf(i);
                getItems().set(i, index < 0 ? new ItemStack(Items.STAINED_GLASS_PANE.black()) : bottles.get(index));
            }
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean stillValid(final Player player) {
            return player == owner && player.isAlive() && player.getItemInHand(hand) == urn;
        }

        @Override
        public void setChanged() {
            if (stillValid(owner)) {
                ArchfiendsUrnState.write(urn, open.stream().map(this::getItem).toList());
                owner.getInventory().setChanged();
            }
        }
    }

    @Override
    protected void add3x3GridSlots(final Container grid, final int left, final int top) {
        for (int i = 0; i < 9; i++) {
            final boolean socket = ((Sockets) grid).open.contains(i);
            addSlot(new Slot(grid, i, left + i % 3 * 18, top + i / 3 * 18, Slot.Section.CONTAINER) {
                @Override
                public boolean mayPlace(final ItemStack stack) {
                    return socket && ArchfiendsUrnState.accepts(stack);
                }

                @Override
                public boolean mayPickup(final Player player) {
                    return socket;
                }
            });
        }
    }

    @Override
    public ItemStack quickMoveStack(final Player player, final int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        final Slot source = getSlot(index);
        final ItemStack stack = source.getItem();
        if (stack.isEmpty() || stack == urn || !source.mayPickup(player)) return ItemStack.EMPTY;
        if (index < 9) return super.quickMoveStack(player, index);
        if (!ArchfiendsUrnState.accepts(stack)) return ItemStack.EMPTY;
        for (int socket : SOCKETS) {
            if (!getSlot(socket).hasItem() && getSlot(socket).mayPlace(stack)) {
                final ItemStack previous = stack.copy();
                getSlot(socket).setByPlayer(stack.split(1));
                source.setChanged();
                return previous;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void clicked(final int index, final int button, final ContainerInput action, final Player player) {
        if (!stillValid(player) || index >= 0 && index < slots.size() && getSlot(index).getItem() == urn) return;
        final int held = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : Inventory.SLOT_OFFHAND;
        if (action == ContainerInput.SWAP && button == held) return;
        super.clicked(index, button, action, player);
    }
}
