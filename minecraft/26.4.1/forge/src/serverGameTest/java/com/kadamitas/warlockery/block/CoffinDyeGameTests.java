package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.CoffinBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.CommonColors;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class CoffinDyeGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private CoffinDyeGameTests() {}

    public static void liningSurvivesPlacement(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var foot = helper.absolutePos(new BlockPos(5, 2, 4));
        checkCoffin(helper, player, foot, "coffin", false);
        checkCoffin(helper, player, foot.south(5), "coffinblock", true);

        final var single = foot.south(2);
        helper.getLevel().setBlockAndUpdate(single, ModBlocks.ALL.get("coffinblock").get().defaultBlockState());
        player.setGameMode(GameType.CREATIVE);
        player.setPos(Vec3.atBottomCenterOf(single.west()));
        final var dye = new ItemStack(Items.DYE.pick(DyeColor.BLUE));
        apply(player, single, dye);
        helper.assertTrue(dye.getCount() == 1 && helper.getLevel().getBlockEntity(single) instanceof CoffinBlockEntity old
            && old.liningColor() == (CommonColors.TEXTURE_TINT_COLORS.pick(DyeColor.BLUE) & 0xFFFFFF),
            "a compact coffin accepts creative dye without a second half or item cost");
        helper.succeed();
    }

    private static void checkCoffin(final GameTestHelper helper, final ServerPlayer player,
                                    final BlockPos foot, final String id, final boolean open) {
        final var level = helper.getLevel();
        final var head = foot.east();
        level.setBlockAndUpdate(foot.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(head.below(), Blocks.STONE.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(foot.west()));
        player.setYRot(Direction.EAST.toYRot());

        final var plain = new ItemStack(ModItems.ALL.get(id).get());
        final var input = CraftingInput.of(3, 1, List.of(plain,
            new ItemStack(Items.DYE.pick(DyeColor.RED)), new ItemStack(Items.DYE.pick(DyeColor.BLUE))));
        final var recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
        helper.assertTrue(recipe.isPresent(), id + " accepts dyes in the crafting grid");
        final var mixed = recipe.orElseThrow().value().assemble(input);
        final var tint = mixed.get(DataComponents.DYED_COLOR);
        helper.assertTrue(mixed.is(plain.getItem()) && tint != null && !plain.has(DataComponents.DYED_COLOR),
            "crafting colors a copy of " + id);
        place(helper, player, foot, mixed);
        int rgb = tint.rgb();
        checkBoth(helper, foot, open, rgb);

        for (final var color : DyeColor.values()) {
            final var dye = new ItemStack(Items.DYE.pick(color), 2);
            final boolean fromHead = color.ordinal() % 2 == 0;
            apply(player, fromHead ? head : foot, dye);
            helper.assertTrue(dye.getCount() == 1 && !player.isSleeping(), id + " uses one " + color + " dye");
            rgb = CommonColors.TEXTURE_TINT_COLORS.pick(color) & 0xFFFFFF;
            checkBoth(helper, foot, open, rgb);
            apply(player, fromHead ? foot : head, dye);
            helper.assertTrue(dye.getCount() == 1 && !player.isSleeping(), "matching " + color + " dye is free");
            checkBoth(helper, foot, open, rgb);
        }

        final var expected = plain.copy();
        expected.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
        for (final var pos : List.of(foot, head)) {
            final var state = level.getBlockState(pos);
            final var coffin = (CoffinBlockEntity) level.getBlockEntity(pos);
            final var saved = coffin.saveWithFullMetadata(level.registryAccess());
            helper.assertTrue(BlockEntity.loadStatic(pos, state, saved, level.registryAccess()) instanceof CoffinBlockEntity copy
                && copy.liningColor() == rgb, "both halves of " + id + " save their color");
            final var synced = new CoffinBlockEntity(pos, state);
            synced.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING,
                level.registryAccess(), coffin.getUpdatePacket().getTag()));
            helper.assertTrue(synced.liningColor() == rgb, "the update packet carries the " + id + " lining");
            helper.assertTrue(ItemStack.isSameItemSameComponents(expected, state.getCloneItemStack(level, pos, false)),
                "pick-block from either half preserves the dyed " + id);
        }

        player.setItemInHand(HAND, ItemStack.EMPTY);
        player.gameMode.destroyBlock(open ? head : foot);
        final var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(foot).inflate(2));
        helper.assertTrue(level.isEmptyBlock(foot) && level.isEmptyBlock(head) && drops.size() == 1
            && drops.getFirst().getItem().getCount() == 1
            && ItemStack.isSameItemSameComponents(expected, drops.getFirst().getItem()),
            "breaking the dyed " + id + " returns one matching item");
        final var recovered = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        place(helper, player, foot, recovered);
        checkBoth(helper, foot, open, rgb);

        final var cauldron = foot.north();
        level.setBlockAndUpdate(cauldron, Blocks.WATER_CAULDRON.defaultBlockState());
        apply(player, cauldron, level.getBlockState(head).getCloneItemStack(level, head, false));
        helper.assertTrue(ItemStack.isSameItemSameComponents(plain, player.getMainHandItem()),
            "a cauldron washes the lining back to the original " + id);
    }

    private static void checkBoth(final GameTestHelper helper, final BlockPos foot, final boolean open, final int rgb) {
        final var level = helper.getLevel();
        for (final var pos : List.of(foot, foot.east())) {
            helper.assertTrue(level.getBlockEntity(pos) instanceof CoffinBlockEntity coffin && coffin.liningColor() == rgb
                && level.getBlockState(pos).getValue(BlockStateProperties.OPEN) == open
                && !level.getBlockState(pos).getValue(BlockStateProperties.OCCUPIED),
                "both halves must have color " + rgb + " and keep their lid state at " + pos);
        }
    }

    private static void place(final GameTestHelper helper, final ServerPlayer player, final BlockPos pos, final ItemStack item) {
        player.setItemInHand(HAND, item);
        player.gameMode.useItemOn(player, player.level(), item, HAND,
            new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false));
        helper.assertTrue(item.isEmpty(), "placement consumes the colored coffin");
    }

    private static void apply(final ServerPlayer player, final BlockPos pos, final ItemStack item) {
        player.setItemInHand(HAND, item);
        player.gameMode.useItemOn(player, player.level(), item, HAND,
            new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }
}
