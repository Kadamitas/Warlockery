package com.kadamitas.warlockery.item.replication;

import com.kadamitas.warlockery.entity.illusion.MirrorFollower;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ReplicationGameTests {
    private ReplicationGameTests() {}

    public static void largeRotations(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var staff = new ItemStack(ModItems.ALL.get("replication_staff").get());
        player.setItemInHand(InteractionHand.MAIN_HAND, staff);
        final var source = helper.absolutePos(new BlockPos(3, 3, 3));
        final var last = source.offset(8, 7, 7);
        final var origin = helper.absolutePos(new BlockPos(17, 3, 17));
        player.teleportTo(source.getX(), source.getY(), source.getZ() - 2.0);
        level.setBlockAndUpdate(source, Blocks.GOLD_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(last, Blocks.DIAMOND_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(source.east(), Blocks.OAK_STAIRS.defaultBlockState()
            .setValue(StairBlock.FACING, Direction.NORTH));
        level.setBlockAndUpdate(source.east(2), Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(source.east(4), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(source.east(5), Blocks.STONE.defaultBlockState());
        final var highMarker = last.offset(1, 1, 1);
        final var lowMarker = source.offset(-1, -1, -1);
        level.setBlockAndUpdate(highMarker, Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(lowMarker, Blocks.REDSTONE_BLOCK.defaultBlockState());
        use(helper, player, highMarker);
        use(helper, player, lowMarker);
        final var tag = staff.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        final var saved = tag.getCompoundOrEmpty(ReplicationTemplate.KEY);
        helper.assertTrue(saved.contains("PackedCells") && !saved.contains("Cells"), "large templates use packed indices");
        final var template = ReplicationTemplate.read(saved).orElseThrow();
        helper.assertValueEqual(template.cells().length, 576, "only the 9 x 8 x 8 interior is captured");
        level.setBlockAndUpdate(last, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(origin.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(origin.south(6), Blocks.IRON_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(origin.south(5), Blocks.IRON_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(origin.south(4), Blocks.BEDROCK.defaultBlockState());
        level.setBlockAndUpdate(origin.south(3), Blocks.CHEST.defaultBlockState());
        player.teleportTo(origin.getX() - 2.0, origin.getY(), origin.getZ());

        use(helper, player, origin.below());
        helper.assertTrue(level.getBlockState(origin.south(8)).is(Blocks.GOLD_BLOCK)
            && level.getBlockState(origin.offset(7, 7, 0)).is(Blocks.DIAMOND_BLOCK),
            "the first copy turns left, keeping the last captured cell even after source removal");
        final var stair = level.getBlockState(origin.south(7));
        helper.assertTrue(stair.is(Blocks.OAK_STAIRS) && stair.getValue(StairBlock.FACING) == Direction.WEST,
            "block facing turns with the template");
        helper.assertTrue(level.getBlockState(origin.south(6)).is(Blocks.IRON_BLOCK)
            && level.getBlockState(origin.south(5)).isAir(), "protected source is skipped while air clears its destination");
        helper.assertTrue(level.getBlockState(origin.south(4)).is(Blocks.BEDROCK)
            && level.getBlockState(origin.south(3)).is(Blocks.CHEST), "bedrock and destination storage stay protected");
        use(helper, player, origin.below());
        helper.assertTrue(level.getBlockState(origin.offset(8, 0, 7)).is(Blocks.GOLD_BLOCK), "half turn");
        use(helper, player, origin.below());
        helper.assertTrue(level.getBlockState(origin.east(7)).is(Blocks.GOLD_BLOCK), "three quarter turns");
        use(helper, player, origin.below());
        helper.assertTrue(level.getBlockState(origin).is(Blocks.GOLD_BLOCK), "four turns restore the original");
        use(helper, player, origin.below());
        player.setShiftKeyDown(true);
        use(helper, player, origin.below());
        player.setShiftKeyDown(false);
        helper.assertTrue(level.getBlockState(origin).is(Blocks.GOLD_BLOCK)
            && level.getBlockState(origin.offset(8, 7, 7)).is(Blocks.DIAMOND_BLOCK), "sneaking resets the rotation");
        helper.assertTrue(!staff.isEmpty() && staff.getDamageValue() == 0, "copying does not wear out the staff");

        final var old = new ItemStack(staff.getItem());
        new ReplicationSelection(level.dimension().identifier(), source.east(), Optional.of(source)).write(old);
        player.setItemInHand(InteractionHand.MAIN_HAND, old);
        use(helper, player, origin.below());
        helper.assertTrue(ReplicationSelection.read(old).isEmpty()
            && level.getBlockState(origin.south()).is(Blocks.GOLD_BLOCK), "old inclusive corners migrate on first use");
        helper.succeed();
    }

    public static void chargeBindingReload(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var center = new BlockPos(7, 2, 7);
        final var pos = helper.absolutePos(center);
        BlockPos.betweenClosedStream(center.offset(-6, -1, -6), center.offset(6, -1, 6))
            .forEach(p -> helper.setBlock(p, Blocks.STONE));
        final var maker = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var thrower = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        maker.teleportTo(pos.getX() + 4.5, pos.getY(), pos.getZ() + 0.5);
        thrower.teleportTo(pos.getX() - 3.5, pos.getY(), pos.getZ() + 0.5);
        maker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        final var item = (ReplicationChargeItem) ModItems.ALL.get("replication_charge").get();
        final var stack = new ItemStack(item);
        SympatheticBinding.from(maker).write(stack);
        final var original = item.createPotion(level, thrower, stack);
        original.setPos(Vec3.atCenterOf(pos));
        original.setDeltaMovement(0, -1, 0);
        final var save = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        helper.assertTrue(original.save(save), "the in-flight charge saves with its own entity id");
        final var loaded = EntityType.loadEntityRecursive(
            TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), save.buildResult()),
            level, EntitySpawnReason.LOAD, EntityProcessor.NOP);
        helper.assertTrue(loaded instanceof ReplicationCharge charge && charge.getOwner() == thrower
            && SympatheticBinding.read(charge.getItem()).orElseThrow().targets(maker),
            "the original maker and the different thrower both survive reload");
        helper.assertTrue(level.addFreshEntity(loaded), "the restored charge can resume flight");
        final var pursuer = helper.spawn(EntityTypes.HUSK, center.south(4), EntitySpawnReason.EVENT);
        final var other = helper.spawn(EntityTypes.HUSK, center.north(4), EntitySpawnReason.EVENT);
        pursuer.setNoAi(true);
        other.setNoAi(true);
        pursuer.setTarget(maker);
        other.setTarget(thrower);
        loaded.tick();
        final var area = new AABB(pos).inflate(2.0);
        final var copies = level.getEntitiesOfClass(MirrorFollower.class, area);
        helper.assertTrue(loaded.isRemoved() && copies.size() == 1, "impact releases exactly one mirror follower");
        final var copy = copies.getFirst();
        helper.assertTrue(copy.followerType() == MirrorFollower.REPLICA && copy.getCustomName() != null
            && copy.getCustomName().getString().equals(maker.getName().getString()), "the maker is reflected");
        helper.assertTrue(pursuer.getTarget() == copy && other.getTarget() == thrower,
            "only a monster hunting the original maker is distracted");
        pursuer.discard();
        other.discard();
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(copy.getMainHandItem().is(Items.IRON_SWORD), "the replica wears the maker's equipment");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, area,
                drop -> drop.getItem().is(ModItems.ALL.get("ingredient_quartz_sphere").get())).size() == 1,
                "the spent shell returns one quartz sphere");
        });
        helper.runAfterDelay(205, () -> {
            helper.assertTrue(copy.isRemoved() && maker.getMainHandItem().is(Items.IRON_SWORD),
                "the temporary replica expires without consuming the original equipment");
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, area.inflate(6.0),
                drop -> drop.getItem().is(Items.IRON_SWORD)).isEmpty(), "copied equipment never drops");
            helper.succeed();
        });
    }

    private static void use(final GameTestHelper helper, final ServerPlayer player, final BlockPos pos) {
        final var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        final var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        helper.assertValueEqual(player.getMainHandItem().getItem().useOn(context), InteractionResult.SUCCESS,
            "the staff accepts the marker or destination");
    }
}
