package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.trap.PlantMineBlock;
import com.kadamitas.warlockery.block.trap.PlantMinePayload;
import com.kadamitas.warlockery.magic.BranchDrawing;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class GarbGameTests {
    private GarbGameTests() {}

    private static ItemStack item(final String id) {
        return new ItemStack(ModItems.ALL.get(id).get());
    }

    private static ItemStack craft(final GameTestHelper helper, final int width, final ItemStack... stacks) {
        final var level = helper.getLevel();
        final var input = CraftingInput.of(width, stacks.length / width, List.of(stacks));
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
            .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    private static void checkRepair(final GameTestHelper helper, final ItemStack worn, final int cost) {
        final var leather = item("ingredient_impregnated_leather");
        final var expected = worn.copy();
        expected.setDamageValue(0);
        final var empty = ItemStack.EMPTY;
        final var fourth = cost == 4 ? leather : empty;
        final var grid = CraftingInput.of(3, 3, List.of(leather, empty, leather, empty, worn, empty, fourth, empty, leather));
        final var level = helper.getLevel();
        final var recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value();
        final var display = (ShapelessCraftingRecipeDisplay) recipe.display().getFirst();
        final var context = SlotDisplayContext.fromLevel(level);
        helper.assertTrue(display.ingredients().size() == cost + 1
            && display.ingredients().stream().filter(slot -> slot.resolveForStacks(context).stream()
                .anyMatch(candidate -> candidate.is(leather.getItem()))).count() == cost,
            "recipe book shows exactly " + cost + " leather slots for " + worn.getItem());
        final var result = recipe.assemble(grid);
        helper.assertTrue(result.getCount() == 1 && ItemStack.isSameItemSameComponents(result, expected)
            && worn.isDamaged(), "repair only resets wear and consumes exactly " + cost + " slots for " + worn.getItem());
        helper.assertTrue(craft(helper, 2, worn, leather.copyWithCount(cost)).isEmpty()
            && craft(helper, 3, leather, leather, worn, fourth, empty, empty).isEmpty()
            && craft(helper, 3, leather, leather, worn, fourth, leather, leather).isEmpty(),
            "stacking, missing or extra leather cannot repair " + worn.getItem());
    }

    public static void repairAndDyeClothing(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var basin = helper.absolutePos(new BlockPos(4, 2, 4));
        final var hit = new BlockHitResult(Vec3.atCenterOf(basin), Direction.UP, basin, false);
        player.setPos(Vec3.atBottomCenterOf(basin.west(2)));
        final var blue = new ItemStack(Items.DYE.pick(DyeColor.BLUE));
        final var red = new ItemStack(Items.DYE.pick(DyeColor.RED));
        for (final var id : List.of("warlockhat", "warlockrobe", "necromancerrobe", "bitingbelt", "barkbelt",
            "iceslippers", "seepingshoes", "vampirehat", "vampirecoat", "vampirelegs", "vampireboots",
            "vampirecoat_female", "vampirelegs_kilt", "vampirehelmet", "vampirechaincoat", "vampirechaincoat_female",
            "ruby_slippers", "hedge_crones_hat")) {
            final var garment = id.equals("bitingbelt")
                ? craft(helper, 2, item(id), PotionContents.createItemStack(Items.POTION, Potions.POISON)) : item(id);
            helper.assertTrue(garment.isDamageableItem(), "expected wearable item " + id);
            if (id.endsWith("belt") || id.endsWith("slippers") || id.equals("seepingshoes")) {
                final var outfit = garment.get(DataComponents.EQUIPPABLE).assetId().orElseThrow().identifier();
                helper.assertTrue(outfit.toString().equals("warlockery:" + id), "original worn color on " + id);
            }
            garment.setDamageValue(garment.getMaxDamage() - 1);
            garment.set(DataComponents.CUSTOM_NAME, Component.literal("Wardrobe"));
            garment.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.UNBREAKING), 1);
            final var dyed = craft(helper, 2, blue, garment);
            if (id.equals("ruby_slippers") || id.equals("hedge_crones_hat")) {
                helper.assertTrue(dyed.isEmpty(), "the fixed color stays unchanged on " + id);
                checkRepair(helper, garment, 3);
                continue;
            }
            final var recolored = craft(helper, 2, dyed, red);
            final var color = dyed.get(DataComponents.DYED_COLOR);
            helper.assertTrue(color != null && !garment.has(DataComponents.DYED_COLOR)
                && recolored.has(DataComponents.DYED_COLOR) && !color.equals(recolored.get(DataComponents.DYED_COLOR)),
                "dye a copy and blend a second color into " + id);
            if (!id.startsWith("vampire")) {
                checkRepair(helper, recolored, id.endsWith("belt") || id.endsWith("robe") ? 4 : 3);
            }
            level.setBlockAndUpdate(basin, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 2));
            player.setItemInHand(InteractionHand.MAIN_HAND, recolored);
            level.getBlockState(basin).useItemOn(recolored, level, player, InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(ItemStack.isSameItemSameComponents(player.getMainHandItem(), garment)
                && level.getBlockState(basin).getValue(LayeredCauldronBlock.LEVEL) == 1,
                "washing removes only the dye and uses one water level for " + id);
        }
        helper.succeed();
    }

    private static ItemStack harvest(final GameTestHelper helper, final ServerPlayer player, final BlockPos pos,
        final BlockState state, final int wear) {
        final var level = helper.getLevel();
        final var boline = player.getMainHandItem();
        final int before = boline.getDamageValue();
        level.setBlockAndUpdate(pos, state);
        helper.assertTrue(player.gameMode.destroyBlock(pos) && level.getBlockState(pos).isAir(),
            "survival player harvests " + state);
        final var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(0.2));
        helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1
            && drops.getFirst().getItem().is(state.getBlock().asItem()), "one intact drop from " + state);
        helper.assertTrue(boline.getDamageValue() == before + wear, "expected " + wear + " wear for " + state);
        final var result = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        return result;
    }

    public static void bolineHarvestsWebsAndLeaves(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var pos = helper.absolutePos(new BlockPos(5, 3, 5));
        player.setPos(Vec3.atBottomCenterOf(pos.west(2)));
        level.setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
        final var boline = item("boline");
        player.setItemInHand(InteractionHand.MAIN_HAND, boline);
        final var web = Blocks.COBWEB.defaultBlockState();
        final var leaves = Blocks.OAK_LEAVES.defaultBlockState();
        final var wool = Blocks.WOOL.pick(DyeColor.WHITE).defaultBlockState();
        final var mine = ModBlocks.ALL.get("plant_mine_poppy_ink").get().defaultBlockState();
        helper.assertTrue(boline.getDestroySpeed(web) == 15.0F && boline.getDestroySpeed(leaves) == 15.0F
            && boline.getDestroySpeed(ModBlocks.ALL.get("web").get().defaultBlockState()) == 15.0F
            && boline.getDestroySpeed(wool) == 5.0F && boline.getDestroySpeed(mine) == 5.0F,
            "a Boline cuts webs and leaves at 15, wool and trapped plants at 5");
        final var sword = new ItemStack(Items.IRON_SWORD);
        helper.assertTrue(Block.getDrops(web, level, pos, null, player, sword).getFirst().is(Items.STRING)
            && Block.getDrops(mine, level, pos, null, player, sword).isEmpty(),
            "ordinary swords still cut string and cannot reclaim disguised mines");
        harvest(helper, player, pos, web, 0);
        harvest(helper, player, pos, leaves, 1);
        harvest(helper, player, pos, ModBlocks.ALL.get("alder_leaves").get().defaultBlockState(), 1);
        harvest(helper, player, pos, Blocks.FERN.defaultBlockState(), 1);
        harvest(helper, player, pos, wool, 2);
        harvest(helper, player, pos, mine, 2);
        final var loaded = ModBlocks.ALL.get("plantmine").get().defaultBlockState()
            .setValue(PlantMineBlock.PAYLOAD, PlantMinePayload.WEBS);
        final var recovered = harvest(helper, player, pos, loaded, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, recovered);
        recovered.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false)));
        helper.assertTrue(level.getBlockState(pos).equals(loaded), "replanting keeps the hand-loaded web charge");
        helper.succeed();
    }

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
