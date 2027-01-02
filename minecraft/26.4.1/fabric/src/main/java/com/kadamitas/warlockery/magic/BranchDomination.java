package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.util.DataParsing;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** A sign's allegiance is independent of taming, familiars and demon contracts. */
public final class BranchDomination {
    private static final String PREFIX = "warlockery_domination=";
    // Only the bond persists. The revenge clock belongs to the currently loaded creature.
    private static final Map<Mob, Integer> REVENGE = new WeakHashMap<>();

    private BranchDomination() {
    }

    // Check the saved owner reference even if the pet's player is offline or in another dimension.
    static boolean protectedPet(final Mob mob) {
        return mob instanceof TamableAnimal pet && pet.isTame()
            || mob instanceof OwnableEntity owned && owned.getOwnerReference() != null
            || CreatureBehaviorState.owner(mob).isPresent();
    }

    static boolean bind(final ServerLevel level, final ServerPlayer caster, final Mob mob) {
        if (protectedPet(mob) || mob instanceof AbstractGolem || mob instanceof Witch
            || mob.getType() == EntityTypes.ENDER_DRAGON || mob.getType() == EntityTypes.WITHER
            || mob instanceof ArcaneCreature creature && switch (creature.creatureKind()) {
                case IMP, ENT, DEMON, HEDGE_CRONE, FORGEWARDEN, STONEBROKER, DEATH, THORNED_PURSUER,
                     EMBERHORN_ARCHFIEND, NAAMAH, ABYSSAL_REGENT, GLASS_DOPPELGANGER,
                     BRAMBLE_COLOSSUS, IRONBOUND_SENTINEL -> true;
                default -> false;
            }) {
            return false;
        }
        final String old = bond(mob);
        final String next = PREFIX + caster.getUUID();
        if (next.equals(old) || !mob.addTag(next)) {
            return false;
        }
        if (old != null) {
            mob.removeTag(old);
        }
        // Migrate legacy direct bindings without touching the separate Animus contract on demons.
        if (!mob.typeHolder().is(com.kadamitas.warlockery.registry.WarlockeryTags.EntityTypes.DEMONS)) {
            com.kadamitas.warlockery.data.WarlockeryEntityData.get(mob).remove(com.kadamitas.warlockery.item.InfernalPactEffects.OWNER_KEY);
        }
        REVENGE.remove(mob);
        releaseTarget(mob);
        level.sendParticles(ParticleTypes.ENCHANT, mob.getX(), mob.getY() + 1, mob.getZ(), 8, 0.5, 1, 0.5, 0.1);
        level.playSound(null, mob.blockPosition(), SoundEvents.ZOMBIE_INFECT, SoundSource.HOSTILE, 1, 1);
        return true;
    }

    static @Nullable String bond(final Mob mob) {
        for (final String tag : mob.entityTags()) {
            if (tag.startsWith(PREFIX)) {
                return tag;
            }
        }
        return null;
    }

    public static boolean protects(final Mob mob, final @Nullable LivingEntity candidate) {
        return candidate instanceof Player && !mob.entityTags().isEmpty()
            && mob.entityTags().contains(PREFIX + candidate.getUUID()) && !protectedPet(mob);
    }

    private static void releaseTarget(final Mob mob) {
        mob.setTarget(null);
        mob.setLastHurtByMob(null);
        mob.getNavigation().stop();
    }

    public static void tick(final ServerLevel level, final LivingEntity entity) {
        if (!(entity instanceof Mob mob) || !mob.isAlive() || mob.entityTags().isEmpty()) {
            return;
        }
        final String tag = bond(mob);
        if (tag == null) {
            return;
        }
        // An animal can be tamed after a successful sign. Its new owner takes priority immediately.
        if (protectedPet(mob)) {
            mob.removeTag(tag);
            REVENGE.remove(mob);
            return;
        }
        if (protects(mob, mob.getTarget())) {
            releaseTarget(mob);
        }
        if (!(mob instanceof PathfinderMob)) {
            return;
        }
        final UUID owner = DataParsing.uuid(tag.substring(PREFIX.length())).orElse(null);
        if (owner == null || !(level.getPlayerByUUID(owner) instanceof ServerPlayer caster) || !caster.isAlive()) {
            return;
        }
        final LivingEntity aggressor = caster.getLastHurtByMob();
        final int stamp = caster.getLastHurtByMobTimestamp();
        if (aggressor == null || aggressor == mob || aggressor == caster || !aggressor.isAlive()
            || aggressor.level() != level || aggressor.isSpectator() || mob.isAlliedTo(aggressor)
            || REVENGE.getOrDefault(mob, 0) == stamp || !mob.canAttack(aggressor)
            || aggressor instanceof Player other && (other.isCreative() || !caster.canHarmPlayer(other))) {
            return;
        }
        mob.setTarget(aggressor);
        REVENGE.put(mob, stamp);
    }
}
