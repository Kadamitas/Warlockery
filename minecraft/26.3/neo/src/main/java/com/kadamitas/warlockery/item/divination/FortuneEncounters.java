package com.kadamitas.warlockery.item.divination;

import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.coven.HedgeCroneEntity;
import com.kadamitas.warlockery.entity.coven.HedgeCroneRuntime;
import com.kadamitas.warlockery.entity.familiar.AnimalFamiliarMob;
import com.kadamitas.warlockery.entity.plant.EntEntity;
import com.kadamitas.warlockery.entity.plant.EntRuntime;
import com.kadamitas.warlockery.item.divination.Fortunes.Fate;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.util.DataParsing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;

public final class FortuneEncounters {
    private static final String COURTSHIP = "warlockery_fortune_courtship";
    private static final String RESCUE = "warlockery_fortune_rescue";
    private static final String PARTNER = "WarlockeryFortunePartner";
    private static final String TIME_LEFT = "WarlockeryFortuneTimeLeft";

    private FortuneEncounters() {}

    static boolean matches(final Entity attacker, final Fate fate) {
        return switch (fate) {
            case ZOMBIE -> attacker instanceof Zombie;
            case ENT -> attacker instanceof EntEntity;
            case FRIEND_WOLF -> attacker instanceof Wolf;
            case HOSTILE_CRONE, FRIENDLY_CRONE -> attacker != null && attacker.getType() == type(fate);
            default -> false;
        };
    }

    private static EntityType<?> type(final Fate fate) {
        return switch (fate) {
            case ZOMBIE -> EntityTypes.ZOMBIE;
            case ARROW -> EntityTypes.SKELETON;
            case ENT -> ModEntities.ENT.get();
            case FRIEND_WOLF, WOLF_RESCUE -> EntityTypes.WOLF;
            case HOSTILE_CRONE, FRIENDLY_CRONE -> ModEntities.ALL.get("hedge_crone").get();
            case OWL_RESCUE -> ModEntities.ALL.get("owl").get();
            case LOVE -> EntityTypes.VILLAGER;
            case NETHER -> EntityTypes.BLAZE;
            default -> throw new IllegalArgumentException("No encounter for " + fate);
        };
    }

    private static Mob spawn(final ServerPlayer player, final Fate fate) {
        final ServerLevel level = player.level();
        final EntityType<?> type = type(fate);
        final int radius = fate == Fate.LOVE ? 6 : 4;
        final var random = player.getRandom();
        for (int i = 0; i < 8; ++i) {
            final int x = (radius - random.nextInt(3)) * (random.nextBoolean() ? 1 : -1);
            final int z = (radius - random.nextInt(3)) * (random.nextBoolean() ? 1 : -1);
            final BlockPos start = player.blockPosition().offset(x, 0, z);
            if (!level.isLoaded(start) || !level.getWorldBorder().isWithinBounds(start)) continue;
            for (int dy = 0; dy <= 16; ++dy) {
                final BlockPos pos = start.above((dy + 1) / 2 * (dy % 2 == 0 ? 1 : -1));
                if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                    || !level.getFluidState(pos).isEmpty()
                    || !level.noCollision(type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) continue;
                if (type.spawn(level, pos, EntitySpawnReason.EVENT) instanceof Mob mob) {
                    level.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY() + 1, mob.getZ(), 16, 0.4, 0.6, 0.4, 0.02);
                    return mob;
                }
            }
        }
        return null;
    }

    static boolean meet(final ServerPlayer player, final Fate fate) {
        final Mob mob = spawn(player, fate);
        if (mob == null) return false;
        if (mob instanceof Wolf wolf) wolf.tame(player);
        else if (fate == Fate.FRIENDLY_CRONE) CreatureBehaviorState.bind(mob, player.getUUID());
        else if (mob instanceof EntEntity ent) EntRuntime.confront(ent, player);
        else if (mob instanceof HedgeCroneEntity crone) HedgeCroneRuntime.confront(crone, player.level(), player);
        else mob.setTarget(player);
        return true;
    }

    static boolean nether(final ServerPlayer player) {
        // The original marks one portal contact and summons a blaze in the current world.
        player.setAsInsidePortal((Portal) Blocks.NETHER_PORTAL, player.blockPosition());
        player.sendSystemMessage(Component.translatable("message.warlockery.divination.summoned"));
        spawn(player, Fate.NETHER);
        return true;
    }

    static boolean rescue(final ServerPlayer player, final Entity attacker, final Fate fate) {
        if (!(attacker instanceof LivingEntity enemy) || enemy == player || !enemy.isAlive()) return false;
        final Mob mob = spawn(player, fate);
        if (mob == null) return false;
        mob.setTarget(enemy);
        if (fate == Fate.OWL_RESCUE) {
            mob.addTag(RESCUE);
            Fortunes.data(mob).putInt(TIME_LEFT, 300);
            Fortunes.data(mob).putString(PARTNER, enemy.getStringUUID());
        }
        return true;
    }

    static boolean approach(final ServerPlayer player) {
        if (!(spawn(player, Fate.LOVE) instanceof Villager villager)) return false;
        villager.setAge(0);
        villager.addTag(COURTSHIP);
        Fortunes.data(villager).putString(PARTNER, player.getStringUUID());
        Fortunes.data(villager).putInt(TIME_LEFT, 1000);
        return true;
    }

    public static void tick(final ServerLevel level, final LivingEntity living) {
        if (!(living instanceof Villager villager) || !villager.entityTags().contains(COURTSHIP)) return;
        final var data = Fortunes.data(villager);
        final int remaining = data.getIntOr(TIME_LEFT, 0);
        final var partner = DataParsing.uuid(data, PARTNER).map(level::getEntity).orElse(null);
        if (remaining > 0 && partner instanceof ServerPlayer player && player.isAlive()) {
            data.putInt(TIME_LEFT, remaining - 1);
            villager.getLookControl().setLookAt(player, 30.0F, 30.0F);
            if (villager.distanceToSqr(player) > 2.25) {
                if (remaining % 10 == 0) villager.getNavigation().moveTo(player, 0.3);
                return;
            }
            final Villager child = villager.getBreedOffspring(level, villager);
            if (child != null) {
                child.setAge(-24000);
                child.snapTo(villager.position());
                level.addFreshEntity(child);
                villager.setAge(6000);
                level.sendParticles(ParticleTypes.HEART, villager.getX(), villager.getY() + 1.5, villager.getZ(),
                    8, 0.35, 0.5, 0.35, 0.03);
            }
        }
        villager.getNavigation().stop();
        villager.removeTag(COURTSHIP);
        data.remove(PARTNER);
        data.remove(TIME_LEFT);
    }

    /** Unbound owls normally have no combat goal. Only a summoned rescuer pursues the attacker. */
    public static boolean tickRescuer(final ServerLevel level, final AnimalFamiliarMob owl) {
        if (!owl.entityTags().contains(RESCUE)) return false;
        final var data = Fortunes.data(owl);
        final int remaining = data.getIntOr(TIME_LEFT, 0);
        if (remaining <= 1) {
            owl.discard();
            return true;
        }
        data.putInt(TIME_LEFT, remaining - 1);
        if (DataParsing.uuid(data, PARTNER).map(level::getEntity).orElse(null) instanceof LivingEntity enemy
            && enemy.isAlive() && owl.canAttack(enemy)) {
            owl.setTarget(enemy);
            owl.getMoveControl().setWantedPosition(enemy.getX(), enemy.getY(0.55), enemy.getZ(), 1.25);
            if (remaining % 20 == 0 && owl.distanceToSqr(enemy) <= 4 && owl.getSensing().hasLineOfSight(enemy)) {
                enemy.hurtServer(level, owl.damageSources().mobAttack(owl), 2.0F);
            }
        }
        return true;
    }
}
