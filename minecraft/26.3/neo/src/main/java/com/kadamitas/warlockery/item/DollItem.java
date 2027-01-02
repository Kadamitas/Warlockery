package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.entity.DollShelfBlockEntity;
import com.kadamitas.warlockery.block.fetish.FetishRuntime;
import com.kadamitas.warlockery.network.ModNetwork;
import com.kadamitas.warlockery.registry.ModSounds;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.jspecify.annotations.Nullable;

public final class DollItem extends Item {
    private static final String RECIPIENT = "WarlockeryDollRecipient";
    private static final String HEX_ACTION = "WarlockeryHexAction";
    private static final ThreadLocal<Boolean> TRANSFERRING_DAMAGE = ThreadLocal.withInitial(() -> false);
    private static final List<EquipmentSlot> ARMOR_SLOTS = List.of(
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    );

    private final DollKind kind;

    public DollItem(final Properties properties, final DollKind kind) {
        super(properties);
        this.kind = kind;
    }

    public static boolean supports(final String id) {
        return DollKind.find(id).isPresent();
    }

    public static DollItem create(final Item.Properties properties, final String id) {
        final DollKind kind = DollKind.find(id).orElseThrow(() -> new IllegalArgumentException("Unknown doll: " + id));
        final int durability = kind.durability();
        properties.stacksTo(1);
        return new DollItem(durability > 0 ? properties.durability(durability) : properties, kind);
    }

    public DollKind kind() {
        return kind;
    }

    @Override
    public void onCraftedBy(final ItemStack stack, final Player player) {
        if (!player.level().isClientSide()) DollWorldBoundary.recordCreation(stack, DollWorldBoundary.inSpiritWorld(player));
        super.onCraftedBy(stack, player);
    }

    @Override
    public void onCraftedPostProcess(final ItemStack stack, final Level level) {
        if (!level.isClientSide()) DollWorldBoundary.recordCreation(stack,
            com.kadamitas.warlockery.dream.SpiritWorldRuntime.isSpiritWorld(level));
        super.onCraftedPostProcess(stack, level);
    }

    @Override
    public InteractionResult interactLivingEntity(
        final ItemStack stack,
        final Player player,
        final LivingEntity target,
        final InteractionHand hand
    ) {
        if (!player.level().isClientSide()) {
            if (!bind(stack, player, target)) return InteractionResult.FAIL;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final ItemStack stack = player.getItemInHand(hand);
        if (kind.canApplyToSelf()) {
            if (!level.isClientSide()) {
                if (!bind(stack, player, player)) return InteractionResult.FAIL;
            }
            return InteractionResult.SUCCESS;
        }
        if (kind != DollKind.HEXING) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide() && !DollWorldBoundary.allows(stack, player, player)) return wrongWorld(player);
        final boolean drawing = aimsAtLava(level, player) || (player.isShiftKeyDown() && !needle(player).isEmpty())
            || (!player.isShiftKeyDown() && hexAction(stack) == DollHexAction.SHOVE);
        if (drawing) {
            if (!level.isClientSide() && boundLiving(stack, player) == null) return InteractionResult.FAIL;
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        if (player.isSecondaryUseActive()) {
            final DollHexAction next = hexAction(stack).next();
            CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.putString(HEX_ACTION, next.id()));
            updateLore(stack, Component.literal(boundName(stack)));
            player.sendSystemMessage(Component.translatable("message.warlockery.doll.hex_mode", modeName(next)));
            return InteractionResult.SUCCESS;
        }
        final LivingEntity target = boundLiving(stack, player);
        if (target == null || target == player) {
            player.sendSystemMessage(Component.translatable("message.warlockery.doll.no_remote_target"));
            return InteractionResult.FAIL;
        }
        final DollHexAction action = hexAction(stack);
        if (!intercept(serverPlayer, stack, target)) {
            action.apply(serverPlayer, target);
            wear(stack, serverLevel, serverPlayer, stack.getMaxDamage() == 1_000 ? 10 : 1);
        } else {
            player.sendSystemMessage(Component.translatable("message.warlockery.doll.remote_hex_blocked"));
        }
        ModNetwork.notifyDollActivation(serverPlayer, kind.id(), 60);
        if (target instanceof ServerPlayer targetPlayer) {
            ModNetwork.notifyDollActivation(targetPlayer, kind.id(), 60);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return kind == DollKind.HEXING ? 80 : super.getUseDuration(stack, user);
    }

    @Override
    public net.minecraft.world.item.ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return kind == DollKind.HEXING ? net.minecraft.world.item.ItemUseAnimation.BOW : super.getUseAnimation(stack);
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity user) {
        if (kind != DollKind.HEXING) return super.finishUsingItem(stack, level, user);
        releaseUsing(stack, level, user, 0);
        return stack;
    }

    private static boolean aimsAtLava(final Level level, final Player player) {
        final var hit = getPlayerPOVHitResult(level, player, net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY);
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
            && level.getFluidState(hit.getBlockPos()).is(net.minecraft.tags.FluidTags.LAVA);
    }

    private static ItemStack needle(final Player player) {
        final var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof BoneNeedleItem) return stack;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean releaseUsing(final ItemStack stack, final Level level, final LivingEntity user, final int remaining) {
        if (kind != DollKind.HEXING || !(user instanceof ServerPlayer player)) return false;
        final var target = boundLiving(stack, player);
        if (target == null || target == player || !target.isAlive()) return false;
        if (aimsAtLava(level, player)) {
            if (!intercept(player, stack, target) && !EquipmentSetEffects.suppressesProtectionDolls(player)) {
                target.igniteForSeconds(10.0F);
            }
            stack.shrink(1);
            level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH,
                SoundSource.PLAYERS, 0.4F, 2.0F);
            return true;
        }
        if (player.isShiftKeyDown()) {
            final var needle = needle(player);
            if (needle.isEmpty() && !player.hasInfiniteMaterials()) return false;
            return prick(player, stack, needle, 0.5F).consumesAction();
        }
        if (!intercept(player, stack, target) && !EquipmentSetEffects.suppressesProtectionDolls(player)) {
            final double force = DollRules.shoveStrength(remaining);
            final var aim = player.getLookAngle();
            target.setDeltaMovement(aim.x * 0.9 * force, aim.y * 0.3 * force, aim.z * 0.9 * force);
            target.syncVelocity = true;
            spendWear(player, stack, 10);
        }
        return true;
    }

    static InteractionResult prick(final ServerPlayer player, final ItemStack doll, final ItemStack needle, final float damage) {
        final LivingEntity target = boundLiving(doll, player);
        if (target == null || target == player || !target.isAlive()) return BoneNeedleItem.fail(player, "missing_remote_target");
        if (intercept(player, doll, target)) return BoneNeedleItem.fail(player, "protected");
        final boolean hurt = target.hurtServer((ServerLevel) target.level(), target.damageSources().magic(), damage);
        if (!hurt && damage >= 1.0F) return BoneNeedleItem.fail(player, "resisted");
        if (!player.hasInfiniteMaterials()) {
            needle.shrink(1);
            spendWear(player, doll, 10);
        }
        player.sendOverlayMessage(Component.translatable("message.warlockery.bone_needle.success"));
        return InteractionResult.SUCCESS;
    }

    private static boolean intercept(final ServerPlayer source, final ItemStack doll, final LivingEntity target) {
        if (FetishRuntime.protects(target) || EquipmentSetEffects.tryBlockHex(target)) return true;
        if (!(target instanceof ServerPlayer player)) return false;
        final var guard = findBoundDoll(player, item -> item.kind == DollKind.HEX_GUARD);
        if (guard.isEmpty()) return false;
        spendGuardCharge(player, guard.orElseThrow());
        spendWear(source, doll, 350);
        signalActivation(player, DollKind.HEX_GUARD);
        retaliate(player, source);
        return true;
    }

    /** Switch to thousandths on first percentage-based use, preserving wear on existing dolls. */
    private static void spendWear(final ServerPlayer player, final ItemStack stack, final int points) {
        if (stack.isEmpty()) return;
        if (stack.getMaxDamage() != 1_000) {
            final int damage = Math.round(1_000.0F * stack.getDamageValue() / Math.max(1, stack.getMaxDamage()));
            stack.set(DataComponents.MAX_DAMAGE, 1_000);
            stack.setDamageValue(damage);
        }
        wear(stack, (ServerLevel) player.level(), player, points);
    }

    private static void drownBoundTarget(final ServerPlayer player, final ItemStack stack) {
        final var target = boundLiving(stack, player);
        if (target == null || !target.isAlive() || target == player || intercept(player, stack, target)) return;
        if (target.canBreatheUnderwater() || net.minecraft.world.effect.MobEffectUtil.hasWaterBreathing(target)
            || target instanceof Player other && other.getAbilities().invulnerable) return;
        final var level = (ServerLevel) target.level();
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE, target.getX(), target.getEyeY(),
            target.getZ(), 8, 0.3, 0.3, 0.3, 0.01);
        target.hurtServer(level, target.damageSources().drown(), 1.0F);
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return isBound(stack) || super.isFoil(stack);
    }

    @Override
    public void inventoryTick(
        final ItemStack stack,
        final ServerLevel level,
        final Entity owner,
        final @Nullable EquipmentSlot slot
    ) {
        if (kind == DollKind.HEXING && owner instanceof ServerPlayer player
            && player.isUnderWater() && player.getAirSupply() <= 0) {
            drownBoundTarget(player, stack);
        }
        if (owner instanceof ServerPlayer player
            && DollMendingSchedule.isMendingTick(level.getServer().getTickCount())) {
            tryMendBoundEquipment(stack, level, player);
        }
    }

    public static boolean tryMendBoundEquipment(
        final ItemStack doll,
        final ServerLevel level,
        final ServerPlayer player
    ) {
        if (!(doll.getItem() instanceof DollItem item)
            || !item.kind.isMending()
            || !isBoundTo(doll, player)
            || !DollWorldBoundary.allows(doll, player, player)
            || EquipmentSetEffects.suppressesProtectionDolls(player)) {
            return false;
        }
        final Optional<ItemStack> target = repairTarget(player, item.kind);
        if (target.isEmpty()) {
            return false;
        }
        final int serverTick = level.getServer().getTickCount();
        if (!DollMendingSchedule.forServer(level.getServer()).claim(player.getUUID(), item.kind, serverTick)) {
            return false;
        }
        repairUsingDollCharge(player, doll, target.orElseThrow(), item.kind);
        return true;
    }

    public static void handleDamage(final LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getNewDamage() <= 0.0F) {
            return;
        }
        if (com.kadamitas.warlockery.entity.CreatureCombat.isNullifyingHunterShot(event)) {
            return;
        }
        if (EquipmentSetEffects.suppressesProtectionDolls(player)) {
            return;
        }
        if (!TRANSFERRING_DAMAGE.get()) {
            if (transferFullHit(player, event.getSource(), event.getNewDamage())) {
                event.setNewDamage(0.0F);
                return;
            }
            transferLinkedDamage(player, event);
        }
        if (tryLethalGuard(player, event.getSource(), event.getNewDamage())) {
            event.setNewDamage(0.0F);
        }
    }

    /** Check before armor wear so the incoming hit cannot break a nearly spent piece first. */
    public static void protectWornArmor(final LivingEntity victim, final DamageSource source, final float amount) {
        if (amount <= 0.0F || !(victim instanceof ServerPlayer player)
            || com.kadamitas.warlockery.entity.CreatureCombat.isNullifyingHunterShot(source)) return;
        for (final EquipmentSlot slot : ARMOR_SLOTS.reversed()) {
            emergencyRepair(player, player.getItemBySlot(slot), DollKind.ARMOR_MENDING);
        }
    }

    public static void protectHeldTool(final Player player) {
        if (player instanceof ServerPlayer serverPlayer && !player.isSpectator()) {
            emergencyRepair(serverPlayer, player.getMainHandItem(), DollKind.TOOL_MENDING);
        }
    }

    /** A full emergency repair spends the whole doll, independent of the passive repair timer. */
    private static void emergencyRepair(final ServerPlayer player, final ItemStack target, final DollKind kind) {
        if (!target.isDamageableItem() || target.getItem() instanceof DollItem
            || !DollRules.needsEmergencyRepair(target.getDamageValue(), target.getMaxDamage())
            || EquipmentSetEffects.suppressesProtectionDolls(player)) return;
        findBoundDoll(player, item -> item.kind == kind).ifPresent(doll -> {
            target.setDamageValue(0);
            wear(doll, (ServerLevel) player.level(), player, doll.getMaxDamage());
            signalActivation(player, kind);
        });
    }

    /** Shared with fatal dream damage. Only starvation can trigger a guard before the hit is lethal. */
    public static boolean tryLethalGuard(final ServerPlayer player, final DamageSource source, final float amount) {
        final boolean lethal = DollRules.isLethal(player.getHealth(), amount);
        if (amount <= 0.0F
            || (!lethal && !(DollKind.HUNGER_GUARD.protectsAgainst(source)
                && DollRules.needsHungerGuard(player.getHealth(), amount)))
            || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
            || EquipmentSetEffects.suppressesProtectionDolls(player)) {
            return false;
        }
        final Optional<ItemStack> guard = lethal ? findLethalGuard(player, source)
            : findBoundDoll(player, item -> item.kind == DollKind.HUNGER_GUARD);
        if (guard.isEmpty()) {
            return false;
        }
        final ItemStack stack = guard.orElseThrow();
        final DollKind kind = ((DollItem) stack.getItem()).kind;
        player.setHealth(DollRules.restoredHealth(player.getMaxHealth()));
        kind.recover(player, source);
        activate(player, stack, kind);
        return true;
    }

    public static boolean tryBlockHex(final LivingEntity target) {
        return tryBlockHex(target, null);
    }

    public static boolean tryBlockHex(
        final LivingEntity target,
        final @Nullable LivingEntity attacker
    ) {
        return tryBlockHex(target, attacker, 1);
    }

    public static boolean tryBlockHex(
        final LivingEntity target,
        final @Nullable LivingEntity attacker,
        final int requiredGuards
    ) {
        if (!(target instanceof ServerPlayer player)) {
            return false;
        }
        if (EquipmentSetEffects.suppressesProtectionDolls(player)) {
            return false;
        }
        final List<ItemStack> guards = boundDolls(player)
            .filter(stack -> stack.getItem() instanceof DollItem item
                && item.kind == DollKind.HEX_GUARD)
            .limit(requiredGuards)
            .toList();
        if (!DollRules.hasRequiredGuards(guards.size(), requiredGuards)) {
            return false;
        }
        guards.forEach(stack -> wear(stack, (ServerLevel) player.level(), player, stack.getMaxDamage() == 1_000 ? 31 : 1));
        signalActivation(player, DollKind.HEX_GUARD);
        if (attacker != null && attacker != target) {
            retaliate(player, attacker);
        }
        return true;
    }

    /** Rituals can spend several charges on the same guard, even if it breaks before the final charge. */
    public static boolean blockRitual(
        final LivingEntity target, final @Nullable LivingEntity caster, final int charges
    ) {
        if (!(target instanceof ServerPlayer player) || EquipmentSetEffects.suppressesProtectionDolls(player)) {
            return false;
        }
        final int required = charges > 1 && FetishRuntime.enhancesDolls(player) ? 1 : charges;
        for (int charge = 0; charge < required; charge++) {
            final var guard = findBoundDoll(player, item -> item.kind == DollKind.HEX_GUARD);
            if (guard.isEmpty()) return false;
            spendGuardCharge(player, guard.orElseThrow());
        }
        signalActivation(player, DollKind.HEX_GUARD);
        if (caster != null) retaliate(player, caster);
        return true;
    }

    private static void spendGuardCharge(final ServerPlayer player, final ItemStack guard) {
        spendWear(player, guard, 350);
    }

    public static void corruptProtectiveDolls(final ServerPlayer player) {
        corruptProtectiveDolls(player, null);
    }

    public static boolean corruptProtectiveDolls(final ServerPlayer player, final @Nullable LivingEntity caster) {
        if (EquipmentSetEffects.suppressesProtectionDolls(player)) return true;
        final var guard = findBoundDoll(player, item -> item.kind == DollKind.DOLL_GUARD);
        if (guard.isPresent()) {
            spendGuardCharge(player, guard.orElseThrow());
            signalActivation(player, DollKind.DOLL_GUARD);
            if (caster != null) retaliate(player, caster);
            player.sendSystemMessage(Component.translatable("message.warlockery.doll.corruption_blocked"));
            return false;
        }
        final List<ItemStack> dolls = boundDolls(player)
            .filter(stack -> stack.getItem() instanceof DollItem item && item.kind == DollKind.HEX_GUARD)
            .limit(DollRules.MAX_CORRUPTION_TARGETS)
            .toList();
        dolls.forEach(stack -> wear(stack, (ServerLevel) player.level(), player,
            DollRules.destructionWear(stack.isDamageableItem(), stack.getMaxDamage())));
        player.sendSystemMessage(dolls.isEmpty()
            ? Component.translatable("message.warlockery.doll.nothing_to_corrupt")
            : Component.translatable("message.warlockery.doll.protections_corrupted", dolls.size()));
        return true;
    }

    public static boolean isBound(final ItemStack stack) {
        return SympatheticBinding.read(stack).isPresent();
    }

    public static boolean isBoundTo(final ItemStack stack, final Player player) {
        return SympatheticBinding.read(stack).filter(binding -> binding.targets(player)).isPresent();
    }

    public static DollHexAction hexAction(final ItemStack stack) {
        final String id = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .copyTag()
            .getStringOr(HEX_ACTION, DollHexAction.PRICK.id());
        return DollHexAction.fromId(id);
    }

    private static Optional<ItemStack> findLethalGuard(final ServerPlayer player, final DamageSource source) {
        return findBoundDoll(player, item -> item.kind != DollKind.DEATH_GUARD && item.kind.protectsAgainst(source))
            .or(() -> findBoundDoll(player, item -> item.kind == DollKind.DEATH_GUARD));
    }

    private static Optional<ItemStack> findBoundDoll(
        final ServerPlayer player,
        final Predicate<DollItem> predicate
    ) {
        return boundDolls(player)
            .filter(stack -> stack.getItem() instanceof DollItem item && predicate.test(item))
            .findFirst();
    }

    private static java.util.stream.Stream<ItemStack> boundDolls(final ServerPlayer player) {
        final var inventory = player.getInventory();
        final var carried = IntStream.range(0, inventory.getContainerSize())
            .mapToObj(inventory::getItem)
            .filter(stack -> stack.getItem() instanceof DollItem);
        return java.util.stream.Stream.concat(
            carried,
            DollShelfBlockEntity.loadedDolls(player)
        )
            .filter(stack -> isBoundTo(stack, player) && DollWorldBoundary.allows(stack, player, player));
    }

    static Optional<SympatheticBinding> recipient(final ItemStack doll) {
        return doll.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .copyTag().getCompound(RECIPIENT).flatMap(SympatheticBinding::read);
    }

    void bindRecipient(final ItemStack doll, final SympatheticBinding source, final SympatheticBinding destination) {
        final var recipient = new net.minecraft.nbt.CompoundTag();
        destination.writeBinding(recipient);
        CustomData.update(DataComponents.CUSTOM_DATA, doll, data -> data.put(RECIPIENT, recipient));
        updateLore(doll, Component.literal(source.targetName() + " → " + destination.targetName()));
    }

    private static boolean transferFullHit(final ServerPlayer player, final DamageSource source, final float amount) {
        if (source.getEntity() == null || amount <= 0
            || com.kadamitas.warlockery.transformation.SupernaturalState.getForm(player)
                == com.kadamitas.warlockery.transformation.SupernaturalForm.VAMPIRE) return false;
        final var candidate = boundDolls(player)
            .filter(stack -> stack.getItem() instanceof DollItem item && item.kind == DollKind.BLOOD_LINK
                && recipient(stack).isPresent()).findFirst();
        if (candidate.isEmpty()) return false;
        final var doll = candidate.orElseThrow();
        final var target = recipient(doll).flatMap(binding -> binding.resolve(player.level().getServer()))
            .filter(entity -> entity != player && entity.isAlive() && DollWorldBoundary.allows(doll, player, entity));
        spendWear(player, doll, 66);
        if (target.isEmpty() || intercept(player, doll, target.orElseThrow())) return false;
        final LivingEntity victim = target.orElseThrow();
        TRANSFERRING_DAMAGE.set(true);
        try {
            victim.hurtServer((ServerLevel) victim.level(), source, victim instanceof ServerPlayer ? amount : Math.min(15, amount));
        } finally {
            TRANSFERRING_DAMAGE.set(false);
        }
        if (victim instanceof ServerPlayer other) {
            signalActivation(other, DollKind.BLOOD_LINK);
        } else if (!victim.isAlive() && !doll.isEmpty()) {
            CustomData.update(DataComponents.CUSTOM_DATA, doll, data -> data.remove(RECIPIENT));
            ((DollItem) doll.getItem()).updateLore(doll, player.getName());
            DollShelfBlockEntity.markContainingShelfChanged(doll, player.level().getServer());
        }
        signalActivation(player, DollKind.BLOOD_LINK);
        return true;
    }

    private static void transferLinkedDamage(final ServerPlayer player, final LivingDamageEvent.Pre event) {
        final var inventory = player.getInventory();
        IntStream.range(0, inventory.getContainerSize()).mapToObj(inventory::getItem)
            .filter(stack -> stack.getItem() instanceof DollItem item
                && item.kind == DollKind.BLOOD_LINK && recipient(stack).isEmpty())
            .filter(stack -> {
                final ServerPlayer target = boundPlayer(stack, player);
                return target != null && target != player;
            }).findFirst().ifPresent(stack -> {
            final ServerPlayer target = boundPlayer(stack, player);
            if (target == null || target == player) {
                return;
            }
            final boolean guarded = EquipmentSetEffects.tryBlockHex(target) || tryBlockHex(target, player);
            final float incoming = event.getNewDamage();
            final float transferred = incoming * 0.5F;
            if (guarded || transferred <= 0.0F) {
                return;
            }
            event.setNewDamage(incoming - transferred);
            TRANSFERRING_DAMAGE.set(true);
            try {
                target.hurtServer((ServerLevel) target.level(), target.damageSources().magic(), transferred);
            } finally {
                TRANSFERRING_DAMAGE.set(false);
            }
            wear(stack, (ServerLevel) player.level(), player, 1);
            signalActivation(player, DollKind.BLOOD_LINK);
            signalActivation(target, DollKind.BLOOD_LINK);
        });
    }

    private static boolean needsRepair(final ItemStack stack) {
        return stack.isDamageableItem() && DollRules.needsRepair(stack.getDamageValue(), stack.getMaxDamage());
    }

    private static Optional<ItemStack> repairTarget(
        final ServerPlayer player,
        final DollKind kind
    ) {
        return switch (kind) {
            case TOOL_MENDING -> Stream.of(player.getMainHandItem(), player.getOffhandItem())
                .filter(stack -> !(stack.getItem() instanceof DollItem))
                .filter(DollItem::needsRepair)
                .findFirst();
            case ARMOR_MENDING -> ARMOR_SLOTS.stream()
                .map(player::getItemBySlot)
                .filter(DollItem::needsRepair)
                .findFirst();
            default -> Optional.empty();
        };
    }

    private static void repairUsingDollCharge(
        final ServerPlayer player,
        final ItemStack doll,
        final ItemStack target,
        final DollKind kind
    ) {
        target.setDamageValue(DollRules.repairedDamage(target.getDamageValue()));
        wear(doll, (ServerLevel) player.level(), player, 1);
        ModNetwork.notifyDollActivation(player, kind.id(), 30);
    }

    private static void activate(final ServerPlayer player, final ItemStack activated, final DollKind kind) {
        wear(activated, (ServerLevel) player.level(), player, 1);
        signalActivation(player, kind);
    }

    private static void signalActivation(final ServerPlayer player, final DollKind kind) {
        final ServerLevel level = (ServerLevel) player.level();
        level.playSound(null, player.blockPosition(), ModSounds.DOLL_ACTIVATE.get(), SoundSource.PLAYERS, 0.7F, 1.1F);
        ModNetwork.notifyDollActivation(player, kind.id(), 80);
    }

    private static void retaliate(final ServerPlayer protectedPlayer, final LivingEntity attacker) {
        if (!(attacker.level() instanceof ServerLevel level) || !attacker.isAlive()
            || !DollWorldBoundary.sameSide(protectedPlayer, attacker)) {
            return;
        }
        final LightningBolt lightning = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (lightning == null) {
            return;
        }
        lightning.snapTo(attacker.getX(), attacker.getY(), attacker.getZ());
        lightning.setCause(protectedPlayer);
        level.addFreshEntity(lightning);
    }

    private static void wear(
        final ItemStack stack,
        final ServerLevel level,
        final ServerPlayer player,
        final int amount
    ) {
        if (stack.isDamageableItem()) {
            stack.hurtAndBreak(amount, level, player, _ -> { });
        } else {
            stack.shrink(amount);
        }
        DollShelfBlockEntity.markContainingShelfChanged(stack, level.getServer());
    }

    private static @Nullable ServerPlayer boundPlayer(final ItemStack stack, final ServerPlayer source) {
        return SympatheticBinding.read(stack)
            .flatMap(binding -> binding.resolve(source.level().getServer()))
            .filter(target -> DollWorldBoundary.allows(stack, source, target))
            .filter(ServerPlayer.class::isInstance)
            .map(ServerPlayer.class::cast)
            .orElse(null);
    }

    private static @Nullable LivingEntity boundLiving(final ItemStack stack, final Player source) {
        return SympatheticBinding.read(stack).flatMap(binding -> binding.resolve(source.level().getServer()))
            .filter(target -> DollWorldBoundary.allows(stack, source, target)).orElse(null);
    }

    private void updateLore(final ItemStack stack, final Component targetName) {
        final List<Component> lines = new java.util.ArrayList<>(List.of(
            Component.translatable("tooltip.warlockery.doll.bound", targetName),
            Component.translatable(kind.descriptionKey())
        ));
        if (kind == DollKind.HEXING) {
            lines.add(Component.translatable("tooltip.warlockery.doll.hex_mode", modeName(hexAction(stack))));
        }
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    void bindFromVial(final ItemStack stack, final SympatheticBinding binding) {
        DollWorldBoundary.recordLegacyOrigin(stack);
        binding.write(stack);
        if (kind == DollKind.HEXING) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.putString(HEX_ACTION, DollHexAction.SHOVE.id()));
        }
        updateLore(stack, Component.literal(binding.targetName()));
    }

    private boolean bind(final ItemStack stack, final Player player, final LivingEntity target) {
        DollWorldBoundary.recordLegacyOrigin(stack);
        if (!DollWorldBoundary.allows(stack, player, target)) {
            wrongWorld(player);
            return false;
        }
        if (kind == DollKind.BLOOD_LINK) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.remove(RECIPIENT));
        }
        SympatheticBinding.from(target).write(stack);
        updateLore(stack, target.getName());
        player.sendSystemMessage(Component.translatable("message.warlockery.doll.bound", target.getDisplayName()));
        return true;
    }

    private static InteractionResult wrongWorld(final Player player) {
        player.sendSystemMessage(Component.translatable("message.warlockery.doll.realm_mismatch"));
        return InteractionResult.FAIL;
    }

    private static Component modeName(final DollHexAction action) {
        return Component.translatable("doll_action.warlockery." + action.id());
    }

    private static String boundName(final ItemStack stack) {
        return SympatheticBinding.read(stack).map(SympatheticBinding::targetName).orElse("?");
    }
}
