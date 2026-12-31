package com.kadamitas.warlockery.mixin;

import com.kadamitas.warlockery.registry.LegacyGearIds;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Item.class)
public abstract class LegacyGearCodecMixin {
    // Forge's holder lookup bypasses missing-mapping aliases. Only retry unknown item IDs.
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/DefaultedRegistry;holderByNameCodec()Lcom/mojang/serialization/Codec;"))
    private static Codec<Holder<Item>> warlockery$legacyGear(final Codec<Holder<Item>> original) {
        return Codec.withAlternative(original, Identifier.CODEC.<Holder<Item>>comapFlatMap(id -> {
            final var replacement = LegacyGearIds.replacement(id);
            if (replacement == null) return DataResult.error(() -> "Unknown item " + id);
            return BuiltInRegistries.ITEM.get(replacement)
                .<DataResult<Holder<Item>>>map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "Missing replacement " + replacement));
        }, holder -> holder.unwrapKey().orElseThrow().identifier()));
    }
}
