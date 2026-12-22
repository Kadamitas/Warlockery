package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.item.ArchfiendsUrnRecipe;
import com.kadamitas.warlockery.item.BindCompassRecipe;
import com.kadamitas.warlockery.item.SignContractRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipeSerializers {
    public static final DeferredRegister<RecipeSerializer<?>> REGISTRY =
        DeferredRegister.create(Registries.RECIPE_SERIALIZER, Warlockery.MOD_ID);

    static {
        REGISTRY.register("bind_compass", () -> BindCompassRecipe.SERIALIZER);
        REGISTRY.register("sign_contract", () -> SignContractRecipe.SERIALIZER);
        REGISTRY.register("archfiends_urn_upgrade", () -> ArchfiendsUrnRecipe.SERIALIZER);
    }

    private ModRecipeSerializers() {
    }
}
