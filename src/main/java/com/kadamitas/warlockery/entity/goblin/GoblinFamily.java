package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.goblin.AbstractGoblinMerchantEntity.WorkGesture;
import com.kadamitas.warlockery.world.HobgoblinJourneyData;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Family ties and small, local acts of cooperation. Movement stays with each species' scheduler. */
final class GoblinFamily {
    private static final int DIRT = GoblinEnclaveRules.HUT_DIRT_COST;
    private static final int LOGS = GoblinEnclaveRules.HUT_LOG_COST;
    private static final int MEMBER_LIMIT = 8;
    private static final int FULL_MATERIAL_SCORE = 36;
    private @Nullable UUID firstParent;
    private @Nullable UUID secondParent;
    private int nextCheck;
    private boolean following;
    boolean naturalArrival;

    void parents(final UUID first, final UUID second) {
        firstParent = first;
        secondParent = second;
    }

    void save(final ValueOutput output) {
        if (firstParent != null && secondParent != null) {
            output.store("WarlockeryFirstParent", UUIDUtil.CODEC, firstParent);
            output.store("WarlockerySecondParent", UUIDUtil.CODEC, secondParent);
        }
    }

    void load(final ValueInput input) {
        firstParent = input.read("WarlockeryFirstParent", UUIDUtil.CODEC).orElse(null);
        secondParent = input.read("WarlockerySecondParent", UUIDUtil.CODEC).orElse(null);
        following = false;
        nextCheck = 0;
        naturalArrival = false;
    }

    private static Optional<Long> group(final AbstractGoblinMerchantEntity member) {
        return member instanceof GoblinEntity goblin ? goblin.goblinEnclaveState().anchor().enclaveKey()
            : ((HobgoblinEntity) member).journeyState().caravan().key();
    }

    static boolean calm(final AbstractGoblinMerchantEntity member) {
        if (member.colony().assigned() || !member.isAlive() || member.isNoAi() || member.hurtTime > 0 || member.isOnFire()
            || member.isTrading() || member.isWorshipping() || member.getTarget() != null) {
            return false;
        }
        if (member instanceof GoblinEntity goblin) {
            return !goblin.isAssaultMember() && !goblin.goblinTransient().hazardActive()
                && !goblin.goblinEnclaveState().action().intent().isAlarmIntent()
                && goblin.goblinEnclaveState().combat().role() == GoblinEnclaveRules.CombatRole.NONE;
        }
        return member instanceof HobgoblinEntity traveler
            && !traveler.journeyTransient().hazardActive() && !traveler.journeyTransient().insideExcludedSpace()
            && !traveler.journeyState().mode().isUrgent() && !traveler.journeyState().combat().remembersAggressor();
    }

    /** Called only in child play or idle, after shelter, flight and village exclusion. */
    static boolean followGuardian(final AbstractGoblinMerchantEntity child, final ServerLevel level) {
        if (!child.isBaby() || !calm(child)) {
            return false;
        }
        final GoblinFamily family = child instanceof GoblinEntity goblin ? goblin.family
            : ((HobgoblinEntity) child).family;
        if (child.tickCount < family.nextCheck) {
            return family.following;
        }
        family.nextCheck = child.tickCount + 10;
        final Optional<Long> key = group(child);
        if (key.isEmpty()) {
            family.following = false;
            return false;
        }
        // Parents take precedence. If both are absent another adult in this household can mind the child.
        final var adult = BoundedEntityQuery.collect(level, AbstractGoblinMerchantEntity.class,
            child.getBoundingBox().inflate(16.0D, 6.0D, 16.0D),
            other -> child.getType() == other.getType() && !other.isBaby() && calm(other)
                && key.equals(group(other)) && child.distanceToSqr(other) <= 256.0D, MEMBER_LIMIT)
            .stream().min(Comparator.comparing((AbstractGoblinMerchantEntity other) ->
                !other.getUUID().equals(family.firstParent) && !other.getUUID().equals(family.secondParent))
                .thenComparingDouble(other -> child.distanceToSqr(other))).orElse(null);
        if (adult == null) {
            family.following = false;
            return false;
        }
        // A child can run around nearby, but once separated comes all the way back before playing.
        if (child.distanceToSqr(adult) <= (family.following ? 6.25D : 25.0D)) {
            if (family.following) {
                family.following = false;
                child.getNavigation().stop();
                if (adult.workGesture() == WorkGesture.NONE && child.getSensing().hasLineOfSight(adult)) {
                    child.showWork(WorkGesture.GREET, adult.blockPosition());
                    adult.showWork(WorkGesture.GREET, child.blockPosition());
                }
            }
            return false;
        }
        family.following = true;
        child.getLookControl().setLookAt(adult, 30.0F, 30.0F);
        if (child instanceof GoblinEntity goblin) {
            GoblinEnclaveRuntime.guideChild(goblin, level, adult.blockPosition());
        } else {
            HobgoblinJourneyRuntime.guideChild((HobgoblinEntity) child, level, adult.blockPosition());
        }
        return true;
    }

    /** One ration per interaction, up to one family's worth. Neither trades nor ground items pay this cost. */
    static boolean offerBread(final GoblinEntity goblin, final Player player, final ItemStack supplied) {
        if (!supplied.is(Items.BREAD) || goblin.isBaby() || !calm(goblin) || !goblin.goblinEnclaveState().anchor().present()
            || !(goblin.level() instanceof ServerLevel) || player.isSpectator() || player.isSecondaryUseActive()) {
            return false;
        }
        final GoblinEnclaveState state = goblin.goblinEnclaveState();
        if (state.foodPoints() >= GoblinEnclaveRules.BREEDING_FOOD_COST) {
            return false;
        }
        if (!player.hasInfiniteMaterials()) {
            supplied.shrink(1);
        }
        goblin.setGoblinEnclaveState(state.withFoodPoints(
            Math.min(GoblinEnclaveRules.BREEDING_FOOD_COST, state.foodPoints() + 4)));
        goblin.showWork(WorkGesture.GREET, player.blockPosition());
        goblin.playWorkSound();
        return true;
    }

    /** A short window on fresh natural arrivals plus a durable claim on the actual caravan. */
    static void provisionCaravan(final HobgoblinEntity traveler, final ServerLevel level) {
        if (!traveler.family.naturalArrival || traveler.isBaby() || traveler.tickCount > 200
            || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            traveler.family.naturalArrival = false;
            return;
        }
        final var caravan = traveler.journeyState().caravan();
        if (caravan.key().isEmpty() || caravan.leader().isEmpty()) {
            return;
        }
        final var members = BoundedEntityQuery.collect(level, HobgoblinEntity.class,
            traveler.getBoundingBox().inflate(HobgoblinJourneyRules.MEMBER_RADIUS, 12.0D,
                HobgoblinJourneyRules.MEMBER_RADIUS),
            other -> other.isAlive() && !other.isBaby() && other.journeyState().caravan().key().equals(caravan.key()),
            HobgoblinJourneyRules.MAX_MEMBER_RETAINED);
        if (members.size() < 2) {
            return;
        }
        final var leader = members.stream().filter(other -> caravan.leader().get().equals(other.getUUID()))
            .findFirst().orElse(null);
        if (leader == null) {
            return;
        }
        if (members.stream().allMatch(other -> other.family.naturalArrival && other.tickCount <= 200)
            && leader.inventoryStacks().count() <= leader.getInventory().getContainerSize() - 2
            && HobgoblinJourneyData.get(level).claimStarterKit(caravan.key().get())) {
            HobgoblinCamp.provision(leader);
        }
        members.forEach(other -> other.family.naturalArrival = false);
    }

    static void tick(final AbstractGoblinMerchantEntity actor, final ServerLevel level) {
        if (!actor.isBaby() && (actor.tickCount + actor.getId()) % 40 == 0) {
            shareMaterials(actor, level);
        }
    }

    private static boolean available(final AbstractGoblinMerchantEntity adult) {
        if (adult.isBaby() || !calm(adult) || adult.workGesture() != WorkGesture.NONE || adult.miningAge(0.0F) >= 0.0F) {
            return false;
        }
        if (adult instanceof GoblinEntity goblin) {
            return !goblin.goblinEnclaveState().patron().bound() && switch (goblin.goblinEnclaveState().action().intent()) {
                case IDLE, PATROL, GATHER_LOOSE -> true;
                default -> false;
            };
        }
        final HobgoblinJourneyState state = ((HobgoblinEntity) adult).journeyState();
        return !state.contract().active() && switch (state.mode()) {
            case IDLE, TRAVEL, REGROUP -> true;
            default -> false;
        };
    }

    /** Pool compatible supplies with one nearby builder. A completed kit never gets dismantled. */
    static boolean shareMaterials(final AbstractGoblinMerchantEntity donor, final ServerLevel level) {
        if (!available(donor) || group(donor).isEmpty()) {
            return false;
        }
        final Kit supplies = Kit.count(donor);
        if (supplies.complete() || supplies.earth.empty() && supplies.timber.empty()) {
            return false;
        }
        final var adults = BoundedEntityQuery.collect(level, AbstractGoblinMerchantEntity.class,
            donor.getBoundingBox().inflate(3.0D), other -> other != donor && other.getType() == donor.getType()
                && donor.distanceToSqr(other) <= 9.0D && available(other) && group(other).equals(group(donor)),
            MEMBER_LIMIT);
        // A strict order prevents oscillating passes. A smith gets first choice, then the most complete kit.
        for (final var builder : adults) {
            final Kit held = Kit.count(builder);
            if (held.complete() || held.score() < supplies.score()
                || held.score() == supplies.score() && builder.getUUID().compareTo(donor.getUUID()) >= 0
                || !donor.getSensing().hasLineOfSight(builder)) {
                continue;
            }
            if (pass(donor, builder, supplies.earth, held.earth)
                || pass(donor, builder, supplies.timber, held.timber)) {
                donor.showWork(WorkGesture.PASS, builder.blockPosition());
                builder.showWork(WorkGesture.GREET, donor.blockPosition());
                return true;
            }
        }
        return false;
    }

    /** A single item species per material, just like the construction recipes. */
    private record Bundle(ItemStack sample, int count, int cost) {
        private static final Bundle EMPTY = new Bundle(ItemStack.EMPTY, 0, 1);

        boolean empty() {
            return count == 0;
        }

        int progress() {
            return FULL_MATERIAL_SCORE * count / cost;
        }

        Bundle including(final AbstractGoblinMerchantEntity adult, final ItemStack stack, final int needed) {
            if (count >= cost || sample.is(stack.getItem())) {
                return this;
            }
            final int available = adult.countInventory(other -> other.is(stack.getItem()));
            final Bundle candidate = new Bundle(stack, Math.min(available, needed), needed);
            return candidate.progress() > progress() ? candidate : this;
        }
    }

    private record Kit(Bundle earth, Bundle timber, int score) {
        static Kit count(final AbstractGoblinMerchantEntity adult) {
            Bundle earth = Bundle.EMPTY;
            Bundle timber = Bundle.EMPTY;
            final boolean caravan = adult instanceof HobgoblinEntity;
            final var inventory = adult.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                final ItemStack stack = inventory.getItem(slot);
                if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem)) {
                    continue;
                }
                if (caravan ? stack.is(Items.DIRT) : stack.is(ItemTags.DIRT)) {
                    earth = earth.including(adult, stack, caravan ? HobgoblinJourneyRules.CAMP_DIRT_COST : DIRT);
                } else if (stack.is(ItemTags.LOGS)) {
                    timber = timber.including(adult, stack, caravan ? HobgoblinJourneyRules.CAMP_LOG_COST : LOGS);
                } else if (caravan && stack.is(ItemTags.PLANKS)) {
                    timber = timber.including(adult, stack, HobgoblinJourneyRules.CAMP_PLANK_COST);
                }
            }
            final int bonus = adult.goblinProfession() == GoblinProfession.SMITH ? 2 * FULL_MATERIAL_SCORE : 0;
            return new Kit(earth, timber, bonus + earth.progress() + timber.progress());
        }

        boolean complete() {
            return earth.count >= earth.cost && timber.count >= timber.cost;
        }
    }

    /** Only debit the number actually inserted, retaining components and any overflow in the original slot. */
    private static boolean pass(final AbstractGoblinMerchantEntity donor, final AbstractGoblinMerchantEntity builder,
                                final Bundle source, final Bundle held) {
        if (source.empty()) {
            return false;
        }
        final ItemStack wanted = held.empty() ? source.sample : held.sample;
        final int missing = held.empty() ? source.cost : held.cost - held.count;
        if (missing <= 0) {
            return false;
        }
        final var inventory = donor.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final ItemStack stack = inventory.getItem(slot);
            if (!stack.is(wanted.getItem())) {
                continue;
            }
            final int offered = Math.min(stack.getCount(), missing);
            final int accepted = offered - builder.getInventory().addItem(stack.copyWithCount(offered)).getCount();
            if (accepted > 0) {
                stack.shrink(accepted);
                inventory.setChanged();
                return true;
            }
        }
        return false;
    }
}
