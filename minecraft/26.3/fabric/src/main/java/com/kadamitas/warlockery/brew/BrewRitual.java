package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.fetish.FetishRuntime;
import com.kadamitas.warlockery.brew.custom.CauldronBatch;
import com.kadamitas.warlockery.brew.custom.CustomBrewCauldronState;
import com.kadamitas.warlockery.brew.custom.CustomBrewComposer;
import com.kadamitas.warlockery.brew.custom.CustomBrewDefinitionManager;
import com.kadamitas.warlockery.brew.custom.CustomBrewDelivery;
import com.kadamitas.warlockery.brew.custom.CustomBrewFailure;
import com.kadamitas.warlockery.brew.custom.CustomBrewFormula;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import com.kadamitas.warlockery.item.CovenRosterData;
import com.kadamitas.warlockery.item.DollItem;
import com.kadamitas.warlockery.item.EquipmentSetEffects;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A full three-bucket batch can be cast in place instead of being bottled. */
public final class BrewRitual {
    public static final int WATER = 3_000;
    public static final int WARMUP = 200;
    public static final int INTERVAL = 10;
    private static final String HAT = "warlockhat";
    private static final String VIAL = "sympathetic_vial";
    private static final String TONGUE = "ingredient_dog_tongue";
    private static final String WAYSTONE = "ingredient_waystone_bound";

    private BrewRitual() {}

    private static boolean is(final ItemStack stack, final String name) {
        return stack.is(ModItems.ALL.get(name).get());
    }

    public static boolean isRitualItem(final ItemStack stack) {
        return is(stack, HAT) || is(stack, VIAL) || is(stack, TONGUE) || is(stack, WAYSTONE)
            || stack.is(Items.CHARCOAL) || stack.is(Items.SNOW_BLOCK)
            || stack.is(Items.BLAZE_ROD) || is(stack, "ingredient_attuned_stone_charged");
    }

    public static boolean matches(final List<ItemStack> slots) {
        for (int slot = slots.size() - 1; slot >= 0; slot--) {
            final ItemStack last = slots.get(slot);
            if (!last.isEmpty()) {
                return is(last, HAT) || is(last, TONGUE) || is(last, VIAL) || last.is(Items.SNOW_BLOCK) || last.is(Items.CHARCOAL);
            }
        }
        return false;
    }

    private record Checked(CustomBrewCauldronState state, int powerUsed) {}

    public record Plan(CustomBrewCauldronState state, List<GlobalPos> stones,
                       @Nullable SympatheticBinding binding, ItemStack product, boolean summonArchfiend, int powerUsed) {
        public Plan(final CustomBrewCauldronState state, final List<GlobalPos> stones,
                    final @Nullable SympatheticBinding binding, final ItemStack product) {
            this(state, stones, binding, product, false, state.requiredPower());
        }

        private Plan(final Checked checked, final List<GlobalPos> stones,
                     final @Nullable SympatheticBinding binding, final ItemStack product, final boolean summonArchfiend) {
            this(checked.state(), stones, binding, product, summonArchfiend, checked.powerUsed());
        }

        public boolean ready() {
            return state.failure() == CustomBrewFailure.NONE
                && (summonArchfiend || !product.isEmpty() || state.formula().isPresent());
        }
    }

    public static Plan prepare(final List<ItemStack> slots, final int amount, final boolean water,
                               final boolean heated, final int available, final CauldronChalkCircles.State rings) {
        final List<ItemStack> ordered = CauldronBatch.actions(slots.stream().filter(s -> !s.isEmpty()).toList());
        final ItemStack last = ordered.getLast();
        final List<ItemStack> ingredients = new ArrayList<>();
        final List<GlobalPos> stones = new ArrayList<>();
        for (ItemStack input : ordered.subList(0, ordered.size() - 1)) {
            if (is(input, WAYSTONE)) {
                final GlobalPos pos = waypoint(input);
                if (pos == null || stones.size() >= 2) return invalid(available, WAYSTONE);
                stones.add(pos);
            } else {
                ingredients.add(input);
            }
        }
        if (is(last, HAT)) {
            final var reagents = List.of(Items.NETHER_WART, ModItems.ALL.get("ingredient_tear_of_the_goddess").get(),
                ModItems.ALL.get("ingredient_diamond_vapour").get(), Items.DIAMOND, Items.NETHER_STAR);
            if (!stones.isEmpty() || ingredients.size() != reagents.size()
                || !reagents.stream().allMatch(item -> ingredients.stream().anyMatch(stack -> stack.is(item)))) {
                return invalid(available, HAT);
            }
            // Five capacity ingredients cost 600 in total, in addition to the hat's 10,000.
            final int price = 10_600;
            final var base = new CustomBrewCauldronState(true, List.of("emberhorn_archfiend"), List.of(),
                CustomBrewFailure.NONE, "", 0, 0, available, price, Optional.empty(), 0);
            return new Plan(check(base, price, amount, water, heated, available, rings), List.of(), null,
                ItemStack.EMPTY, true);
        }
        if (last.is(Items.SNOW_BLOCK) || last.is(Items.CHARCOAL)) {
            if (!stones.isEmpty()) return invalid(available, WAYSTONE);
            return utilityBatch(last.is(Items.SNOW_BLOCK), ingredients, amount, water, heated, available, rings);
        }
        final boolean single = is(last, VIAL);
        final SympatheticBinding binding = single ? SympatheticBinding.read(last).orElse(null) : null;
        if (single && binding == null) return invalid(available, VIAL);
        final CustomBrewCauldronState state = CustomBrewDefinitionManager.INSTANCE.composeRitual(
            ingredients, CustomBrewComposer.Conditions.ready(Integer.MAX_VALUE)
        );
        if (!state.ready()) return new Plan(state, List.of(), null, ItemStack.EMPTY);
        final CustomBrewFormula formula = state.formula().orElseThrow();
        if (!single && formula.components().stream().noneMatch(id -> id.startsWith("warlockery:delivery_"))) {
            return invalid(available, TONGUE);
        }
        final int power = formula.altarPower() + (single ? 1_000 : 250) + 100 * stones.size();
        return new Plan(check(state, power, amount, water, heated, available, rings),
            List.copyOf(stones), binding, ItemStack.EMPTY, false);
    }

    public static Plan prepareItem(final MachineRecipeManager.Match match, final int amount, final boolean water,
                                   final boolean heated, final int available, final CauldronChalkCircles.State rings) {
        final var recipe = match.recipe();
        final int price = recipe.altarPower() + recipe.itemRitual().orElseThrow().extraPower();
        final var result = MachineRecipeManager.INSTANCE.createOutputs(recipe).getFirst();
        final var base = new CustomBrewCauldronState(true, List.of(match.id().getPath()), List.of(),
            CustomBrewFailure.NONE, "", 0, 0, available, price, Optional.empty(), 0);
        return new Plan(check(base, price, amount, water, heated, available, rings), List.of(), null, result, false);
    }

    private static Plan utilityBatch(final boolean waterBottle, final List<ItemStack> ingredients,
                                     final int waterAmount, final boolean water, final boolean heated,
                                     final int available, final CauldronChalkCircles.State rings) {
        final var starter = waterBottle ? Items.NETHER_WART : ModItems.ALL.get("ingredient_mandrake_root").get();
        final var reagents = List.of(starter, Items.GLOWSTONE_DUST, Items.BLAZE_ROD,
            ModItems.ALL.get("ingredient_attuned_stone_charged").get());
        int tier = 0;
        while (tier < reagents.size()) {
            final var reagent = reagents.get(tier);
            if (ingredients.stream().noneMatch(s -> s.is(reagent))) break;
            tier++;
        }
        if (tier == 0 || tier != ingredients.size()) return invalid(available, waterBottle ? "snow_block" : "charcoal");
        final String id = waterBottle ? "endless_water" : tier == 1 ? "combustion" : "combustion_" + tier;
        final ItemStack output = new ItemStack(ModItems.ALL.get("brew_" + id).get());
        if (waterBottle) output.setDamageValue(switch (tier) { case 1 -> 95; case 2 -> 80; case 3 -> 50; default -> 0; });
        final int price = (waterBottle ? 3_050 : 0) + 25 * tier * (tier - 1);
        final var base = new CustomBrewCauldronState(true, List.of(id), List.of(), CustomBrewFailure.NONE, "",
            0, 0, available, price, Optional.empty(), 0);
        return new Plan(check(base, price, waterAmount, water, heated, available, rings), List.of(), null, output, false);
    }

    private static Plan invalid(final int available, final String name) {
        return new Plan(new CustomBrewCauldronState(true, List.of(), List.of(),
            CustomBrewFailure.INVALID_INPUT, name, 0, 0, available, 0, Optional.empty(), 0),
            List.of(), null, ItemStack.EMPTY);
    }

    private static Checked check(final CustomBrewCauldronState state, final int base,
            final int amount, final boolean water, final boolean heated, final int available,
            final CauldronChalkCircles.State rings) {
        final double multiplier = rings.ritualPowerMultiplier();
        // Readiness compares the full scaled value. Only the altar withdrawal rounds down.
        final double scaled = base * multiplier;
        final int power = (int) Math.ceil(scaled);
        final CustomBrewFailure failure = !water && amount > 0 ? CustomBrewFailure.WRONG_FLUID
            : amount < WATER ? CustomBrewFailure.MISSING_WATER
            : !heated ? CustomBrewFailure.MISSING_HEAT
            : available < power ? CustomBrewFailure.MISSING_POWER : CustomBrewFailure.NONE;
        final String detail = switch (failure) {
            case MISSING_WATER -> Integer.toString(WATER - amount);
            case MISSING_POWER -> Integer.toString(power - available);
            case WRONG_FLUID -> "water";
            default -> "";
        };
        final var checked = new CustomBrewCauldronState(true, state.selectedEffects(), state.acceptedInputs(),
            failure, detail, state.capacity(), state.capacityCost(), available, power, state.formula(), 0);
        return new Checked(checked, (int) Math.floor(scaled));
    }

    private static @Nullable GlobalPos waypoint(final ItemStack stack) {
        final var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        final var dimension = Identifier.tryParse(data.getStringOr("WarlockeryDimension", ""));
        if (dimension == null || !data.contains("WarlockeryWaystonePos")) return null;
        return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
            BlockPos.of(data.getLongOr("WarlockeryWaystonePos", 0L)));
    }

    public enum Status { FINISHED, ONGOING, FAILED }

    public static Status cast(final ServerLevel level, final BlockPos pot, final Plan plan, final int pulse) {
        if (!plan.ready()) return Status.FAILED;
        if (plan.summonArchfiend()) {
            if (!(ModEntities.ALL.get("emberhorn_archfiend").get().spawn(level, pot.above(), EntitySpawnReason.EVENT)
                instanceof InfernalHierarchyEntity archfiend)) return Status.FAILED;
            archfiend.beginCauldronSummon();
            level.sendParticles(ParticleTypes.EXPLOSION, archfiend.getX(), archfiend.getY(), archfiend.getZ(),
                1, 0.0, 0.0, 0.0, 0.0);
            level.playSound(null, pot, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 1.0F);
            return Status.FINISHED;
        }
        if (!plan.product().isEmpty()) {
            final ItemEntity output = new ItemEntity(level, pot.getX() + 0.5, pot.getY() + 1.5,
                pot.getZ() + 0.5, plan.product().copy());
            output.setDeltaMovement(0, 0.2, 0);
            return level.addFreshEntity(output) ? Status.FINISHED : Status.FAILED;
        }
        final CustomBrewFormula formula = plan.state().formula().orElseThrow();
        final int coven = countCoven(level, pot);
        final GlobalPos home = GlobalPos.of(level.dimension(), pot);
        final GlobalPos first = plan.stones().isEmpty() ? home : plan.stones().getFirst();
        final GlobalPos second = plan.stones().size() > 1 ? plan.stones().get(1) : home;
        final ServerLevel targetWorld = level.getServer().getLevel(first.dimension());
        if (targetWorld == null || !targetWorld.isLoaded(first.pos())
            || !targetWorld.getWorldBorder().isWithinBounds(first.pos())) return Status.FAILED;
        for (GlobalPos stone : plan.stones()) {
            if (!inRange(level, pot, stone, coven)) return Status.FAILED;
        }
        if (formula.behaviors().contains(BrewBehavior.INFERNO)
            && CauldronChalkCircles.inspect(targetWorld, first.pos()).medium().kind()
                != CauldronChalkCircles.RingKind.INFERNAL) return Status.FAILED;
        if (formula.behaviors().contains(BrewBehavior.RANDOM_TELEPORT)
            && !CauldronChalkCircles.offsets(CauldronChalkCircles.Size.MEDIUM).stream().allMatch(offset ->
                targetWorld.getBlockState(offset.at(first.pos())).is(ModBlocks.ALL.get("circleglyph_veil").get()))) {
            return Status.FAILED;
        }
        final boolean remote = !plan.stones().isEmpty();
        if (plan.binding() != null) {
            final LivingEntity target = plan.binding().resolve(level.getServer()).orElse(null);
            if (target == null || !target.isAlive() || !(target.level() instanceof ServerLevel world)
                || !inRange(level, pot, GlobalPos.of(world.dimension(), target.blockPosition()), coven)) return Status.FAILED;
            if (!EquipmentSetEffects.tryBlockHex(target) && !FetishRuntime.protects(target) && !DollItem.tryBlockHex(target)) {
                final BrewCast cast = new BrewCast(pot, first, remote, coven, pulse, true);
                for (var action : formula.actions()) {
                    BrewRuntime.ritual(world, action, cast, target.position(), target, null, 1);
                }
            }
            return Status.FINISHED;
        }
        final BrewCast cast = new BrewCast(pot, second, remote, coven, pulse, formula.delivery() == CustomBrewDelivery.THROWABLE);
        return BrewRitualDelivery.release(level, targetWorld, first.pos(), formula, cast);
    }

    static int countCoven(final ServerLevel level, final BlockPos pot) {
        final AABB bounds = new AABB(pot).inflate(6);
        final Vec3 center = Vec3.atCenterOf(pot);
        final int circleMages = level.getEntities(ModEntities.ALL.get("circle_mage").get(), bounds, entity ->
            entity.isAlive() && entity.distanceToSqr(center) <= 36.0 && CreatureBehaviorState.owner(entity).isPresent()).size();
        final var roster = CovenRosterData.get(level);
        final int players = level.getEntitiesOfClass(Player.class, bounds, player ->
            player.isAlive() && player.distanceToSqr(center) <= 36.0 && roster.count(player.getUUID()) > 0).size();
        return circleMages + Math.max(0, players - 1);
    }

    static boolean inRange(final ServerLevel level, final BlockPos pot, final GlobalPos point, final int coven) {
        if (point.dimension().equals(level.dimension())) {
            final int range = 32 * (1 + coven) * (1 + coven);
            return coven >= 6 || pot.distSqr(point.pos()) <= (double) range * range;
        }
        return coven >= 6 && !level.getEntities(ModEntities.ALL.get("emberhorn_archfiend").get(),
            new AABB(pot).inflate(16), mob -> mob instanceof LivingEntity boss && boss.getHealth() > 1).isEmpty();
    }

    public static void droplet(final ServerLevel level, final CustomBrewFormula formula,
                               final BlockPos pos, final @Nullable LivingEntity target) {
        final BrewCast cast = new BrewCast(pos, GlobalPos.of(level.dimension(), pos), false, 1, 1, false);
        final BlockHitResult hit = target == null ? new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false) : null;
        for (var action : formula.actions()) {
            BrewRuntime.ritual(level, action, cast, Vec3.atCenterOf(pos), target, hit, 1);
        }
    }
}
