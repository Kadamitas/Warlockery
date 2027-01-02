package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.item.ArchfiendsUrnItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.brew.custom.CustomBrewTriggerData;
import java.util.Objects;
import net.minecraft.world.item.context.UseOnContext;
import java.util.function.Consumer;
import net.minecraft.core.Position;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownLingeringPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public final class BrewItem extends SplashPotionItem {
    private final BrewKind kind;

    public BrewItem(final Item.Properties properties, final BrewKind kind) {
        super(configure(properties, kind));
        this.kind = Objects.requireNonNull(kind, "kind");
    }

    /** Crouch-use quick loads an urn from either hand. */
    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        final InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (player.isSecondaryUseActive() && player.getItemInHand(other).getItem() instanceof ArchfiendsUrnItem) {
            return ArchfiendsUrnItem.store(player, player.getItemInHand(other), player.getItemInHand(hand));
        }
        final ItemStack stack = player.getItemInHand(hand);
        if (canThrowFromBag(stack)) return super.use(level, player, hand);
        if (FixedBrewRuntime.drink(kind.id())) {
            return stack.getOrDefault(DataComponents.CONSUMABLE, FixedBrewDrinks.DRINK)
                .startConsuming(player, stack, hand);
        }
        return InteractionResult.PASS;
    }

    public boolean canThrowFromBag(final ItemStack stack) {
        return CustomBrewRuntime.read(stack).isPresent()
            || !FixedBrewRuntime.drink(kind.id()) && kind != BrewKind.ENDLESS_WATER && kind.fuelBurnTime() <= 0;
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        final ItemStack stack = context.getItemInHand();
        if (kind != BrewKind.ENDLESS_WATER || CustomBrewRuntime.read(stack).isPresent()) return super.useOn(context);
        final var pos = context.getClickedPos();
        if (context.getLevel().getBlockEntity(pos) instanceof MagicMachineBlockEntity machine
            && ("cauldron".equals(machine.machineKind()) || "kettle".equals(machine.machineKind()))) {
            final Player player = context.getPlayer();
            if (context.getLevel() instanceof ServerLevel server && player != null
                && MagicBlockProtection.accessible(server, pos, player) && machine.fillFromEndlessWater()) {
                stack.hurtAndBreak(1, player, context.getHand());
            }
            return context.getLevel().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER;
        }
        return FixedBrewDrinks.water(context);
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity user) {
        final ItemStack result = super.finishUsingItem(stack, level, user);
        if (user instanceof net.minecraft.server.level.ServerPlayer player && FixedBrewRuntime.drink(kind.id())) {
            final InteractionHand hand = player.getUsedItemHand();
            if (FixedBrewDrinks.drink(player, kind.id())) {
                // The Spirit World has already stored the remaining bottles and replaced the inventory.
                return player.getItemInHand(hand);
            }
        }
        return result;
    }

    @Override
    public ItemStack getDefaultInstance() {
        return new ItemStack(this);
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return kind == BrewKind.ENDLESS_WATER || kind.fuelBurnTime() > 0 || super.isFoil(stack);
    }

    public BrewKind kind() {
        return kind;
    }

    @Override
    public Component getName(final ItemStack stack) {
        return displayName(descriptionId);
    }

    static Component displayName(final String descriptionId) {
        return Component.translatable(Objects.requireNonNull(descriptionId, "descriptionId"));
    }

    private static final String URN_SPELL = "warlockery_urn_spell";

    /** An urn casts a copy straight along the sight line. It never spends or refunds a bottle. */
    public boolean launchFromUrn(final ServerLevel level, final Player caster, final ItemStack bottle) {
        final AbstractThrownPotion spell = createPotion(level, caster, bottle.copyWithCount(1));
        final double yaw = Math.toRadians(caster.getYRot());
        spell.setPos(caster.getX() - Math.cos(yaw) * 0.16, caster.getEyeY() - 0.1,
            caster.getZ() - Math.sin(yaw) * 0.16);
        spell.setNoGravity(true);
        spell.addTag(URN_SPELL);
        final var direction = caster.getLookAngle();
        final var random = caster.getRandom();
        // The original projectile initializes its velocity before its spell flag. The flag
        // removes gravity on subsequent ticks, but the launch retains normal bottle speed.
        final var heading = direction.add(random.nextGaussian() * 0.0075, random.nextGaussian() * 0.0075,
            random.nextGaussian() * 0.0075);
        spell.shoot(heading.x, heading.y, heading.z, (float) (0.75 * heading.length()), 0.0F);
        if (!level.addFreshEntity(spell)) return false;
        level.playSound(null, caster.blockPosition(), net.minecraft.sounds.SoundEvents.DISPENSER_LAUNCH,
            net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
        return true;
    }

    public BrewRuntime.ImpactResult onImpact(
        final ServerLevel level,
        final ItemStack stack,
        final HitResult hit,
        final @Nullable Entity directSource,
        final @Nullable Entity owner
    ) {
        final var customFormula = CustomBrewRuntime.read(stack);
        if (customFormula.isPresent()) {
            final var formula = customFormula.orElseThrow();
            if (formula.delivery().triggered()) {
                return hit instanceof BlockHitResult blockHit
                    && CustomBrewTriggerData.get(level).arm(level, blockHit.getBlockPos(), formula, owner)
                    ? BrewRuntime.ImpactResult.event()
                    : BrewRuntime.ImpactResult.ZERO;
            }
            return CustomBrewRuntime.handleImpact(
                level,
                formula,
                hit,
                directSource,
                owner
            );
        }
        final BrewKind impactKind = stack.getItem() instanceof BrewItem item ? item.kind() : kind;
        final BrewRuntime.ImpactResult result = BrewRuntime.handleHit(
            level, impactKind, hit, directSource, owner
        );
        if (FixedBrewRuntime.refundsOnFailure(impactKind.id()) && result.equals(BrewRuntime.ImpactResult.ZERO)
            && (directSource == null || !directSource.entityTags().contains(URN_SPELL))) {
            final var pos = FixedBrewDrinks.refundPosition(hit, impactKind.id());
            final var dropped = new net.minecraft.world.entity.item.ItemEntity(
                level, pos.x, pos.y, pos.z, stack.copyWithCount(1)
            );
            if (level.addFreshEntity(dropped)) {
                return result.plus(BrewRuntime.ImpactResult.event());
            }
        }
        return result;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(
        final ItemStack stack,
        final Item.TooltipContext context,
        final TooltipDisplay display,
        final Consumer<Component> builder,
        final TooltipFlag flag
    ) {
        final PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        if (kind == BrewKind.ENDLESS_WATER && CustomBrewRuntime.read(stack).isEmpty()) {
            final int capacity = stack.getMaxDamage();
            builder.accept(Component.literal((capacity - stack.getDamageValue()) + "/" + capacity)
                .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        if (!display.shows(DataComponents.POTION_CONTENTS) && contents.hasEffects()) {
            PotionContents.addPotionTooltip(
                contents.getAllEffects(),
                builder,
                stack.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0F),
                context.tickRate()
            );
        }
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final ServerLevel level,
        final LivingEntity owner,
        final ItemStack itemStack
    ) {
        if (usesLingeringDelivery(itemStack)) {
            return new BrewThrownLingeringPotion(level, owner, itemStack);
        }
        return new BrewThrownSplashPotion(level, owner, itemStack);
    }

    @Override
    protected AbstractThrownPotion createPotion(
        final Level level,
        final Position position,
        final ItemStack itemStack
    ) {
        if (usesLingeringDelivery(itemStack)) {
            return new BrewThrownLingeringPotion(level, position.x(), position.y(), position.z(), itemStack);
        }
        return new BrewThrownSplashPotion(level, position.x(), position.y(), position.z(), itemStack);
    }

    private static boolean usesLingeringDelivery(final ItemStack stack) {
        return CustomBrewRuntime.read(stack).map(formula -> formula.delivery().lingering()).orElse(false);
    }

    static Item.Properties configure(final Item.Properties properties, final BrewKind kind) {
        if (kind.fuelBurnTime() > 0) {
            properties.component(DataComponents.COOKING_FUEL, new net.minecraft.world.item.component.CookingFuel(
                new net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt.Constant(kind.fuelBurnTime()),
                new net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat.Constant(1.0F)));
        }
        if (FixedBrewRuntime.drink(kind.id())) {
            properties.component(DataComponents.CONSUMABLE, FixedBrewDrinks.DRINK);
        }
        if (kind == BrewKind.ENDLESS_WATER) {
            properties.durability(100).dispensed(BrewDispensers.POUR);
        } else {
            if (kind.fuelBurnTime() == 0 && !FixedBrewRuntime.drink(kind.id())) {
                properties.dispensed(net.minecraft.core.dispenser.DispenseBehaviorIds.THROWN_POTION);
            }
            properties.stacksTo(kind.fuelBurnTime() > 0 ? 64 : 16);
        }
        return properties
            .component(DataComponents.POTION_CONTENTS, kind.potionContents())
            .component(DataComponents.POTION_DURATION_SCALE, 1.0F)
            .component(DataComponents.TOOLTIP_DISPLAY, brewTooltipDisplay());
    }

    static TooltipDisplay brewTooltipDisplay() {
        return TooltipDisplay.DEFAULT.withHidden(DataComponents.POTION_CONTENTS, true);
    }

    private static final class BrewThrownSplashPotion extends ThrownSplashPotion {
        private BrewThrownSplashPotion(
            final Level level,
            final LivingEntity owner,
            final ItemStack itemStack
        ) {
            super(level, owner, itemStack);
        }

        private BrewThrownSplashPotion(
            final Level level,
            final double x,
            final double y,
            final double z,
            final ItemStack itemStack
        ) {
            super(level, x, y, z, itemStack);
        }

        @Override
        public void tick() {
            if (tickCount >= 199 && entityTags().contains(URN_SPELL)) {
                discard();
                return;
            }
            super.tick();
        }

        @Override
        public void onHitAsPotion(final ServerLevel level, final ItemStack potionItem, final HitResult hitResult) {
            if (CustomBrewRuntime.read(potionItem).isEmpty()) {
                super.onHitAsPotion(level, potionItem, hitResult);
            }
        }

        @Override
        protected void onHit(final HitResult hitResult) {
            final ItemStack potionItem = getItem().copy();
            super.onHit(hitResult);
            if (level() instanceof ServerLevel level && potionItem.getItem() instanceof BrewItem brewItem) {
                brewItem.onImpact(level, potionItem, hitResult, this, getOwner());
            }
        }
    }

    private static final class BrewThrownLingeringPotion extends ThrownLingeringPotion {
        private BrewThrownLingeringPotion(
            final Level level,
            final LivingEntity owner,
            final ItemStack itemStack
        ) {
            super(level, owner, itemStack);
        }

        private BrewThrownLingeringPotion(
            final Level level,
            final double x,
            final double y,
            final double z,
            final ItemStack itemStack
        ) {
            super(level, x, y, z, itemStack);
        }

        @Override
        public void tick() {
            if (tickCount >= 199 && entityTags().contains(URN_SPELL)) {
                discard();
                return;
            }
            super.tick();
        }

        @Override
        public void onHitAsPotion(final ServerLevel level, final ItemStack potionItem, final HitResult hitResult) {
            if (CustomBrewRuntime.read(potionItem).isEmpty()) {
                super.onHitAsPotion(level, potionItem, hitResult);
            }
        }

        @Override
        protected void onHit(final HitResult hitResult) {
            final ItemStack potionItem = getItem().copy();
            super.onHit(hitResult);
            if (level() instanceof ServerLevel level && potionItem.getItem() instanceof BrewItem brewItem) {
                brewItem.onImpact(level, potionItem, hitResult, this, getOwner());
            }
        }
    }
}
