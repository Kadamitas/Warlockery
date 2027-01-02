package com.kadamitas.warlockery.block.trap;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class PlantMineGameTests {
    private PlantMineGameTests() {}

    private record Cover(String id, Item plant, Block soil) {}

    public static void disguisedMinesKeepPayloads(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var covers = List.of(new Cover("poppy", Items.POPPY, Blocks.DIRT),
            new Cover("dandelion", Items.DANDELION, Blocks.MYCELIUM),
            new Cover("dead_bush", Items.DEAD_BUSH, Blocks.SAND));
        int x = 3;
        for (Cover cover : covers) {
            int z = 4;
            for (PlantMinePayload payload : PlantMinePayload.values()) {
                if (!payload.isArmed()) continue;
                final String name = payload.getSerializedName();
                final String id = "plant_mine_" + cover.id() + "_" + name;
                final BlockPos pos = helper.absolutePos(new BlockPos(x, 5, z));
                level.setBlockAndUpdate(pos.below(2), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(pos.below(), cover.soil().defaultBlockState());
                final var bottle = new ItemStack(ModItems.ALL.get("brew_" + name).get());
                final var oldBottle = new ItemStack(ModItems.ALL.get("ingredient_brew_" + (name.equals("webs") ? "web" : name)).get());
                final var plate = new ItemStack(Items.STONE_PRESSURE_PLATE);
                final var input = CraftingInput.of(3, 2,
                    List.of(bottle, oldBottle, bottle, plate, new ItemStack(cover.plant()), plate));
                final var recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
                helper.assertTrue(recipe.isPresent(), "Missing " + id + " recipe");
                final var result = recipe.orElseThrow().value().assemble(input);
                helper.assertTrue(result.is(ModItems.ALL.get(id).get()) && result.getCount() == 4,
                    "Each matching recipe should produce four " + id);
                result.getItem().useOn(new UseOnContext(level, null, InteractionHand.MAIN_HAND, result,
                    new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false)));
                final var state = level.getBlockState(pos);
                helper.assertTrue(state.is(ModBlocks.ALL.get(id).get()) && state.getValue(PlantMineBlock.PAYLOAD) == payload,
                    "Using the crafted stack must place the correct armed mine on " + cover.soil() + " for " + id);
                helper.assertTrue(Block.getDrops(state, level, pos, null, null, ItemStack.EMPTY).isEmpty(), "A broken disguise must not refund a charge");
                level.removeBlock(pos.below(), false);
                helper.assertTrue(level.getBlockState(pos).isAir(), "Removing soil must break the disguise");
                z += 4;
            }
            x += 5;
        }
        helper.assertTrue(ModBlocks.ALL.get("plantmine").get().defaultBlockState()
            .getValue(PlantMineBlock.PAYLOAD) == PlantMinePayload.UNARMED, "The original hand-loaded mine stays empty");
        helper.succeed();
    }

    public static void preloadedMinesTriggerOnce(final GameTestHelper helper) {
        final var level = helper.getLevel();
        for (PlantMinePayload payload : PlantMinePayload.values()) {
            if (!payload.isArmed()) continue;
            final int index = payload.ordinal() - 1;
            final BlockPos local = new BlockPos(6 + (index % 2) * 15, 5, 6 + (index / 2) * 15);
            final BlockPos pos = helper.absolutePos(local);
            final var cow = helper.spawn(EntityTypes.COW, local);
            cow.setPos(Vec3.atBottomCenterOf(pos));
            for (BlockPos floor : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, -1, 2))) {
                level.setBlockAndUpdate(floor, Blocks.DIRT.defaultBlockState());
            }
            final String id = "plant_mine_poppy_" + payload.getSerializedName();
            final var mine = ModBlocks.ALL.get(id).get().defaultBlockState();
            level.setBlockAndUpdate(pos, mine);
            mine.entityInside(level, pos, cow, InsideBlockEffectApplier.NOOP, true);
            final var spent = level.getBlockState(pos);
            helper.assertTrue(!spent.is(mine.getBlock()), "Trigger must consume " + id);
            switch (payload) {
                case INK -> {
                    final var blindness = cow.getEffect(MobEffects.BLINDNESS);
                    helper.assertTrue(blindness != null && blindness.getDuration() == 400, "Ink direct hit must last 20 s");
                    cow.removeEffect(MobEffects.BLINDNESS);
                    mine.entityInside(level, pos, cow, InsideBlockEffectApplier.NOOP, true);
                    helper.assertTrue(!cow.hasEffect(MobEffects.BLINDNESS), "Stale collisions cannot spend ink twice");
                }
                case WEBS -> helper.assertTrue(spent.is(Blocks.COBWEB) && level.getBlockState(pos.above()).is(Blocks.COBWEB)
                    && level.getBlockState(pos.east()).is(Blocks.COBWEB) && cow.hasEffect(MobEffects.SLOWNESS),
                    "Webs must catch the victim, keep their center and still slow nearby creatures");
                case THORNS -> helper.assertTrue(level.getBlockState(pos.below()).is(Blocks.SAND) && spent.is(Blocks.CACTUS)
                    && level.getBlockState(pos.above(3)).is(Blocks.CACTUS), "Thorns should grow four blocks of cactus");
                case SPROUTING -> helper.assertTrue(spent.is(BlockTags.LOGS) && level.getBlockState(pos.above(9)).is(BlockTags.LOGS)
                    && cow.getY() >= pos.getY() + 10, "Sprouting should grow a ten-block branch and lift the victim");
                default -> throw new AssertionError(payload);
            }
        }
        helper.succeed();
    }
}
