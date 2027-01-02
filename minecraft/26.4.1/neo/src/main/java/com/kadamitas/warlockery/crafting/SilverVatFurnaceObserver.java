package com.kadamitas.warlockery.crafting;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A vat tracks only unfinished smelts. Availability, identity and progress are separate. */
public final class SilverVatFurnaceObserver {
    private static final String FURNACE_ID = SilverFurnaceLedger.FURNACE_ID;
    private static final Direction[] SIDES = {Direction.UP, Direction.DOWN};
    private Long2ObjectOpenHashMap<Watch> watches;
    private boolean changed;
    private int soundElapsed = -1;
    private int soundRemaining;

    private static final class Watch {
        int elapsed, duration, output, completed;
        int recorded = -1;
        String recipe;
        ItemStack input;
        UUID id;
        WeakReference<Object> live;
    }

    public boolean changed() { return changed; }
    public int soundElapsed() { return soundElapsed; }
    public int soundRemaining() { return soundRemaining; }

    public int poll(final ServerLevel level, final BlockPos vat, final TagKey<Item> goldOre, final TagKey<Item> goldIngot) {
        changed = false;
        soundElapsed = -1;
        int produced = 0;
        for (final var side : SIDES) {
            produced += sample(level, vat.relative(side), goldOre, goldIngot);
        }
        return produced;
    }

    private int sample(final ServerLevel level, final BlockPos pos, final TagKey<Item> ore, final TagKey<Item> ingot) {
        final long key = pos.asLong();
        final var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        final Watch previous = watches == null ? null : watches.get(key);
        if (chunk == null) {
            if (previous != null) previous.live = null;
            return 0;
        }
        // Even getBlockEntity(CHECK) can promote a pending tag. Only consult existing instances.
        final var existing = chunk.getBlockEntities().get(pos);
        if (existing == null && chunk.getBlockEntityNbt(pos) != null) {
            if (previous != null) previous.live = null;
            return 0;
        }
        if (!(existing instanceof AbstractFurnaceBlockEntity furnace) || furnace.isRemoved()
                || furnace.getLevel() != level || furnace instanceof SmokerBlockEntity) {
            forget(key);
            return 0;
        }
        final ItemStack input = furnace.getItem(0);
        final ItemStack output = furnace.getItem(2);
        final boolean goldOutput = output.is(Items.GOLD_INGOT) || output.is(ingot);
        final int count = goldOutput ? output.getCount() : 0;
        final boolean lit = chunk.getBlockState(pos).getValueOrElse(BlockStateProperties.LIT, false);
        final boolean active = lit && input.is(ore);
        final boolean same = previous != null && continues(previous, furnace);
        // Between changes, avoid looking up and assembling a recipe or serializing a furnace.
        // An estimated tick is useful to time the sound. It never grants silver.
        if (same && active && previous.live != null && previous.input != null
                && previous.elapsed < previous.duration - 1 && previous.output == count
                && (goldOutput || output.isEmpty()) && ItemStack.matches(previous.input, input)) {
            previous.elapsed++;
            changed = true;
            sound(previous);
            return 0;
        }
        if (!active && !same) {
            forget(key);
            return 0;
        }
        // XP collection clears RecipesUsed before the vat can poll. Only legacy watches
        // also need the vanilla count for a smelt that finished before the upgrade. Check before
        // testing input and capacity, as the final smelt may fill the last slot.
        final var state = furnace.saveCustomOnly(level.registryAccess());
        final var uses = state.getCompoundOrEmpty("RecipesUsed");
        final int timer = Math.max(0, state.getIntOr("cooking_time_spent", 0));
        final boolean finished = same && (previous.recipe != null
            ? SilverFurnaceLedger.completed(furnace, previous.recipe) > Math.max(0, previous.recorded)
                || (previous.recorded < 0 && uses.getIntOr(previous.recipe, 0) > previous.completed)
            : previous.elapsed == previous.duration - 1 && count > previous.output && timer == 0);
        final int earned = finished ? 1 : 0;
        if (!active || timer == 0) {
            forget(key);
            return earned;
        }
        final SingleRecipeInput recipeInput = new SingleRecipeInput(input);
        final var recipe = furnace instanceof BlastFurnaceBlockEntity
            ? level.recipeAccess().getRecipeFor(RecipeType.BLASTING, recipeInput, level).orElse(null)
            : level.recipeAccess().getRecipeFor(RecipeType.SMELTING, recipeInput, level).orElse(null);
        if (recipe == null) {
            forget(key);
            return earned;
        }
        final var result = recipe.value().assemble(recipeInput);
        if ((!result.is(Items.GOLD_INGOT) && !result.is(ingot)) || (!output.isEmpty()
                && (!ItemStack.isSameItemSameComponents(output, result)
                    || output.getCount() + result.getCount() > output.getMaxStackSize()))) {
            forget(key);
            return earned;
        }
        final Watch watch = same ? previous : new Watch();
        if (watch.id == null) watch.id = identity(furnace, true);
        if (watch.live == null) watch.live = new WeakReference<>(furnace);
        // Fuel can change the nominal cooking time. Restore the actual progress after a
        // skipped tick, recipe switch or reload, including an already running smelt.
        watch.duration = Math.max(1, state.getIntOr("cooking_total_time", recipe.value().cookingTime()));
        watch.elapsed = Math.min(timer, watch.duration - 1);
        watch.recipe = recipe.id().identifier().toString();
        watch.completed = uses.getIntOr(watch.recipe, 0);
        watch.recorded = SilverFurnaceLedger.watch(furnace, watch.recipe);
        watch.input = input.copy();
        watch.output = count;
        if (watches == null) watches = new Long2ObjectOpenHashMap<>(6);
        watches.put(key, watch);
        changed = true;
        sound(watch);
        return earned;
    }

    private void sound(final Watch watch) {
        if (soundElapsed == -1) {
            soundElapsed = Math.max(0, watch.elapsed - 1);
            soundRemaining = watch.duration - soundElapsed;
        }
    }

    private static boolean continues(final Watch watch, final AbstractFurnaceBlockEntity furnace) {
        // Direct replacement must fail even if another tool cloned the furnace's NBT.
        // After an unload, use only the token saved in both halves of the pair.
        if (watch.live != null) return watch.live.get() == furnace;
        return watch.id != null && watch.id.equals(identity(furnace, false));
    }

    private static UUID identity(final AbstractFurnaceBlockEntity furnace, final boolean create) {
        final var components = furnace.components();
        final var data = components.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        final var saved = data.read(FURNACE_ID, UUIDUtil.CODEC).orElse(null);
        if (saved != null || !create) return saved;
        // Mark only a working gold furnace, once. Leave all existing custom data intact.
        final var id = UUID.randomUUID();
        data.store(FURNACE_ID, UUIDUtil.CODEC, id);
        furnace.setComponents(DataComponentMap.builder().addAll(components)
            .set(DataComponents.CUSTOM_DATA, CustomData.of(data)).build());
        furnace.setChanged();
        return id;
    }

    private void forget(final long position) {
        if (watches != null && watches.remove(position) != null) changed = true;
    }

    private int advance(final long position, final Watch watch) {
        changed = true;
        if (++watch.elapsed >= watch.duration) {
            forget(position);
            return 1;
        }
        if (watches == null) watches = new Long2ObjectOpenHashMap<>(6);
        watches.put(position, watch);
        return 0;
    }

    public void save(final ValueOutput output) {
        final var entries = output.childrenList("SilverVatFurnaces");
        if (watches == null) return;
        for (final var row : watches.long2ObjectEntrySet()) {
            final var tag = entries.addChild();
            final var watch = row.getValue();
            tag.putLong("Position", row.getLongKey());
            tag.putInt("Progress", watch.elapsed);
            tag.putInt("Duration", watch.duration);
            tag.putInt("Output", watch.output);
            if (watch.recipe != null) {
                tag.putString("ObservedRecipe", watch.recipe);
                tag.putInt("Completed", watch.completed);
                if (watch.recorded >= 0) tag.putInt("RecordedSmelts", watch.recorded);
            }
            if (watch.id != null) tag.store("FurnaceId", UUIDUtil.CODEC, watch.id);
        }
    }

    public void load(final ValueInput input, final BlockPos vat) {
        watches = null;
        for (final var row : input.childrenListOrEmpty("SilverVatFurnaces")) {
            final long key = row.getLongOr("Position", vat.asLong());
            if (vat.distManhattan(BlockPos.of(key)) != 1) continue;
            final Watch watch = new Watch();
            watch.elapsed = row.getIntOr("Progress", 0);
            watch.duration = row.getIntOr("Duration", 0);
            watch.output = Math.max(0, row.getIntOr("Output", 0));
            watch.recipe = row.getStringOr("ObservedRecipe", "");
            if (watch.recipe.isEmpty()) watch.recipe = null;
            watch.completed = Math.max(0, row.getIntOr("Completed", 0));
            watch.recorded = row.getIntOr("RecordedSmelts", -1);
            watch.id = row.read("FurnaceId", UUIDUtil.CODEC).orElse(null);
            if (watch.elapsed <= 0 || watch.duration < 0 || (watch.duration > 0
                    && (watch.elapsed >= watch.duration || watch.id == null))) continue;
            if (watches == null) watches = new Long2ObjectOpenHashMap<>(6);
            watches.put(key, watch);
        }
    }

    // An output change gives one chance, including when several ingots arrive together.
    // A newly placed vat must not harvest pre-existing gold simply by sitting next to it.
    public static boolean outputIncreased(final int previous, final int current) {
        return previous >= 0 && current > previous;
    }

    // Retain the 2.0.2 position-only API for callers counting full active cycles.
    // Position alone cannot establish that an empty replacement completed a smelt.
    public record FurnaceCycle(long position, boolean active, boolean inputDepleted, int cookingTime) {}

    public int observe(final Collection<FurnaceCycle> furnaces) {
        if (watches != null) watches.keySet().removeIf((long key) ->
            furnaces.stream().noneMatch(cycle -> cycle.position == key));
        int produced = 0;
        for (final FurnaceCycle cycle : furnaces) {
            if (!cycle.active) {
                forget(cycle.position);
                continue;
            }
            Watch watch = watches == null ? null : watches.get(cycle.position);
            if (watch == null || watch.id != null) watch = new Watch();
            watch.duration = Math.max(1, cycle.cookingTime);
            produced += advance(cycle.position, watch);
        }
        return produced;
    }

    public Map<Long,Integer> snapshot() {
        final Map<Long,Integer> result = new HashMap<>();
        if (watches != null) watches.forEach((key, watch) -> result.put(key, watch.elapsed));
        return Map.copyOf(result);
    }

    public void restore(final Map<Long,Integer> progress) {
        watches = new Long2ObjectOpenHashMap<>(6);
        progress.forEach((pos, amount) -> {
            if (amount > 0) {
                final Watch watch = new Watch();
                watch.elapsed = amount;
                watches.put(pos.longValue(), watch);
            }
        });
    }
}
