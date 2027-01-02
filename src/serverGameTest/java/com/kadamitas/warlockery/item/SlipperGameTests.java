package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

public final class SlipperGameTests {
    private SlipperGameTests() {}

    public static void icySlippersFreezeFootprintAndActivatePlate(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var slippers = new ItemStack(ModItems.ALL.get("iceslippers").get());
        final var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        helper.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(
            enchantments.getOrThrow(Enchantments.FROST_WALKER), slippers) == 2, "keep Frost Walker II");
        final BlockPos shore = helper.absolutePos(new BlockPos(8, 3, 8));
        player.setPos(Vec3.atBottomCenterOf(shore.above()));
        player.setOnGround(false);
        player.setItemSlot(EquipmentSlot.FEET, slippers);
        level.setBlockAndUpdate(shore, Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(shore.east(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 4));
        level.setBlockAndUpdate(shore.south(), Blocks.FROSTED_ICE.defaultBlockState());
        level.setBlockAndUpdate(shore.west(), Blocks.FROSTED_ICE.defaultBlockState());
        final var slab = Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        level.setBlockAndUpdate(shore.south().east(), slab);
        EquipmentSetEffects.tick(player);
        for (final BlockPos pos : List.of(shore, shore.east(), shore.south())) {
            helper.assertTrue(level.getBlockState(pos).is(Blocks.ICE), "solid ice at " + pos);
        }
        helper.assertTrue(level.getBlockState(shore.west()).is(Blocks.FROSTED_ICE), "outer frost stays temporary");
        helper.assertTrue(level.getBlockState(shore.south().east()) == slab, "preserve waterlogged blocks");
        helper.assertTrue(slippers.getDamageValue() == 0, "water never wears the slippers");

        final BlockPos lava = shore.south(6);
        player.setPos(Vec3.atBottomCenterOf(lava.above()));
        level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
        level.setBlockAndUpdate(lava.east(), Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 3));
        player.setGameMode(GameType.ADVENTURE);
        EquipmentSetEffects.tick(player);
        helper.assertTrue(level.getBlockState(lava).is(Blocks.LAVA) && level.getBlockState(lava.east()).is(Blocks.LAVA),
            "cannot harden lava without build permission");
        player.setGameMode(GameType.SURVIVAL);
        EquipmentSetEffects.tick(player);
        helper.assertTrue(level.getBlockState(lava).is(Blocks.OBSIDIAN)
            && level.getBlockState(lava.east()).is(Blocks.OBSIDIAN), "source and flowing lava become obsidian");
        helper.assertTrue(slippers.getDamageValue() == 0, "lava conversion never wears the slippers");

        final BlockPos plate = new BlockPos(19, 4, 8);
        helper.setBlock(plate.below(), Blocks.STONE);
        helper.setBlock(plate.above(3), Blocks.STONE);
        helper.setBlock(plate, ModBlocks.ALL.get("icepressureplate").get());
        final var mob = helper.spawn(EntityTypes.ZOMBIE, plate);
        mob.setNoAi(true);
        mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        helper.runAfterDelay(3, () -> {
            helper.assertFalse(helper.getBlockState(plate).getValue(BlockStateProperties.POWERED),
                "ordinary boots cannot trigger the plate");
            mob.setItemSlot(EquipmentSlot.FEET, slippers.copy());
            helper.succeedWhen(() -> helper.assertTrue(helper.getBlockState(plate).getValue(BlockStateProperties.POWERED),
                "a zombie wearing Icy Slippers must trigger the plate"));
        });
    }

    public static void seepingShoesCleanseAndGrowExposedCrops(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos center = helper.absolutePos(new BlockPos(12, 4, 12));
        level.setBlockAndUpdate(center.below(), Blocks.STONE.defaultBlockState());
        for (int x = -3; x <= 3; x += 3) {
            for (int z = -3; z <= 3; z += 3) {
                level.setBlockAndUpdate(center.offset(x, 4, z), Blocks.GLOWSTONE.defaultBlockState());
            }
        }
        // Run all checks in the same world tick, before random ticks can change the wheat.
        helper.startSequence().thenWaitUntil(() -> {
            helper.assertTrue(level.getGameTime() % 20 == 0, "waiting for the cleansing pulse");
            helper.assertTrue(level.getMaxLocalRawBrightness(center.offset(-3, -1, -3)) >= 9, "waiting for grow lights");
        }).thenExecute(() -> {
            final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
            player.setPos(Vec3.atBottomCenterOf(center));
            final var shoes = new ItemStack(ModItems.ALL.get("seepingshoes").get());
            final var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            helper.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(
                enchantments.getOrThrow(Enchantments.DEPTH_STRIDER), shoes) == 3, "keep Depth Strider III");
            player.setItemSlot(EquipmentSlot.FEET, shoes);
            final List<BlockPos> exposed = new ArrayList<>();
            for (int x = -3; x <= 3; x++) {
                for (int z = 1; z <= 3; z++) {
                    exposed.add(center.offset(x, 0, z));
                }
            }
            exposed.add(center.offset(-3, -1, -3));
            exposed.add(center.offset(3, 1, -3));
            exposed.forEach(pos -> plant(level, pos));
            final BlockPos covered = center.west(2);
            final BlockPos high = center.offset(1, 2, -2);
            final BlockPos far = center.east(4);
            level.setBlockAndUpdate(covered.above(), Blocks.GLASS.defaultBlockState());
            for (final BlockPos pos : List.of(covered, high, far)) plant(level, pos);

            player.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
            player.addEffect(new MobEffectInstance(MobEffects.WITHER, 200));
            player.setOnGround(false);
            EquipmentSetEffects.tick(player);
            helper.assertTrue(player.hasEffect(MobEffects.POISON) && player.hasEffect(MobEffects.WITHER)
                && age(level, exposed.getFirst()) == 0, "an airborne player keeps both effects");
            player.setOnGround(true);
            EquipmentSetEffects.tick(player);
            helper.assertTrue(!player.hasEffect(MobEffects.POISON) && !player.hasEffect(MobEffects.WITHER),
                "both effects are cleansed together");
            for (final BlockPos pos : exposed) {
                helper.assertTrue(age(level, pos) > 0, "every exposed crop should grow at " + pos);
            }
            for (final BlockPos pos : List.of(covered, high, far)) {
                helper.assertTrue(age(level, pos) == 0, "covered or out-of-range wheat stays unchanged at " + pos);
            }
            plant(level, exposed.getFirst());
            EquipmentSetEffects.tick(player);
            helper.assertTrue(age(level, exposed.getFirst()) == 0, "no free growth without cleansing");
            player.addEffect(new MobEffectInstance(MobEffects.WITHER, 200));
            EquipmentSetEffects.tick(player);
            helper.assertTrue(!player.hasEffect(MobEffects.WITHER) && age(level, exposed.getFirst()) > 0,
                "Wither alone powers growth");
        }).thenSucceed();
    }

    private static void plant(final ServerLevel level, final BlockPos pos) {
        level.setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.WHEAT.defaultBlockState());
    }

    private static int age(final ServerLevel level, final BlockPos pos) {
        return level.getBlockState(pos).getValue(CropBlock.AGE);
    }
}
