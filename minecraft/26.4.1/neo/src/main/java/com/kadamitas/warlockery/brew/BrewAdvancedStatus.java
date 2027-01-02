package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.config.WarlockeryConfig;
import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.magic.MagicPathState;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

final class BrewAdvancedStatus {
    static final String POISON_TOAD = "warlockery_poison_toad";
    static final String RAISED = "warlockery_raised";
    static final String MORTAL_COIL = "warlockery_raised_until_";
    private static final EquipmentSlot[] ARMOR = {
        EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD
    };
    private static final Identifier RESIZE = Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "brew_resizing");
    private static final Identifier SICKNESS = Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "brew_disease");
    private static final Identifier CHILL = Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "brew_chilled");
    private static final ThreadLocal<Set<LivingEntity>> DETONATING = ThreadLocal.withInitial(HashSet::new);
    private static final ThreadLocal<Boolean> REFLECTING = ThreadLocal.withInitial(() -> false);

    private BrewAdvancedStatus() {
    }

    static void tick(final ServerLevel level, final LivingEntity target) {
        if (target instanceof Mob mob && mob.entityTags().contains(RAISED)) {
            for (String tag : mob.entityTags()) {
                if (tag.startsWith(MORTAL_COIL)) {
                    try {
                        if (level.getGameTime() >= Long.parseLong(tag.substring(MORTAL_COIL.length()))) {
                            mob.kill(level);
                            return;
                        }
                    } catch (NumberFormatException ignored) {
                        // Ignore unrelated or malformed command tags.
                    }
                }
            }
            guardOwner(level, mob);
        }
        final boolean marked = BrewMarkerState.hasMarkers(target);
        if (marked || target.getAttributes().hasModifier(Attributes.SCALE, RESIZE)) {
            resize(target);
        }
        if (marked || target.getAttributes().hasModifier(Attributes.MOVEMENT_SPEED, CHILL)) {
            chill(level, target);
        }
        if (marked || target.getAttributes().hasModifier(Attributes.ATTACK_DAMAGE, SICKNESS)) {
            updateDisease(target);
        }
        if (target.entityTags().contains(POISON_TOAD) && !BrewMarkerState.isActive(target, BrewMarkerKind.POISON_TOAD)) {
            burst(level, target);
            return;
        }
        if (!marked) {
            return;
        }
        final int aura = BrewMarkerState.remainingTicks(target, BrewMarkerKind.INFERNO);
        if (aura > 0) {
            final int rank = BrewMarkerState.strength(target, BrewMarkerKind.INFERNO);
            if (aura % Math.max(1, 25 >> Math.min(5, rank)) == 0) {
                for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                    target.getBoundingBox().inflate(1.5, 0, 1.5), other -> other != target && other.isAlive())) {
                    victim.hurtServer(level, new DamageSource(level.damageSources().onFire().typeHolder(), target), 1);
                    level.sendParticles(ParticleTypes.FLAME, victim.getX(), victim.getY() + 0.5, victim.getZ(),
                        5, 0.25, 0.4, 0.25, 0);
                    if (rank > 0) {
                        victim.igniteForSeconds(rank);
                    }
                }
            }
        }
        final int ill = BrewMarkerState.remainingTicks(target, BrewMarkerKind.ILL_FITTING);
        if (ill > 0 && ill % 15 == 0) {
            dropArmor(level, target, ill);
        }
        if (BrewMarkerState.remainingTicks(target, BrewMarkerKind.GRUES_PREY) % 20 == 4
            && level.getMaxLocalRawBrightness(target.blockPosition())
                < 2 + 2 * BrewMarkerState.strength(target, BrewMarkerKind.GRUES_PREY)) {
            target.hurtServer(level, level.damageSources().fellOutOfWorld(), 1);
        }
        if (level.getGameTime() % 20 == 0 && BrewMarkerState.isActive(target, BrewMarkerKind.SUNLIGHT_CURSE)) {
            sunlight(level, target);
        }
    }

    private static void guardOwner(final ServerLevel level, final Mob undead) {
        final var id = CreatureBehaviorState.owner(undead);
        if (id.isEmpty()) {
            return;
        }
        final LivingEntity current = undead.getTarget();
        if (current != null && (id.get().equals(current.getUUID()) || CreatureBehaviorState.isOwnedBy(current, id.get()))) {
            undead.setTarget(null);
        }
        if (undead.tickCount % 10 != 0 || !(level.getEntity(id.get()) instanceof LivingEntity owner)) {
            return;
        }
        final LivingEntity enemy = owner.getLastHurtByMob() != null
            && owner.tickCount - owner.getLastHurtByMobTimestamp() <= 100 ? owner.getLastHurtByMob()
            : owner.tickCount - owner.getLastHurtMobTimestamp() <= 100 ? owner.getLastHurtMob() : null;
        if (enemy != null && enemy != owner && enemy != undead && enemy.isAlive() && !owner.isAlliedTo(enemy)
            && !CreatureBehaviorState.isOwnedBy(enemy, owner.getUUID())) {
            undead.setTarget(enemy);
        } else if (undead.getTarget() == null && undead.distanceToSqr(owner) > 36) {
            undead.getNavigation().moveTo(owner, 1.1);
        }
    }

    private static void burst(final ServerLevel level, final LivingEntity toad) {
        final var bounds = toad.getBoundingBox().inflate(3, 2, 3);
        toad.discard();
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, bounds,
            other -> other != toad && other.distanceToSqr(toad) < 9)) {
            victim.addEffect(new MobEffectInstance(MobEffects.POISON, 60));
        }
        level.sendParticles(ParticleTypes.ITEM_SLIME, toad.getX(), toad.getY(), toad.getZ(), 12, 0.4, 0.4, 0.4, 0.05);
    }

    private static void dropArmor(final ServerLevel level, final LivingEntity target, final int remaining) {
        final int rank = BrewMarkerState.strength(target, BrewMarkerKind.ILL_FITTING);
        if (remaining > (rank >= 1 && rank <= 3 ? rank + 1 : 1) * 15
            || target instanceof com.kadamitas.warlockery.entity.illusion.MirrorFollower
            || target instanceof ArcaneCreature creature && switch (creature.creatureKind()) {
                case GLASS_DOPPELGANGER, BLOOD_THRALL -> true;
                default -> false;
            }) {
            return;
        }
        final EquipmentSlot slot = ARMOR[level.getRandom().nextInt(ARMOR.length)];
        final ItemStack piece = target.getItemBySlot(slot);
        if (piece.isEmpty()) {
            return;
        }
        final ItemEntity drop = new ItemEntity(level, target.getX(), target.getY(), target.getZ(), piece.copy());
        drop.setPickUpDelay(5 + 5 * rank);
        if (level.addFreshEntity(drop)) {
            target.setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    private static void sunlight(final ServerLevel level, final LivingEntity target) {
        if (!level.isBrightOutside() || target.isInWater() || !level.canSeeSky(target.blockPosition())) {
            return;
        }
        final BlockPos eyes = BlockPos.containing(target.getX(), target.getEyeY(), target.getZ());
        final float raw = level.getMaxLocalRawBrightness(eyes) / 15.0F;
        final float brightness = raw / (4.0F - 3.0F * raw);
        final float light = brightness + level.dimensionType().ambientLight() * (1.0F - brightness);
        if (light <= 0.5F || level.getRandom().nextFloat() >= light - 0.45F) {
            return;
        }
        final ItemStack helmet = target.getItemBySlot(EquipmentSlot.HEAD);
        if (target instanceof Player) {
            final int damage = BrewMarkerState.strength(target, BrewMarkerKind.SUNLIGHT_CURSE) >= 3 ? 2 : 1;
            target.hurtServer(level, level.damageSources().fellOutOfWorld(), damage);
        } else if (helmet.isEmpty()) {
            target.igniteForSeconds(8);
        } else if (helmet.isDamageableItem() && level.getRandom().nextBoolean()) {
            helmet.hurtAndBreak(1, target, EquipmentSlot.HEAD);
        }
    }

    // Attribute damage only. Disease must not weaken arrows, potions or a summoned attack.
    static void updateDisease(final LivingEntity target) {
        final int rank = BrewMarkerState.strength(target, BrewMarkerKind.SICKNESS);
        attribute(target, Attributes.ATTACK_DAMAGE, SICKNESS,
            BrewMarkerState.isActive(target, BrewMarkerKind.SICKNESS) ? -0.5 * (1 + Math.min(1, rank)) : null,
            AttributeModifier.Operation.ADD_VALUE);
    }

    private static void chill(final ServerLevel level, final LivingEntity target) {
        final int remaining = BrewMarkerState.remainingTicks(target, BrewMarkerKind.CHILLED);
        final int rank = BrewMarkerState.strength(target, BrewMarkerKind.CHILLED);
        attribute(target, Attributes.MOVEMENT_SPEED, CHILL, remaining > 0 ? -0.1 * (rank + 1) : null,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        if (remaining > 0 && (rank >= 2 || target.getType() == EntityTypes.BLAZE)
            && remaining % Math.max(1, 25 >> Math.min(rank, 5)) == 0) {
            target.hurtServer(level, level.damageSources().magic(), 1);
        }
    }

    private static void resize(final LivingEntity target) {
        final boolean active = BrewMarkerState.isActive(target, BrewMarkerKind.RESIZING);
        final double size = scale(BrewMarkerState.strength(target, BrewMarkerKind.RESIZING));
        final double jump = size > 1 ? size * 0.5 + 0.5 : Math.max(size, 0.5) * 1.5;
        final var step = target.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) {
            attribute(target, Attributes.STEP_HEIGHT, RESIZE, active ? Math.max(0, size - 1) - step.getBaseValue() : null,
                AttributeModifier.Operation.ADD_VALUE);
        }
        // The original moved the collision height by 0.6 blocks per second. Modern scale updates
        // synchronize dimensions and eye height together, so apply the same rate every tick.
        final var scaleAttribute = target.getAttribute(Attributes.SCALE);
        if (scaleAttribute != null) {
            final AttributeModifier current = scaleAttribute.getModifier(RESIZE);
            final double from = current == null ? 1 : current.amount() + 1;
            final double fullHeight = target.getBbHeight() / Math.max(0.01, from);
            final double increment = 0.03 / Math.max(0.01, fullHeight);
            final double next = Math.clamp(size, from - increment, from + increment);
            attribute(target, Attributes.SCALE, RESIZE, active ? next - 1 : null, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        }
        attribute(target, Attributes.JUMP_STRENGTH, RESIZE, active ? jump - 1 : null, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static double scale(final int rank) {
        return switch (rank) {
            case 1 -> 0.4;
            case 2 -> 2.0;
            case 3 -> 3.0;
            default -> 0.25;
        };
    }

    private static void attribute(final LivingEntity target, final Holder<Attribute> type, final Identifier id,
                                  final @Nullable Double value, final AttributeModifier.Operation op) {
        final var attribute = target.getAttribute(type);
        if (attribute == null) {
            return;
        }
        final AttributeModifier old = attribute.getModifier(id);
        if (value == null) {
            if (old != null) {
                attribute.removeModifier(id);
            }
        } else if (old == null || old.amount() != value || old.operation() != op) {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(id, value, op));
        }
    }

    static float damage(final LivingEntity target, final DamageSource source, final float incoming) {
        if (incoming <= 0 || !(target.level() instanceof ServerLevel level)) {
            return incoming;
        }
        if (source.getEntity() instanceof Mob attacker && attacker.entityTags().contains(RAISED)
            && CreatureBehaviorState.isOwnedBy(attacker, target.getUUID())) {
            return 0;
        }
        float amount = incoming;
        if (source.getEntity() instanceof LivingEntity attacker && attacker != target) {
            if (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.PLAYER_ATTACK)) {
                // The original used integral size ranks before clamping the multiplier.
                amount *= Math.clamp((float) (sizeRank(attacker) / sizeRank(target)), 0.5F, 3.0F);
            }
            if (BrewMarkerState.isActive(target, BrewMarkerKind.REFLECT_DAMAGE) && !REFLECTING.get()) {
                final int rank = BrewMarkerState.strength(target, BrewMarkerKind.REFLECT_DAMAGE);
                final boolean projectile = source.is(DamageTypeTags.IS_PROJECTILE);
                if (!projectile || rank >= 2) {
                    final float reflected = (float) Math.ceil(amount * 0.1F * (rank + (projectile ? 0 : 1)));
                    REFLECTING.set(true);
                    try {
                        attacker.hurtServer(level, source, reflected);
                    } finally {
                        REFLECTING.remove();
                    }
                    amount = Math.max(0, amount - reflected);
                }
            }
        }
        if (source.is(DamageTypes.FALL) && BrewMarkerState.isActive(target, BrewMarkerKind.RESIZING)
            && scale(BrewMarkerState.strength(target, BrewMarkerKind.RESIZING)) > amount) {
            return 0;
        }
        if (source.is(DamageTypeTags.IS_FIRE) && BrewMarkerState.isActive(target, BrewMarkerKind.CHILLED)) {
            final int rank = BrewMarkerState.strength(target, BrewMarkerKind.CHILLED);
            amount = Math.max(amount - (rank + 1), Math.min(amount, rank >= 2 ? 0 : 1));
        }
        if (source.is(BrewCompatibilityTags.MAGICAL) && BrewMarkerState.isActive(target, BrewMarkerKind.ABSORB_MAGIC)) {
            final float prevented = Math.min(amount, amount * 0.2F * (1 + BrewMarkerState.strength(target, BrewMarkerKind.ABSORB_MAGIC)));
            amount -= prevented;
            if (prevented > 1 && target instanceof Player player) {
                MagicPathState.selected(player).ifPresent(path -> MagicPathState.recharge(player, path, (int) prevented));
            }
        }
        if (amount > 0 && BrewMarkerState.isActive(target, BrewMarkerKind.VOLATILITY)) {
            volatility(level, target, source);
        }
        return amount;
    }

    private static int sizeRank(final LivingEntity target) {
        if (!BrewMarkerState.isActive(target, BrewMarkerKind.RESIZING)) {
            return 3;
        }
        return switch (BrewMarkerState.strength(target, BrewMarkerKind.RESIZING)) {
            case 0 -> 1;
            case 1 -> 2;
            case 2 -> 4;
            case 3 -> 5;
            default -> 3;
        };
    }

    private static void volatility(final ServerLevel level, final LivingEntity target, final DamageSource source) {
        if (source.is(DamageTypes.DROWN) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.FALL)
            || source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.STARVE)) {
            return;
        }
        final int rank = BrewMarkerState.strength(target, BrewMarkerKind.VOLATILITY);
        final boolean explosion = source.is(DamageTypeTags.IS_EXPLOSION);
        if (explosion || level.getRandom().nextInt(5 - Math.min(rank, 3)) == 0) {
            // Allow another volatile target to chain, but never re-enter the same detonation.
            final Set<LivingEntity> active = DETONATING.get();
            if (!active.add(target)) {
                return;
            }
            try {
                if (level.getRandom().nextInt(rank + 3) == 0) {
                    BrewMarkerState.remove(target, BrewMarkerKind.VOLATILITY);
                }
                final boolean damageBlocks = WarlockeryConfig.allowVolatilityPotionBlockDamage()
                    && MagicBlockProtection.mayReplace(level, target.blockPosition(), target);
                BrewExplosion.detonate(level, explosion ? target : null, target, target.position(),
                    Math.min(3.0F, 2.0F + rank * 0.5F),
                    damageBlocks ? Level.ExplosionInteraction.MOB : Level.ExplosionInteraction.NONE);
            } finally {
                active.remove(target);
                if (active.isEmpty()) {
                    DETONATING.remove();
                }
            }
        }
    }

    static void reincarnate(final ServerLevel level, final LivingEntity target, final @Nullable DamageSource source) {
        if (!BrewMarkerState.isActive(target, BrewMarkerKind.REINCARNATE)) {
            return;
        }
        final int rank = BrewMarkerState.strength(target, BrewMarkerKind.REINCARNATE);
        BrewMarkerState.remove(target, BrewMarkerKind.REINCARNATE);
        final boolean beast = target instanceof Animal || target instanceof Spider;
        final EntityType<? extends Mob> kind = beast
            ? rank > 2 ? EntityTypes.CREEPER : rank > 1 ? EntityTypes.CAVE_SPIDER : EntityTypes.SPIDER
            : rank > 2 ? EntityTypes.BLAZE : rank > 1 ? EntityTypes.SKELETON : EntityTypes.ZOMBIE;
        final Mob replacement = kind.spawn(level, target.blockPosition(), EntitySpawnReason.EVENT);
        if (replacement != null && source != null && source.getEntity() instanceof LivingEntity attacker && attacker != target) {
            replacement.setTarget(attacker);
        }
    }
}
