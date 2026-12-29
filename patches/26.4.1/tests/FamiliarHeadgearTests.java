package com.kadamitas.warlockery.entity.familiar;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

public final class FamiliarHeadgearTests {
    private static final EquipmentSlot HEAD = EquipmentSlot.HEAD;
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private FamiliarHeadgearTests() {}

    public static void ownerAndReload(final GameTestHelper helper) {
        var owner = player(helper, 6);
        var stranger = player(helper, 8);
        for (String id : List.of("familiar_cat", "toad", "owl")) {
            owner.getInventory().clearContent();
            owner.getInventory().setSelectedSlot(0);
            var pet = spawn(helper, id);
            var hat = witchHat();
            owner.setItemInHand(HAND, hat.copy());
            use(owner, pet, true);
            check(helper, pet.getItemBySlot(HEAD), ItemStack.EMPTY, id + " starts unbound");
            check(helper, owner.getMainHandItem(), hat, id + " leaves the offered hat alone");
            bind(helper, pet, owner);
            var automatic = helmet();
            automatic.set(DataComponents.EQUIPPABLE, Equippable.builder(HEAD).setEquipOnInteract(true).build());
            stranger.setItemInHand(HAND, automatic.copy());
            use(stranger, pet, false);
            check(helper, stranger.getMainHandItem(), automatic, id + " blocks automatic equipping by a stranger");
            check(helper, pet.getItemBySlot(HEAD), ItemStack.EMPTY, id + " keeps the head slot free");
            use(owner, pet, true);
            check(helper, pet.getItemBySlot(HEAD), hat, id + " wears the named witch hat");
            check(helper, owner.getMainHandItem(), ItemStack.EMPTY, id + " takes one hat");
            var helmet = helmet();
            stranger.setItemInHand(HAND, helmet.copy());
            use(stranger, pet, true);
            check(helper, stranger.getMainHandItem(), helmet, id + " refuses a stranger's swap");
            stranger.setItemInHand(HAND, ItemStack.EMPTY);
            use(stranger, pet, true);
            check(helper, stranger.getMainHandItem(), ItemStack.EMPTY, id + " refuses a stranger's removal");
            check(helper, pet.getItemBySlot(HEAD), hat, id + " keeps its owner's hat");

            owner.setItemInHand(HAND, helmet.copy());
            use(owner, pet, true);
            check(helper, owner.getMainHandItem(), hat, id + " returns the previous hat intact");
            pet = reload(helper, pet);
            helper.assertTrue(CreatureBehaviorState.isOwnedBy(pet, owner.getUUID()), id + " retains its owner");
            check(helper, pet.getItemBySlot(HEAD), helmet, id + " reloads the damaged helmet");
            helper.assertTrue(pet.getDropChances().isPreserved(HEAD), id + " preserves owner-supplied equipment");
            owner.getInventory().setSelectedSlot(1);
            use(owner, pet, true);
            check(helper, owner.getMainHandItem(), helmet, id + " returns the exact helmet to an empty hand");
            check(helper, pet.getItemBySlot(HEAD), ItemStack.EMPTY, id + " clears the equipment slot");
            helper.assertValueEqual(count(owner, hat), 1, id + " returns the hat once");
            helper.assertValueEqual(count(owner, helmet), 1, id + " returns the helmet once");
            helper.assertTrue(drops(helper, owner).isEmpty(), id + " leaves no duplicate drops");
            pet.discard();
        }
        convertedKitten(helper, owner);
        helper.succeed();
    }

    private static void convertedKitten(GameTestHelper helper, ServerPlayer owner) {
        var cat = helper.spawn(EntityTypes.CAT, new BlockPos(7, 2, 7));
        cat.tame(owner);
        cat.setBaby(true);
        helper.assertTrue(AnimalFamiliarMob.bind(helper.getLevel(), cat, owner, 2400), "bind the tamed kitten");
        var replacements = helper.getLevel().getEntitiesOfClass(AnimalFamiliarMob.class, cat.getBoundingBox().inflate(1));
        helper.assertValueEqual(replacements.size(), 1, "one familiar replaces the kitten");
        var pet = replacements.getFirst();
        helper.assertTrue(pet.isBaby() && pet.getType() == ModEntities.ALL.get("familiar_cat").get(),
            "the new familiar is still a kitten");
        checkSize(helper, pet, 0.5F, "converted kitten");
        owner.setItemInHand(HAND, witchHat());
        use(owner, pet, true);
        check(helper, pet.getItemBySlot(HEAD), witchHat(), "the kitten wears its owner's hat");
        pet.refreshDimensions();
        checkSize(helper, pet, 0.5F, "kitten in a hat");
        pet.getAttribute(Attributes.SCALE).setBaseValue(1.5);
        pet.refreshDimensions();
        checkSize(helper, pet, 0.75F, "kitten at 150% scale");
        pet.setBaby(false);
        checkSize(helper, pet, 1.5F, "adult at 150% scale");
        pet.getAttribute(Attributes.SCALE).setBaseValue(1.0);
        pet.refreshDimensions();
        checkSize(helper, pet, 1.0F, "adult in a hat");
        use(owner, pet, true);
        check(helper, owner.getMainHandItem(), witchHat(), "retrieve the same hat after growing up");
        checkSize(helper, pet, 1.0F, "adult without a hat");
        pet.discard();
    }

    private static void checkSize(GameTestHelper helper, AnimalFamiliarMob pet, float multiplier, String stage) {
        var adult = pet.getType().getDimensions();
        var box = pet.getBoundingBox();
        float width = adult.width() * multiplier;
        helper.assertTrue(Math.abs(box.getXsize() - width) < 1e-5 && Math.abs(box.getZsize() - width) < 1e-5,
            stage + " width " + box.getXsize() + ", expected " + width);
        helper.assertTrue(Math.abs(box.getYsize() - adult.height() * multiplier) < 1e-5,
            stage + " height " + box.getYsize() + ", expected " + adult.height() * multiplier);
        helper.assertValueEqual(pet.getEyeHeight(), adult.eyeHeight() * multiplier, stage + " eye height");
    }

    public static void owlParcel(final GameTestHelper helper) {
        var owner = player(helper, 6);
        var owl = spawn(helper, "owl");
        bind(helper, owl, owner);
        var parcel = helmet();
        var hat = witchHat();
        owner.setItemInHand(HAND, parcel.copy());
        use(owner, owl, false);
        check(helper, owner.getMainHandItem(), ItemStack.EMPTY, "normal use sends the helmet as a parcel");
        check(helper, owl.getItemBySlot(HEAD), ItemStack.EMPTY, "the owl does not wear its parcel");
        var automatic = helmet();
        automatic.set(DataComponents.EQUIPPABLE, Equippable.builder(HEAD).setEquipOnInteract(true).build());
        owner.setItemInHand(HAND, automatic.copy());
        use(owner, owl, false);
        check(helper, owner.getMainHandItem(), automatic, "a busy owl refuses a second parcel");
        check(helper, owl.getItemBySlot(HEAD), ItemStack.EMPTY, "a failed delivery cannot equip the item");
        owner.setItemInHand(HAND, hat.copy());
        use(owner, owl, true);
        check(helper, owner.getMainHandItem(), ItemStack.EMPTY, "a busy owl accepts a hat");
        owl = reload(helper, owl);
        use(owner, owl, false);
        helper.assertValueEqual(count(owner, parcel), 1, "normal use retrieves the original parcel after reload");
        check(helper, owl.getItemBySlot(HEAD), hat, "parcel retrieval leaves the hat in place");

        owner.getInventory().setSelectedSlot(1);
        var letter = new ItemStack(Items.PAPER);
        owner.setItemInHand(HAND, letter.copy());
        use(owner, owl, true);
        check(helper, owner.getMainHandItem(), ItemStack.EMPTY, "a non-hat still goes to the courier");
        use(owner, owl, true);
        check(helper, owner.getMainHandItem(), hat, "sneak-use retrieves headgear before cargo");
        check(helper, owl.getItemBySlot(HEAD), ItemStack.EMPTY, "headgear removal clears the owl's head");
        helper.assertValueEqual(count(owner, letter), 0, "the letter is still on the owl");
        owner.getInventory().setSelectedSlot(2);
        use(owner, owl, false);
        helper.assertValueEqual(count(owner, letter), 1, "the letter can still be collected");
        helper.assertValueEqual(count(owner, hat), 1, "only one hat came back");
        helper.assertValueEqual(count(owner, parcel), 1, "only one helmet came back");
        owl.discard();
        helper.succeed();
    }

    public static void swaps(final GameTestHelper helper) {
        var owner = player(helper, 6);
        var pet = spawn(helper, "toad");
        bind(helper, pet, owner);
        var restricted = helmet();
        restricted.set(DataComponents.EQUIPPABLE, Equippable.builder(HEAD).setAllowedEntities(EntityTypes.PLAYER).build());
        for (var invalid : List.of(new ItemStack(Items.IRON_CHESTPLATE), restricted)) {
            owner.setItemInHand(HAND, invalid.copy());
            use(owner, pet, true);
            check(helper, owner.getMainHandItem(), invalid, "incompatible equipment stays in hand");
            check(helper, pet.getItemBySlot(HEAD), ItemStack.EMPTY, "the toad cannot wear that item");
        }
        pet.addTag("warlockery_poison_toad");
        owner.setItemInHand(HAND, witchHat());
        use(owner, pet, true);
        check(helper, owner.getMainHandItem(), witchHat(), "a timed summon cannot take its owner's hat");
        check(helper, pet.getItemBySlot(HEAD), ItemStack.EMPTY, "temporary toads wear no headgear");
        pet.removeTag("warlockery_poison_toad");
        var cursed = helmet();
        cursed.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.BINDING_CURSE), 1);
        owner.setItemInHand(HAND, cursed.copy());
        use(owner, pet, true);
        check(helper, owner.getMainHandItem(), ItemStack.EMPTY, "the cursed helmet was equipped");
        use(owner, pet, true);
        check(helper, pet.getItemBySlot(HEAD), cursed, "binding blocks survival removal");
        check(helper, owner.getMainHandItem(), ItemStack.EMPTY, "survival removal returns no copy");
        var hat = witchHat();
        owner.setItemInHand(HAND, hat.copy());
        use(owner, pet, true);
        check(helper, owner.getMainHandItem(), hat, "the rejected swap costs nothing");
        check(helper, pet.getItemBySlot(HEAD), cursed, "binding blocks survival swaps");
        pet.discard();

        // The mock player's gameMode() always reports its constructor argument.
        var creative = GameTestMockPlayers.connect(helper, GameType.CREATIVE);
        creative.setPos(owner.position());
        var cat = spawn(helper, "familiar_cat");
        bind(helper, cat, creative);
        creative.setItemInHand(HAND, cursed.copy());
        use(creative, cat, true);
        check(helper, cat.getItemBySlot(HEAD), cursed, "creative equips a cursed helmet");
        creative.setItemInHand(HAND, hat.copy());
        use(creative, cat, true);
        check(helper, creative.getMainHandItem(), hat, "creative keeps the offered hat");
        check(helper, cat.getItemBySlot(HEAD), hat, "creative can replace a bound helmet");
        helper.assertValueEqual(count(creative, cursed), 1, "creative returns the displaced helmet once");
        cat.discard();

        pet = spawn(helper, "toad");
        bind(helper, pet, owner);
        use(owner, pet, true);
        check(helper, pet.getItemBySlot(HEAD), hat, "the toad wears the hat before the full inventory swap");
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            owner.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        }
        var pumpkin = new ItemStack(Items.CARVED_PUMPKIN);
        owner.setItemInHand(HAND, pumpkin.copyWithCount(2));
        use(owner, pet, true);
        check(helper, owner.getMainHandItem(), pumpkin, "one item stays in the stack");
        check(helper, pet.getItemBySlot(HEAD), pumpkin, "one pumpkin is equipped");
        var drops = drops(helper, owner);
        helper.assertValueEqual(drops.size(), 1, "a full inventory produces one drop");
        check(helper, drops.getFirst().getItem(), hat, "the dropped hat retains its name");
        helper.assertValueEqual(count(owner, hat), 0, "the dropped hat was not also added to inventory");
        drops.getFirst().discard();
        pet.discard();
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper, int x) {
        var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(x, 2, 7))));
        player.getInventory().clearContent();
        player.getInventory().setSelectedSlot(0);
        return player;
    }

    private static AnimalFamiliarMob spawn(GameTestHelper helper, String id) {
        var pet = (AnimalFamiliarMob) ModEntities.ALL.get(id).get().create(helper.getLevel(), EntitySpawnReason.EVENT);
        helper.assertTrue(pet != null, id + " registered");
        pet.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 7))));
        helper.assertTrue(helper.getLevel().addFreshEntity(pet), "spawn " + id);
        return pet;
    }

    private static void bind(GameTestHelper helper, AnimalFamiliarMob pet, ServerPlayer owner) {
        helper.assertTrue(AnimalFamiliarMob.bind(helper.getLevel(), pet, owner, 2400), "bind the familiar");
    }

    private static void use(ServerPlayer player, AnimalFamiliarMob pet, boolean sneak) {
        player.setShiftKeyDown(sneak);
        player.interactOn(pet, HAND, Vec3.ZERO);
    }

    private static AnimalFamiliarMob reload(GameTestHelper helper, AnimalFamiliarMob original) {
        var level = helper.getLevel();
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        original.saveWithoutId(output);
        var saved = output.buildResult();
        original.discard();
        var restored = (AnimalFamiliarMob) original.getType().create(level, EntitySpawnReason.LOAD);
        helper.assertTrue(restored != null, "recreate the registered familiar");
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        helper.assertTrue(level.addFreshEntity(restored), "load the saved familiar into the level");
        return restored;
    }

    private static ItemStack witchHat() {
        var stack = new ItemStack(ModItems.ALL.get("witchhat").get());
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Night shift"));
        return stack;
    }

    private static ItemStack helmet() {
        var stack = new ItemStack(Items.IRON_HELMET);
        stack.setDamageValue(19);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Courier"));
        return stack;
    }

    private static int count(ServerPlayer player, ItemStack expected) {
        return player.getInventory().getNonEquipmentItems().stream()
            .filter(stack -> ItemStack.isSameItemSameComponents(expected, stack)).mapToInt(ItemStack::getCount).sum();
    }

    private static List<ItemEntity> drops(GameTestHelper helper, ServerPlayer player) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3));
    }

    private static void check(GameTestHelper helper, ItemStack actual, ItemStack expected, String what) {
        helper.assertTrue(ItemStack.matches(actual, expected), what + ", expected " + expected + ", got " + actual);
    }
}
