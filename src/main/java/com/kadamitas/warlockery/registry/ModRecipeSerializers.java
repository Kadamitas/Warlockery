package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.item.ArchfiendsUrnRecipe;
import com.kadamitas.warlockery.item.BatBallRecipe;
import com.kadamitas.warlockery.item.BindCompassRecipe;
import com.kadamitas.warlockery.item.BindDollRecipe;
import com.kadamitas.warlockery.item.SignContractRecipe;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ModRecipeSerializers {
    private ModRecipeSerializers() {
    }

    public static void register() {
        RegistrationHandle.create("bat_ball_from_snares", () -> BatBallRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("bind_doll", () -> BindDollRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("bind_compass", () -> BindCompassRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("combine_rowan_keys", () -> com.kadamitas.warlockery.item.CombineRowanKeysRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("copy_biome_note", () -> com.kadamitas.warlockery.item.CopyBiomeNoteRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("parasytic_louse_load", () -> com.kadamitas.warlockery.item.ParasyticLouseRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("dream_weaver", () -> com.kadamitas.warlockery.item.DreamWeaverRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("vampire_book_upgrade", () -> com.kadamitas.warlockery.item.manual.VampireBookUpgradeRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("load_biting_belt", () -> com.kadamitas.warlockery.item.LoadBitingBeltRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("sign_contract", () -> SignContractRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
        RegistrationHandle.create("archfiends_urn_upgrade", () -> ArchfiendsUrnRecipe.SERIALIZER)
            .register(BuiltInRegistries.RECIPE_SERIALIZER);
    }
}
