package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.lycan.HunterBoltItem;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class HunterEquipmentGameTests {
    private HunterEquipmentGameTests() {}

    private static ItemStack item(final String key) {
        return new ItemStack(ModItems.ALL.get(key).get());
    }

    private static void equip(final Player player) {
        player.setItemSlot(EquipmentSlot.HEAD, item("werewolf_hunter_hat"));
        player.setItemSlot(EquipmentSlot.CHEST, item("werewolf_hunter_coat_dawn"));
        player.setItemSlot(EquipmentSlot.LEGS, item("werewolf_hunter_leggings_silvered"));
        player.setItemSlot(EquipmentSlot.FEET, item("werewolf_hunter_boots"));
    }

    private static boolean draw(final Player player, final int ticks) {
        final var bow = player.getMainHandItem();
        bow.use(player.level(), player, InteractionHand.MAIN_HAND);
        if (!player.isUsingItem()) return false;
        final boolean result = bow.getItem().releaseUsing(bow, player.level(), player, 72_000 - ticks);
        player.stopUsingItem();
        return result;
    }

    public static void handbowCyclesBoltsAndCapturesItsShot(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3))));
        final var bow = item("handbow");
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        final var stake = item("ingredient_bolt_stake");
        final var nullifier = item("ingredient_bolt_anti_magic");
        player.getInventory().setItem(1, stake.copy());
        player.getInventory().setItem(2, nullifier.copy());
        player.setShiftKeyDown(true);
        helper.assertTrue(!draw(player, 9) && HandbowItem.loaded(bow).isEmpty(), "a short draw cannot load");
        helper.assertTrue(draw(player, 10) && HandbowItem.loaded(bow).is(stake.getItem())
            && player.getInventory().countItem(stake.getItem()) == 0, "ten ticks load one wooden bolt");
        helper.assertTrue(draw(player, 10) && HandbowItem.loaded(bow).is(nullifier.getItem())
            && player.getInventory().countItem(stake.getItem()) == 1, "cycling gives back the unfired bolt");
        equip(player);
        MagicPathState.infuse(player, MagicPath.GRAVE);
        player.setShiftKeyDown(false);
        helper.assertTrue(draw(player, 20) && HandbowItem.loaded(bow).isEmpty() && bow.getDamageValue() == 2,
            "a single shot empties the chamber and costs two durability");
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        final var shots = level.getEntitiesOfClass(AbstractArrow.class, player.getBoundingBox().inflate(3),
            arrow -> arrow.getOwner() == player);
        helper.assertTrue(shots.size() == 1 && shots.getFirst().entityTags().contains(HunterBoltItem.POWERED)
            && MagicPathState.reserve(player, MagicPath.GRAVE) == 0, "mixed armor powers the shot at launch");
        shots.getFirst().discard();
        helper.succeed();
    }

    private static ItemStack craft(final GameTestHelper helper, final int width, final ItemStack... items) {
        final var level = helper.getLevel();
        final var input = CraftingInput.of(width, items.length / width, List.of(items));
        return level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value().assemble(input);
    }

    private static void checkHunterUpgrades(final GameTestHelper helper) {
        for (final String piece : List.of("hat", "coat", "leggings", "boots")) {
            final String id = "werewolf_hunter_" + piece;
            final var plain = item(id);
            helper.assertTrue(plain.getRarity() == Rarity.UNCOMMON, "hunter clothing is uncommon");
            plain.setDamageValue(9);
            plain.set(DataComponents.CUSTOM_NAME, Component.literal("Patrol"));
            plain.enchant(helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.UNBREAKING), 1);
            final var dyed = craft(helper, 2, plain, new ItemStack(Items.DYE.pick(DyeColor.BLUE)));
            final var color = dyed.get(DataComponents.DYED_COLOR);
            helper.assertTrue(color != null && !plain.has(DataComponents.DYED_COLOR), "dye a copy of " + piece);
            final var dust = item("ingredient_silverdust");
            final var herb = item("ingredient_wolfsbane");
            final var thread = new ItemStack(Items.STRING);
            final var silver = craft(helper, 3, dust, herb, dust, herb, dyed, herb, dust, thread, dust);
            final var garlic = item("garlic");
            final var empty = ItemStack.EMPTY;
            final var dawn = craft(helper, 3, empty, garlic, empty, garlic, silver, garlic, empty, thread, empty);
            helper.assertTrue(silver.is(item(id + "_silvered").getItem()) && dawn.is(item(id + "_dawn").getItem()),
                "both shaped upgrades produce the next tier of " + piece);
            for (final var upgraded : List.of(silver, dawn)) {
                helper.assertTrue(upgraded.getDamageValue() == 9 && upgraded.isEnchanted()
                    && upgraded.getHoverName().getString().equals("Patrol") && color.equals(upgraded.get(DataComponents.DYED_COLOR))
                    && !plain.get(DataComponents.EQUIPPABLE).equals(upgraded.get(DataComponents.EQUIPPABLE)),
                    "upgrades retain wear, enchantment, name and color but equip the new material");
                final var recolored = craft(helper, 2, upgraded, new ItemStack(Items.DYE.pick(DyeColor.RED)));
                helper.assertTrue(recolored.is(upgraded.getItem()) && !color.equals(recolored.get(DataComponents.DYED_COLOR))
                    && recolored.getDamageValue() == 9 && recolored.isEnchanted(), "each tier can be dyed again");
            }
        }
    }

    // Keep incoming damage and resulting wear constant across GameTest server difficulty settings.
    private static DamageSource strike(final LivingEntity attacker) {
        return new DamageSource(attacker.damageSources().mobAttack(attacker).typeHolder(), attacker) {
            @Override
            public boolean scalesWithDifficulty() {
                return false;
            }
        };
    }

    private static void landPearl(final Player player, final Vec3 landing) {
        new ThrownEnderpearl(player.level(), player, new ItemStack(Items.ENDER_PEARL)) {
            void land() {
                snapTo(landing);
                level().addFreshEntity(this);
                onHit(new BlockHitResult(landing, Direction.UP, BlockPos.containing(landing).below(), false));
            }
        }.land();
    }

    public static void hunterArmorResistsItsPreyWithoutWear(final GameTestHelper helper) {
        checkHunterUpgrades(helper);
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3))));
        equip(player);
        player.doTick();
        final var hat = player.getItemBySlot(EquipmentSlot.HEAD);
        final var coat = player.getItemBySlot(EquipmentSlot.CHEST);
        final var legs = player.getItemBySlot(EquipmentSlot.LEGS);
        final var boots = player.getItemBySlot(EquipmentSlot.FEET);
        helper.assertTrue(player.getArmorValue() == 7, "hunter armor has cloth defense");
        final var wolf = (LivingEntity) helper.spawn(ModEntities.ALL.get("werewolf").get(),
            new BlockPos(5, 2, 3), EntitySpawnReason.EVENT);
        final float before = player.getHealth();
        player.hurtServer(level, strike(wolf), 8.0F);
        helper.assertTrue(Math.abs(before - player.getHealth() - 3.36F) < 0.001F,
            "five silver-treated points absorb 50 percent, two untreated points absorb eight");
        helper.assertTrue(boots.getDamageValue() == 2 && hat.getDamageValue() == 2
            && coat.getDamageValue() == 0 && legs.getDamageValue() == 0,
            "a werewolf wears the two untreated pieces only");
        wolf.discard();

        final var vampire = (LivingEntity) helper.spawn(ModEntities.ALL.get("vampire").get(),
            new BlockPos(5, 2, 4), EntitySpawnReason.EVENT);
        player.damageCooldownTime = 0;
        final float afterWolf = player.getHealth();
        player.hurtServer(level, strike(vampire), 8.0F);
        helper.assertTrue(Math.abs(afterWolf - player.getHealth() - 4.32F) < 0.001F,
            "three garlic-treated points absorb 30 percent, four ordinary points absorb sixteen");
        helper.assertTrue(boots.getDamageValue() == 4 && hat.getDamageValue() == 4
            && coat.getDamageValue() == 0 && legs.getDamageValue() == 2,
            "a vampire wears silvered leggings but the Dawn coat is protected");
        vampire.discard();

        final var cow = helper.spawn(EntityTypes.COW, new BlockPos(5, 2, 5));
        player.damageCooldownTime = 0;
        player.hurtServer(level, strike(cow), 8.0F);
        helper.assertTrue(boots.getDamageValue() == 6 && hat.getDamageValue() == 6
            && coat.getDamageValue() == 2 && legs.getDamageValue() == 4,
            "unrelated attacks still wear every slot once");
        cow.discard();

        player.damageCooldownTime = 0;
        player.setHealth(player.getMaxHealth());
        final Vec3 start = player.position();
        final Vec3 landing = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(7, 2, 5)));
        landPearl(player, landing);
        helper.assertTrue(player.position().equals(start) && player.getHealth() == player.getMaxHealth(),
            "a mixed suit stops an Ender Pearl without teleport damage");
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        landPearl(player, landing);
        helper.assertTrue(player.position().distanceToSqr(landing) < 0.01, "removing one piece restores pearl travel");
        helper.succeed();
    }

    public static void hunterArrowsAndDeathRobeBeforeArmor(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3))));
        final var quiver = item("stonebrokers_quiver");
        helper.assertTrue(quiver.hasFoil() && quiver.getRarity() == Rarity.EPIC, "the quiver has an epic glint");
        player.setItemSlot(EquipmentSlot.CHEST, quiver);
        final var bow = new ItemStack(Items.BOW);
        final var ammo = player.getProjectile(bow);
        helper.assertTrue(ammo.is(Items.ARROW), "an empty inventory still supplies a bow arrow");
        final var arrow = new Arrow(level, player, ammo, bow);
        arrow.setDeltaMovement(1.0, 0.0, 0.0);
        level.addFreshEntity(arrow);
        helper.assertTrue(arrow.getDeltaMovement().x == 1.5 && arrow.pickup == AbstractArrow.Pickup.CREATIVE_ONLY,
            "the quiver boosts the shot once and prevents free arrow pickups");
        arrow.setOwner(null);
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        final var shot = level.damageSources().arrow(arrow, null);
        final var cow = helper.spawn(EntityTypes.COW, new BlockPos(5, 2, 3));
        cow.setOnGround(true);
        cow.needsSync = false;
        final float before = cow.getHealth();
        cow.hurtServer(level, shot, 2.0F);
        final var weakness = cow.getEffect(MobEffects.WEAKNESS);
        helper.assertTrue(before - cow.getHealth() == 2.0F && weakness != null
            && weakness.getDuration() == 200 && weakness.getAmplifier() == 0,
            "a grounded target receives ten seconds of Weakness I after the shooter is gone");
        cow.damageCooldownTime = 0;
        cow.setOnGround(true);
        cow.jumpFromGround();
        helper.assertTrue(cow.onGround() && cow.needsSync, "jump starts before the ground flag changes");
        cow.hurtServer(level, shot, 2.0F);
        helper.assertTrue(before - cow.getHealth() == 8.0F, "the marked arrow triples its damage during takeoff");
        cow.discard();

        final var armor = new ItemStack(Items.IRON_CHESTPLATE);
        player.setItemSlot(EquipmentSlot.CHEST, armor);
        player.doTick();
        helper.assertTrue(!HunterBoltItem.holyWeakness(player), "a living player is not weak to a Bone Bolt");
        item("ingredient_brew_grave").finishUsingItem(level, player);
        helper.assertTrue(HunterBoltItem.holyWeakness(player), "the active Grave brew counts as undead");
        final var bolt = new Arrow(level, player, item("ingredient_bolt_holy"), new ItemStack(Items.CROSSBOW));
        final var boneHit = level.damageSources().arrow(bolt, null);
        final float afterArmor = CombatRules.getDamageAfterAbsorb(player, 16.0F, boneHit, player.getArmorValue(), 0.0F);
        final float prior = player.getHealth();
        player.hurtServer(level, boneHit, 11.0F);
        helper.assertTrue(armor.getDamageValue() == 4 && Math.abs(prior - player.getHealth() - afterArmor) < 0.001F,
            "a Bone Bolt floors 11 × 1.5 to 16 before armor and applies its bonus once");
        bolt.discard();

        player.damageCooldownTime = 0;
        player.setHealth(player.getMaxHealth());
        final var robe = item("deathsrobe");
        player.setItemSlot(EquipmentSlot.CHEST, robe);
        player.doTick();
        player.hurtServer(level, player.damageSources().inFire(), 12.0F);
        final var resistance = player.getEffect(MobEffects.FIRE_RESISTANCE);
        helper.assertTrue(robe.getDamageValue() == 0 && player.getHealth() == player.getMaxHealth()
            && resistance != null && resistance.getDuration() == 100, "the robe stops fire before armor wears");
        player.setItemSlot(EquipmentSlot.HEAD, item("deathscowl"));
        player.setItemSlot(EquipmentSlot.FEET, item("deathsfeet"));
        player.setItemInHand(InteractionHand.MAIN_HAND, item("deathshand"));
        helper.assertTrue(player.getMainHandItem().getRarity() == Rarity.EPIC && robe.getRarity() == Rarity.EPIC,
            "the Hand and robe have epic rarity");
        player.doTick();
        player.damageCooldownTime = 0;
        player.setOnGround(true);
        player.jumpFromGround();
        final float capped = CombatRules.getDamageAfterAbsorb(player, 7.0F, shot, player.getArmorValue(),
            (float) player.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        player.hurtServer(level, shot, 4.0F);
        helper.assertTrue(robe.getDamageValue() == 1 && Math.abs(player.getMaxHealth() - player.getHealth() - capped) < 0.001F,
            "the full disguise with the Hand caps a boosted hit at seven before armor");
        arrow.discard();
        helper.succeed();
    }

    public static void hunterSuitAndDoseCrafts(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        equip(player);
        helper.assertTrue(EquipmentSetEffects.wearsCompleteHunterSet(player), "mixed tiers count as a suit");
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        helper.assertTrue(!EquipmentSetEffects.wearsCompleteHunterSet(player), "a missing piece breaks the suit");
        final var recipe = new LoadBitingBeltRecipe();
        final var belt = item("bitingbelt");
        final var dose = PotionContents.createItemStack(Items.POTION, Potions.POISON);
        final var result = recipe.assemble(CraftingInput.of(2, 1, List.of(belt, dose)));
        helper.assertTrue(!result.isEmpty() && BitingBeltState.read(result).helpful().isPresent()
            && BitingBeltState.read(belt).equals(BitingBeltState.EMPTY), "crafting doses a copy of the belt");
        helper.assertTrue(recipe.assemble(CraftingInput.of(3, 1, List.of(belt, dose, dose))).isEmpty(),
            "only one potion can be added at a time");
        final var hood = item("deathscowl");
        player.setItemInHand(InteractionHand.MAIN_HAND, hood);
        helper.assertTrue(DeathHoodItem.gazeEnabled(hood), "the death gaze defaults to enabled");
        player.setShiftKeyDown(true);
        hood.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(!DeathHoodItem.gazeEnabled(hood.copy()), "the hood retains a disabled gaze");
        helper.succeed();
    }
}
