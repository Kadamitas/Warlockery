package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.entity.DollShelfBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.transformation.SupernaturalAdvancement;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class SympatheticMagicGameTests {
    private SympatheticMagicGameTests() {}

    public static void vialsBindShelvedBloodLinksAndNeedles(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var shelfPos = new BlockPos(6, 4, 6);
        helper.setBlock(shelfPos, ModBlocks.ALL.get("doll_shelf").get());
        helper.runAfterDelay(2, () -> {
            final var shelf = helper.getBlockEntity(shelfPos, DollShelfBlockEntity.class);
            helper.assertTrue(shelf.requiresChunkTicket(), "a placed shelf already needs a ticket while empty");
            final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
            final var hand = InteractionHand.MAIN_HAND;
            player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(10, 4, 10))));
            final var vial = ModItems.ALL.get("sympathetic_vial").get();
            final var empties = new ItemStack(vial, 2);
            helper.assertValueEqual(empties.getMaxStackSize(), 16, "vial stack limit");
            player.setItemInHand(hand, empties);
            final var cow = helper.spawn(EntityTypes.COW, new BlockPos(12, 4, 10));
            vial.interactLivingEntity(empties, player, cow, hand);
            helper.assertTrue(empties.getCount() == 1 && SympatheticBinding.read(empties).isEmpty(),
                "a single sample leaves the rest of the vials empty");
            final var recipient = player.getInventory().getNonEquipmentItems().stream()
                .filter(stack -> stack.is(vial) && SympatheticBinding.read(stack).filter(b -> b.targets(cow)).isPresent())
                .findFirst().orElseThrow();
            final var bed = helper.absolutePos(new BlockPos(10, 4, 12));
            level.setBlockAndUpdate(bed.below(), Blocks.STONE.defaultBlockState());
            level.setBlock(bed, net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getValue(net.minecraft.resources.Identifier.parse("minecraft:red_bed")).defaultBlockState(), 2);
            player.setShiftKeyDown(true);
            helper.assertTrue(SympatheticVialItem.sampleBed(player, empties, bed)
                && SympatheticBinding.read(empties).filter(b -> b.targets(player)).isPresent(),
                "crouching at an unclaimed bed samples the collector");
            player.setShiftKeyDown(false);
            final var blood = new ItemStack(ModItems.ALL.get("blood_link_doll").get());
            final var link = craft(helper, List.of(empties, blood, recipient));
            helper.assertTrue(DollItem.isBoundTo(link, player) && DollItem.recipient(link).filter(b -> b.targets(cow)).isPresent(),
                "two samples bind the source and recipient in order");
            shelf.setItem(0, link);
            final var attacker = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(12, 4, 12));
            final float playerHealth = player.getHealth();
            final float cowHealth = cow.getHealth();
            player.damageCooldownTime = 0;
            player.hurtServer(level, player.damageSources().mobAttack(attacker), 6.0F);
            helper.assertTrue(player.getHealth() == playerHealth && cow.getHealth() == cowHealth - 6.0F,
                "a shelved link redirects the entire entity hit");
            helper.assertValueEqual(link.getDamageValue(), 66, "lookup wear in thousandths");

            final var needle = new ItemStack(ModItems.ALL.get("ingredient_bone_needle").get(), 2);
            final var hex = craft(helper, List.of(new ItemStack(ModItems.ALL.get("hexing_doll").get()), recipient));
            player.setItemInHand(hand, hex);
            player.setYRot(0);
            player.setXRot(0);
            player.getInventory().setItem(8, needle);
            helper.assertTrue(hex.getItem().use(level, player, hand).consumesAction() && player.isUsingItem(),
                "a vial-bound hex begins charging a shove");
            hex.getItem().releaseUsing(hex, level, player, 40);
            player.stopUsingItem();
            helper.assertTrue(cow.getDeltaMovement().dot(player.getLookAngle()) > 1.7, "two-second shove follows the gaze");
            cow.damageCooldownTime = 0;
            final float before = cow.getHealth();
            player.setShiftKeyDown(true);
            hex.getItem().releaseUsing(hex, level, player, 70);
            player.setShiftKeyDown(false);
            helper.assertTrue(cow.getHealth() == before - 0.5F && needle.getCount() == 1 && hex.getDamageValue() == 20,
                "a crouching release consumes one needle and charges ten wear");

            player.getInventory().setItem(8, ItemStack.EMPTY);
            player.setItemInHand(hand, needle);
            final var wool = helper.absolutePos(new BlockPos(11, 4, 10));
            final var use = new UseOnContext(player, hand, new BlockHitResult(Vec3.atCenterOf(wool), Direction.UP, wool, false));
            level.setBlockAndUpdate(wool, Blocks.WOOL.white().defaultBlockState());
            final var path = SupernaturalProgression.Path.VAMPIRE;
            helper.assertTrue(SupernaturalAdvancement.beginVampire(player), "vampire initiation");
            SupernaturalProgression.setLevel(player, path, 4);
            SupernaturalProgression.setResource(player, path, 124);
            needle.getItem().useOn(use);
            helper.assertTrue(level.getBlockState(wool).is(Blocks.WOOL.white()), "124 blood is insufficient");
            SupernaturalProgression.setResource(player, path, 125);
            needle.getItem().useOn(use);
            helper.assertTrue(level.getBlockState(wool).is(ModBlocks.ALL.get("bloodedwool").get())
                && SupernaturalProgression.resource(player, path) == 0 && needle.getCount() == 1,
                "white wool costs exactly 125 blood and keeps the needle");
            helper.succeed();
        });
    }

    private static ItemStack craft(final GameTestHelper helper, final List<ItemStack> ingredients) {
        final var level = helper.getLevel();
        final var input = CraftingInput.of(ingredients.size(), 1, ingredients);
        return level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
            .orElseThrow().value().assemble(input);
    }
}
