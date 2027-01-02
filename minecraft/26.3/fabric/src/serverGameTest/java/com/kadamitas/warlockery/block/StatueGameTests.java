package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.StatueBlock.Part;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class StatueGameTests {
    private StatueGameTests() { }

    public static void statuesShareWardsBindingsAndOneDrop(final GameTestHelper helper) {
        final ServerPlayer owner = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, owner,
            CommonListenerCookie.createInitial(owner.getGameProfile(), false));
        GameTestMockPlayers.autoDisconnect(helper, owner);
        owner.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        owner.setGameMode(GameType.SURVIVAL);
        final ServerPlayer stranger = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));

        checkStatue(helper, owner, stranger, "statuegoddess", 5, Direction.NORTH, Part.BASE);
        checkStatue(helper, owner, stranger, "broken_hexes_statue", 11, Direction.EAST, Part.TOP_LEFT);
        checkStatue(helper, owner, stranger, "occluded_summons_statue", 17, Direction.SOUTH, Part.MIDDLE);
        checkStatue(helper, owner, stranger, "statueofworship", 23, Direction.WEST, Part.TOP_RIGHT);
        helper.succeed();
    }

    private static void checkStatue(final GameTestHelper helper, final ServerPlayer owner,
        final ServerPlayer stranger, final String id, final int x, final Direction facing, final Part mined) {
        final var level = helper.getLevel();
        final var block = ModBlocks.ALL.get(id).get();
        final BlockPos base = helper.absolutePos(new BlockPos(x, 2, 12));
        final BlockPos middle = base.above();
        final BlockPos top = base.above(2);
        final Direction right = facing.getClockWise();
        final Direction left = facing.getCounterClockWise();
        final boolean hexWard = id.equals("broken_hexes_statue");
        final boolean summonsWard = id.equals("occluded_summons_statue");
        final boolean patron = id.equals("statueofworship");
        final boolean wide = hexWard || patron;
        final Map<Part, BlockPos> sections = wide ? Map.of(
            Part.BASE_LEFT, base.relative(left), Part.BASE, base, Part.BASE_RIGHT, base.relative(right),
            Part.MIDDLE_LEFT, middle.relative(left), Part.MIDDLE, middle, Part.MIDDLE_RIGHT, middle.relative(right),
            Part.TOP_LEFT, top.relative(left), Part.TOP, top, Part.TOP_RIGHT, top.relative(right)
        ) : Map.of(Part.BASE, base, Part.MIDDLE, middle, Part.TOP, top);
        final var wards = StatueWardData.get(level);
        final var bindings = BoundStatueData.get(level);
        final var binding = SympatheticBinding.from(owner);

        helper.assertValueEqual(block.defaultBlockState().getValue(StatueBlock.PART), Part.SINGLE,
            id + " keeps the legacy single-block default");
        owner.setPos(Vec3.atBottomCenterOf(base.relative(facing, 2)));
        owner.setYRot(facing.getOpposite().toYRot());
        level.setBlockAndUpdate(base.below(), Blocks.STONE.defaultBlockState());
        if (!wide) {
            // Both narrow designs must still fit between existing walls.
            for (final var pos : sections.values()) {
                level.setBlockAndUpdate(pos.relative(left), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(pos.relative(right), Blocks.STONE.defaultBlockState());
            }
        }
        final ItemStack statue = new ItemStack(block);
        if (patron) binding.write(statue);
        owner.setItemInHand(InteractionHand.MAIN_HAND, statue);
        final var floor = new BlockHitResult(Vec3.atBottomCenterOf(base), Direction.UP, base.below(), false);
        for (final BlockPos obstruction : sections.values()) {
            if (obstruction.equals(base)) continue;
            level.setBlockAndUpdate(obstruction, Blocks.STONE.defaultBlockState());
            owner.gameMode.useItemOn(owner, level, statue, InteractionHand.MAIN_HAND, floor);
            helper.assertTrue(statue.getCount() == 1 && level.getBlockState(obstruction).is(Blocks.STONE)
                && sections.values().stream().allMatch(pos -> pos.equals(obstruction) || level.isEmptyBlock(pos)),
                id + " must leave the item and remaining cells intact when blocked at " + obstruction);
            level.removeBlock(obstruction, false);
        }

        owner.gameMode.useItemOn(owner, level, statue, InteractionHand.MAIN_HAND, floor);
        helper.assertTrue(statue.isEmpty(), id + " consumes exactly one item for the complete statue");
        final var expected = block.defaultBlockState().setValue(StatueBlock.FACING, facing)
            .setValue(StatueBlock.ACTIVE, hexWard);
        for (final var section : sections.entrySet()) {
            final var pos = section.getValue();
            final var state = level.getBlockState(pos);
            helper.assertValueEqual(state, expected.setValue(StatueBlock.PART, section.getKey()),
                id + " placement at " + section.getKey());
            if (!wide) {
                helper.assertTrue(level.getBlockState(pos.relative(left)).is(Blocks.STONE)
                    && level.getBlockState(pos.relative(right)).is(Blocks.STONE), id + " must preserve both walls");
            }
            if (hexWard || summonsWard) {
                helper.assertTrue(state.getDestroyProgress(stranger, level, pos) == 0.0F
                    && state.getDestroyProgress(owner, level, pos) > 0.0F,
                    id + " must check the base owner when mining " + section.getKey());
            }
        }

        final var target = wide ? sections.get(Part.TOP_LEFT) : top;
        final var hit = new BlockHitResult(Vec3.atCenterOf(target), facing, target, false);
        if (hexWard) {
            helper.assertTrue(wards.protectsHex(base), "Broken Hexes protects its surroundings immediately");
        } else if (summonsWard) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            owner.gameMode.useItemOn(owner, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(wards.occludesSummoning(base), "using the top activates the summoning ward at the base");
            for (final BlockPos pos : sections.values()) {
                helper.assertTrue(level.getBlockState(pos).getValue(StatueBlock.ACTIVE),
                    "ward activation reaches every section including " + pos);
            }
        } else if (patron) {
            helper.assertTrue(bindings.binding(base).filter(binding::equals).isPresent()
                && sections.values().stream().allMatch(pos -> pos.equals(base) || bindings.binding(pos).isEmpty()),
                "only the patron's base stores the binding");
            final ItemStack offering = new ItemStack(Items.GOLD_INGOT);
            owner.setItemInHand(InteractionHand.MAIN_HAND, offering);
            owner.gameMode.useItemOn(owner, level, offering, InteractionHand.MAIN_HAND, hit);
            helper.assertTrue(offering.isEmpty() && owner.hasEffect(MobEffects.LUCK) && owner.hasEffect(MobEffects.HASTE),
                "a gold offering at the top left must bless the player bound at the base");
        }

        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        owner.gameMode.destroyBlock(sections.get(mined));
        helper.assertTrue(sections.values().stream().allMatch(level::isEmptyBlock),
            id + " must come down together when mining " + mined);
        helper.assertTrue(!wards.protectsHex(base) && !wards.occludesSummoning(base) && bindings.binding(base).isEmpty(),
            id + " must clear its ward or binding immediately");
        final var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(middle).inflate(2),
            entity -> entity.getItem().is(block.asItem()));
        helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1,
            id + " must drop just one item when mining " + mined);
        if (patron) {
            helper.assertTrue(SympatheticBinding.read(drops.getFirst().getItem()).filter(binding::equals).isPresent(),
                "the patron item dropped from the top right keeps its binding");
        }
    }
}
