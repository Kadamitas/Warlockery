package com.kadamitas.warlockery.entity.familiar;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewItem;
import com.kadamitas.warlockery.brew.custom.CustomBrewDelivery;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.wildlife.StormSimianEntity;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.WaystoneItem;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The animal holds a single real parcel. The waystone is a route only and never becomes loot. */
public final class FamiliarDelivery {
    private static final String CARGO = "WarlockeryParcel";
    private static final String WAYPOINT = "WarlockeryParcelWaypoint";
    private static final String HOME = "WarlockeryParcelHome";
    private static final String AGE = "WarlockeryFlightTicks";
    private static final int TIMEOUT = 600;
    private ItemStack cargo = ItemStack.EMPTY;
    private ItemStack waypoint = ItemStack.EMPTY;
    private @Nullable GlobalPos home;
    private int flightTicks;

    public void save(final ValueOutput output) {
        if (!cargo.isEmpty()) output.store(CARGO, ItemStack.CODEC, cargo);
        if (home == null) return;
        output.store(HOME, GlobalPos.CODEC, home);
        if (!waypoint.isEmpty()) output.store(WAYPOINT, ItemStack.CODEC, waypoint);
        output.putInt(AGE, flightTicks);
    }

    public void load(final ValueInput input) {
        cargo = input.read(CARGO, ItemStack.CODEC).orElse(ItemStack.EMPTY);
        home = input.read(HOME, GlobalPos.CODEC).orElse(null);
        waypoint = home == null || cargo.isEmpty() ? ItemStack.EMPTY
            : input.read(WAYPOINT, ItemStack.CODEC).filter(FamiliarDelivery::isWaystone).orElse(ItemStack.EMPTY);
        flightTicks = Math.clamp(input.getIntOr(AGE, 0), 0, TIMEOUT);
    }

    public void drop(final Mob carrier, final ServerLevel level) {
        if (!cargo.isEmpty()) carrier.spawnAtLocation(level, cargo);
        cargo = ItemStack.EMPTY;
        stop();
    }

    private void stop() {
        home = null;
        waypoint = ItemStack.EMPTY;
        flightTicks = 0;
    }

    private static boolean isWaystone(final ItemStack stack) {
        return stack.is(WarlockeryTags.Items.BOUND_WAYSTONES)
            || stack.getItem() instanceof WaystoneItem stone && stone.kind() == WaystoneItem.Kind.CREATURE;
    }

    private static boolean splash(final ItemStack stack) {
        if (stack.is(Items.SPLASH_POTION)) return true;
        return stack.getItem() instanceof BrewItem brew && brew.canThrowFromBag(stack)
            && CustomBrewRuntime.read(stack).map(formula -> formula.delivery() == CustomBrewDelivery.THROWABLE)
                .orElse(true);
    }

    private static void say(final Player player, final String key, final Object... args) {
        player.sendSystemMessage(Component.translatable("message.warlockery.courier." + key, args));
    }

    private static ItemStack take(final Player player, final ItemStack stack) {
        final ItemStack one = stack.copyWithCount(1);
        if (!player.hasInfiniteMaterials()) stack.shrink(1);
        return one;
    }

    /** Null delegates to the normal binding, unbound waystone or passenger travel action. */
    public static @Nullable InteractionResult interact(final Mob carrier, final ServerLevel level,
                                                       final Player player, final InteractionHand hand) {
        final boolean monkey = carrier instanceof StormSimianEntity;
        final FamiliarDelivery trip;
        if (carrier instanceof AnimalFamiliarMob pet) trip = pet.delivery();
        else if (carrier instanceof StormSimianEntity simian) trip = simian.delivery();
        else return null;
        final ItemStack held = player.getItemInHand(hand);
        final boolean route = isWaystone(held);
        if (!route && hand == InteractionHand.MAIN_HAND && isWaystone(player.getOffhandItem())
            && (!monkey || !trip.cargo.isEmpty() || splash(held))) {
            return interact(carrier, level, player, InteractionHand.OFF_HAND);
        }
        if (!CreatureBehaviorState.isOwnedBy(carrier, player.getUUID())) {
            if (!route) return null;
            say(player, "owner");
            return InteractionResult.FAIL;
        }
        if (held.isEmpty()) {
            if (trip.cargo.isEmpty()) return null;
            final ItemStack returned = trip.cargo;
            trip.cargo = ItemStack.EMPTY;
            trip.stop();
            carrier.getNavigation().stop();
            if (!player.addItem(returned)) player.drop(returned, false, net.minecraft.util.Prediction.SERVER_ONLY);
            return InteractionResult.SUCCESS;
        }
        if (!route) {
            if (held.getItem() instanceof WaystoneItem || held.is(WarlockeryTags.Items.COMPANION_BINDERS)) return null;
            if (!trip.cargo.isEmpty() || trip.home != null) {
                say(player, "busy");
                return InteractionResult.FAIL;
            }
            trip.cargo = take(player, held);
            say(player, "holding", trip.cargo.getHoverName());
            return InteractionResult.SUCCESS;
        }
        final ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND
            ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (trip.home != null) {
            say(player, "busy");
            return InteractionResult.FAIL;
        }
        if (trip.cargo.isEmpty()) {
            // Preserve the Storm Simian's ride when there is no staged item or splash bottle.
            if (monkey && !splash(other)) return null;
            if (other.isEmpty()) {
                say(player, "empty");
                return InteractionResult.FAIL;
            }
        }
        final Destination destination = resolve(level, held);
        if (destination == null || !destination.available()) {
            say(player, "unavailable");
            return InteractionResult.FAIL;
        }
        if (trip.cargo.isEmpty()) trip.cargo = take(player, other);
        trip.waypoint = held.copyWithCount(1);
        trip.home = GlobalPos.of(level.dimension(), carrier.blockPosition());
        trip.flightTicks = 0;
        carrier.getNavigation().stop();
        carrier.setTarget(null);
        say(player, "sent", trip.cargo.getHoverName());
        return InteractionResult.SUCCESS;
    }

    private record Destination(ServerLevel level, Vec3 position) {
        boolean available() {
            final BlockPos pos = BlockPos.containing(position);
            return level.isInWorldBounds(pos) && level.getWorldBorder().isWithinBounds(pos) && level.isLoaded(pos);
        }
    }

    private static @Nullable Destination resolve(final ServerLevel current, final ItemStack stone) {
        final var binding = SympatheticBinding.read(stone);
        if (binding.isPresent()) {
            return binding.orElseThrow().resolve(current.getServer()).filter(entity -> entity.isAlive())
                .map(entity -> new Destination((ServerLevel) entity.level(), entity.position())).orElse(null);
        }
        final var point = WaystoneState.read(stone).orElse(null);
        if (point == null) return null;
        final ServerLevel target = current.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, point.dimension()));
        return target == null ? null : new Destination(target, Vec3.atBottomCenterOf(point.position()));
    }

    /** Return true while the trip owns movement. Recheck a moving recipient on each approach. */
    public boolean tick(final Mob carrier, final ServerLevel level) {
        if (home == null) return false;
        final boolean outbound = !waypoint.isEmpty();
        final ServerPlayer owner = CreatureBehaviorState.owner(carrier).map(level.getServer().getPlayerList()::getPlayer).orElse(null);
        final ServerLevel origin = level.getServer().getLevel(home.dimension());
        final Destination target = outbound ? resolve(level, waypoint)
            : origin == null ? null : new Destination(origin, Vec3.atBottomCenterOf(home.pos()));
        if (target == null || !target.available() || ++flightTicks > TIMEOUT) {
            if (outbound) returnTurn(owner, false);
            else stop();
            return true;
        }
        final Vec3 delta = target.position().subtract(carrier.position());
        if (level != target.level() || delta.lengthSqr() >= 128.0 * 128.0) {
            // Long flights may cross unloaded terrain. Transfer the carrier with its inventory
            // intact, then release from the arriving entity on its next server tick.
            final Vec3 approach = target.position().add(0, 0.75, 0);
            if (!target.level().noCollision(carrier, carrier.getBoundingBox().move(approach.subtract(carrier.position())))
                || carrier.teleport(new TeleportTransition(target.level(), approach, Vec3.ZERO,
                    carrier.getYRot(), carrier.getXRot(), TeleportTransition.DO_NOTHING)) == null) {
                if (outbound) returnTurn(owner, false);
                else stop();
            }
            return true;
        }
        carrier.getNavigation().stop();
        if (delta.lengthSqr() <= 1.0) {
            carrier.setDeltaMovement(Vec3.ZERO);
            if (outbound) returnTurn(owner, release(level, target.position(), owner));
            else stop();
            return true;
        }
        final Vec3 step = delta.normalize().scale(0.42);
        final Vec3 movement = level.noCollision(carrier, carrier.getBoundingBox().move(step))
            ? step : new Vec3(0, 0.36, 0);
        carrier.getLookControl().setLookAt(target.position().x, target.position().y, target.position().z);
        carrier.setDeltaMovement(movement);
        return true;
    }

    private void returnTurn(final @Nullable ServerPlayer owner, final boolean delivered) {
        if (delivered) {
            if (owner != null) say(owner, "delivered", cargo.getHoverName());
            cargo = ItemStack.EMPTY;
        } else if (owner != null) {
            say(owner, "unavailable");
        }
        waypoint = ItemStack.EMPTY;
        flightTicks = 0;
    }

    private boolean release(final ServerLevel level, final Vec3 destination, final @Nullable ServerPlayer owner) {
        if (cargo.isEmpty()) return false;
        final Vec3 point = destination.add(0.0, 0.5, 0.0);
        if (splash(cargo) && cargo.getItem() instanceof SplashPotionItem bottle) {
            if (owner == null || !MagicBlockProtection.mayUse(level, BlockPos.containing(destination), owner)) return false;
            // Use the item's own projectile factory so fixed, custom and vanilla splash effects
            // take the same impact path as a hand-thrown bottle and retain all item components.
            final var potion = bottle.asProjectile(level, point, cargo.copyWithCount(1), Direction.DOWN);
            potion.setOwner(owner);
            potion.setDeltaMovement(0.0, -0.5, 0.0);
            if (!level.addFreshEntity(potion)) return false;
            level.playSound(null, BlockPos.containing(point), SoundEvents.SPLASH_POTION_THROW,
                SoundSource.NEUTRAL, 0.5F, 1.0F);
            return true;
        }
        final var item = new ItemEntity(level, point.x, point.y, point.z, cargo.copy());
        item.setDefaultPickUpDelay();
        return level.addFreshEntity(item);
    }
}
