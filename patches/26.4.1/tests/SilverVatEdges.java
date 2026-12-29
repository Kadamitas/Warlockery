package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.crafting.SilverVatFurnaceObserver;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;

/** Real vanilla gold recipes and inventories. Each sample runs after a real furnace tick. */
public final class SilverVatEdges {
    private final GameTestHelper test;
    private final ServerLevel level;
    private final BlockPos vatPos;
    private final BlockPos furnacePos;

    private SilverVatEdges(final GameTestHelper test, final int x) {
        this(test, x, false);
    }

    private SilverVatEdges(final GameTestHelper test, final int x, final boolean blast) {
        this(test, x, blast, 1, 0);
    }

    private SilverVatEdges(final GameTestHelper test, final int x, final boolean blast, final int ores, final int ingots) {
        this.test = test;
        this.level = test.getLevel();
        final var relative = new BlockPos(x, 2, 5);
        vatPos = test.absolutePos(relative);
        furnacePos = vatPos.east();
        level.setBlockAndUpdate(vatPos, ModBlocks.ALL.get("silvervat").get().defaultBlockState());
        level.setBlockAndUpdate(furnacePos, (blast ? Blocks.BLAST_FURNACE : Blocks.FURNACE).defaultBlockState());
        final var data = CustomData.EMPTY.update(tag -> tag.putInt("OtherData", 37));
        furnace().setComponents(DataComponentMap.builder().addAll(furnace().components())
            .set(DataComponents.CUSTOM_DATA, data).build());
        furnace().setItem(0, new ItemStack(Items.GOLD_ORE, ores));
        furnace().setItem(1, new ItemStack(Items.COAL));
        if (ingots > 0) furnace().setItem(2, new ItemStack(Items.GOLD_INGOT, ingots));
        for (int i=0; i<(blast ? 99 : 199); i++) smelt();
        test.assertTrue(furnace().getItem(0).is(Items.GOLD_ORE) && furnace().getItem(2).getCount() == ingots, "still smelting");
        check(0, "no early deposit");
    }

    private AbstractFurnaceBlockEntity furnace() {
        return (AbstractFurnaceBlockEntity) level.getBlockEntity(furnacePos);
    }

    private void observe() {
        final var vat = (MagicMachineBlockEntity) level.getBlockEntity(vatPos);
        MagicMachineBlockEntity.serverTick(level, vatPos, vat.getBlockState(), vat);
    }

    private void smelt() {
        AbstractFurnaceBlockEntity.serverTick(level, furnacePos, level.getBlockState(furnacePos), furnace());
        observe();
    }

    private void check(final int expected, final String message) {
        final var vat = (MagicMachineBlockEntity) level.getBlockEntity(vatPos);
        test.assertValueEqual(vat.countItem(ModItems.ALL.get("ingredient_silverdust").get()), expected, message);
    }

    private void reload(final BlockPos pos) {
        final var chunk = level.getChunkAt(pos);
        final var saved = level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
        chunk.removeBlockEntity(pos);
        final var restored = BlockEntity.loadStatic(pos, chunk.getBlockState(pos), saved, level.registryAccess());
        test.assertTrue(restored != null, "saved block entity must load");
        chunk.setBlockEntity(restored);
    }

    private void finish() {
        final var vat = (MagicMachineBlockEntity) level.getBlockEntity(vatPos);
        final var before = vat.saveCustomOnly(level.registryAccess()).get("SilverVatFurnaces");
        final var details = furnace().components().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        smelt();
        test.assertTrue(furnace().getItem(2).is(Items.GOLD_INGOT), "last tick smelted gold");
        test.assertValueEqual(furnace().components().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .copyTag().getIntOr("OtherData", 0), 37, "other furnace data preserved");
        check(1, "exactly one silver deposit at " + furnace().getBlockState() + " with watch " + before + " and " + details);
        smelt();
        smelt();
        check(1, "no repeat credit");
    }

    public static void finalSmelt(final GameTestHelper helper) {
        new SilverVatEdges(helper, 2).finish();
        final var pair = new SilverVatEdges(helper, 6);
        pair.reload(pair.vatPos);
        pair.reload(pair.furnacePos);
        pair.finish();
        final var blast = new SilverVatEdges(helper, 10, true);
        blast.check(0, "blast furnace still smelting");
        blast.reload(blast.vatPos);
        blast.reload(blast.furnacePos);
        blast.finish();
        final var extracted = new SilverVatEdges(helper, 14);
        extracted.reload(extracted.vatPos);
        extracted.reload(extracted.furnacePos);
        final var result = extracted.furnace();
        AbstractFurnaceBlockEntity.serverTick(extracted.level, extracted.furnacePos, result.getBlockState(), result);
        // Automating extraction can remove the output before the vat ticks.
        helper.assertTrue(result.removeItem(2, 1).is(Items.GOLD_INGOT), "a real ingot was withdrawn");
        extracted.observe();
        extracted.check(1, "an automated extraction in the same tick preserves the completed smelt");
        extracted.observe();
        extracted.check(1, "extracted output counted just once");
        final var batch = new SilverVatEdges(helper, 18, true, 3, 0);
        for (int i=0; i<201; i++) batch.smelt();
        helper.assertValueEqual(batch.furnace().getItem(2).getCount(), 3, "three blast smelts");
        batch.check(3, "continuous smelting counts each completion once");
        helper.succeed();
    }

    public static void replacement(final GameTestHelper helper) {
        final var pair = new SilverVatEdges(helper, 2);
        final var chunk = pair.level.getChunkAt(pair.furnacePos);
        chunk.removeBlockEntity(pair.furnacePos);
        chunk.setBlockEntity(new FurnaceBlockEntity(pair.furnacePos, chunk.getBlockState(pair.furnacePos)));
        pair.observe();
        pair.check(0, "replacement between observations cannot finish the old smelt");
        final var cloned = new SilverVatEdges(helper, 6);
        cloned.reload(cloned.furnacePos);
        cloned.smelt();
        cloned.check(0, "new live furnace instance cannot inherit progress from the previous object");
        final var moved = new SilverVatEdges(helper, 10);
        moved.level.setBlockAndUpdate(moved.furnacePos, Blocks.AIR.defaultBlockState());
        moved.observe();
        moved.level.setBlockAndUpdate(moved.furnacePos, Blocks.FURNACE.defaultBlockState());
        moved.observe();
        moved.check(0, "missing neighbor clears its entry");
        final var emptied = new SilverVatEdges(helper, 14);
        emptied.furnace().setItem(0, ItemStack.EMPTY);
        emptied.observe();
        emptied.check(0, "manually removing the last ore is not a smelt");
        final var paused = new SilverVatEdges(helper, 18, false, 2, 0);
        paused.observe();
        paused.check(0, "the same lit sample seen twice is not another furnace tick");
        paused.smelt();
        paused.check(1, "a real completion following a paused tick is still credited");
        helper.succeed();
    }

    public static void pending(final GameTestHelper helper) {
        final var pair = new SilverVatEdges(helper, 2);
        final var chunk = pair.level.getChunkAt(pair.furnacePos);
        final var saved = pair.furnace().saveWithFullMetadata(pair.level.registryAccess());
        chunk.removeBlockEntity(pair.furnacePos);
        chunk.setBlockEntityNbt(saved);
        helper.assertTrue(!chunk.getBlockEntities().containsKey(pair.furnacePos), "pending before tick");
        pair.observe();
        helper.assertTrue(!chunk.getBlockEntities().containsKey(pair.furnacePos), "vat must not instantiate a pending furnace");
        pair.check(0, "unavailable neighbor grants nothing");
        helper.assertTrue(pair.furnace() != null, "game can still load the pending furnace");
        pair.finish();
        final var capped = new SilverVatEdges(helper, 6, false, 2, 63);
        capped.smelt();
        helper.assertValueEqual(capped.furnace().getItem(2).getCount(), 64, "last ingot fills output");
        helper.assertValueEqual(capped.furnace().getItem(0).getCount(), 1, "one more ore waiting");
        capped.check(1, "the last free output slot counts before smelting stalls");
        for (int i=0;i<204;i++) capped.smelt();
        capped.check(1, "blocked output earns no further deposit");
        // This section starts unloaded. A direct getBlockEntity would synchronously load it.
        final int cx = (pair.vatPos.getX() >> 4) + 128;
        final int cz = pair.vatPos.getZ() >> 4;
        final var remote = new BlockPos((cx << 4) + 8, pair.vatPos.getY(), (cz << 4) + 8);
        final TagKey<Item> tag = TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("gold_ores"));
        final var cache = pair.level.getChunkSource();
        helper.assertTrue(cache.getChunkNow(cx, cz) == null, "distant test chunk starts unloaded");
        final var observer = new SilverVatFurnaceObserver();
        helper.assertValueEqual(observer.poll(pair.level, remote, tag, tag), 0, "no unavailable deposits");
        helper.assertTrue(cache.getChunkNow(cx, cz) == null, "observer never loads the distant chunk");
        helper.succeed();
    }
}
