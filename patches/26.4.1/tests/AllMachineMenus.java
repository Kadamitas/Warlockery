package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.menu.MachineMenu;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModMenus;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.network.CommonListenerCookie;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class AllMachineMenus {
    public static void run(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player,
            CommonListenerCookie.createInitial(player.getGameProfile(), false));
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        GameTestMockPlayers.autoDisconnect(helper, player);
        var cases = Map.of("alchemical_oven", "alchemical_oven", "alchemical_oven_lit", "alchemical_oven",
            "distilleryidle", "distillery", "distilleryburning", "distillery", "brazier", "brazier",
            "cauldron", "cauldron", "kettle", "kettle", "silvervat", "silvervat", "spinningwheel", "spinningwheel");
        helper.assertTrue(cases.keySet().equals(MachineProfiles.blockIds()), "every machine block has a case");
        helper.assertTrue(ModMenus.MACHINES.size() == 7, "seven machine menu types");
        int i = 0;
        for (String id : cases.keySet().stream().sorted().toList()) {
            var relative = new BlockPos(++i, 1, 3);
            var pos = helper.absolutePos(relative);
            helper.setBlock(relative, ModBlocks.ALL.get(id).get());
            var state = level.getBlockState(pos);
            var machine = helper.getBlockEntity(relative, MagicMachineBlockEntity.class);
            player.setPos(Vec3.atCenterOf(pos.south()));
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false);
            var block = (MagicMachineBlock) state.getBlock();
            for (var hand : InteractionHand.values()) {
                player.setItemInHand(hand, ItemStack.EMPTY);
                helper.assertTrue(block.useItemOn(ItemStack.EMPTY, state, level, pos, player, hand, hit)
                    == InteractionResult.TRY_WITH_EMPTY_HAND, id + " delegates " + hand);
            }
            player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(player.containerMenu instanceof MachineMenu, id + " opens a machine menu");
            var menu = (MachineMenu) player.containerMenu;
            String kind = cases.get(id);
            helper.assertTrue(kind.equals(menu.kind()) && menu.getType() == ModMenus.MACHINES.get(kind).get(),
                id + " opens its own menu");
            var mirror = MachineMenu.client(kind, menu.containerId, player.getInventory());
            helper.assertTrue(menu.slots.size() == 45 && mirror.slots.size() == menu.slots.size(), id + " synced slots");
            for (int index = 0; index < 9; index++) {
                final boolean visible = menu.layout().slots().get(index).visible();
                for (var view : java.util.List.of(menu, mirror)) {
                    var slot = view.getSlot(index);
                    helper.assertTrue(slot.index == index && slot.getContainerSlot() == index, id + " stable slot " + index);
                    helper.assertTrue(slot.isActive() == visible, id + " active slot " + index);
                    if (!visible) {
                        var stone = new ItemStack(Items.STONE);
                        helper.assertTrue(!slot.mayPlace(stone) && !slot.mayPickup(player), id + " hidden access");
                        slot.set(stone);
                        helper.assertTrue(view.quickMoveStack(player, index).isEmpty()
                            && slot.getItem().is(Items.STONE), id + " hidden quick move");
                        slot.set(ItemStack.EMPTY);
                    }
                }
            }
            helper.assertTrue(menu.quickMoveStack(player, 0).isEmpty(), id + " empty quick move");
            player.closeContainer();
            MagicMachineBlockEntity.serverTick(level, pos, state, machine);
            helper.assertTrue(machine.isEmpty(), id + " stays empty after closing and ticking");
            System.out.println("MACHINE PASS " + id + " -> " + kind);
        }
        helper.succeed();
    }
}
