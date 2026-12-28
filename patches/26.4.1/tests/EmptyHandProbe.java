package com.kadamitas.warlockery.entity.court;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class EmptyHandProbe {
    public static void main(String[] args) throws Exception {
        var constructor = SpouseCookingMachine.class.getDeclaredConstructor(BlockEntity.class);
        constructor.setAccessible(true);
        var machine = constructor.newInstance((BlockEntity) null);
        // Missing world and machine are sentinels. Empty input must return before either is used.
        boolean accepted = switch (args[0]) {
            case "availableFor" -> machine.availableFor(null, ItemStack.EMPTY);
            case "insertOne" -> machine.insertOne(null, ItemStack.EMPTY);
            default -> throw new AssertionError(args[0]);
        };
        if (accepted) throw new AssertionError("Accepted empty input");
        System.out.println(args[0] + " rejected empty input before any machine or world access.");
    }
}