package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.ritual.hex.HexKind;
import com.kadamitas.warlockery.ritual.hex.HexRuntime;
import com.kadamitas.warlockery.ritual.hex.HexState;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class HexMetalRitualGameTests {
    private HexMetalRitualGameTests() {
    }

    public static void heatMetalRitualTargetReachesThePersistentHex(final GameTestHelper helper) {
        final Zombie victim = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(1, 1, 1));
        victim.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));

        HexBehavior.require("heat_metal").apply(victim, 400);

        helper.assertTrue(
            HexState.isActive(victim, HexKind.HEAT_METAL),
            "the heat_metal ritual target must reach HexKind.HEAT_METAL, not a fallback status effect"
        );
        helper.succeed();
    }

    public static void heatMetalCureRitualClearsTheHex(final GameTestHelper helper) {
        final Zombie victim = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(1, 1, 1));
        victim.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        HexRuntime.apply(victim, HexKind.HEAT_METAL, 4_000);
        helper.assertTrue(HexState.isActive(victim, HexKind.HEAT_METAL), "heat metal must begin active");

        HexBehavior.require("heat_metal").remove(victim);

        helper.assertFalse(
            HexState.isActive(victim, HexKind.HEAT_METAL),
            "the cure_heat_metal cleanse target must clear the persistent hex"
        );
        helper.succeed();
    }
}
