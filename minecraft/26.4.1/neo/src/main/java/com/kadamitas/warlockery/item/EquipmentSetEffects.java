package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.CreatureCombat;
import com.kadamitas.warlockery.entity.lycan.HunterBoltItem;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.brew.BrewMarkerKind;
import com.kadamitas.warlockery.brew.BrewMarkerState;
import com.kadamitas.warlockery.ritual.hex.HexKind;
import com.kadamitas.warlockery.ritual.hex.HexState;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;
import org.jspecify.annotations.Nullable;

public final class EquipmentSetEffects {
    public static final float GIRDLE_UNARMED_DAMAGE = 5.0F;
    public static final int QUIVER_WEAKNESS_AMPLIFIER = 0;
    public static final int HEDGE_CRONE_RESERVE_COST = 5;
    private static final String BARK_CHARGE = "WarlockeryBarkCharge";

    private static final String STONEBROKER_QUIVER_SHOT = "WarlockeryStonebrokerQuiverShot";
    private static final ThreadLocal<Boolean> RETALIATING = ThreadLocal.withInitial(() -> false);
    private static final List<EquipmentSlot> ARMOR = List.of(
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    );

    private EquipmentSetEffects() {
    }

    public static void tick(final Player player) {
        if (!(player.level() instanceof ServerLevel level)) return;
        final long tick = level.getGameTime();
        if (tick % 10 == 1 || tick % 10 == 2) applyDeathHood(player, level);
        if (tick % 5 == 1) applyTwistingBand(player, level);
        if (tick % 100 == 0) {
            rechargeBark(player, level);
            applyPatronArmorSynergy(player, level);
        }
        SlipperEffects.tick(level, player);
        if (player.tickCount % 20 == 2) checkHunterClothing(player, level);
        if (player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.ALL.get("deathsfeet").get())
            && (player.isInWater() || player.isInLava()) && player.getDeltaMovement().y < 0.0
            && !HexState.isActive(player, HexKind.SINKING) && !BrewMarkerState.isActive(player, BrewMarkerKind.SINKING)) {
            player.setDeltaMovement(player.getDeltaMovement().add(0.0, 0.1, 0.0));
            player.syncVelocity = true;
        }
        if (player.tickCount % 20 != 0) return;
        if (player.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.NECROMANCER_GARB)) {
            level.getEntitiesOfClass(Mob.class, new AABB(player.blockPosition()).inflate(16), mob ->
                mob.getTarget() == player && mob.typeHolder().is(EntityTypeTags.UNDEAD)
            ).forEach(mob -> mob.setTarget(null));
        }
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(WarlockeryTags.Items.SOUND_DAMPENING_ARMOR)) {
            player.removeEffect(MobEffects.NAUSEA);
            player.removeEffect(MobEffects.BLINDNESS);
        }
        if (countArmor(player, WarlockeryTags.Items.BREWING_GARB) > 0) {
            level.getEntitiesOfClass(Creeper.class, new AABB(player.blockPosition()).inflate(12), creeper ->
                creeper.getTarget() == player
            ).forEach(creeper -> creeper.setTarget(null));
        }
    }

    public static void handleGetProjectile(final LivingGetProjectileEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        final ItemStack bolt = CrossbowBoltAmmo.select(
            player, event.getProjectileWeaponItemStack(), event.getProjectileItemStack());
        if (bolt != event.getProjectileItemStack()) {
            event.setProjectileItemStack(bolt);
            return;
        }
        final boolean wearingQuiver = player.getItemBySlot(EquipmentSlot.CHEST)
            .is(WarlockeryTags.Items.ARCHERY_ARMOR);
        if (!wearingQuiver || !(event.getProjectileWeaponItemStack().getItem() instanceof BowItem)) {
            return;
        }
        event.setProjectileItemStack(new ItemStack(Items.ARROW));
    }

    public static void handleEntityJoinLevel(final EntityJoinLevelEvent event) {
        if (event.loadedFromDisk()
            || !(event.getLevel() instanceof ServerLevel)
            || !(event.getEntity() instanceof AbstractArrow arrow)
            || isQuiverShot(arrow) || !(arrow.getOwner() instanceof Player shooter)
            || arrow.getWeaponItem() == null || !(arrow.getWeaponItem().getItem() instanceof BowItem)
            || !shooter.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.ARCHERY_ARMOR)) {
            return;
        }
        arrow.getPersistentData().putBoolean(STONEBROKER_QUIVER_SHOT, true);
        arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        arrow.setDeltaMovement(arrow.getDeltaMovement().scale(1.5));
    }

    public static void handleDamage(final LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide() || event.getNewDamage() <= 0.0F) {
            return;
        }
        applyIncomingProtection(event);
        CreatureCombat.capDeathDamage(event);
    }

    public static boolean robesPreventTargeting(final Mob attacker, final @Nullable LivingEntity target) {
        if (!(target instanceof Player player)) return false;
        final ItemStack robe = player.getItemBySlot(EquipmentSlot.CHEST);
        if (robe.isEmpty()) return false;
        if (attacker instanceof Creeper) return robe.is(ModItems.ALL.get("warlockrobe").get());
        return attacker.typeHolder().is(EntityTypeTags.UNDEAD) && robe.is(WarlockeryTags.Items.NECROMANCER_GARB);
    }

    public static boolean tryBlockHex(final LivingEntity target) {
        if (!(target instanceof Player player) || !wearsCompleteHunterSet(player)) {
            return false;
        }
        return player.getRandom().nextDouble() < 0.9;
    }

    public static boolean suppressesProtectionDolls(final LivingEntity target) {
        return target instanceof Player player && wearsCompleteHunterSet(player);
    }

    public static List<ItemStack> enhanceMachineOutputs(
        final ServerLevel level,
        final @Nullable Player brewer,
        final String recipeType,
        final List<ItemStack> outputs
    ) {
        if (brewer == null || !brewer.isAlive()) {
            return duplicateOutputs(outputs, 0);
        }
        final boolean brewOutput = outputs.stream().anyMatch(stack -> stack.is(WarlockeryTags.Items.BREWS));
        return duplicateOutputs(outputs, rollExtraCopies(level, brewer, brewOutput, recipeType));
    }

    public static List<ItemStack> enhanceNearbyMachineOutputs(
        final ServerLevel level,
        final BlockPos position,
        final String recipeType,
        final List<ItemStack> outputs
    ) {
        final boolean brewOutput = outputs.stream().anyMatch(stack -> stack.is(WarlockeryTags.Items.BREWS));
        final int additionalCopies = level.getEntitiesOfClass(
            Player.class,
            new AABB(position).inflate(8.0),
            Player::isAlive
        ).stream().mapToInt(player -> rollExtraCopies(level, player, brewOutput, recipeType)).max().orElse(0);
        return duplicateOutputs(outputs, additionalCopies);
    }

    private static List<ItemStack> duplicateOutputs(final List<ItemStack> outputs, final int extraCopies) {
        return outputs.stream().map(stack -> {
            final ItemStack copy = stack.copy();
            copy.grow(Math.min(stack.getCount() * extraCopies, stack.getMaxStackSize() - stack.getCount()));
            return copy;
        }).toList();
    }

    private static void applyIncomingProtection(final LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        final LivingEntity attacker = event.getSource().getEntity() instanceof LivingEntity living ? living : null;
        if (tryHedgeCroneEvasion(player, event)
            || event.getSource().getEntity() != null && blockWithBark(player, event)) {
            event.setNewDamage(0.0F);
            return;
        }
        final boolean guarding = player.isUsingItem() && player.getUseItem().getItem() instanceof ThornSpearItem;
        if (guarding && !event.getSource().is(DamageTypeTags.BYPASSES_ARMOR)) {
            event.setNewDamage(Math.min(event.getNewDamage(), (1.0F + event.getNewDamage()) * 0.5F));
        }
        if (event.getSource().is(DamageTypeTags.WITCH_RESISTANT_TO) && wearsCompleteHunterSet(player)) {
            event.setNewDamage(event.getNewDamage() * 0.5F);
        }
        if (attacker != null && attacker != player) {
            // Armor-piercing hits skip the armor calculation. Keep their existing set bonus.
            if (event.getSource().is(DamageTypeTags.BYPASSES_ARMOR)) {
                event.setNewDamage(hunterArmorDamage(player, event.getSource(), event.getNewDamage()));
            }
            if (CreatureCombat.isWerewolfTarget(attacker)
                && (wearsFullSet(player, WarlockeryTags.Items.DAWN_HUNTER_ARMOR)
                    || wearsFullSet(player, WarlockeryTags.Items.SILVERED_HUNTER_ARMOR))) {
                attacker.igniteForSeconds(4.0F);
            }
        }
        if (attacker != null && attacker != player
            && ParasyticLouseItem.discharge(player, attacker)) {
            // Count the bite in this hit. A nested hurt call can be swallowed by the attack cooldown.
            event.setNewDamage(event.getNewDamage() + 1.0F);
        }
        if (attacker != null && attacker.isAlive() && guarding
            && player.getRandom().nextFloat() < 0.25F
            && player.level() instanceof ServerLevel level) {
            final Wolf wolf = EntityTypes.WOLF.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (wolf != null) {
                wolf.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
                wolf.setPersistentAngerTarget(EntityReference.of(attacker.getUUID()));
                wolf.setPersistentAngerEndTime(level.getGameTime() + 12_000L);
                wolf.addEffect(new MobEffectInstance(MobEffects.WITHER, 12_000, 1));
                wolf.setTarget(attacker);
                level.addFreshEntity(wolf);
            }
        }
        final int silverPieces = countArmor(player, WarlockeryTags.Items.SILVER_ARMOR)
            + countArmor(player, WarlockeryTags.Items.SILVERED_HUNTER_ARMOR)
            + countArmor(player, WarlockeryTags.Items.DAWN_HUNTER_ARMOR);
        if (silverPieces > 0
            && attacker != null
            && !RETALIATING.get()
            && CreatureCombat.isWerewolfTarget(attacker)
            && attacker.level() instanceof ServerLevel level) {
            retaliate(level, player, attacker, silverPieces);
            ARMOR.stream()
                .filter(slot -> player.getItemBySlot(slot).is(WarlockeryTags.Items.SILVER_ARMOR))
                .forEach(slot -> player.getItemBySlot(slot).hurtAndBreak(1, player, slot));
        }
    }

    private static void retaliate(
        final ServerLevel level,
        final Player wearer,
        final LivingEntity attacker,
        final float damage
    ) {
        RETALIATING.set(true);
        try {
            attacker.hurtServer(level, attacker.damageSources().thorns(wearer), damage);
        } finally {
            RETALIATING.set(false);
        }
    }

    // Apply projectile and melee bonuses before the disguise cap and before armor wears.
    public static void applyOffensiveEquipment(final LivingIncomingDamageEvent event) {
        final LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || event.getAmount() <= 0.0F) return;
        if (target instanceof Player wearer && event.getSource().is(DamageTypeTags.IS_FIRE)
            && wearer.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.DEATH_ROBES)) {
            if (!wearer.hasEffect(MobEffects.FIRE_RESISTANCE)) {
                wearer.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100));
            }
            event.setCanceled(true);
            return;
        }
        if (target instanceof Player wearer && event.getSource().is(DamageTypeTags.WITCH_RESISTANT_TO)
            && wearsCompleteHunterSet(wearer) && wearer.getRandom().nextFloat() < 0.25F) {
            event.setCanceled(true);
            return;
        }
        if (event.getSource().getEntity() instanceof Player attacker && event.getSource().is(DamageTypes.PLAYER_ATTACK)
            && attacker.getMainHandItem().isEmpty()
            && attacker.getItemBySlot(EquipmentSlot.LEGS).is(WarlockeryTags.Items.UNARMED_POWER_ARMOR)) {
            event.setAmount(GIRDLE_UNARMED_DAMAGE);
            final Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x, 1.0, motion.z);
            target.syncVelocity = true;
        }
        if (event.getSource().getDirectEntity() instanceof AbstractArrow arrow) {
            if (HunterBoltItem.isBoneBolt(arrow.getPickupItemStackOrigin()) && HunterBoltItem.holyWeakness(target)) {
                final float raw = event.getAmount();
                event.setAmount(raw == (int) raw ? (int) (raw * 1.5F) : raw * 1.5F);
            }
            // The mark travels with the arrow, including after its owner disconnects.
            if (isQuiverShot(arrow)) {
                // A jump or knockback sets the impulse flag before onGround changes.
                if (target.needsSync || target.isFallFlying()
                    || !target.onGround() && !target.isInWater() && !target.isPassenger()) {
                    event.setAmount(event.getAmount() * 3.0F);
                }
                target.removeEffect(MobEffects.WEAKNESS);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, QUIVER_WEAKNESS_AMPLIFIER));
            }
        }
        if (target instanceof Player wearer && wearsDeathSet(wearer)
            && wearer.getMainHandItem().is(WarlockeryTags.Items.DEATH_WEAPONS)) {
            event.setAmount(Math.min(event.getAmount(), 7.0F));
        }
    }

    private static boolean wearsFullSet(final Player player, final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag) {
        for (final EquipmentSlot slot : ARMOR) {
            if (!player.getItemBySlot(slot).is(tag)) {
                return false;
            }
        }
        return true;
    }

    public static boolean wearsCompleteHunterSet(final Player player) {
        for (final var slot : ARMOR) {
            final var stack = player.getItemBySlot(slot);
            if (!stack.is(WarlockeryTags.Items.WARLOCK_HUNTER_ARMOR)
                && !stack.is(WarlockeryTags.Items.SILVERED_HUNTER_ARMOR)
                && !stack.is(WarlockeryTags.Items.DAWN_HUNTER_ARMOR)) return false;
        }
        return true;
    }

    private static void checkHunterClothing(final Player player, final ServerLevel level) {
        final boolean wolf = CreatureCombat.isWerewolfTarget(player);
        final boolean vampire = CreatureCombat.isVampireTarget(player);
        if (!wolf && !vampire) return;
        for (final var slot : ARMOR) {
            final var stack = player.getItemBySlot(slot);
            if (treatedFor(stack, wolf)) {
                player.hurtServer(level, player.damageSources().inFire(), 1.0F);
            }
        }
    }

    private static boolean treatedFor(final ItemStack stack, final boolean wolf) {
        return stack.is(WarlockeryTags.Items.DAWN_HUNTER_ARMOR)
            || wolf && stack.is(WarlockeryTags.Items.SILVERED_HUNTER_ARMOR);
    }

    /** Only the pieces that repel this particular attacker escape ordinary armor wear. */
    public static EquipmentSlot[] damageableSlots(final Player player, final DamageSource source,
                                                   final EquipmentSlot[] slots) {
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == player) return slots;
        final boolean wolf = HunterBoltItem.needsSilver(attacker);
        if (!wolf && !CreatureCombat.isVampireTarget(attacker)) return slots;
        return java.util.Arrays.stream(slots).filter(slot -> !treatedFor(player.getItemBySlot(slot), wolf))
            .toArray(EquipmentSlot[]::new);
    }

    /** Called after vanilla has worn unprotected pieces and before enchantments or absorption. */
    public static float hunterArmorDamage(final Player player, final DamageSource source, final float damage) {
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == player) return damage;
        final boolean wolf = CreatureCombat.isWerewolfTarget(attacker);
        if (!wolf && !CreatureCombat.isVampireTarget(attacker)) return damage;
        int points = 0;
        for (final var slot : ARMOR) {
            if (treatedFor(player.getItemBySlot(slot), wolf)) {
                points += slot == EquipmentSlot.CHEST ? 3 : slot == EquipmentSlot.LEGS ? 2 : 1;
            }
        }
        if (points == 0) return damage;

        final float bonus = wearsFullSet(player, WarlockeryTags.Items.DAWN_HUNTER_ARMOR) ? 0.25F
            : wolf && wearsFullSet(player, WarlockeryTags.Items.SILVERED_HUNTER_ARMOR) ? 0.4F
            : 1.0F - points * 1.5F / 25.0F;
        if (source.is(DamageTypeTags.BYPASSES_ARMOR)) return damage * bonus;

        final int armor = player.getArmorValue();
        final float modern = CombatRules.getDamageAfterAbsorb(player, damage, source, armor,
            (float) player.getAttributeValue(Attributes.ARMOR_TOUGHNESS)) * bonus;
        if (wolf && !HunterBoltItem.needsSilver(attacker)) return modern;
        // The base point is already included in armor. Each treated point absorbs 2.5 / 25 in total.
        final float classic = damage * (25.0F - Math.min(20.0F, armor + points * 1.5F)) / 25.0F;
        return Math.min(classic, modern);
    }

    private static int countArmor(
        final Player player,
        final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag
    ) {
        int count = 0;
        for (final EquipmentSlot slot : ARMOR) {
            if (player.getItemBySlot(slot).is(tag)) {
                count++;
            }
        }
        return count;
    }

    private static int rollExtraCopies(
        final ServerLevel level,
        final Player player,
        final boolean brewOutput,
        final String recipeType
    ) {
        final ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!brewOutput) {
            return "brazier".equals(recipeType) && chest.is(ModItems.ALL.get("necromancerrobe").get())
                ? rollCopy(level, 45) : 0;
        }
        final ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        int remaining = countArmor(player, WarlockeryTags.Items.BREWING_GARB);
        int copies = 0;
        if (head.is(ModItems.ALL.get("hedge_crones_hat").get())) {
            copies += rollCopy(level, 25) + rollCopy(level, 25);
            remaining--;
        }
        if (head.is(ModItems.ALL.get("warlockhat").get())) {
            copies += rollCopy(level, 35);
            remaining--;
        }
        if (chest.is(ModItems.ALL.get("warlockrobe").get())) {
            copies += rollCopy(level, 35);
            remaining--;
        }
        for (int piece = 0; piece < remaining; piece++) {
            copies += rollCopy(level, 20);
        }
        return copies;
    }

    private static int rollCopy(final ServerLevel level, final int chance) {
        return level.getRandom().nextInt(100) < chance ? 1 : 0;
    }

    static boolean wearsDeathSet(final Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(WarlockeryTags.Items.DEATH_DISGUISE_ARMOR)
            && player.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.DEATH_DISGUISE_ARMOR)
            && player.getItemBySlot(EquipmentSlot.FEET).is(WarlockeryTags.Items.DEATH_DISGUISE_ARMOR);
    }

    private static void applyDeathHood(final Player wearer, final ServerLevel level) {
        if (!wearer.getItemBySlot(EquipmentSlot.HEAD).is(WarlockeryTags.Items.DEATH_HOODS)) {
            return;
        }
        if (level.getGameTime() % 10 == 2) {
            final var vision = wearer.getEffect(MobEffects.NIGHT_VISION);
            if (level.getMaxLocalRawBrightness(wearer.blockPosition()) < 8
                && (vision == null || vision.getDuration() <= 300)) {
                wearer.removeEffect(MobEffects.NIGHT_VISION);
                wearer.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, true, false, true));
            }
            return;
        }
        if (!DeathHoodItem.gazeEnabled(wearer.getItemBySlot(EquipmentSlot.HEAD))) return;
        final Vec3 eye = wearer.getEyePosition();
        final Vec3 ray = wearer.getLookAngle().scale(16.0);
        final var hit = ProjectileUtil.getEntityHitResult(wearer, eye, eye.add(ray),
            wearer.getBoundingBox().expandTowards(ray).inflate(1.0),
            entity -> entity instanceof LivingEntity && entity.isAlive() && !entity.isSpectator(), 256.0);
        if (hit != null && hit.getEntity() instanceof LivingEntity victim && victim.hasLineOfSight(wearer)
            && !victim.hasEffect(MobEffects.SLOWNESS)) {
            victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2));
        }
    }

    static int barkCharge(final ItemStack belt) {
        return Math.max(0, belt.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
            .getIntOr(BARK_CHARGE, 0));
    }

    private static int barkCapacity(final Player player) {
        // The belt itself and each other piece of warlock clothing contribute two charges.
        int pieces = 1 + countArmor(player, WarlockeryTags.Items.BREWING_GARB);
        if (player.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.NECROMANCER_GARB)) pieces++;
        final var feet = player.getItemBySlot(EquipmentSlot.FEET);
        if (feet.is(ModItems.ALL.get("iceslippers").get()) || feet.getItem() instanceof HomewardSlippersItem
            || feet.is(WarlockeryTags.Items.POISON_REDIRECTING_FOOTWEAR)) pieces++;
        return pieces * 2;
    }

    private static void rechargeBark(final Player wearer, final ServerLevel level) {
        final ItemStack belt = wearer.getItemBySlot(EquipmentSlot.LEGS);
        if (!belt.is(WarlockeryTags.Items.BARK_ARMOR)) return;
        final var ground = level.getBlockState(wearer.blockPosition().below());
        if (!ground.is(Blocks.GRASS_BLOCK) && !ground.is(Blocks.MYCELIUM)) return;
        final int charge = barkCharge(belt);
        if (charge >= barkCapacity(wearer)) return;
        CustomData.update(DataComponents.CUSTOM_DATA, belt, data -> data.putInt(BARK_CHARGE, charge + 1));
        level.playSound(null, wearer.blockPosition(), SoundEvents.WOOD.placeSound().orElseThrow().value(), SoundSource.PLAYERS, 0.5F, 0.7F);
    }

    private static boolean blockWithBark(final Player wearer, final LivingDamageEvent.Pre event) {
        final ItemStack belt = wearer.getItemBySlot(EquipmentSlot.LEGS);
        if (!belt.is(WarlockeryTags.Items.BARK_ARMOR) || !(wearer.level() instanceof ServerLevel level)) return false;
        final var direct = event.getSource().getDirectEntity();
        if (direct instanceof LivingEntity attacker && (attacker.getMainHandItem().is(Items.WOODEN_SWORD)
            || attacker.getMainHandItem().getItem() instanceof ThornSpearItem
            || attacker.getMainHandItem().getItem() instanceof WoodenStakeItem
            || attacker.getType() == com.kadamitas.warlockery.registry.ModEntities.ALL.get("thorned_pursuer").get())
            || direct instanceof AbstractArrow arrow
            && (arrow.getPickupItemStackOrigin().is(ModItems.ALL.get("ingredient_bolt_stake").get())
                || arrow.getPickupItemStackOrigin().is(ModItems.ALL.get("ingredient_bolt_anti_magic").get()))) return false;
        final int charge = Math.min(barkCapacity(wearer), barkCharge(belt));
        if (charge == 0) return false;
        final int cost = charge > 1 && wearer.getRandom().nextFloat() < 0.25F ? 2 : 1;
        CustomData.update(DataComponents.CUSTOM_DATA, belt, data -> data.putInt(BARK_CHARGE, charge - cost));
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.STICK),
            wearer.getX(), wearer.getY() + 1.5, wearer.getZ(), cost * 4, 0.4, 0.2, 0.4, 0.1);
        return true;
    }

    private static boolean tryHedgeCroneEvasion(final Player player, final LivingDamageEvent.Pre event) {
        if (!player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.ALL.get("hedge_crones_hat").get())
            || player.level().dimension().equals(AbyssalBanishment.DIMENSION)
            || event.getSource().getEntity() == null && !event.getSource().is(DamageTypeTags.IS_EXPLOSION)
            || CreatureCombat.isNullifyingHunterShot(event) || CreatureCombat.isWerewolfTarget(player)) {
            return false;
        }
        final var selected = MagicPathState.selected(player);
        if (player.getRandom().nextFloat() >= 0.25F || selected.isEmpty()
            || !MagicPathState.spend(player, selected.orElseThrow(), HEDGE_CRONE_RESERVE_COST)) {
            return false;
        }
        evadeInColumn(player);
        return true;
    }

    private static void evadeInColumn(final Player player) {
        final var level = player.level();
        BlockPos floor = player.blockPosition().offset(player.getRandom().nextInt(12) - 6, 0,
            player.getRandom().nextInt(12) - 6);
        if (!level.hasChunkAt(floor) || !level.getWorldBorder().isWithinBounds(floor)) return;
        final int ceiling = Math.min(floor.getY() + 64, level.getMaxY() - 2);
        while (floor.getY() > level.getMinY() && !level.getBlockState(floor).isSolid()) floor = floor.below();
        while (floor.getY() < ceiling) {
            final var state = level.getBlockState(floor);
            if (state.isSolid() && !state.is(Blocks.BEDROCK) && level.isEmptyBlock(floor.above())
                && level.isEmptyBlock(floor.above(2)) && level.isEmptyBlock(floor.above(3))) {
                player.teleportTo(floor.getX() + 0.5, floor.getY() + 1.0, floor.getZ() + 0.5);
                return;
            }
            floor = floor.above();
        }
    }

    private static void applyTwistingBand(final Player wearer, final ServerLevel level) {
        if (!wearer.getItemBySlot(EquipmentSlot.HEAD).is(WarlockeryTags.Items.TWISTING_BANDS)) {
            return;
        }
        final Vec3 center = wearer.getBoundingBox().getCenter();
        final AABB bounds = AABB.ofSize(wearer.position(), 32.0, 32.0, 32.0);
        for (final LivingEntity observer : level.getEntitiesOfClass(LivingEntity.class, bounds)) {
            if (observer == wearer || !observer.isAlive() || observer.isSpectator()
                || observer.getItemBySlot(EquipmentSlot.FEET).is(Items.CARVED_PUMPKIN)) continue;
            final Vec3 offset = center.subtract(observer.getEyePosition());
            final double distance = offset.length();
            if (distance < 1.0E-6 || observer.getLookAngle().dot(offset.normalize()) <= 1.0 - 0.025 / distance
                || !observer.hasLineOfSight(wearer)) continue;
            if (observer instanceof ServerPlayer player) {
                // Witchery used the wearer's Z coordinate in both arguments of the turn calculation.
                final double radians = Math.atan2(player.getZ() - wearer.getZ(), player.getX() - wearer.getZ());
                final float yaw = ((float) (Math.toDegrees(radians) + 180.0) + 90.0F) % 360.0F;
                player.forceSetRotation(yaw, false, player.getXRot(), false);
                player.setYHeadRot(yaw);
                if (!player.hasEffect(MobEffects.HUNGER)) player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 100));
            } else if (!observer.hasEffect(MobEffects.WEAKNESS)) {
                observer.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100));
            }
        }
    }

    private static void applyPatronArmorSynergy(final Player wearer, final ServerLevel level) {
        final boolean girdle = wearer.getItemBySlot(EquipmentSlot.LEGS).is(WarlockeryTags.Items.UNARMED_POWER_ARMOR);
        final boolean quiver = wearer.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.ARCHERY_ARMOR);
        if (!girdle && !quiver) {
            return;
        }
        final boolean counterpartNearby = BoundedEntityQuery.any(
            level,
            Player.class,
            AABB.ofSize(wearer.position(), 16.0, 16.0, 16.0),
            other -> other != wearer && other.isAlive()
                && (girdle && other.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.ARCHERY_ARMOR)
                    || quiver && other.getItemBySlot(EquipmentSlot.LEGS).is(WarlockeryTags.Items.UNARMED_POWER_ARMOR))
        );
        if (counterpartNearby) {
            wearer.removeEffect(MobEffects.RESISTANCE);
            wearer.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 1));
        }
    }

    private static boolean isQuiverShot(final AbstractArrow arrow) {
        return arrow.getPersistentData().getBooleanOr(STONEBROKER_QUIVER_SHOT, false);
    }
}
