package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.item.ArchfiendsUrnRecipe;
import com.kadamitas.warlockery.item.BatBallRecipe;
import com.kadamitas.warlockery.item.BindCompassRecipe;
import com.kadamitas.warlockery.item.BindDollRecipe;
import com.kadamitas.warlockery.item.SignContractRecipe;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeSerializer;

public final class ModRecipeSerializers {
    private ModRecipeSerializers() {
    }

    public static void register() {
        registerSynced("bat_ball_from_snares", BatBallRecipe.SERIALIZER);
        registerSynced("bind_doll", BindDollRecipe.SERIALIZER);
        registerSynced("bind_compass", BindCompassRecipe.SERIALIZER);
        registerSynced("combine_rowan_keys", com.kadamitas.warlockery.item.CombineRowanKeysRecipe.SERIALIZER);
        registerSynced("copy_biome_note", com.kadamitas.warlockery.item.CopyBiomeNoteRecipe.SERIALIZER);
        registerSynced("clothing_repair", com.kadamitas.warlockery.item.ClothingRepairRecipe.SERIALIZER);
        registerSynced("mirror_conversion", com.kadamitas.warlockery.item.MirrorConversionRecipe.SERIALIZER);
        registerSynced("potion_shaped", com.kadamitas.warlockery.item.PotionCraftingRecipe.SHAPED);
        registerSynced("potion_shapeless", com.kadamitas.warlockery.item.PotionCraftingRecipe.SHAPELESS);
        registerSynced("hunter_upgrade", com.kadamitas.warlockery.item.HunterUpgradeRecipe.SERIALIZER);
        registerSynced("parasytic_louse_load", com.kadamitas.warlockery.item.ParasyticLouseRecipe.SERIALIZER);
        registerSynced("dream_weaver", com.kadamitas.warlockery.item.DreamWeaverRecipe.SERIALIZER);
        registerSynced("vampire_book_upgrade", com.kadamitas.warlockery.item.manual.VampireBookUpgradeRecipe.SERIALIZER);
        registerSynced("load_biting_belt", com.kadamitas.warlockery.item.LoadBitingBeltRecipe.SERIALIZER);
        registerSynced("sign_contract", SignContractRecipe.SERIALIZER);
        registerSynced("archfiends_urn_upgrade", ArchfiendsUrnRecipe.SERIALIZER);
    }

    // Fabric sends only opted-in serializers. Register and opt in together so viewers use the server's recipes.
    private static void registerSynced(final String path, final RecipeSerializer<?> serializer) {
        RegistrationHandle.create(path, () -> serializer).register(BuiltInRegistries.RECIPE_SERIALIZER);
        RecipeSynchronization.synchronizeRecipeSerializer(serializer);
    }
}
