package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.block.entity.AltarSurface;
import com.kadamitas.warlockery.block.entity.DollShelfBlockEntity;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.brew.BrewEffectSpec;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.brew.BrewRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewCloudRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewDelivery;
import com.kadamitas.warlockery.brew.custom.CustomBrewFormula;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.util.GameTestAltars;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.item.DollItem;
import com.kadamitas.warlockery.item.DollMendingSchedule;
import com.kadamitas.warlockery.item.DollRules;
import com.kadamitas.warlockery.ritual.hex.HexKind;
import com.kadamitas.warlockery.ritual.hex.HexRuntime;
import com.kadamitas.warlockery.ritual.hex.HexState;
import com.kadamitas.warlockery.crafting.AltarUpgradeResolver;
import com.kadamitas.warlockery.transformation.SupernaturalAdvancement;
import com.kadamitas.warlockery.transformation.SupernaturalProgression;
import com.kadamitas.warlockery.transformation.WerewolfProgressionRules;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.UUID;
import java.util.List;
import java.util.stream.IntStream;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class WarlockeryGameTests {
    private WarlockeryGameTests() {
    }

    private static CustomBrewFormula customStrengthFormula(final CustomBrewDelivery delivery, final boolean skipEntities) {
        return new CustomBrewFormula(
            List.of("warlockery:test_strength"),
            List.of("minecraft:strength"),
            delivery,
            List.of(new BrewEffectSpec("minecraft:strength", 200, 0)),
            List.of(),
            8,
            1,
            0,
            1,
            1,
            1,
            0,
            0x932423,
            1.0F,
            1.0F,
            false,
            false,
            skipEntities,
            false,
            0
        );
    }

    public static void ritualSessionsRejectDuplicateCenters(final GameTestHelper helper) {
        final RitualSessionData sessions = RitualSessionData.get(helper.getLevel());
        final BlockPos center = helper.absolutePos(new BlockPos(1, 1, 1));
        final Identifier ritual = Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "sanctity");
        helper.assertTrue(sessions.start(center, ritual, UUID.randomUUID(), 40, 0), "first ritual session should start");
        helper.assertFalse(sessions.start(center, ritual, UUID.randomUUID(), 40, 0), "duplicate ritual session must be rejected");
        helper.assertTrue(sessions.isActive(center), "session should remain active");
        helper.succeed();
    }

    public static void drinkableCustomBrewAppliesItsFormula(final GameTestHelper helper) {
        final Zombie target = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(1, 1, 1));
        final CustomBrewFormula blocked = customStrengthFormula(CustomBrewDelivery.DRINKABLE, true);
        helper.assertValueEqual(
            CustomBrewRuntime.applyDrinkEffects(helper.getLevel(), blocked, target),
            0,
            "skip-entity formula result"
        );
        helper.assertFalse(target.hasEffect(MobEffects.STRENGTH), "skip-entity formula must not affect the drinker");
        final CustomBrewFormula active = customStrengthFormula(CustomBrewDelivery.DRINKABLE, false);
        helper.assertValueEqual(
            CustomBrewRuntime.applyDrinkEffects(helper.getLevel(), active, target),
            1,
            "drinkable formula result"
        );
        helper.assertTrue(target.hasEffect(MobEffects.STRENGTH), "drinkable formula must affect the drinker");

        target.removeEffect(MobEffects.STRENGTH);
        target.setNoAi(true);
        target.setNoGravity(true);
        final CustomBrewFormula gas = customStrengthFormula(CustomBrewDelivery.GAS, false);
        final AreaEffectCloud cloud = new AreaEffectCloud(helper.getLevel(), target.getX(), target.getY(), target.getZ());
        cloud.setWaitTime(gas.delivery().cloudWaitTime());
        cloud.setRadius(gas.delivery().cloudRadius(gas.radius()));
        cloud.applyComponentsFromItemStack(CustomBrewRuntime.createOutput(gas));
        cloud.setPotionContents(PotionContents.EMPTY);
        CustomBrewCloudRuntime.mark(cloud, gas.delivery());
        helper.assertTrue(helper.getLevel().addFreshEntity(cloud), "custom brew cloud must spawn");
        final CustomBrewFormula stored = CustomBrewRuntime.read(cloud).orElseThrow();
        helper.assertValueEqual(
            CustomBrewRuntime.applyEffectsTo(helper.getLevel(), stored, target, cloud, null),
            1,
            "gas contact applies the stored dose"
        );
        helper.assertValueEqual(target.getEffect(MobEffects.STRENGTH).getDuration(), 100,
            "gas halves the 200 tick status without reducing its amplifier");
        helper.assertValueEqual(CustomBrewCloudRuntime.dissipate(helper.getLevel(), target.blockPosition(), 1),
            1, "the single occupied gas cell is tracked at spawn");
        helper.assertFalse(cloud.isAlive(), "the cloud ends when no gas remains");

        final AreaEffectCloud late = new AreaEffectCloud(helper.getLevel(), target.getX(), target.getY(), target.getZ());
        late.applyComponentsFromItemStack(CustomBrewRuntime.createOutput(gas));
        late.setPotionContents(PotionContents.EMPTY);
        helper.assertTrue(helper.getLevel().addFreshEntity(late), "unmarked cloud must spawn");
        helper.assertValueEqual(CustomBrewCloudRuntime.dissipate(helper.getLevel(), target.blockPosition(), 1),
            0, "unmarked clouds cannot expose a target");
        CustomBrewCloudRuntime.mark(late, gas.delivery());
        helper.assertValueEqual(CustomBrewCloudRuntime.dissipate(helper.getLevel(), target.blockPosition(), 1),
            1, "a cloud marked after spawn becomes active");
        helper.succeed();
    }

    public static void sanctityWardRepelsHostilesImmediately(final GameTestHelper helper) {
        // Ritual completion starts upkeep immediately, after the casting cost has been paid.
        withPoweredAltar(helper, new BlockPos(1, 1, 1), 16, altar -> {
            final BlockPos relativeCenter = new BlockPos(8, 1, 8);
            final BlockPos center = helper.absolutePos(relativeCenter);
            final Zombie target = helper.spawn(EntityTypes.ZOMBIE, relativeCenter.offset(1, 0, -1));
            target.snapTo(center.getX() + 1.5, center.getY(), center.getZ() - 0.5);
            final Vec3 before = new Vec3(0.04, 0.0, -0.03);
            target.setDeltaMovement(before);
            RitualManager.INSTANCE.complete(
                helper.getLevel(), center, null,
                Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "sanctity"), 0
            );
            helper.assertTrue(
                RitualWardData.get(helper.getLevel()).contains(
                    RitualWardType.SANCTITY,
                    target.position(),
                    helper.getLevel().getGameTime()
                ),
                "sanctity must create an active ward"
            );
            helper.assertValueEqual(altar.availablePower(), 15, "sanctity pays the first tick of upkeep immediately");
            final Vec3 impulse = target.getDeltaMovement().subtract(before);
            helper.assertTrue(Math.abs(impulse.x - 0.22) < 1.0E-6, "sanctity must immediately push east by 0.22");
            helper.assertTrue(Math.abs(impulse.z + 0.22) < 1.0E-6, "sanctity must immediately push north by 0.22");
            helper.succeed();
        });
    }

    public static void murderousFlockSpawnsTargetedHexBats(final GameTestHelper helper) {
        final BlockPos relativeCenter = new BlockPos(1, 1, 1);
        final BlockPos center = helper.absolutePos(relativeCenter);
        final Zombie target = helper.spawn(EntityTypes.ZOMBIE, relativeCenter);
        final BrewRuntime.ImpactResult result = BrewRuntime.handleImpact(
            helper.getLevel(), BrewKind.MURDEROUS_FLOCK, Vec3.atCenterOf(center), null, null
        );
        final List<Mob> flock = helper.getLevel().getEntitiesOfClass(
            Mob.class,
            new AABB(center).inflate(8.0),
            entity -> entity instanceof ArcaneCreature creature
                && creature.creatureKind() == ArcaneCreature.CreatureKind.HEX_BAT
        );
        helper.assertTrue(result.affectedEntities() >= 3, "murderous flock must report its summoned bats");
        helper.assertTrue(flock.size() >= 3, "murderous flock must summon at least three hex bats");
        helper.assertTrue(flock.stream().allMatch(entity -> entity.getTarget() == target),
            "every summoned hex bat must acquire a nearby victim");
        helper.succeed();
    }

    public static void fertilityGrowsAndCures(final GameTestHelper helper) {
        final BlockPos relativeCenter = new BlockPos(8, 1, 8);
        final BlockPos center = helper.absolutePos(relativeCenter);
        // The first pulse visits the four-block crop ring and entities farther than three blocks out.
        final BlockPos cropRelative = relativeCenter.east(4);
        helper.setBlock(cropRelative.below(), Blocks.FARMLAND);
        helper.setBlock(cropRelative, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 0));
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        player.snapTo(center.getX() + 3.5, center.getY(), center.getZ() + 1.5);
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
        player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 200));
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200));
        final ZombieVillager zombieVillager = helper.spawn(EntityTypes.ZOMBIE_VILLAGER, relativeCenter.offset(-3, 0, -1));
        zombieVillager.snapTo(center.getX() - 2.5, center.getY(), center.getZ() - 0.5);

        RitualManager.INSTANCE.complete(
            helper.getLevel(), center, player,
            Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "fertility")
        , 0);

        helper.assertTrue(helper.getBlockState(cropRelative).getValue(CropBlock.AGE) > 0,
            "the first fertility pulse must grow wheat four blocks from the center");
        helper.assertFalse(player.hasEffect(MobEffects.POISON), "fertility must cure poison");
        helper.assertFalse(player.hasEffect(MobEffects.NAUSEA), "fertility must cure nausea");
        helper.assertFalse(player.hasEffect(MobEffects.BLINDNESS), "fertility must cure blindness");
        helper.assertTrue(zombieVillager.isRemoved(), "fertility must cure zombie villagers");
        helper.assertTrue(!helper.getLevel().getEntitiesOfClass(Villager.class, new AABB(center).inflate(4.0)).isEmpty(),
            "fertility must create a restored villager");
        helper.succeed();
    }

    public static void allRegisteredCreaturesInstantiate(final GameTestHelper helper) {
        helper.assertTrue(ModEntities.ALL.containsKey("village_guard"), "Village Guard missing from creature registry");
        helper.assertValueEqual(ModEntities.ALL.size(), 49, "registered creature count");
        ModEntities.ALL.forEach((id, registration) -> {
            final Entity entity = registration.get().create(helper.getLevel(), EntitySpawnReason.TRIGGERED);
            helper.assertTrue(entity != null, "entity factory returned null for " + id);
            if (entity instanceof ArcaneCreature creature) {
                helper.assertValueEqual(creature.creatureKind(), ModEntities.kindFor(id), "creature kind for " + id);
            }
            if (entity != null) entity.discard();
        });
        helper.succeed();
    }

    public static void wolfAltarFinalTrialCompletesOnce(final GameTestHelper helper) {
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        final ItemStack offerings = new ItemStack(Items.BEEF, 2);
        SupernaturalAdvancement.beginWerewolf(player);
        SupernaturalProgression.setLevel(player, SupernaturalProgression.Path.WEREWOLF, 9);
        SupernaturalProgression.setCounter(
            player,
            SupernaturalProgression.Path.WEREWOLF,
            WerewolfProgressionRules.Metric.TRUSTED_PREY_DEFEATED_WHILE_TRANSFORMED,
            1
        );

        final var finalTrial = SupernaturalAdvancement.useWolfAltar(player, offerings);
        helper.assertTrue(finalTrial.advanced(), "completed final Wolf Altar trial must advance");
        helper.assertValueEqual(
            SupernaturalProgression.level(player, SupernaturalProgression.Path.WEREWOLF),
            10,
            "werewolf level after final trial"
        );
        helper.assertValueEqual(offerings.getCount(), 2, "non-offering final trial must not consume held items");

        final var completedPath = SupernaturalAdvancement.useWolfAltar(player, offerings);
        helper.assertFalse(completedPath.advanced(), "completed Wolf Altar path must not advance again");
        helper.assertValueEqual(offerings.getCount(), 2, "completed path must not consume held items");
        helper.succeed();
    }

    public static void deathGuardRestoresFullHealthWithoutTotemEffects(final GameTestHelper helper) {
        final var player = connectedSurvivalPlayer(helper);
        final ItemStack doll = boundDoll(player, "death_guard_doll");
        player.getInventory().setItem(0, doll);
        player.setHealth(4.0F);
        final float maximum = player.getMaxHealth();
        final LivingDamageEvent.Pre event = damageEvent(player, helper.getLevel().damageSources().generic(), 20.0F);
        DollItem.handleDamage(event);
        helper.assertValueEqual(event.getNewDamage(), 0.0F, "lethal damage after death guard");
        helper.assertValueEqual(player.getHealth(), maximum, "death guard restores exactly the full existing maximum");
        helper.assertValueEqual(player.getMaxHealth(), maximum, "death guard must not change maximum health");
        helper.assertValueEqual(player.getAbsorptionAmount(), 0.0F, "death guard must not add absorption hearts");
        helper.assertFalse(player.hasEffect(MobEffects.REGENERATION), "death guard must not apply Totem regeneration");
        helper.assertFalse(player.hasEffect(MobEffects.ABSORPTION), "death guard must not apply Totem absorption");
        helper.assertFalse(player.hasEffect(MobEffects.FIRE_RESISTANCE), "death guard must not apply Totem fire resistance");
        helper.assertFalse(doll.isEmpty(), "death guard must remain reusable after activation");
        helper.assertValueEqual(doll.getDamageValue(), 1, "death guard durability spent");
        helper.succeed();
    }

    public static void shelvedMendingDollsRepairOncePerSecond(final GameTestHelper helper) {
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        final ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(20);
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);

        final ItemStack firstDoll = boundDoll(player, "tool_mending_doll");
        final ItemStack secondDoll = boundDoll(player, "tool_mending_doll");
        final BlockPos firstShelfPosition = new BlockPos(0, 1, 1);
        final BlockPos secondShelfPosition = new BlockPos(2, 1, 1);
        helper.setBlock(firstShelfPosition, ModBlocks.ALL.get("doll_shelf").get());
        helper.setBlock(secondShelfPosition, ModBlocks.ALL.get("doll_shelf").get());
        final DollShelfBlockEntity firstShelf = helper.getBlockEntity(
            firstShelfPosition,
            DollShelfBlockEntity.class
        );
        final DollShelfBlockEntity secondShelf = helper.getBlockEntity(
            secondShelfPosition,
            DollShelfBlockEntity.class
        );
        final var registries = helper.getLevel().registryAccess();
        final var display = new DollShelfBlockEntity(firstShelf.getBlockPos(), firstShelf.getBlockState());
        firstShelf.setItem(8, firstDoll);
        display.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, registries, firstShelf.getUpdateTag(registries)));
        helper.assertTrue(ItemStack.matches(display.getItem(8), new ItemStack(firstDoll.getItem()))
            && DollItem.isBound(firstShelf.getItem(8)), "shelf sends the doll type and slot while preserving the private binding");

        firstShelf.setItem(0, firstShelf.removeItemNoUpdate(8));
        display.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, registries, firstShelf.getUpdatePacket().getTag()));
        helper.assertTrue(display.getItem(8).isEmpty()
            && ItemStack.matches(display.getItem(0), new ItemStack(firstDoll.getItem())),
            "moving a doll replaces its previous slot in the display packet");
        firstShelf.clearContent();
        display.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, registries, firstShelf.getUpdatePacket().getTag()));
        helper.assertTrue(display.isEmpty(), "emptying the shelf clears the final displayed doll");

        firstShelf.setItem(0, firstDoll);
        secondShelf.setItem(0, secondDoll);

        final int[] previousDamage = {sword.getDamageValue()};
        final int[] repairs = {0};
        final long[] previousRepairTick = {-1L};
        helper.onEachTick(() -> {
            final int currentDamage = sword.getDamageValue();
            if (currentDamage == previousDamage[0]) {
                return;
            }
            helper.assertValueEqual(
                previousDamage[0] - currentDamage,
                DollRules.DURABILITY_REPAIRED_PER_CHARGE,
                "one shelf mending repair per cycle"
            );
            if (previousRepairTick[0] >= 0L) {
                helper.assertTrue(
                    helper.getTick() - previousRepairTick[0] >= DollMendingSchedule.INTERVAL_TICKS,
                    "duplicate shelved dolls must not repair inside the same second"
                );
            }
            repairs[0]++;
            previousDamage[0] = currentDamage;
            previousRepairTick[0] = helper.getTick();
            helper.assertValueEqual(
                firstDoll.getDamageValue() + secondDoll.getDamageValue(),
                repairs[0],
                "exactly one shelved doll charge per repair"
            );
            if (repairs[0] == 2) {
                helper.succeed();
            }
        });
    }

    public static void attunedStoneTransfersThroughNormalBlockUse(final GameTestHelper helper) {
        final BlockPos relative = new BlockPos(4, 1, 4);
        withPoweredAltar(helper, relative, 500, altar -> {
            final ServerPlayer player = connectedSurvivalPlayer(helper);
            final BlockPos absolute = helper.absolutePos(relative);
            player.setPos(Vec3.atBottomCenterOf(absolute.north(2)));
            final ItemStack stone = new ItemStack(ModItems.ALL.get("ingredient_attuned_stone").get());
            player.setItemInHand(InteractionHand.MAIN_HAND, stone);
            final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.NORTH, absolute, false);
            player.gameMode.useItemOn(player, helper.getLevel(), stone, InteractionHand.MAIN_HAND, hit);
            helper.assertValueEqual(com.kadamitas.warlockery.item.AttunedStoneItem.storedPower(stone), 250,
                "normal block interaction reaches the stone's withdrawal instead of the altar status action");
            helper.assertValueEqual(altar.getPower(), 250, "withdrawal conserves altar power");
            player.setShiftKeyDown(true);
            player.gameMode.useItemOn(player, helper.getLevel(), stone, InteractionHand.MAIN_HAND, hit);
            helper.assertValueEqual(com.kadamitas.warlockery.item.AttunedStoneItem.storedPower(stone), 0,
                "crouched block interaction returns the charge");
            helper.assertValueEqual(altar.getPower(), 500, "deposit restores the original altar reserve");
            helper.assertValueEqual(stone.getCount(), 1, "power transfers preserve the stone");
            helper.assertValueEqual(altar.attachmentCount(), 0, "the portable stone never becomes an altar attachment");
            helper.succeed();
        });
    }
    public static void altarAttachmentsInstallRenderAndShiftRemove(final GameTestHelper helper) {
        final BlockPos relativePosition = new BlockPos(1, 1, 1);
        final BlockPos position = helper.absolutePos(relativePosition);
        GameTestAltars.place(helper, List.of(relativePosition));
        final AltarBlockEntity altar = helper.getBlockEntity(relativePosition, AltarBlockEntity.class);
        final ServerPlayer player = connectedSurvivalPlayer(helper);
        final BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(position), Direction.UP, position, false);

        final var knifeItem = ModItems.ALL.get("ritual_knife").get();
        final ItemStack ritualKnife = new ItemStack(knifeItem);
        player.setItemInHand(InteractionHand.MAIN_HAND, ritualKnife);
        helper.getLevel().getBlockState(position).useItemOn(
            ritualKnife,
            helper.getLevel(),
            player,
            InteractionHand.MAIN_HAND,
            hit
        );
        helper.assertTrue(altar.hasRangeFocus(), "ritual knife attachment must activate the altar range focus");
        helper.assertValueEqual(altar.attachmentCount(), 1, "ritual knife attachment count");

        final var candelabraItem = ModItems.ALL.get("candelabra").get();
        final ItemStack candelabra = new ItemStack(candelabraItem);
        player.setItemInHand(InteractionHand.MAIN_HAND, candelabra);
        helper.getLevel().getBlockState(position).useItemOn(
            candelabra,
            helper.getLevel(),
            player,
            InteractionHand.MAIN_HAND,
            hit
        );
        helper.assertValueEqual(altar.attachmentCount(), 2, "altar upgrade attachment count");
        helper.assertValueEqual(
            AltarUpgradeResolver.resolve(altar.attachmentUpgrades()).rechargeMultiplier(),
            3,
            "attached candelabra recharge multiplier"
        );
        helper.assertValueEqual(altar.attachmentStacks().size(), 2, "client-visible attachment snapshots");

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(true);
        helper.getLevel().getBlockState(position).useWithoutItem(helper.getLevel(), player, hit);
        helper.assertValueEqual(altar.attachmentCount(), 1, "centered shift-click removes one attachment");
        helper.assertTrue(altar.hasRangeFocus(), "a tie on an incomplete altar favors the latest attachment");
        helper.getLevel().getBlockState(position).useWithoutItem(helper.getLevel(), player, hit);
        helper.assertValueEqual(altar.attachmentCount(), 0, "second shift-click removes the ritual knife");
        helper.assertFalse(altar.hasRangeFocus(), "removing the ritual knife must clear the range focus");
        player.setShiftKeyDown(false);

        helper.assertTrue(altar.installAttachment(new ItemStack(knifeItem)), "reinstall ritual knife");
        helper.assertTrue(altar.installAttachment(new ItemStack(candelabraItem)), "reinstall candelabra");
        final var blade = AltarSurface.offerings(altar).stream().filter(offer -> offer.stack().is(knifeItem))
            .findFirst().orElseThrow();
        takeDisplayedOffering(helper, player, blade);
        helper.assertFalse(altar.hasRangeFocus(), "the selected knife comes off an incomplete altar first");
        helper.assertTrue(altar.installAttachment(new ItemStack(knifeItem)), "restore knife before breaking");
        helper.destroyBlock(relativePosition);
        helper.assertItemEntityCountIs(knifeItem, relativePosition, 1.0, 1);
        helper.assertItemEntityCountIs(candelabraItem, relativePosition, 1.0, 1);

        player.getInventory().setSelectedSlot(8);
        assertAltarSurface(helper, player, new BlockPos(6, 1, 6), 3, 2);
        assertAltarSurface(helper, player, new BlockPos(20, 1, 20), 2, 3);
        helper.succeed();
    }

    private static void assertAltarSurface(
        final GameTestHelper helper, final ServerPlayer player, final BlockPos origin, final int width, final int depth
    ) {
        final BlockPos opposite = origin.offset(width - 1, 0, depth - 1);
        final List<BlockPos> tiles = BlockPos.betweenClosedStream(origin, opposite).map(BlockPos::immutable).toList();
        GameTestAltars.place(helper, tiles);
        final AltarBlockEntity owner = helper.getBlockEntity(origin, AltarBlockEntity.class);
        final AltarBlockEntity other = helper.getBlockEntity(opposite, AltarBlockEntity.class);
        final Item knife = ModItems.ALL.get("ritual_knife").get();
        final Item chalice = ModItems.ALL.get("chalice").get();
        final Item candelabra = ModItems.ALL.get("candelabra").get();
        for (final Item item : List.of(knife, chalice, Items.SKELETON_SKULL, candelabra)) {
            helper.assertTrue(owner.installAttachment(new ItemStack(item)), "attach " + item + " to one corner");
        }
        final var offerings = AltarSurface.offerings(other);
        helper.assertValueEqual(offerings.size(), 4, "the opposite corner sees all four offerings");
        helper.assertValueEqual(offerings.stream().map(AltarSurface.Offering::tile).distinct().count(), 4L,
            "each offering occupies a separate altar tile");
        final List<BlockPos> positions = tiles.stream().map(helper::absolutePos).toList();
        helper.assertTrue(offerings.stream().allMatch(offer -> positions.contains(offer.tile())),
            "all offerings lie on the altar");

        // Pick a middle insertion on a different tile so a last-in-first-out fallback cannot pass.
        final var remote = offerings.stream()
            .filter(offer -> !offer.tile().equals(owner.getBlockPos()))
            .filter(offer -> offer.stack().is(chalice) || offer.stack().is(Items.SKELETON_SKULL))
            .findFirst().orElseThrow();
        final Item selected = remote.stack().getItem();
        takeDisplayedOffering(helper, player, remote);
        helper.assertValueEqual(owner.attachmentCount(), 3, "the display tile removes one item from its owner");
        helper.assertTrue(owner.hasRangeFocus(), "taking an upgrade leaves the knife in place");
        final var remaining = AltarSurface.offerings(other);
        helper.assertValueEqual(remaining.size(), 3, "the surface updates after a removal");
        helper.assertTrue(remaining.stream().noneMatch(offer -> offer.stack().is(selected)),
            "the selected upgrade disappears from the surface");
        final var blade = remaining.stream().filter(offer -> offer.stack().is(knife)).findFirst().orElseThrow();
        takeDisplayedOffering(helper, player, blade);
        helper.assertValueEqual(owner.attachmentCount(), 2, "only two upgrades remain on the owner");
        helper.assertFalse(owner.hasRangeFocus(), "taking the displayed knife clears the range focus");
        owner.removeAllAttachments();
    }

    private static void takeDisplayedOffering(
        final GameTestHelper helper, final ServerPlayer player, final AltarSurface.Offering offer
    ) {
        final BlockPos tile = offer.tile();
        final Item item = offer.stack().getItem();
        final int before = player.getInventory().countItem(item);
        final Vec3 point = new Vec3(offer.x(), tile.getY() + 1.0, offer.z());
        player.setShiftKeyDown(true);
        helper.getLevel().getBlockState(tile).useWithoutItem(helper.getLevel(), player,
            new BlockHitResult(point, Direction.UP, tile, false));
        player.setShiftKeyDown(false);
        helper.assertValueEqual(player.getInventory().countItem(item), before + 1, "retrieve exactly one " + item);
    }

    public static void malformedChalkRingIsRejectedEvenWithTheRightCounts(final GameTestHelper helper) {
        final BlockPos center = new BlockPos(8, 2, 8);
        placeRing(helper, center, ChalkCircleLayout.Size.SMALL, "circleglyphritual");
        final BlockPos wrongMark = center.offset(0, 0, ChalkCircleLayout.Size.SMALL.radius());
        placeSupportedGlyph(helper, wrongMark, "circleglyphinfernal");
        placeSupportedGlyph(helper, center.offset(0, 0, 2), "circleglyphritual");
        helper.assertFalse(
            ChalkCircleLayout.matches(
                helper.getLevel(),
                helper.absolutePos(center),
                java.util.Map.of("circleglyphritual", 8)
            ),
            "a misplaced replacement mark must not hide a broken ring"
        );
        helper.succeed();
    }

    private static void placeRing(
        final GameTestHelper helper,
        final BlockPos center,
        final ChalkCircleLayout.Size size,
        final String glyph
    ) {
        size.offsets().stream().map(center::offset).forEach(position -> placeSupportedGlyph(helper, position, glyph));
    }

    private static void placeSupportedGlyph(
        final GameTestHelper helper,
        final BlockPos position,
        final String glyph
    ) {
        helper.setBlock(position.below(), Blocks.STONE);
        helper.setBlock(position, ModBlocks.ALL.get(glyph).get());
    }

    public static void hexGuardBlocksHostileHex(final GameTestHelper helper) {
        final var player = connectedSurvivalPlayer(helper);
        final ItemStack doll = boundDoll(player, "hex_guard_doll");
        player.getInventory().setItem(0, doll);
        helper.assertTrue(DollItem.tryBlockHex(player), "hex guard must report that it blocked the hex");
        helper.assertValueEqual(doll.getDamageValue(), 1, "hex guard durability spent");
        HexRuntime.apply(player, HexKind.HEAT_METAL, 200);
        helper.assertTrue(HexState.isActive(player, HexKind.HEAT_METAL), "Heat Metal must begin active");
        HexRuntime.tick(new EntityTickEvent.Post(player));
        helper.assertFalse(HexState.isActive(player, HexKind.HEAT_METAL), "hex guard must remove Heat Metal");
        helper.assertValueEqual(doll.getDamageValue(), 2, "Heat Metal protection must spend durability");
        helper.succeed();
    }

    public static void machineProfileProcessesARealInventory(final GameTestHelper helper) {
        final BlockPos relative = new BlockPos(1, 1, 1);
        final BlockPos absolute = helper.absolutePos(relative);
        helper.setBlock(relative, ModBlocks.ALL.get("spinningwheel").get());
        final MagicMachineBlockEntity machine = helper.getBlockEntity(relative, MagicMachineBlockEntity.class);
        final BlockPos altarRelative = new BlockPos(4, 1, 4);
        withPoweredAltar(helper, altarRelative, 0, altar -> {
            machine.setItem(0, new ItemStack(Items.STRING, 8));
            IntStream.range(0, 20).forEach(_ -> MagicMachineBlockEntity.serverTick(
                helper.getLevel(), absolute, helper.getLevel().getBlockState(absolute), machine
            ));
            helper.assertValueEqual(machine.getItem(0).getCount(), 8,
                "an unpowered machine preserves its waiting ingredients");
            helper.assertValueEqual(machine.getProgress(), 0,
                "an unpowered machine cannot advance its recipe");
            helper.assertValueEqual(altar.receivePower(180), 180,
                "power arrives after the waiting machine has cached its recipe");
            assertAltarServiceReach(helper, altarRelative, altar);
            final int powerBefore = totalAltarPower(helper, altarRelative);
            IntStream.range(0, 300).forEach(_ -> MagicMachineBlockEntity.serverTick(
                helper.getLevel(), absolute, helper.getLevel().getBlockState(absolute), machine
            ));
            helper.assertTrue(machine.getItem(0).isEmpty(), "spinning wheel must consume eight string");
            helper.assertTrue(machine.getItem(4).is(Items.COBWEB), "spinning wheel must produce a cobweb");
            helper.assertValueEqual(machine.getItem(4).getCount(), 1, "spinning wheel output count");
            helper.assertValueEqual(
                powerBefore - totalAltarPower(helper, altarRelative),
                180,
                "spinning consumes exactly 180 altar power across the six-block altar"
            );

            final BlockPos brazierRelative = new BlockPos(2, 1, 1);
            helper.setBlock(brazierRelative, ModBlocks.ALL.get("brazier").get());
            final MagicMachineBlockEntity brazier = helper.getBlockEntity(
                brazierRelative,
                MagicMachineBlockEntity.class
            );
            brazier.setItem(0, new ItemStack(Items.GUNPOWDER));
            helper.assertTrue(brazier.igniteBrazier(), "a nonempty brazier accepts a legal ignition");
            helper.assertTrue(
                brazier.getItem(3).is(ModItems.ALL.get("ingredient_ash_wood").get()),
                "ignition immediately places the retained Wood Ash marker"
            );
            helper.assertValueEqual(brazier.extinguishBrazier(), 2, "water reset clears reagent and ash");
            helper.assertTrue(brazier.isEmpty(), "water reset clears every brazier slot");
            helper.succeed();
        });
    }

    private static void assertAltarServiceReach(
        final GameTestHelper helper,
        final BlockPos relativeAltar,
        final AltarBlockEntity altar
    ) {
        final BlockPos origin = helper.absolutePos(relativeAltar);
        for (final int distance : new int[]{31, 32}) {
            helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
                helper.getLevel(), origin.west(distance)), 180, "ordinary altar range " + distance);
        }
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            helper.getLevel(), origin.west(33)), 0, "ordinary altar stops after32 blocks");
        helper.assertTrue(altar.installRangeFocus(new ItemStack(ModItems.ALL.get("ritual_knife").get())),
            "a Ritual Knife extends service range");
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            helper.getLevel(), origin.west(64)), 180, "focused altar reaches64 blocks");
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            helper.getLevel(), origin.west(65)), 0, "focused altar stops after64 blocks");
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            helper.getLevel(), origin.above(8)), 180, "focused altar reaches8 blocks down");
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            helper.getLevel(), origin.above(9)), 0, "focused altar stops after8 blocks down");
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            helper.getLevel(), origin.below(12)), 180, "focused altar reaches12 blocks up");
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            helper.getLevel(), origin.below(13)), 0, "focused altar stops after12 blocks up");
        altar.removeRangeFocus();
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            helper.getLevel(), origin.west(64)), 0, "removing the focus restores ordinary range");

        final BlockPos unloaded = origin.offset(4_096, 0, 4_096);
        helper.assertFalse(helper.getLevel().hasChunkAt(unloaded), "stale index fixture begins unloaded");
        com.kadamitas.warlockery.crafting.AltarRangeIndex.update(helper.getLevel(), unloaded, false);
        helper.assertTrue(com.kadamitas.warlockery.crafting.AltarPowerNetwork.best(
            helper.getLevel(), unloaded).isEmpty(), "a stale unloaded position cannot supply power");
        helper.assertFalse(helper.getLevel().hasChunkAt(unloaded), "altar queries must not load chunks");
        com.kadamitas.warlockery.crafting.AltarRangeIndex.remove(helper.getLevel(), unloaded);

        final BlockPos invalidRelative = new BlockPos(0, 1, 0);
        helper.setBlock(invalidRelative, ModBlocks.ALTAR.get());
        final AltarBlockEntity invalid = helper.getBlockEntity(invalidRelative, AltarBlockEntity.class);
        final BlockPos invalidPosition = helper.absolutePos(invalidRelative);
        AltarBlockEntity.serverTick(helper.getLevel(), invalidPosition,
            helper.getLevel().getBlockState(invalidPosition), invalid);
        helper.assertTrue(com.kadamitas.warlockery.crafting.AltarPowerNetwork.best(
            helper.getLevel(), invalidPosition.west(32)).isEmpty(), "an incomplete altar cannot serve a machine");
        helper.setBlock(invalidRelative, Blocks.AIR);
        helper.assertFalse(com.kadamitas.warlockery.crafting.AltarRangeIndex.within(
            helper.getLevel(), invalidPosition, 32, 4, 6).anyMatch(invalidPosition::equals),
            "removing an altar removes its indexed position");
        assertAltarIndexReloadLifecycle(helper, origin, altar);
    }

    private static void assertAltarIndexReloadLifecycle(
        final GameTestHelper helper,
        final BlockPos position,
        final AltarBlockEntity original
    ) {
        final var level = helper.getLevel();
        final var saved = original.saveCustomOnly(level.registryAccess());
        final var chunk = level.getChunkAt(position);
        chunk.removeBlockEntity(position);
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            level, position.west(32)), 0, "removing the loaded altar removes its spendable power");

        final AltarBlockEntity restored = new AltarBlockEntity(position, level.getBlockState(position));
        restored.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), saved.copy()));
        helper.assertTrue(restored.isMultiblockValid(), "deserialization restores the valid multiblock state");
        chunk.setBlockEntity(restored);
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            level, position.west(32)), 180, "a deserialized altar serves power before its first tick");

        restored.installRangeFocus(new ItemStack(ModItems.ALL.get("ritual_knife").get()));
        final var focusedSave = restored.saveCustomOnly(level.registryAccess());
        final AltarBlockEntity replacement = new AltarBlockEntity(position, level.getBlockState(position));
        replacement.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), focusedSave.copy()));
        chunk.setBlockEntity(replacement);
        helper.assertTrue(restored.isRemoved(), "replacing a block entity removes its predecessor");
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            level, position.west(64)), 180, "old-instance removal preserves its replacement's indexed focus");
        restored.setRemoved();
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            level, position.west(64)), 180, "repeated stale removal cannot erase the replacement");

        replacement.setRemoved();
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            level, position.west(64)), 0, "unloading the current instance removes its power");
        chunk.setBlockEntity(replacement);
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            level, position.west(64)), 180, "reinstalling a loaded altar restores service before ticking");

        replacement.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), saved.copy()));
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            level, position.west(64)), 0, "loading unfocused data updates the index immediately");
        replacement.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), focusedSave.copy()));
        helper.assertValueEqual(com.kadamitas.warlockery.crafting.AltarPowerNetwork.available(
            level, position.west(64)), 180, "loading focused data updates the index before ticking");
        replacement.removeRangeFocus();
    }

    public static void commonMaterialAndWoodTagsArePopulated(final GameTestHelper helper) {
        final ItemStack silverIngot = new ItemStack(ModItems.ALL.get("silver_ingot").get());
        final ItemStack delvealloyIngot = new ItemStack(ModItems.ALL.get("ingredient_delvealloyingot").get());
        helper.assertTrue(silverIngot.is(itemTag("ingots/silver")), "silver ingot must use c:ingots/silver");
        helper.assertTrue(silverIngot.is(itemTag("ingots")), "silver ingot must use the c:ingots parent");
        helper.assertTrue(delvealloyIngot.is(itemTag("ingots/delvealloy")),
            "delvealloy ingot must use c:ingots/delvealloy");
        helper.assertTrue(delvealloyIngot.is(itemTag("ingots")), "delvealloy ingot must use the c:ingots parent");

        final Block silverOre = ModBlocks.ALL.get("silver_ore").get();
        final Block delvealloyBlock = ModBlocks.ALL.get("delvealloy_block").get();
        helper.assertTrue(silverOre.defaultBlockState().is(blockTag("ores/silver")),
            "silver ore must use c:ores/silver");
        helper.assertTrue(silverOre.defaultBlockState().is(blockTag("ores")),
            "silver ore must use the c:ores parent");
        helper.assertTrue(delvealloyBlock.defaultBlockState().is(blockTag("storage_blocks/delvealloy")),
            "delvealloy block must use c:storage_blocks/delvealloy");

        final ItemStack hexLog = new ItemStack(ModItems.ALL.get("hex_log").get());
        final ItemStack hexwood = new ItemStack(ModItems.ALL.get("hexwood").get());
        helper.assertTrue(hexLog.is(ItemTags.LOGS), "hex log must be interchangeable with tagged logs");
        helper.assertTrue(ModBlocks.ALL.get("hex_log").get().defaultBlockState().is(BlockTags.LOGS),
            "placed hex log must be in minecraft:logs");
        helper.assertTrue(hexwood.is(ItemTags.PLANKS), "hexwood must be interchangeable with tagged planks");
        helper.assertTrue(ModBlocks.ALL.get("hexwood").get().defaultBlockState().is(BlockTags.PLANKS),
            "placed hexwood must be in minecraft:planks");
        helper.succeed();
    }

    public static void pipeAutomationUsesSidedItemHandlers(final GameTestHelper helper) {
        final BlockPos relative = new BlockPos(1, 1, 1);
        final BlockPos absolute = helper.absolutePos(relative);
        helper.setBlock(relative, ModBlocks.ALL.get("spinningwheel").get());
        final MagicMachineBlockEntity machine = helper.getBlockEntity(relative, MagicMachineBlockEntity.class);
        final ResourceHandler<ItemResource> top = requireCapability(
            helper.getLevel().getCapability(Capabilities.Item.BLOCK, absolute, Direction.UP),
            "top item handler"
        );

        helper.assertValueEqual(
            insert(top, 0, ItemResource.of(Items.IRON_SWORD), 1, false),
            0,
            "top pipe must reject items unrelated to every spinning-wheel recipe"
        );
        helper.assertValueEqual(
            insert(top, 0, ItemResource.of(Items.STRING), 8, false),
            8,
            "top pipe must simulate accepting recipe inputs"
        );
        helper.assertTrue(machine.getItem(0).isEmpty(), "simulated pipe insertion must not mutate inventory");

        // A second owned altar proves accounting follows the real reachable power network.
        final BlockPos secondAltar = new BlockPos(9, 1, 9);
        GameTestAltars.place(helper, secondAltar);
        final BlockPos altarRelative = new BlockPos(4, 1, 4);
        withPoweredAltar(helper, altarRelative, 180, altar -> {
            final var second = helper.getBlockEntity(secondAltar, AltarBlockEntity.class);
            helper.assertTrue(second.consumePower(second.availablePower()), "normalize the second altar charge");
            BlockPos.betweenClosedStream(secondAltar, secondAltar.offset(2, 0, 1)).forEach(position -> {
                final AltarBlockEntity part = helper.getBlockEntity(position, AltarBlockEntity.class);
                helper.assertTrue(part.isMultiblockValid(), "the second reachable altar becomes valid");
                helper.assertTrue(part.powerSource() == second.powerSource(), "each tile draws on the same balance");
                helper.assertValueEqual(part.receivePower(30), 30, "the second altar accepts its exact charge");
            });
            helper.assertValueEqual(
                insert(top, 0, ItemResource.of(Items.STRING), 8, true),
                8,
                "top pipe must insert recipe inputs"
            );
            helper.assertTrue(machine.getItem(0).is(Items.STRING) && machine.getItem(0).getCount() == 8,
                "top pipe must commit all eight string to the recipe input slot");
            helper.assertValueEqual(
                extract(top, 0, ItemResource.of(Items.STRING), 1, true),
                0,
                "top pipe must not extract recipe inputs"
            );
            // Count each shared reservoir once, even when all six access points are reachable.
            final java.util.List<AltarBlockEntity> powerSources = reachableMachineAltars(helper, absolute);
            helper.assertTrue(powerSources.size() >= 2, "both complete altars must be eligible power sources");
            final long powerTick = helper.getLevel().getGameTime();
            final int powerBefore = powerSources.stream().mapToInt(AltarBlockEntity::availablePower).sum();
            IntStream.range(0, 300).forEach(_ -> MagicMachineBlockEntity.serverTick(
                helper.getLevel(), absolute, helper.getLevel().getBlockState(absolute), machine
            ));

            final ResourceHandler<ItemResource> bottom = requireCapability(
                helper.getLevel().getCapability(Capabilities.Item.BLOCK, absolute, Direction.DOWN),
                "bottom item handler"
            );
            helper.assertValueEqual(
                insert(bottom, 0, ItemResource.of(Items.STRING), 1, true),
                0,
                "bottom pipe must reject insertion"
            );
            final ItemResource outputResource = bottom.getResource(0);
            helper.assertTrue(outputResource.is(Items.COBWEB),
                "bottom pipe must expose finished output (input=" + machine.getItem(0)
                    + ", output=" + machine.getItem(4)
                    + ", progress=" + machine.getProgress()
                    + ", altar=" + totalAltarPower(helper, altarRelative) + ")");
            helper.assertTrue(machine.getItem(4).is(Items.COBWEB), "simulated extraction must preserve output");
            helper.assertValueEqual(
                extract(bottom, 0, outputResource, 1, false),
                1,
                "bottom pipe must simulate finished output extraction"
            );
            helper.assertTrue(machine.getItem(4).is(Items.COBWEB), "simulated extraction must preserve output");
            helper.assertValueEqual(
                extract(bottom, 0, outputResource, 1, true),
                1,
                "bottom pipe must extract finished output"
            );
            helper.assertTrue(machine.getItem(4).isEmpty(), "real extraction must remove output");
            helper.assertValueEqual(helper.getLevel().getGameTime(), powerTick,
                "the power measurement cannot include natural altar recharge");
            helper.assertValueEqual(
                powerBefore - powerSources.stream().mapToInt(AltarBlockEntity::availablePower).sum(),
                180,
                "automated spinning consumes exactly 180 power across every reachable altar"
            );

            final BlockPos ovenRelative = new BlockPos(2, 1, 1);
            helper.setBlock(ovenRelative, ModBlocks.ALL.get("alchemical_oven").get());
            final MagicMachineBlockEntity oven = helper.getBlockEntity(ovenRelative, MagicMachineBlockEntity.class);
            final ItemStack ovenInput = new ItemStack(ModItems.ALL.get("stewraw").get());
            helper.assertTrue(oven.canPlaceItem(0, ovenInput),
                "exact recipe ingredients must enter input slots");
            helper.assertTrue(!oven.canPlaceFromMenu(0, new ItemStack(Items.COAL)),
                "the oven menu must not route fuel to a cooking slot");
            helper.assertTrue(oven.canPlaceItem(oven.machineProfile().fuelSlot(), new ItemStack(Items.COAL)),
                "fuel must enter the dedicated fuel slot");
            helper.assertTrue(!oven.canPlaceItem(oven.machineProfile().fuelSlot(), ovenInput),
                "non-fuel recipe ingredients must not enter the dedicated fuel slot");
            helper.assertTrue(!oven.canPlaceItem(oven.machineProfile().outputStart(), ovenInput),
                "output slots must reject insertion");

            final BlockPos cauldronRelative = new BlockPos(0, 1, 1);
            helper.setBlock(cauldronRelative, ModBlocks.ALL.get("cauldron").get());
            final MagicMachineBlockEntity cauldron = helper.getBlockEntity(
                cauldronRelative,
                MagicMachineBlockEntity.class
            );
            final ItemStack customBrew = new ItemStack(ModItems.ALL.get("brew_murderous_flock").get());
            helper.assertTrue(cauldron.canPlaceItem(0, customBrew),
                "reloadable custom brew components must enter cauldron input slots");
            helper.succeed();
        });
    }

    private static java.util.List<AltarBlockEntity> reachableMachineAltars(
        final GameTestHelper helper, final BlockPos machine
    ) {
        return com.kadamitas.warlockery.crafting.AltarRangeIndex.within(helper.getLevel(), machine, 32, 4, 6)
            .filter(helper.getLevel()::hasChunkAt)
            .map(helper.getLevel()::getBlockEntity)
            .filter(AltarBlockEntity.class::isInstance)
            .map(AltarBlockEntity.class::cast)
            .filter(altar -> !altar.isRemoved() && altar.isMultiblockValid())
            .map(AltarBlockEntity::powerSource)
            .distinct()
            .toList();
    }

    private static void withPoweredAltar(
        final GameTestHelper helper,
        final BlockPos relativeAltar,
        final int power,
        final java.util.function.Consumer<AltarBlockEntity> assertions
    ) {
        GameTestAltars.place(helper, relativeAltar);
        helper.setBlock(relativeAltar.above(), ModBlocks.ALL.get("paradox_egg").get());
        helper.runAfterDelay(165L, () -> {
            final AltarBlockEntity altar = helper.getBlockEntity(relativeAltar, AltarBlockEntity.class);
            helper.assertTrue(altar.isMultiblockValid(), "the six-block machine altar becomes valid");
            BlockPos.betweenClosedStream(relativeAltar, relativeAltar.offset(2, 0, 1))
                .map(position -> helper.getBlockEntity(position, AltarBlockEntity.class))
                .forEach(part -> helper.assertTrue(
                    part.consumePower(part.availablePower()),
                    "generated altar power is normalized before the exact machine charge"
                ));
            helper.assertValueEqual(totalAltarPower(helper, relativeAltar), 0,
                "the six-block altar starts the machine proof empty");
            helper.assertValueEqual(altar.receivePower(power), power, "the machine altar accepts its exact charge");
            assertions.accept(altar);
        });
    }

    private static int totalAltarPower(final GameTestHelper helper, final BlockPos relativeAltar) {
        return BlockPos.betweenClosedStream(relativeAltar, relativeAltar.offset(2, 0, 1))
            .map(position -> helper.getBlockEntity(position, AltarBlockEntity.class).powerSource())
            .distinct()
            .mapToInt(AltarBlockEntity::availablePower)
            .sum();
    }

    public static void fluidPipesConnectToLiquidMachines(final GameTestHelper helper) {
        final BlockPos relative = new BlockPos(1, 1, 1);
        final BlockPos absolute = helper.absolutePos(relative);
        helper.setBlock(relative, ModBlocks.ALL.get("kettle").get());
        final ResourceHandler<FluidResource> handler = requireCapability(
            helper.getLevel().getCapability(Capabilities.Fluid.BLOCK, absolute, Direction.NORTH),
            "fluid handler"
        );
        final FluidResource water = FluidResource.of(Fluids.WATER);
        helper.assertValueEqual(
            insert(handler, 0, water, 1_000, false),
            1_000,
            "fluid pipe simulation"
        );
        helper.assertValueEqual(handler.getAmountAsInt(0), 0, "simulation must preserve the tank");
        helper.assertValueEqual(
            insert(handler, 0, water, 1_000, true),
            1_000,
            "fluid pipe insertion"
        );
        helper.assertValueEqual(handler.getAmountAsInt(0), 1_000, "tank amount after insertion");
        helper.assertValueEqual(
            extract(handler, 0, water, 250, true),
            250,
            "fluid pipe extraction"
        );
        helper.assertValueEqual(handler.getAmountAsInt(0), 750, "tank amount after extraction");
        assertKettleContents(helper, helper.getBlockEntity(relative, MagicMachineBlockEntity.class));
        helper.succeed();
    }

    private static void assertKettleContents(final GameTestHelper helper, final MagicMachineBlockEntity kettle) {
        final var registries = helper.getLevel().registryAccess();
        final var display = new MagicMachineBlockEntity(kettle.getBlockPos(), kettle.getBlockState());
        kettle.setItem(0, new ItemStack(Items.GLOWSTONE_DUST, 3));
        kettle.setItem(4, new ItemStack(Items.SUGAR));
        kettle.setItem(kettle.machineProfile().outputStart(), new ItemStack(Items.GLASS_BOTTLE));
        display.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, registries, kettle.getUpdateTag(registries)));
        helper.assertValueEqual(display.getVisibleContents().amount(), 750, "display tracks the unheated kettle fill");
        helper.assertTrue(display.getVisibleContents().fluid() == Fluids.WATER, "display tracks the water type");
        helper.assertValueEqual(display.getVisibleContents().ingredients(), List.of(Items.GLOWSTONE_DUST, Items.SUGAR),
            "only occupied input slots are shown");
        helper.assertTrue(display.isEmpty(), "display data never populates the real inventory");
        kettle.clearContent();
        display.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, registries, kettle.getUpdatePacket().getTag()));
        helper.assertTrue(display.getVisibleContents().ingredients().isEmpty(), "clearing the kettle removes the display items");
        helper.assertValueEqual(display.getVisibleContents().amount(), 750, "emptying input slots leaves water intact");
    }

    private static LivingDamageEvent.Pre damageEvent(
        final net.minecraft.world.entity.LivingEntity target,
        final net.minecraft.world.damagesource.DamageSource source,
        final float amount
    ) {
        return new LivingDamageEvent.Pre(target, new DamageContainer(source, amount));
    }

    private static <T extends net.neoforged.neoforge.transfer.resource.Resource> int insert(
        final ResourceHandler<T> handler,
        final int index,
        final T resource,
        final int amount,
        final boolean commit
    ) {
        try (Transaction transaction = Transaction.openRoot()) {
            final int inserted = handler.insert(index, resource, amount, transaction);
            if (commit) {
                transaction.commit();
            }
            return inserted;
        }
    }

    private static <T extends net.neoforged.neoforge.transfer.resource.Resource> int extract(
        final ResourceHandler<T> handler,
        final int index,
        final T resource,
        final int amount,
        final boolean commit
    ) {
        try (Transaction transaction = Transaction.openRoot()) {
            final int extracted = handler.extract(index, resource, amount, transaction);
            if (commit) {
                transaction.commit();
            }
            return extracted;
        }
    }

    private static <T> T requireCapability(final T capability, final String name) {
        if (capability == null) {
            throw new IllegalStateException("Missing " + name);
        }
        return capability;
    }

    private static TagKey<Item> itemTag(final String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", path));
    }

    private static TagKey<Block> blockTag(final String path) {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", path));
    }

    private static ItemStack boundDoll(
        final net.minecraft.server.level.ServerPlayer player,
        final String id
    ) {
        final ItemStack stack = new ItemStack(ModItems.ALL.get(id).get());
        ((DollItem) stack.getItem()).interactLivingEntity(stack, player, player, InteractionHand.MAIN_HAND);
        return stack;
    }

    private static ServerPlayer connectedSurvivalPlayer(final GameTestHelper helper) {
        final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(player.getGameProfile(), false);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return GameTestMockPlayers.autoDisconnect(helper, player);
    }
}
