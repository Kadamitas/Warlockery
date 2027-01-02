package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.item.ArchfiendsUrnRecipe;
import com.kadamitas.warlockery.item.BatBallRecipe;
import com.kadamitas.warlockery.item.BindCompassRecipe;
import com.kadamitas.warlockery.item.BindDollRecipe;
import com.kadamitas.warlockery.item.SignContractRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipeSerializers {
    public static final DeferredRegister<RecipeSerializer<?>> REGISTRY =
        DeferredRegister.create(Registries.RECIPE_SERIALIZER, Warlockery.MOD_ID);

    static {
        REGISTRY.register("bat_ball_from_snares", () -> BatBallRecipe.SERIALIZER);
        REGISTRY.register("bind_compass", () -> BindCompassRecipe.SERIALIZER);
        REGISTRY.register("combine_rowan_keys", () -> com.kadamitas.warlockery.item.CombineRowanKeysRecipe.SERIALIZER);
        REGISTRY.register("copy_biome_note", () -> com.kadamitas.warlockery.item.CopyBiomeNoteRecipe.SERIALIZER);
        REGISTRY.register("clothing_repair", () -> com.kadamitas.warlockery.item.ClothingRepairRecipe.SERIALIZER);
        REGISTRY.register("mirror_conversion", () -> com.kadamitas.warlockery.item.MirrorConversionRecipe.SERIALIZER);
        REGISTRY.register("potion_shaped", () -> com.kadamitas.warlockery.item.PotionCraftingRecipe.SHAPED);
        REGISTRY.register("potion_shapeless", () -> com.kadamitas.warlockery.item.PotionCraftingRecipe.SHAPELESS);
        REGISTRY.register("hunter_upgrade", () -> com.kadamitas.warlockery.item.HunterUpgradeRecipe.SERIALIZER);
        REGISTRY.register("parasytic_louse_load", () -> com.kadamitas.warlockery.item.ParasyticLouseRecipe.SERIALIZER);
        REGISTRY.register("dream_weaver", () -> com.kadamitas.warlockery.item.DreamWeaverRecipe.SERIALIZER);
        REGISTRY.register("vampire_book_upgrade", () -> com.kadamitas.warlockery.item.manual.VampireBookUpgradeRecipe.SERIALIZER);
        REGISTRY.register("load_biting_belt", () -> com.kadamitas.warlockery.item.LoadBitingBeltRecipe.SERIALIZER);
        REGISTRY.register("bind_doll", () -> BindDollRecipe.SERIALIZER);
        REGISTRY.register("sign_contract", () -> SignContractRecipe.SERIALIZER);
        REGISTRY.register("archfiends_urn_upgrade", () -> ArchfiendsUrnRecipe.SERIALIZER);
    }

    private ModRecipeSerializers() {
    }
}
