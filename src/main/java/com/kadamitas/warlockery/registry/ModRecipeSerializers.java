package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.item.ArchfiendsUrnRecipe;
import com.kadamitas.warlockery.item.BindCompassRecipe;
import com.kadamitas.warlockery.item.SignContractRecipe;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModRecipeSerializers {
    private ModRecipeSerializers() {
    }

    public static void register() {
        RegistrationHandle.create("bind_compass", () -> BindCompassRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("sign_contract", () -> SignContractRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("archfiends_urn_upgrade", () -> ArchfiendsUrnRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
    }
}
