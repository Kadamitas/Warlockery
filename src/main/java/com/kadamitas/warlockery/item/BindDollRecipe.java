package com.kadamitas.warlockery.item;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Read the source vial before the recipient in row-major crafting order. Rebinding preserves wear and realm. */
public final class BindDollRecipe extends CustomRecipe {
    private static final BindDollRecipe INSTANCE = new BindDollRecipe();
    public static final RecipeSerializer<BindDollRecipe> SERIALIZER =
        new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public RecipeSerializer<BindDollRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(final CraftingInput input, final Level level) {
        final ItemStack result = assemble(input);
        if (result.isEmpty() || !DollWorldBoundary.matchesOrigin(result,
            com.kadamitas.warlockery.dream.SpiritWorldRuntime.isSpiritWorld(level))) return false;
        if (!(level instanceof ServerLevel server)) return true;
        // Offline players can still be bound. All activations check the target's current realm again.
        return java.util.stream.Stream.concat(SympatheticBinding.read(result).stream(), DollItem.recipient(result).stream())
            .flatMap(binding -> binding.resolve(server.getServer()).stream())
            .allMatch(target -> DollWorldBoundary.sameSide(level, target));
    }

    @Override
    public ItemStack assemble(final CraftingInput input) {
        if (input.ingredientCount() < 2 || input.ingredientCount() > 3) return ItemStack.EMPTY;
        ItemStack doll = ItemStack.EMPTY;
        final var samples = new java.util.ArrayList<SympatheticBinding>(2);
        for (final ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof DollItem item && item.kind() != DollKind.TEMPLATE && doll.isEmpty()) {
                doll = stack;
            } else if (stack.getItem() instanceof SympatheticVialItem) {
                final var sample = SympatheticBinding.read(stack);
                if (sample.isEmpty()) return ItemStack.EMPTY;
                samples.add(sample.orElseThrow());
            } else {
                return ItemStack.EMPTY;
            }
        }
        if (doll.isEmpty()) return ItemStack.EMPTY;
        final var item = (DollItem) doll.getItem();
        final boolean linked = item.kind() == DollKind.BLOOD_LINK;
        if (samples.size() != (linked ? 2 : 1)) return ItemStack.EMPTY;
        if (linked && samples.getFirst().targetId().equals(samples.getLast().targetId())) return ItemStack.EMPTY;
        final ItemStack result = doll.copyWithCount(1);
        item.bindFromVial(result, samples.getFirst());
        if (linked) item.bindRecipient(result, samples.getFirst(), samples.getLast());
        return result;
    }
}
