package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.magic.BranchDrawing;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class GarbGameTests {
    private GarbGameTests() {}

    private static ItemStack restoredGear(final GameTestHelper helper, final String oldId, final String id) {
        final var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        final var expected = new ItemStack(ModItems.ALL.get(id).get());
        expected.setDamageValue(3);
        final var saved = (CompoundTag) ItemStack.CODEC.encodeStart(ops, expected).getOrThrow();
        saved.putString("id", "warlockery:" + oldId);
        final var loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
        helper.assertTrue(ItemStack.isSameItemSameComponents(loaded, expected) && loaded.getDamageValue() == 3,
            "old " + oldId + " restores the right gear with its wear");
        final var updated = (CompoundTag) ItemStack.CODEC.encodeStart(ops, loaded).getOrThrow();
        helper.assertTrue(updated.getStringOr("id", "").equals("warlockery:" + id), "write the current ID for " + id);
        return loaded;
    }

    public static void robesPreventHostileTargetAcquisition(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3))));
        final var creeper = helper.spawn(EntityTypes.CREEPER, new BlockPos(24, 2, 3));
        final var skeleton = helper.spawn(EntityTypes.SKELETON, new BlockPos(3, 2, 24));
        player.setItemSlot(EquipmentSlot.HEAD, restoredGear(helper, "witchhat", "warlockhat"));
        creeper.setTarget(player);
        helper.assertTrue(creeper.getTarget() == player, "the hat alone does not block initial targeting");
        creeper.setTarget(null);
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.CHEST, restoredGear(helper, "witchrobe", "warlockrobe"));
        creeper.setTarget(player);
        skeleton.setTarget(player);
        helper.assertTrue(creeper.getTarget() == null && skeleton.getTarget() == player,
            "Warlock Robes immediately reject Creepers only, even outside the periodic sweep");
        skeleton.setTarget(null);
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.ALL.get("necromancerrobe").get()));
        skeleton.setTarget(player);
        creeper.setTarget(player);
        helper.assertTrue(skeleton.getTarget() == null && creeper.getTarget() == player,
            "Necromancer Robes immediately reject undead only");
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        skeleton.setTarget(player);
        helper.assertTrue(skeleton.getTarget() == player, "taking off the robe allows targeting again");
        helper.succeed();
    }

    public static void drawnCaneGuardsWithoutSpearRetaliation(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(8, 2, 8))));
        final ItemStack cane = new ItemStack(ModItems.ALL.get("canesword").get());
        player.setItemInHand(InteractionHand.MAIN_HAND, cane);
        helper.assertTrue(cane.getMaxDamage() == ToolMaterial.DIAMOND.durability()
            && CaneSwordItem.attackDamage(false) == 2.0 && CaneSwordItem.attackDamage(true) == 8.0,
            "restore the sheathed and drawn attack modifiers and diamond durability");
        helper.assertTrue(CaneSwordItem.movementSpeed(false, 1.0) > 1.14 && CaneSwordItem.movementSpeed(true, 1.0) == 1.0,
            "the movement bonus still belongs to the sheathed cane");
        player.setShiftKeyDown(true);
        cane.use(level, player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        cane.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.isUsingItem() && cane.getUseAnimation() == ItemUseAnimation.BLOCK
            && cane.getUseDuration(player) == 72_000, "a drawn blade guards while held");
        helper.assertTrue(BranchDrawing.guardedDamage(player, player.damageSources().magic(), 9.0F) == 9.0F,
            "armor-bypassing damage is unaffected");
        final var attacker = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(9, 2, 8));
        final var hit = level.getDifficulty() == Difficulty.PEACEFUL
            ? level.damageSources().cactus() : level.damageSources().mobAttack(attacker);
        final float incoming = switch (level.getDifficulty()) {
            case EASY -> 5.5F;
            case HARD -> 13.5F;
            default -> 9.0F;
        };
        final float before = player.getHealth();
        helper.assertTrue(player.hurtServer(level, hit, 9.0F)
            && before - player.getHealth() == (incoming + 1.0F) * 0.5F, "the active guard softens an ordinary hit once");
        helper.assertTrue(level.getEntitiesOfClass(Wolf.class, player.getBoundingBox().inflate(2)).isEmpty(),
            "the cane does not summon a retaliating wolf");
        player.stopUsingItem();
        helper.assertTrue(BranchDrawing.guardedDamage(player, hit, 9.0F) == 9.0F, "releasing the guard restores full damage");
        helper.succeed();
    }
}
