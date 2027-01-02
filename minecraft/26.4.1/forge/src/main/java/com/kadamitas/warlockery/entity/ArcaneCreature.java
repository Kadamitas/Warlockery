package com.kadamitas.warlockery.entity;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;

public interface ArcaneCreature {
    CreatureKind creatureKind();

    /** The mob runtime owns navigation. Idle glances may only claim LOOK. */
    static RandomLookAroundGoal lookOnly(final Mob mob) {
        final RandomLookAroundGoal goal = new RandomLookAroundGoal(mob);
        goal.setFlags(EnumSet.of(Goal.Flag.LOOK));
        return goal;
    }

    static void addLookGoals(final Mob mob, final GoalSelector goals) {
        goals.addGoal(9, new LookAtPlayerGoal(mob, Player.class, 8.0F));
        goals.addGoal(10, lookOnly(mob));
    }

    static FlyingPathNavigation flightNavigation(final Mob mob, final Level level) {
        final FlyingPathNavigation navigation = new FlyingPathNavigation(mob, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        return navigation;
    }

    static void clearEquipment(final Mob mob) {
        for (final EquipmentSlot slot : EquipmentSlot.values()) {
            if (!mob.getItemBySlot(slot).isEmpty()) mob.setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    /**
     * A full cube directly under the center of the feet is already the nearest support.
     * Recheck the live block shape. Use normal support selection on edges, steps and after
     * a block change. This only skips the second floor scan after movement has collided.
     */
    static boolean stillSupported(final Mob mob) {
        final BlockPos floor = mob.mainSupportingBlockPos.orElse(null);
        if (floor == null || !(mob.level() instanceof ServerLevel level)) return false;
        final BlockPos feet = mob.blockPosition();
        if (floor.getX() != feet.getX() || floor.getZ() != feet.getZ()
            || floor.getY() + 1 != feet.getY() || mob.getY() != feet.getY()
            || mob.getBoundingBox().minY != feet.getY()) return false;
        final double dx = mob.getX() - feet.getX();
        final double dz = mob.getZ() - feet.getZ();
        if (dx <= 1.0E-6 || dz <= 1.0E-6 || dx >= 1.0 - 1.0E-6 || dz >= 1.0 - 1.0E-6) return false;
        final var chunk = level.getChunkSource().getChunkNow(feet.getX() >> 4, feet.getZ() >> 4);
        if (chunk == null || !chunk.getBlockState(feet).isAir()) return false;
        return chunk.getBlockState(floor).getCollisionShape(level, floor, CollisionContext.of(mob)) == Shapes.block();
    }

    enum CreatureKind {
        HEX_BAT, HEDGE_CRONE, BANSHEE, CAT, CORPSE, CIRCLE_MAGE, UMBRAL_SIGIL, DEATH,
        PALE_STEED, DEMON, ENT, ELDRITCH_WATCHER, FAMILIAR, BLOOD_THRALL, FORGEWARDEN, HELLHOUND,
        GOBLIN, HOBGOBLIN, THORNED_PURSUER, ILLUSION_CREEPER, ILLUSION_SPIDER,
        ILLUSION_ZOMBIE, IMP, EMBERHORN_ARCHFIEND, NAAMAH, ABYSSAL_REGENT, LOST_SOUL, LOUSE,
        MANDRAKE, DREAMROOT, GLASS_DOPPELGANGER, STONEBROKER, NIGHTMARE, OWL, POLTERGEIST,
        ECHO_SHADE, SPECTRE, SPIRIT, TOAD, BRAMBLE_COLOSSUS, VAMPIRE, IRONBOUND_SENTINEL,
        LYCAN_VILLAGER, WEREWOLF, STORM_SIMIAN, WEREWOLF_HUNTER;

        public boolean isSupernatural() {
            return isVampiric() || this == WEREWOLF || this == LYCAN_VILLAGER;
        }

        public boolean isVampiric() {
            return this == VAMPIRE || this == NAAMAH || this == BLOOD_THRALL;
        }

        public boolean isDemonic() {
            return switch (this) {
                case DEMON, IMP, EMBERHORN_ARCHFIEND, ABYSSAL_REGENT, HELLHOUND -> true;
                default -> false;
            };
        }

        public boolean isUndead() {
            return switch (this) {
                case BANSHEE, CORPSE, DEATH, LOST_SOUL, POLTERGEIST, ECHO_SHADE, SPECTRE, SPIRIT -> true;
                default -> isVampiric();
            };
        }

        public boolean isWoodenVulnerable() {
            return this == ENT || this == BRAMBLE_COLOSSUS;
        }
    }
}
