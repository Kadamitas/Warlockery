package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.item.MirrorState;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.ritual.RitualManager;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class MirrorPlacementGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private MirrorPlacementGameTests() {}

    public static void restoresMemoryAndChamber(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        final var source = helper.absolutePos(new BlockPos(6, 2, 6));
        final var destination = source.east(6);
        final var finalBase = destination.east(6);
        final var fresh = new ItemStack(ModItems.ALL.get("mirrorblock").get());
        final var input = CraftingInput.of(2, 1, List.of(fresh.copy(), new ItemStack(Items.STICK)));
        final var handheld = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level)
            .orElseThrow().value().assemble(input);
        helper.assertTrue(handheld.is(ModItems.ALL.get("mirror").get()), "a standing mirror and a stick make the handheld tool");
        checkOffering(helper, player, handheld, true);
        checkOffering(helper, player, fresh, true);

        place(helper, player, source, fresh);
        final var rooms = MirrorRooms.get(level);
        final var mirrorWorld = level.getServer().getLevel(MirrorWorld.DIMENSION);
        helper.assertTrue(mirrorWorld != null, "the chamber dimension is registered");
        final var original = GlobalPos.of(level.dimension(), source);
        final var door = rooms.allocate(mirrorWorld, original).door();
        rooms.defeat(door);
        final var linked = mine(helper, player, source, source.above());
        helper.assertTrue(MirrorBlock.linkedTo(linked, door) && rooms.at(door).detached()
            && rooms.from(original) == null, "breaking the upper half detaches exactly this chamber");
        checkOffering(helper, player, linked, false);
        checkConversions(helper, linked);

        level.setBlockAndUpdate(destination.above(), Blocks.STONE.defaultBlockState());
        tryPlace(player, destination, linked);
        helper.assertTrue(linked.getCount() == 1 && level.isEmptyBlock(destination)
            && level.getBlockState(destination.above()).is(Blocks.STONE) && rooms.at(door).detached(),
            "a blocked upper half preserves the item and cannot claim its chamber");
        level.removeBlock(destination.above(), false);
        place(helper, player, destination, linked);
        final var memory = MagicMirrorMemory.get(level);
        memory.record(destination, "Rowan");
        memory.record(destination, "Hazel");
        final var historyOnly = new ItemStack(ModItems.ALL.get("mirrorblock").get());
        memory.saveItem(level, destination, historyOnly);
        helper.assertTrue(MagicMirrorMemory.carriesState(historyOnly) && !MirrorBlock.linkedTo(historyOnly, door),
            "visitor history can exist independently of the chamber");
        checkOffering(helper, player, historyOnly, false);
        checkConversions(helper, historyOnly);
        final var carried = mine(helper, player, destination, destination);
        helper.assertTrue(MirrorBlock.linkedTo(carried, door) && rooms.at(door).detached(),
            "mining the lower half also preserves the chamber");

        final var saved = new CompoundTag();
        final var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        saved.store("mirror", ItemStack.CODEC, ops, carried);
        // Pass the one-tick block-loot cache. The saved item must restore everything on its own.
        helper.runAfterDelay(2, () -> {
            final var reloaded = saved.read("mirror", ItemStack.CODEC, ops).orElseThrow();
            checkOffering(helper, player, reloaded, false);
            checkConversions(helper, reloaded);
            place(helper, player, finalBase, reloaded);
            final var entrance = GlobalPos.of(level.dimension(), finalBase);
            final var link = rooms.from(entrance);
            helper.assertTrue(link != null && link.door().equals(door) && link.source().equals(entrance)
                && !link.detached() && link.defeated() && rooms.at(door).equals(link)
                && rooms.from(GlobalPos.of(level.dimension(), destination)) == null,
                "the original defeated chamber points only to the newly placed entrance");
            helper.assertValueEqual(memory.record(finalBase, "Rowan"), List.of("Rowan", "Hazel"),
                "the visitors survived mining, serialization and a native two-block placement");
            player.setItemInHand(HAND, handheld);
            player.gameMode.useItemOn(player, level, handheld, HAND, new BlockHitResult(
                Vec3.atCenterOf(finalBase.above()), Direction.SOUTH, finalBase.above(), false));
            helper.assertTrue(MirrorState.read(handheld)
                .filter(binding -> binding.dimension().equals(level.dimension().identifier())
                    && binding.position().equals(finalBase.above(2))).isPresent(),
                "using the handheld tool on the upper half binds above the whole standing mirror");
            helper.succeed();
        });
    }

    private static void tryPlace(final ServerPlayer player, final BlockPos base, final ItemStack stack) {
        final var level = player.level();
        level.setBlockAndUpdate(base.below(), Blocks.STONE.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(base.south(2)));
        player.setYRot(Direction.NORTH.toYRot());
        player.setItemInHand(HAND, stack);
        player.gameMode.useItemOn(player, level, stack, HAND,
            new BlockHitResult(Vec3.atBottomCenterOf(base), Direction.UP, base.below(), false));
    }

    private static void place(final GameTestHelper helper, final ServerPlayer player, final BlockPos base,
                              final ItemStack stack) {
        tryPlace(player, base, stack);
        final var lower = player.level().getBlockState(base);
        helper.assertTrue(stack.isEmpty() && lower.getBlock() instanceof MirrorBlock
            && lower.getValue(MirrorBlock.PART) == MirrorBlock.Part.LOWER
            && lower.getValue(MirrorBlock.FACING) == Direction.SOUTH
            && player.level().getBlockState(base.above()) == lower.setValue(MirrorBlock.PART, MirrorBlock.Part.UPPER),
            "one standing mirror places two aligned halves facing the player");
    }

    private static ItemStack mine(final GameTestHelper helper, final ServerPlayer player, final BlockPos base,
                                  final BlockPos hit) {
        final var level = helper.getLevel();
        player.setItemInHand(HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        player.gameMode.destroyBlock(hit);
        final var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(2),
            item -> item.isAlive() && item.getItem().is(ModItems.ALL.get("mirrorblock").get()));
        helper.assertTrue(level.isEmptyBlock(base) && level.isEmptyBlock(base.above())
            && drops.size() == 1 && drops.getFirst().getItem().getCount() == 1,
            "mining either half yields one portable mirror");
        final var drop = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        return drop;
    }

    private static void checkConversions(final GameTestHelper helper, final ItemStack saved) {
        final var level = helper.getLevel();
        for (final boolean handheld : List.of(true, false)) {
            final var plain = conversionInput(new ItemStack(ModItems.ALL.get("mirrorblock").get()), handheld);
            final var recipe = CrafterBlock.getPotentialResults(level, plain).orElseThrow().value();
            final var result = recipe.assemble(plain);
            helper.assertTrue(result.is(ModItems.ALL.get(handheld ? "mirror" : "mirrorwall").get())
                && result.getCount() == (handheld ? 1 : 4) && !recipe.display().isEmpty()
                && !recipe.placementInfo().isImpossibleToPlace(), "both fresh mirror conversions keep their book display and output");
            final var occupied = conversionInput(saved.copy(), handheld);
            helper.assertTrue(level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, occupied, level).isEmpty()
                && CrafterBlock.getPotentialResults(level, occupied).isEmpty()
                && !recipe.matches(occupied, level) && recipe.assemble(occupied).isEmpty()
                && ItemStack.matches(saved, occupied.getItem(0)),
                "neither crafting nor an automated crafter may recycle a mirror carrying a chamber or visitors");
            helper.assertTrue(CrafterBlock.getPotentialResults(level, plain).isPresent(),
                "a refused mirror cannot prevent a later fresh mirror conversion");
        }
    }

    private static CraftingInput conversionInput(final ItemStack stack, final boolean handheld) {
        return handheld ? CraftingInput.of(2, 1, List.of(stack, new ItemStack(Items.STICK)))
            : CraftingInput.of(1, 1, List.of(stack));
    }

    private static void checkOffering(final GameTestHelper helper, final ServerPlayer player, final ItemStack stack,
                                      final boolean expected) {
        final var level = helper.getLevel();
        final var center = helper.absolutePos(new BlockPos(20, 2, 20));
        final var item = new ItemEntity(level, center.getX() + 0.5, center.getY(), center.getZ() + 0.5, stack.copy());
        level.addFreshEntity(item);
        try {
            final var option = RitualManager.INSTANCE.option(level, center, player, Identifier.parse("warlockery:summon_reflection"))
                .orElseThrow();
            final var mirror = option.requirements().stream()
                .filter(status -> status.label().equals("#warlockery:crafting/reflection_mirrors")).findFirst().orElseThrow();
            helper.assertValueEqual(mirror.met(), expected,
                "the Echo Shade rite accepts a handheld tool or a fresh standing mirror but protects a carried one");
        } finally {
            item.discard();
        }
    }
}
