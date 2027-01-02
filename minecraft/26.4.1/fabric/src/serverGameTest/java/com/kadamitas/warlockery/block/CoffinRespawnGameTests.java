package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

public final class CoffinRespawnGameTests {
    private CoffinRespawnGameTests() {}

    public static void coffinRespawnFindsSafeExit(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var foot = helper.absolutePos(new BlockPos(8, 5, 8));
        final var head = foot.east();
        final var exit = foot.west();
        player.setPos(Vec3.atBottomCenterOf(head.above(2)));
        for (final var pos : BlockPos.betweenClosed(foot.offset(-1, -1, -1), head.offset(1, 1, 1))) {
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        final var coffin = ModBlocks.ALL.get("coffinblock").get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        level.setBlockAndUpdate(foot, coffin.setValue(CoffinBlock.PART, CoffinBlock.Part.FOOT));
        level.setBlockAndUpdate(head, coffin.setValue(CoffinBlock.PART, CoffinBlock.Part.HEAD));
        openExit(level, exit);
        openExit(level, head.east());
        level.setBlockAndUpdate(head.east().below(), Blocks.MAGMA_BLOCK.defaultBlockState());
        claim(player, head);
        checkExit(helper, player, exit, false);
        checkExit(helper, player, exit, true);
        claim(player, foot);
        checkExit(helper, player, exit, true);
        level.setBlockAndUpdate(exit.above(), Blocks.STONE.defaultBlockState());
        helper.assertTrue(player.findRespawnPositionAndUseSpawnBlock(true, TeleportTransition.DO_NOTHING).missingRespawnBlock(),
            "a low ceiling and magma are both unsafe, so normal spawn fallback is required");
        openExit(level, exit);
        level.setBlockAndUpdate(head.east().below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(foot, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(head, coffin.setValue(CoffinBlock.PART, CoffinBlock.Part.HEAD));
        claim(player, head);
        helper.assertTrue(player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING).missingRespawnBlock(),
            "an orphaned head cannot stand in for a complete coffin even with a safe exit");
        level.setBlockAndUpdate(head, coffin);
        checkExit(helper, player, head.east(), false);
        level.setBlockAndUpdate(head, Blocks.AIR.defaultBlockState());
        helper.assertTrue(player.findRespawnPositionAndUseSpawnBlock(true, TeleportTransition.DO_NOTHING).missingRespawnBlock(),
            "removing the compact coffin invalidates its saved position");
        final var bed = BuiltInRegistries.BLOCK.getValue(Identifier.parse("minecraft:red_bed")).defaultBlockState()
            .setValue(BedBlock.FACING, Direction.EAST);
        level.setBlock(foot, bed.setValue(BedBlock.PART, BedPart.FOOT), 2);
        level.setBlock(head, bed.setValue(BedBlock.PART, BedPart.HEAD), 2);
        helper.assertTrue(!player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING).missingRespawnBlock(),
            "vanilla beds retain their own spawn handling");
        helper.succeed();
    }

    private static void claim(final ServerPlayer player, final BlockPos pos) {
        player.setRespawnPosition(new ServerPlayer.RespawnConfig(
            LevelData.RespawnData.of(player.level().dimension(), pos, 0.0F, 0.0F), false), false);
    }

    private static void openExit(final ServerLevel level, final BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
    }

    private static void checkExit(
        final GameTestHelper helper, final ServerPlayer player, final BlockPos expected, final boolean consume
    ) {
        final var transition = player.findRespawnPositionAndUseSpawnBlock(consume, TeleportTransition.PLAY_PORTAL_SOUND);
        helper.assertTrue(!transition.missingRespawnBlock() && transition.newLevel() == helper.getLevel()
            && transition.position().equals(Vec3.atBottomCenterOf(expected))
            && transition.postTeleportTransition() == TeleportTransition.PLAY_PORTAL_SOUND
            && !player.getRespawnConfig().forced(), "the existing claim resolves to the safe exit and keeps its callback");
    }
}
