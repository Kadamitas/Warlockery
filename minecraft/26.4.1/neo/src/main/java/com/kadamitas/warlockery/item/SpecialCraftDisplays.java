package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.trap.CritterSnareBlock;
import com.kadamitas.warlockery.block.trap.CritterSnarePayload;
import com.kadamitas.warlockery.item.manual.ManualItem;
import com.kadamitas.warlockery.item.manual.ManualProgress;
import com.kadamitas.warlockery.item.manual.VampireBookUpgradeRecipe;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;

/** Examples for the books and crafting viewers. No example is registered as a gameplay recipe. */
public enum SpecialCraftDisplays {
    ARCHFIENDS_URN_UPGRADE(ArchfiendsUrnRecipe::new, SpecialCraftDisplays::urns),
    BAT_BALL_FROM_SNARES(BatBallRecipe::new, SpecialCraftDisplays::batBall),
    BIND_COMPASS(BindCompassRecipe::new, rows -> rows.add(item("playercompass"), vial(EntityTypes.PLAYER))),
    BIND_DOLL(BindDollRecipe::new, SpecialCraftDisplays::dolls),
    COMBINE_ROWAN_KEYS(CombineRowanKeysRecipe::new, SpecialCraftDisplays::keys),
    COPY_BIOME_NOTE(CopyBiomeNoteRecipe::new, SpecialCraftDisplays::notes),
    DREAM_WEAVER(DreamWeaverRecipe::new, SpecialCraftDisplays::weaves),
    LOAD_BITING_BELT(LoadBitingBeltRecipe::new, rows -> doses(rows, "bitingbelt")),
    PARASYTIC_LOUSE_LOAD(ParasyticLouseRecipe::new, rows -> doses(rows, "louse")),
    SIGN_CONTRACT(SignContractRecipe::new, SpecialCraftDisplays::contracts),
    VAMPIRE_BOOK_UPGRADE(VampireBookUpgradeRecipe::new, rows -> rows.add(item("vampirebook"), item("ingredient_vbook_page")));

    public static final List<String> IDS = Arrays.stream(values()).map(SpecialCraftDisplays::path).toList();

    private final Supplier<? extends CustomRecipe> recipe;
    private final Consumer<Rows> populate;

    SpecialCraftDisplays(final Supplier<? extends CustomRecipe> recipe, final Consumer<Rows> populate) {
        this.recipe = recipe;
        this.populate = populate;
    }

    public String path() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Class<? extends CustomRecipe> recipeClass() {
        return recipe.get().getClass();
    }

    public static List<Example> examples(final String recipePath) {
        for (final var display : values()) {
            if (display.path().equals(recipePath)) return display.examples();
        }
        return List.of();
    }

    /** Resolve after tag synchronization. Every call owns its stacks and uses the actual assembly rules. */
    public List<Example> examples() {
        final var rows = new Rows(recipe.get());
        populate.accept(rows);
        return List.copyOf(rows.examples);
    }

    public record Example(int width, int height, boolean shapeless, List<ItemStack> inputs, ItemStack output) {}

    /** Explain the bits of an example stack that its ordinary item tooltip does not describe. */
    public static Optional<Component> detail(final ItemStack stack) {
        if (stack.is(ModItems.ALL.get("crittersnare").get())
            && CritterSnareBlock.storedCritter(stack) == CritterSnarePayload.BAT) {
            return Optional.of(EntityTypes.BAT.getDescription());
        }
        if (stack.getItem() instanceof RowanKeyItem) {
            return Optional.of(Component.translatable("tooltip.warlockery.crafting.bound_doors",
                RowanKeyState.read(stack).doors().size()));
        }
        if (stack.getItem() instanceof ManualItem manual && ManualProgress.isObservations(manual.profile())) {
            return Optional.of(Component.translatable("tooltip.warlockery.crafting.torn_pages",
                ManualProgress.insertedTornPages(manual.profile(), stack.copy())));
        }
        if (stack.getItem() instanceof BitingBeltItem) {
            return BitingBeltState.read(stack).helpful().flatMap(BitingBeltState.StoredEffect::resolve).map(effect -> {
                final var name = PotionContents.getPotionDescription(effect.getEffect(), effect.getAmplifier());
                return effect.endsWithin(20) ? name : Component.translatable(
                    "potion.withDuration", name, MobEffectUtil.formatDuration(effect, 1.0F, 20.0F));
            });
        }
        return Optional.empty();
    }

    private static final class Rows {
        private final CustomRecipe recipe;
        private final List<Example> examples = new ArrayList<>();

        Rows(final CustomRecipe recipe) {
            this.recipe = recipe;
        }

        void add(final ItemStack... cells) {
            final boolean shapeless = cells.length != 9;
            final int width = shapeless ? cells.length : 3;
            final int height = shapeless ? 1 : 3;
            final var inputs = List.of(cells);
            final var result = recipe.assemble(CraftingInput.of(width, height, inputs));
            if (!result.isEmpty()) examples.add(new Example(width, height, shapeless, inputs, result));
        }
    }

    private static ItemStack item(final String path) {
        return new ItemStack(ModItems.ALL.get(path).get());
    }

    private static void urns(final Rows rows) {
        for (int sockets = 1; sockets < ArchfiendsUrnState.CAPACITY; sockets++) {
            rows.add(ArchfiendsUrnState.empty(sockets), ArchfiendsUrnState.empty(1));
        }
    }

    private static void batBall(final Rows rows) {
        final var snare = CritterSnareBlock.snareStack(ModItems.ALL.get("crittersnare").get(), CritterSnarePayload.BAT);
        rows.add(new ItemStack(Items.SLIME_BALL), snare, new ItemStack(Items.SLIME_BALL),
            snare.copy(), ItemStack.EMPTY, snare.copy(),
            new ItemStack(Items.SLIME_BALL), snare.copy(), new ItemStack(Items.SLIME_BALL));
    }

    private static ItemStack vial(final EntityType<?> type) {
        final var sample = item("sympathetic_vial");
        // Reserved example identities. Never read players, nearby entities or real locations for a preview.
        final var identity = new UUID(0, BuiltInRegistries.ENTITY_TYPE.getId(type) + 1L);
        new SympatheticBinding(identity, type.getDescription().getString(),
            BuiltInRegistries.ENTITY_TYPE.getKey(type).toString()).write(sample);
        sample.set(DataComponents.LORE, new ItemLore(List.of(
            Component.translatable("tooltip.warlockery.sympathetic_vial.bound", type.getDescription()))));
        return sample;
    }

    private static void dolls(final Rows rows) {
        for (final var kind : DollKind.values()) {
            if (kind == DollKind.TEMPLATE || kind == DollKind.DEATH_GUARD || kind == DollKind.BLOOD_LINK) continue;
            rows.add(item(kind.id()), vial(kind == DollKind.HEXING ? EntityTypes.WOLF : EntityTypes.PLAYER));
        }
        rows.add(item(DollKind.BLOOD_LINK.id()), vial(EntityTypes.PLAYER), vial(EntityTypes.SHEEP));
    }

    private static void keys(final Rows rows) {
        rows.add(key(0), key(1));
        rows.add(rows.examples.getFirst().output().copy(), key(2));
    }

    private static ItemStack key(final int index) {
        final var key = item("ingredient_door_key");
        new RowanKeyState(List.of(new RowanKeyState.Door(Level.OVERWORLD.identifier(), new BlockPos(index, 64, 0)))).write(key);
        return key;
    }

    private static void notes(final Rows rows) {
        for (final var id : List.of("ingredient_book_biomes", "bookbiomes2")) {
            final var book = item(id);
            BiomeNoteState.write(book, Biomes.PLAINS.identifier());
            rows.add(book, new ItemStack(Items.PAPER));
        }
    }

    private static void doses(final Rows rows, final String carrier) {
        // Start with a familiar bottle. Assembly filters the complete registry, including modded equivalents.
        rows.add(item(carrier), PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS));
        for (final var potion : BuiltInRegistries.POTION) {
            if (potion != Potions.SWIFTNESS.value()) {
                rows.add(item(carrier), PotionContents.createItemStack(Items.POTION, BuiltInRegistries.POTION.wrapAsHolder(potion)));
            }
        }
    }

    private static void contracts(final Rows rows) {
        for (final var contract : BuiltInRegistries.ITEM.getTagOrEmpty(WarlockeryTags.Items.INFERNAL_CONTRACTS)) {
            rows.add(new ItemStack(contract.value()), vial(EntityTypes.PLAYER));
        }
    }

    private static void weaves(final Rows rows) {
        for (int mask = 0; mask < 4; mask++) {
            final boolean longLeft = (mask & 1) != 0;
            final boolean longRight = (mask & 2) != 0;
            weave(rows, splash(longLeft ? Potions.LONG_SWIFTNESS : Potions.SWIFTNESS),
                splash(longRight ? Potions.LONG_SLOWNESS : Potions.SLOWNESS), false);
            weave(rows, splash(longLeft ? Potions.LONG_STRENGTH : Potions.STRENGTH),
                splash(longRight ? Potions.LONG_WEAKNESS : Potions.WEAKNESS), false);
            if (mask == 0) weave(rows, splash(Potions.STRONG_HEALING), item("ingredient_mellifluous_hunger"), false);
            if (!longRight) {
                weave(rows, item("brew_flowing_spirit"), item(longLeft ? "ingredient_brew_sleep" : "brew_sleeping"), false);
            }
            weave(rows, splash(longLeft ? Potions.LONG_POISON : Potions.POISON),
                splash(longRight ? Potions.LONG_NIGHT_VISION : Potions.NIGHT_VISION), true);
        }
    }

    private static ItemStack splash(final Holder<Potion> potion) {
        return PotionContents.createItemStack(Items.SPLASH_POTION, potion);
    }

    private static void weave(final Rows rows, final ItemStack left, final ItemStack right, final boolean nightmare) {
        final String thread = nightmare ? "ingredient_tormented_twine" : "ingredient_fanciful_thread";
        rows.add(left, item("ingredient_diamond_vapour"), right,
            item(thread), new ItemStack(Items.ITEM_FRAME), item(thread),
            new ItemStack(Items.FEATHER), item("ingredient_tormented_twine"), new ItemStack(Items.FEATHER));
    }
}
