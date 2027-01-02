package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.block.WickerBundleBlock;
import com.kadamitas.warlockery.entity.boss.BossFighter;
import com.kadamitas.warlockery.entity.boss.BossMove;
import com.kadamitas.warlockery.block.entity.AltarBlockEntity;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.brew.BrewRuntime;
import com.kadamitas.warlockery.brew.KettleBrewing;
import com.kadamitas.warlockery.compat.viewer.RecipeViewerIngredients;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.guardian.ThornedPursuerEntity;
import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEffects;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.util.GameTestAltars;
import com.kadamitas.warlockery.util.GameTestMockPlayers;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class BranchMagicGameTests {
    private static final BlockPos CENTER = new BlockPos(7, 3, 7);

    private BranchMagicGameTests() {}

    private static ServerPlayer caster(final GameTestHelper helper) {
        final var player = GameTestMockPlayers.connect(helper, GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(CENTER.north(5))));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ALL.get("mysticbranch").get()));
        player.setYRot(0.0F);
        player.setXRot(0.0F);
        return player;
    }

    private static void draw(final ServerPlayer player, final String strokes) {
        final ItemStack branch = player.getMainHandItem();
        player.setXRot(0);
        player.setYRot(178);
        branch.use(player.level(), player, InteractionHand.MAIN_HAND);
        int remaining = branch.getUseDuration(player);
        for (char stroke : strokes.toCharArray()) {
            switch (stroke) {
                case 'U' -> player.setXRot(player.getXRot() - 7);
                case 'D' -> player.setXRot(player.getXRot() + 7);
                case 'L' -> player.setYRot(Mth.wrapDegrees(player.getYRot() - 7));
                case 'R' -> player.setYRot(Mth.wrapDegrees(player.getYRot() + 7));
                default -> throw new IllegalArgumentException(strokes);
            }
            branch.getItem().onUseTick(player.level(), player, branch, --remaining);
        }
    }

    public static void drawingAndCosts(final GameTestHelper helper) {
        final ServerPlayer player = caster(helper);
        final ItemStack branch = player.getMainHandItem();
        helper.assertTrue(branch.getMaxStackSize() == 1 && branch.get(DataComponents.RARITY) == Rarity.RARE
            && branch.getItem().isFoil(branch) && branch.getUseAnimation() == ItemUseAnimation.BLOCK
            && branch.getUseDuration(player) == 36_000, "the rare Branch guards while drawing");
        final var signs = EnumSet.noneOf(SymbolSpell.class);
        final int[] ranks = new int[4];
        BranchGestures.patterns().forEach((word, sign) -> {
            draw(player, word);
            helper.assertTrue(BranchDrawing.prepared(player).filter(sign::equals).isPresent(),
                "seven-degree strokes resolve the full gesture before release: " + word);
            signs.add(sign.spell());
            ranks[sign.rank()]++;
            player.stopUsingItem();
        });
        helper.assertTrue(BranchDrawing.prepared(player).isEmpty(), "an interrupted drawing leaves no prepared spell");
        helper.assertTrue(signs.size() == 31 && ranks[1] == 71 && ranks[2] == 20 && ranks[3] == 14,
            "all 105 gestures reach their original ranks");
        MagicPathState.grantPermanent(player, MagicPath.OVERWORLD);
        final int full = MagicPathState.reserve(player, MagicPath.OVERWORLD);
        for (String blocked : new String[]{"L", "DLDDR", "LLUDD"}) {
            draw(player, blocked);
            player.releaseUsingItem();
        }
        helper.assertValueEqual(MagicPathState.reserve(player, MagicPath.OVERWORLD), full,
            "an incomplete drawing, the wrong path and a missing soul are free");

        player.setHealth(10);
        final int food = player.getFoodData().getFoodLevel();
        draw(player, "RRUULLDDDDRR");
        player.setXRot(45);
        player.releaseUsingItem();
        helper.assertTrue(player.getHealth() == 15 && player.getFoodData().getFoodLevel() == food - 5
            && player.hasEffect(MobEffects.NAUSEA) && MagicPathState.reserve(player, MagicPath.OVERWORLD) == full - 1,
            "a completed Mend Flesh stays locked during aiming and falls back to rank one without Worship");
        player.addEffect(new MobEffectInstance(ModEffects.WORSHIP.getHolder().orElseThrow(), 100, 1));
        draw(player, "RRUULLDDDDRR");
        player.releaseUsingItem();
        helper.assertValueEqual(MagicPathState.reserve(player, MagicPath.OVERWORLD), full - 5,
            "Worship II pays four points for rank three");
        for (String urn : new String[]{"RULLD", "LDRRU", "DRUUL", "ULDDR"}) {
            draw(player, urn);
            player.releaseUsingItem();
        }
        helper.assertValueEqual(MagicPathState.reserve(player, MagicPath.OVERWORLD), full - 25,
            "each of the four empty Urn slots still costs five");
        SymbolMagicRuntime.learnSoul(player, "ingredient_brew_soul_hunger");
        draw(player, "RRUDD");
        player.releaseUsingItem();
        helper.assertValueEqual(MagicPathState.reserve(player, MagicPath.OVERWORLD), full - 16,
            "a learned Communion restores ten before charging one");

        final var level = helper.getLevel();
        draw(player, "");
        player.releaseUsingItem();
        final var bolt = level.getEntitiesOfClass(BranchBolt.class, player.getBoundingBox().inflate(3),
            entity -> entity.getOwner() == player).getFirst();
        player.setYRot(0);
        helper.assertTrue(bolt.hurtServer(level, player.damageSources().playerAttack(player), 1)
            && bolt.getDeltaMovement().distanceToSqr(player.getLookAngle()) < 1e-6,
            "a stationary tap launches the selected sign and an attack with the Branch redirects it");
        bolt.discard();
        player.setShiftKeyDown(true);
        branch.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(SymbolSpell.selected(branch) == SymbolSpell.WARLOCKLIGHT.next()
            && SymbolSpell.find("witchlight").orElseThrow() == SymbolSpell.WARLOCKLIGHT
            && MagicPathState.reserve(player, MagicPath.OVERWORLD) == full - 17, "cycling is free and old saves still resolve");
        player.setShiftKeyDown(false);
        final var weather = level.getServer().overworld().getWeatherData();
        final boolean rain = weather.isRaining(), thunder = weather.isThundering();
        final float amount = level.getRainLevel(1);
        try {
            weather.setRaining(true);
            weather.setThundering(true);
            level.setRainLevel(1);
            draw(player, "UUURRDURRDD");
            player.releaseUsingItem();
            helper.assertTrue(!weather.isRaining() && !weather.isThundering()
                && MagicPathState.reserve(player, MagicPath.OVERWORLD) == full - 117, "Calm Skies clears a storm for 100");
        } finally {
            weather.setRaining(rain);
            weather.setThundering(thunder);
            level.setRainLevel(amount);
        }
        helper.succeed();
    }

    private static void strike(final ServerPlayer player, final BranchBolt bolt, final SymbolSpell spell,
                               final int rank, final Entity target) {
        BranchCasting.impact(player, new BranchGestures.Sign(spell, rank), bolt, new EntityHitResult(target));
    }

    public static void livingImpacts(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = caster(helper);
        final var bolt = new BranchBolt(ModEntities.BRANCH_BOLT.get(), level);
        final Vec3 point = Vec3.atBottomCenterOf(helper.absolutePos(CENTER));
        bolt.setOwner(player);
        bolt.setPos(point);
        bolt.setDeltaMovement(0.4, 0, 0);
        final var cow = helper.spawn(EntityTypes.COW, CENTER.east(2));
        final var bystander = helper.spawn(EntityTypes.COW, CENTER.west(2));
        final var outside = helper.spawn(EntityTypes.COW, CENTER.east(4));
        cow.setPos(point.add(2, 0, 0));
        bystander.setPos(point.add(-2, 0, 0));
        outside.setPos(point.add(4, 0, 0));
        player.setPos(point.add(0, 0, -1));
        strike(player, bolt, SymbolSpell.KINDLE, 2, cow);
        helper.assertTrue(cow.getRemainingFireTicks() == 40 && bystander.getRemainingFireTicks() == 40
            && !outside.isOnFire() && !player.isOnFire(), "Kindle measures from the bolt and excludes its caster");
        final var cart = helper.spawn(EntityTypes.MINECART, CENTER);
        strike(player, bolt, SymbolSpell.KINDLE, 3, cart);
        helper.assertTrue(outside.getRemainingFireTicks() == 60 && !player.isOnFire(),
            "a non-living collision still releases the six-block burn");
        strike(player, bolt, SymbolSpell.BEWILDER, 2, cow);
        strike(player, bolt, SymbolSpell.HOBBLE, 2, cow);
        strike(player, bolt, SymbolSpell.STUN, 1, bystander);
        helper.assertTrue(bystander.hasEffect(MobEffects.NAUSEA) && bystander.getEffect(MobEffects.SLOWNESS).getAmplifier() == 1
            && !outside.hasEffect(MobEffects.NAUSEA), "Stun does not overwrite an existing Hobble");
        strike(player, bolt, SymbolSpell.REPULSE, 1, cow);
        helper.assertTrue(cow.getDeltaMovement().distanceToSqr(new Vec3(1, 0.3, 0)) < 1e-6,
            "Repulse accelerates a slowed target by 2.5");
        strike(player, bolt, SymbolSpell.AWAKEN, 2, cow);
        helper.assertFalse(bystander.hasEffect(MobEffects.SLOWNESS) || bystander.hasEffect(MobEffects.NAUSEA),
            "Awaken clears both ailments across its radius");
        strike(player, bolt, SymbolSpell.STUN, 1, bystander);
        helper.assertTrue(bystander.getEffect(MobEffects.SLOWNESS).getDuration() == 6_000
            && bystander.getEffect(MobEffects.SLOWNESS).getAmplifier() == 9, "a fresh Stun lasts five minutes");
        strike(player, bolt, SymbolSpell.BECKON, 1, cow);
        helper.assertTrue(cow.hasEffect(MobEffects.JUMP_BOOST) && cow.getDeltaMovement().x < 0,
            "Beckon pulls toward the caster");
        cow.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
        strike(player, bolt, SymbolSpell.DISARM, 1, cow);
        helper.assertTrue(cow.getMainHandItem().isEmpty(), "Disarm removes the held item");
        final var stick = level.getEntitiesOfClass(ItemEntity.class, cow.getBoundingBox().inflate(2),
            item -> item.getItem().is(Items.STICK)).getFirst();
        strike(player, bolt, SymbolSpell.GRASP_OF_AIR, 2, cow);
        helper.assertTrue(stick.position().distanceToSqr(player.position().add(0, 1, 0)) < 1e-6,
            "Grasp collects the disarmed item above its caster");
        final float health = cow.getHealth();
        strike(player, bolt, SymbolSpell.AGONY, 3, cow);
        final var source = cow.getLastDamageSource();
        helper.assertTrue(cow.getHealth() == health - 4 && source != null && source.getDirectEntity() == bolt
            && source.getEntity() == player, "Agony retains its projectile and caster and deals four to mobs at any rank");
        strike(player, bolt, SymbolSpell.DOMINATE, 1, cow);
        helper.assertTrue(BranchDomination.protects(cow, player), "a dominated creature protects its caster");
        final var demon = (Mob) helper.spawn(ModEntities.ALL.get("demon").get(), CENTER.south(4), EntitySpawnReason.EVENT);
        final float before = demon.getHealth();
        strike(player, bolt, SymbolSpell.DEATH_KNELL, 1, demon);
        helper.assertTrue(demon.isAlive() && demon.getHealth() == before - 15, "a Reef Demon caps Death Knell at 15");
        player.setPos(point.add(0, 0, -5));
        final var victim = helper.spawn(EntityTypes.COW, CENTER);
        final float initial = victim.getHealth();
        strike(player, bolt, SymbolSpell.SOULFIRE_LANCE, 1, victim);
        helper.assertTrue(victim.getHealth() == initial - 2, "Soulfire Lance scales with the caster's health");
        strike(player, bolt, SymbolSpell.DREAD_SIGIL, 1, victim);
        helper.assertTrue(!level.getEntitiesOfClass(Display.ItemDisplay.class, victim.getBoundingBox().inflate(2),
            mark -> mark.getSlot(0).get().is(Items.WITHER_SKELETON_SKULL)).isEmpty(),
            "Dread Sigil leaves a floating mark at the bolt");
        final var crone = helper.spawn(ModEntities.ALL.get("hedge_crone").get(), CENTER, EntitySpawnReason.EVENT);
        final var forgewarden = helper.spawn(ModEntities.FORGEWARDEN.get(), CENTER, EntitySpawnReason.EVENT);
        final var stonebroker = helper.spawn(ModEntities.STONEBROKER.get(), CENTER, EntitySpawnReason.EVENT);
        demon.setPos(victim.position());
        final var croneAttack = ((BossFighter) crone).bossAction();
        final var forgeAttack = ((BossFighter) forgewarden).bossAction();
        helper.assertTrue(croneAttack.start(BossMove.KOSHAY_SIGIL, player)
            && forgeAttack.start(BossMove.FORGE_SLAM, player), "both bosses begin an attack");
        final var reflection = ModEntities.ALL.get("glass_doppelganger").get();
        final var guardian = (MimicEntity) helper.spawn(reflection, CENTER, EntitySpawnReason.EVENT);
        guardian.addTag("warlockery.mirror_guardian");
        final var decoy = helper.spawn(reflection, CENTER, EntitySpawnReason.EVENT);
        strike(player, bolt, SymbolSpell.ABYSSAL_BANISHMENT, 1, victim);
        helper.assertTrue(crone.isAlive() && forgewarden.isAlive() && stonebroker.isAlive(),
            "Banishment spares the crone and both goblin patrons");
        helper.assertTrue(croneAttack.move() == BossMove.KOSHAY_SIGIL && forgeAttack.move() == BossMove.FORGE_SLAM
            && player.getUUID().equals(croneAttack.targetId()) && player.getUUID().equals(forgeAttack.targetId()),
            "Banishment leaves active boss attacks and their targets intact");
        helper.assertTrue(demon.isRemoved(), "an ordinary Reef Demon can still be banished");
        helper.assertTrue(guardian.isMirrorGuardian() && guardian.isAlive() && decoy.isRemoved(),
            "only the mirror room guardian has boss immunity among glass doppelgangers");
        helper.assertTrue(victim.isRemoved() && outside.isAlive() && BranchSouls.cooldownRemaining(player) > 35_900,
            "a successful Banishment removes nearby creatures and starts its thirty-minute cooldown");
        MagicPathState.grantPermanent(player, MagicPath.OVERWORLD);
        SymbolMagicRuntime.learnSoul(player, "ingredient_brew_soul_torment");
        final int reserve = MagicPathState.reserve(player, MagicPath.OVERWORLD);
        draw(player, "DDLRR");
        player.releaseUsingItem();
        helper.assertValueEqual(MagicPathState.reserve(player, MagicPath.OVERWORLD), reserve,
            "an active cooldown rejects the next sign without taking its charge");
        helper.succeed();
    }

    public static void dominatedZombieLove(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = caster(helper);
        final var other = caster(helper);
        final Vec3 point = Vec3.atBottomCenterOf(helper.absolutePos(CENTER));
        final var bolt = new BranchBolt(ModEntities.BRANCH_BOLT.get(), level);
        bolt.setOwner(player);
        bolt.setPos(point);
        for (int i = -1; i <= 1; i += 2) {
            final var zombie = helper.spawn(EntityTypes.ZOMBIE, CENTER.offset(i, 0, 0));
            zombie.setBaby(false);
            strike(player, bolt, SymbolSpell.DOMINATE, 1, zombie);
            helper.assertTrue(BranchDomination.protects(zombie, player), "the sign binds both adult zombies");
            final var raised = helper.spawn(EntityTypes.ZOMBIE, CENTER.offset(i, 0, 1));
            raised.setBaby(false);
            CreatureBehaviorState.bind(raised, player.getUUID());
            final var rival = helper.spawn(EntityTypes.ZOMBIE, CENTER.offset(i, 0, -1));
            rival.setBaby(false);
            helper.assertTrue(BranchDomination.bind(level, other, rival), "another caster binds the other pair");
        }
        BrewRuntime.handleImpact(level, BrewKind.LOVE, point, null, player);
        final var area = new AABB(point, point).inflate(3);
        helper.assertValueEqual(level.getEntitiesOfClass(ZombieVillager.class, area,
            parent -> BranchDomination.protects(parent, player) && CreatureBehaviorState.owner(parent).isEmpty()).size(),
            2, "dominated parents become zombie villagers without turning into permanent pets");
        helper.assertValueEqual(level.getEntitiesOfClass(ZombieVillager.class, area,
            parent -> CreatureBehaviorState.isOwnedBy(parent, player.getUUID())).size(),
            2, "the brew preserves previously owned zombies' bonds");
        helper.assertValueEqual(level.getEntitiesOfClass(Zombie.class, area,
            zombie -> zombie.getType() == EntityTypes.ZOMBIE && BranchDomination.protects(zombie, other)).size(),
            2, "another caster's pair is unaffected");
        helper.assertValueEqual(level.getEntitiesOfClass(Zombie.class, area,
            child -> child.getType() == EntityTypes.ZOMBIE && child.isBaby()
                && BranchDomination.bond(child) == null && CreatureBehaviorState.owner(child).isEmpty()).size(),
            2, "each eligible pair produces one independent baby zombie");
        helper.succeed();
    }

    private static BlockHitResult hit(final BlockPos pos, final Direction face) {
        return new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false);
    }

    public static void wickerFigureAwakening(final GameTestHelper helper) {
        final var level = helper.getLevel();
        final var player = caster(helper);
        final var foot = new BlockPos(9, 2, 9);
        final var hornSite = new BlockPos(21, 2, 21);
        BlockPos.betweenClosedStream(foot.offset(-5, -1, -5), hornSite.offset(4, -1, 4))
            .forEach(pos -> helper.setBlock(pos, Blocks.OBSIDIAN));
        final var wicker = ModBlocks.ALL.get("wickerbundle").get().defaultBlockState()
            .setValue(WickerBundleBlock.BLOODIED, true);
        for (int y = 0; y < 7; y++) {
            final int arm = y >= 2 && y <= 4 ? 1 : 0;
            for (int z = -arm; z <= 1 + arm; z++) helper.setBlock(foot.offset(0, y, z), wicker);
        }
        final var base = helper.absolutePos(foot);
        final var arm = helper.absolutePos(foot.north().above(3));
        final var hit = hit(arm, Direction.WEST);
        final var flint = new ItemStack(Items.FLINT_AND_STEEL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(foot.west(3))));
        player.setItemInHand(InteractionHand.MAIN_HAND, flint);
        player.getAbilities().mayBuild = false;
        final var blocked = level.getBlockState(arm).useItemOn(flint, level, player, InteractionHand.MAIN_HAND, hit);
        player.getAbilities().mayBuild = true;
        helper.assertTrue(blocked == InteractionResult.FAIL && level.getBlockState(base).equals(wicker),
            "a protected figure stays intact and blocks ordinary fire");
        final var result = level.getBlockState(arm).useItemOn(flint, level, player, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(result.consumesAction() && flint.getDamageValue() == 0,
            "flint and steel awakens a figure from its arm without spending durability");
        helper.assertValueEqual(BlockPos.betweenClosedStream(base.offset(-2, 0, -2), base.offset(2, 6, 2))
            .filter(pos -> level.getBlockState(pos).equals(wicker)).count(), 8L,
            "the twelve sacrificial bundles burn and the other eight remain");
        final var hunters = level.getEntitiesOfClass(ThornedPursuerEntity.class, new AABB(base).inflate(7));
        helper.assertValueEqual(hunters.size(), 1, "the figure calls exactly one hunter");
        final var hunter = hunters.getFirst();
        helper.assertValueEqual(hunter.getHealth(), hunter.getMaxHealth() / 4.0F, "a wicker hunter starts at quarter health");
        helper.assertFalse(hunter.hurtServer(level, hunter.damageSources().inFire(), 1.0F),
            "a burning figure cannot hurt the hunter");
        helper.assertFalse(hunter.hurtServer(level, hunter.damageSources().lava(), 4.0F),
            "the hunter also resists lava");
        final float beforeHit = hunter.getHealth();
        helper.assertTrue(hunter.hurtServer(level, hunter.damageSources().generic(), 40.0F)
            && hunter.getHealth() < beforeHit && hunter.getHealth() >= beforeHit - 15.0F,
            "an awakening wicker hunter can take damage but caps the hit at fifteen");
        final var horn = (ThornedPursuerEntity) helper.spawn(ModEntities.ALL.get("thorned_pursuer").get(),
            hornSite, EntitySpawnReason.EVENT);
        horn.beginHornEntrance();
        helper.runAfterDelay(140, () -> {
            helper.assertValueEqual(hunter.getHealth(), hunter.getMaxHealth(), "the wicker hunter heals during awakening");
            final var wickerMarker = entranceMarker(helper, hunter);
            final var hornMarker = entranceMarker(helper, horn);
            helper.runAfterDelay(18, () -> {
                helper.assertTrue(hunter.isAlive() && wickerMarker.isAlive(), "the wicker awakening ends without a blast");
                helper.assertTrue(!hornMarker.isAlive(), "the Horn still explodes after its 150-tick entrance");
                helper.succeed();
            });
        });
    }

    // Blocks and dropped items can both ignore mob explosions when mob griefing is disabled.
    private static Mob entranceMarker(final GameTestHelper helper, final ThornedPursuerEntity hunter) {
        final var marker = helper.spawn(EntityTypes.CHICKEN, CENTER, EntitySpawnReason.EVENT);
        marker.setNoAi(true);
        marker.setNoGravity(true);
        marker.setPos(hunter.getX(), hunter.getEyeY() + 1.0, hunter.getZ());
        return marker;
    }

    public static void mysticUnguentKettle(final GameTestHelper helper) {
        final var id = Identifier.fromNamespaceAndPath("warlockery", "kettle_mystic_unguent");
        final var recipe = MachineRecipeManager.INSTANCE.byId(id).orElseThrow();
        final ItemStack example = RecipeViewerIngredients.machineInputs(recipe, 1).getFirst();
        helper.assertTrue(example.is(Items.POTION) && example.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)
            .is(Potions.LONG_STRENGTH), "the recipe viewer shows the eight-minute Strength potion");

        final var origin = new BlockPos(2, 3, 4);
        GameTestAltars.place(helper, origin);
        helper.setBlock(origin.above(), ModBlocks.ALL.get("paradox_egg").get());
        helper.setBlock(CENTER.below(), Blocks.MAGMA_BLOCK);
        helper.setBlock(CENTER, ModBlocks.ALL.get("kettle").get());
        helper.runAfterDelay(165, () -> {
            final var altar = helper.getBlockEntity(origin, AltarBlockEntity.class);
            final var kettle = helper.getBlockEntity(CENTER, MagicMachineBlockEntity.class);
            final var player = caster(helper);
            player.setNoGravity(true);
            helper.assertTrue(BranchTerrain.cast(SymbolSpell.WELLSPRING, player, hit(kettle.getBlockPos(), Direction.UP), 1)
                && kettle.getFluidAmount() == 1_000, "Wellspring fills one kettle batch");
            altar.consumePower(altar.availablePower());
            helper.assertValueEqual(altar.receivePower(3_000), 3_000, "the altar holds one charge");
            kettle.setItem(0, new ItemStack(ModBlocks.ALL.get("rowan_sapling").get()));
            kettle.setItem(1, new ItemStack(ModItems.ALL.get("ingredient_infernal_blood").get()));
            kettle.setItem(2, new ItemStack(Items.DIAMOND));
            kettle.setItem(3, new ItemStack(ModItems.ALL.get("ingredient_redstone_soup").get()));
            kettle.setItem(4, new ItemStack(ModItems.ALL.get("ingredient_creeper_heart").get()));
            kettle.setItem(5, PotionContents.createItemStack(Items.POTION, Potions.STRENGTH));
            helper.runAfterDelay(5, () -> {
                helper.assertValueEqual(kettle.getProgress(), 0, "ordinary Strength cannot start the recipe");
                kettle.setItem(5, PotionContents.createItemStack(Items.POTION, Potions.LONG_STRENGTH));
            });
            helper.runAfterDelay(12, () -> helper.assertTrue(kettle.getProgress() > 0
                && kettle.getTotalAltarPower() == 3_000, "extended Strength starts the heated batch"));
            helper.runAfterDelay(30, () -> {
                helper.assertTrue(altar.availablePower() < 1_000 && kettle.getFluidAmount() == 0,
                    "the batch consumes a bucket and its altar charge");
                for (int slot = 0; slot < 6; slot++) {
                    helper.assertTrue(kettle.getItem(slot).isEmpty(), "all six inputs are consumed");
                }
                final ItemStack drawn = KettleBrewing.draw(helper.getLevel(), kettle, player);
                helper.assertTrue(drawn.is(ModItems.ALL.get("ingredient_mysticunguent").get()) && drawn.getCount() == 1
                    && kettle.getItem(kettle.machineProfile().outputStart()).isEmpty(),
                    "one glass bottle draws the finished Mystic Unguent");
                helper.succeed();
            });
        });
    }

    public static void terrainImpacts(final GameTestHelper helper) {
        final var player = caster(helper);
        final var level = helper.getLevel();
        final var center = helper.absolutePos(CENTER);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, -2, 0), center.offset(2, 2, 0))) {
            level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
        }
        final var face = hit(center, Direction.NORTH);
        BranchTerrain.cast(SymbolSpell.REINFORCE, player, face, 2);
        helper.assertTrue(level.getBlockState(center.above().east()).is(Blocks.STONE)
            && level.getBlockState(center.above(2)).is(Blocks.DIRT), "rank two reinforces the struck 3 x 3 plane");
        level.setBlockAndUpdate(center, Blocks.CHEST.defaultBlockState());
        BranchTerrain.cast(SymbolSpell.DELVE, player, face, 3);
        helper.assertTrue(level.isEmptyBlock(center.above(2).east(2)) && level.isEmptyBlock(center.below().west())
            && level.getBlockState(center).is(Blocks.CHEST), "rank three delves a 5 x 5 plane while preserving storage");

        final BlockPos foot = center.east(4);
        level.setBlockAndUpdate(foot.below(), Blocks.STONE.defaultBlockState());
        final var lower = Blocks.OAK_DOOR.defaultBlockState();
        level.setBlock(foot, lower, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlockAndUpdate(foot.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        final var door = hit(foot.above(), Direction.NORTH);
        helper.assertTrue(BranchTerrain.cast(SymbolSpell.SEAL, player, door, 1)
            && level.getBlockState(foot).is(ModBlocks.ALL.get("rowanwooddoor").get())
            && BranchTerrain.cast(SymbolSpell.UNSEAL, player, door, 1)
            && level.getBlockState(foot).getValue(DoorBlock.OPEN), "Seal and Unseal work on either door half");

        final BlockPos floor = center.south(4).below();
        for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-2, 0, -2), floor.offset(2, 0, 2))) {
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        final var bolt = new BranchBolt(ModEntities.BRANCH_BOLT.get(), level);
        bolt.setPos(Vec3.atBottomCenterOf(floor.above()).add(-2, 0, 0));
        final var edge = helper.spawn(EntityTypes.COW, CENTER.south(4).west(4));
        BranchCasting.impact(player, new BranchGestures.Sign(SymbolSpell.KINDLE, 2), bolt, hit(floor, Direction.UP));
        helper.assertTrue(level.getBlockState(floor.above().east().north()).is(Blocks.FIRE)
            && level.isEmptyBlock(floor.above().east(2)) && edge.isOnFire(),
            "Kindle centers the fire square on the top face but measures the burn from the bolt");
        final BlockPos water = center.west(4);
        level.setBlockAndUpdate(water.below(), Blocks.STONE.defaultBlockState());
        BranchTerrain.cast(SymbolSpell.WELLSPRING, player, hit(water.below(), Direction.UP), 2);
        helper.assertTrue(level.getBlockState(water).is(Blocks.WATER) && level.getBlockState(water.above()).is(Blocks.WATER)
            && level.getBlockState(water.north()).is(Blocks.WATER) && level.getBlockState(water.below()).is(Blocks.STONE),
            "Wellspring spreads to empty neighbors only");
        final var anchor = center.north(3).east(3);
        level.setBlockAndUpdate(anchor, Blocks.STONE.defaultBlockState());
        helper.assertTrue(BranchTerrain.cast(SymbolSpell.INFERNAL_GLYPH, player, hit(anchor, Direction.UP), 1)
            && level.getBlockState(anchor.above()).is(ModBlocks.ALL.get("circleglyphinfernal").get()),
            "the drawn glyph uses the infernal chalk block");
        final var ward = anchor.west(6);
        level.setBlockAndUpdate(ward, Blocks.STONE.defaultBlockState());
        helper.assertTrue(BranchTerrain.cast(SymbolSpell.SENTINEL_WARD, player, hit(ward, Direction.UP), 1)
            && level.getBlockState(ward.above(3).east()).is(ModBlocks.ALL.get("barrier").get()),
            "a forward-facing ward spans three rows and three columns");

        final var torch = center.above().north();
        level.setBlockAndUpdate(torch.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(torch, Blocks.TORCH.defaultBlockState());
        helper.assertTrue(BranchBolt.launch(player, new BranchGestures.Sign(SymbolSpell.WARLOCKLIGHT, 1)),
            "launch a real light bolt");
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(level.getBlockState(torch.north()).is(ModBlocks.ALL.get("glowglobe").get()),
                "a selectable torch can stop the bolt even without a movement collision box");
            player.setPos(Vec3.atBottomCenterOf(center.above()));
            helper.assertTrue(BranchTerrain.snuff(player) && level.isEmptyBlock(torch)
                && level.isEmptyBlock(torch.north()), "Snuff Light clears both the torch and the globe");
            helper.succeed();
        });
    }
}
