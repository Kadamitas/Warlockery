package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.magic.BranchWorship;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.GameTestCleanup;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class QuarryWorshipGameTests {
    private QuarryWorshipGameTests() {}

    public static void prayerAndPatrons(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final BlockPos center = new BlockPos(16, 5, 16);
        final BlockPos heart = helper.absolutePos(center);
        // Every possible Nether Star spawn column has a floor and at least two blocks of air.
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                level.setBlockAndUpdate(heart.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            }
        }
        final var owner = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        owner.snapTo(Vec3.atBottomCenterOf(heart.south(2)));
        owner.setYRot(Direction.NORTH.toYRot());
        final var data = BoundStatueData.get(level);
        GameTestCleanup.add(helper, passed -> data.remove(heart));
        final ItemStack statue = new ItemStack(ModBlocks.ALL.get("statueofworship").get());
        SympatheticBinding.from(owner).write(statue);
        owner.setItemInHand(InteractionHand.MAIN_HAND, statue);
        owner.gameMode.useItemOn(owner, level, statue, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atBottomCenterOf(heart), Direction.UP, heart.below(), false));
        helper.assertTrue(data.binding(heart).filter(binding -> binding.targets(owner)).isPresent(),
            "the placed statue belongs to the Survival player");

        final var crew = new ArrayList<AbstractGoblinMerchantEntity>();
        for (int i = 0; i < 10; i++) {
            final var worker = adult(helper, center.offset(i % 5 - 2, 0, -2 - i / 5), i);
            helper.assertTrue(worker.colony().bind(worker, level, heart, owner.getUUID(), GoblinColony.Role.PRAY),
                "either species can be assigned to pray");
            crew.add(worker);
        }
        final ItemStack stars = new ItemStack(Items.NETHER_STAR, 2);
        owner.setItemInHand(InteractionHand.MAIN_HAND, stars);
        crew.subList(0, 4).forEach(worker -> BranchWorship.tickPrayer(worker, level, heart));
        BranchWorship.pulse(level, heart, owner.getUUID());
        helper.assertValueEqual(data.quarryMana(heart), 24, "only the four actually kneeling contribute");
        offerStar(owner, level, heart);
        helper.assertTrue(stars.getCount() == 2 && patrons(level, heart).isEmpty()
            && crew.stream().allMatch(worker -> worker.isAlive()), "four prayers cost no star or lives");

        BranchWorship.tickPrayer(crew.get(4), level, heart);
        BranchWorship.pulse(level, heart, owner.getUUID());
        helper.assertValueEqual(data.quarryMana(heart), 54, "five worshippers add thirty mana");
        crew.subList(5, 10).forEach(worker -> BranchWorship.tickPrayer(worker, level, heart));
        BranchWorship.pulse(level, heart, owner.getUUID());
        helper.assertValueEqual(data.quarryMana(heart), 84, "ten still add only thirty per pulse");
        helper.assertValueEqual(BranchWorship.rank(owner), 1, "colony prayer does not grant personal Worship");
        for (int i = 0; i < 9; i++) BranchWorship.pulse(level, heart, owner.getUUID());
        helper.assertValueEqual(data.quarryMana(heart), BoundStatueData.MAX_QUARRY_MANA,
            "prayer cannot overfill the statue");

        crew.subList(5, 10).forEach(AbstractGoblinMerchantEntity::endPrayer);
        offerStar(owner, level, heart);
        final var pair = patrons(level, heart);
        GameTestCleanup.add(helper, passed -> pair.forEach(GoblinPatronEntity::discard));
        helper.assertTrue(pair.size() == 2 && pair.stream().anyMatch(p -> p.getType() == ModEntities.STONEBROKER.get())
            && pair.stream().anyMatch(p -> p.getType() == ModEntities.FORGEWARDEN.get()),
            "the fifth prayer makes a Nether Star call both patrons");
        helper.assertTrue(pair.stream().allMatch(p -> p.isStatueSummon() && p.getTarget() == owner
            && p.goblinPatronState().combat().challenger().filter(owner.getUUID()::equals).isPresent()),
            "both patrons challenge the statue owner");
        helper.assertTrue(stars.getCount() == 1 && crew.subList(0, 5).stream().noneMatch(worker -> worker.isAlive())
            && crew.subList(5, 10).stream().allMatch(worker -> worker.isAlive()),
            "one star and the five kneeling workers are sacrificed");
        crew.subList(5, 10).forEach(worker -> BranchWorship.tickPrayer(worker, level, heart));
        offerStar(owner, level, heart);
        helper.assertTrue(stars.getCount() == 1 && patrons(level, heart).size() == 2
            && crew.subList(5, 10).stream().allMatch(worker -> worker.isAlive()),
            "nearby patrons prevent a second sacrifice");

        // Keep the real pair present. Even a successful natural roll must respect their exclusion
        // radius, so the rank boundary can be exercised without seeding the world or touching config.
        data.disableQuarry(heart);
        for (int i = 0; i < 15; i++) {
            final var free = adult(helper, center.offset(i % 5 - 2, 0, 3 + i / 5), i);
            free.sustainPrayer(heart);
            if (i == 13) {
                BranchWorship.pulse(level, heart, owner.getUUID());
                helper.assertValueEqual(BranchWorship.rank(owner), 2, "fourteen free prayers grant Worship I");
            }
        }
        BranchWorship.pulse(level, heart, owner.getUUID());
        helper.assertValueEqual(BranchWorship.rank(owner), 3, "fifteen free prayers grant Worship II");
        helper.assertValueEqual(patrons(level, heart).size(), 2, "the original pair remains alone");
        helper.succeed();
    }

    private static AbstractGoblinMerchantEntity adult(final GameTestHelper helper, final BlockPos pos, final int i) {
        final AbstractGoblinMerchantEntity body = i % 2 == 0
            ? helper.spawn(ModEntities.GOBLIN.get(), pos, EntitySpawnReason.EVENT)
            : helper.spawn(ModEntities.HOBGOBLIN.get(), pos, EntitySpawnReason.EVENT);
        body.setAge(0);
        body.setNoAi(true);
        return body;
    }

    private static void offerStar(final ServerPlayer owner, final ServerLevel level, final BlockPos heart) {
        owner.gameMode.useItemOn(owner, level, owner.getMainHandItem(), InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(heart), Direction.SOUTH, heart, false));
    }

    private static List<GoblinPatronEntity> patrons(final ServerLevel level, final BlockPos heart) {
        return level.getEntitiesOfClass(GoblinPatronEntity.class, new AABB(heart).inflate(16));
    }
}
