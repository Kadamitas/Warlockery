package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class ImpContractRuntime {
    private static final int BINDING_LEVEL_COST = 25;
    private static final int TOUCH_TICKS = 10 * 60 * 20;
    // Existing signed contracts and saved timers keep their original identifiers.
    private static final String DEEP_SIGHT = "WarlockeryImpMeltingTicks";
    private static final String LEGACY_MELTING = "WarlockeryImpMeltingExpiration";
    private static final String FROSTBITE = "WarlockeryImpFireTicks";
    private static final String UNDERTOW = "WarlockeryImpDryTicks";
    private static final List<String> EFFECTS = List.of(DEEP_SIGHT, FROSTBITE, UNDERTOW);
    private static final String GRACE_DURATION = "WarlockeryNymphGraceDuration";
    private static final String VISION_DURATION = "WarlockeryNymphVisionDuration";
    private static final String POWER = "WarlockeryImpPowerUntil";

    private ImpContractRuntime() {}

    public static InteractionResult interact(
        final Mob imp, final Player player, final ItemStack held, final CreatureBehavior profile
    ) {
        if (!(imp.level() instanceof ServerLevel level) || held.isEmpty()) return InteractionResult.PASS;
        final boolean ownership = held.is(ModItems.ALL.get("ingredient_contract").get());
        final boolean heart = held.is(ModItems.ALL.get("demonheart").get());
        final boolean needle = held.is(ModItems.ALL.get("ingredient_icy_needle").get());
        final boolean gift = held.is(MagicCompatibilityTags.IMP_GIFTS) && ImpSoulGifts.accepts(held);
        final boolean contract = profile.accepts(held) && !held.is(ModItems.ALL.get("ingredient_contract_torment").get());
        if (!contract && !heart && !needle && !gift) return InteractionResult.PASS;
        final var owner = CreatureBehaviorState.owner(imp);
        if (owner.isEmpty()) {
            if (!contract) return InteractionResult.PASS;
            if (!ownership) return refuse(player, "binding_required");
            if (SympatheticBinding.read(held).filter(binding -> binding.targets(player)).isEmpty()) {
                return refuse(player, "sign_ownership");
            }
            if (!player.hasInfiniteMaterials() && player.experienceLevel < BINDING_LEVEL_COST) {
                return refuse(player, "experience");
            }
            if (!CreatureBehaviorState.bind(imp, player.getUUID())) return refuse(player, "bound_elsewhere");
            imp.setTarget(null);
            imp.setPersistenceRequired();
            if (!player.hasInfiniteMaterials()) player.giveExperienceLevels(-BINDING_LEVEL_COST);
            consume(player, held);
            player.sendSystemMessage(Component.translatable("message.warlockery.creature.bound", imp.getDisplayName()));
            return InteractionResult.SUCCESS;
        }
        // Visitors can offer gifts and signed spells. Binding and tending stay with the owner.
        if (!owner.get().equals(player.getUUID()) && (ownership || heart || needle)) {
            return refuse(player, "bound_elsewhere");
        }
        if (heart || needle) {
            if (heart) WarlockeryEntityData.get(imp).putLong(POWER, System.currentTimeMillis() / 50L + 72_000L);
            else WarlockeryEntityData.get(imp).remove(POWER);
            consume(player, held);
            player.sendSystemMessage(Component.translatable("message.warlockery.imp_contract."
                + (heart ? "empowered" : "cooled")));
            return InteractionResult.SUCCESS;
        }
        if (gift) {
            ImpSoulGifts.offer(imp, player, held);
            consume(player, held);
            player.sendSystemMessage(Component.translatable("message.warlockery.imp_contract.favor",
                ImpSoulGifts.affection(imp), 20));
            return InteractionResult.SUCCESS;
        }
        if (ownership) return refuse(player, "wrong_item");
        if (powered(imp)) return refuse(player, "powered");
        if (ImpSoulGifts.affection(imp) < 20) return refuse(player, "imp_unimpressed");
        if (!player.hasInfiniteMaterials() && ImpSoulGifts.recovering(imp)) return refuse(player, "recovering");
        final var signed = SympatheticBinding.read(held);
        if (signed.isEmpty()) return refuse(player, "unsigned");
        final var target = signed.get().resolve(level.getServer()).filter(LivingEntity::isAlive);
        if (target.isEmpty() || !(target.get().level() instanceof ServerLevel destination)) {
            return refuse(player, "missing");
        }
        final String id = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
        if (!cast(id, destination, target.get())) return refuse(player, "failed");
        ImpSoulGifts.markCast(imp);
        consume(player, held);
        player.sendSystemMessage(Component.translatable("message.warlockery.imp_contract.ready"));
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult refuse(final Player player, final String reason) {
        player.sendSystemMessage(Component.translatable("message.warlockery.imp_contract." + reason));
        return InteractionResult.FAIL;
    }

    public static void tickImp(final Mob imp, final ServerLevel level) {
        if (imp.tickCount % 400 == 0) imp.heal(1.0F);
        if (imp.tickCount % 20 == 0 && powered(imp)) imp.heal(1.0F);
        if (imp.tickCount % 6_000 == 0 && CreatureBehaviorState.owner(imp)
                .map(level.getServer().getPlayerList()::getPlayer)
                .filter(owner -> owner.level() == level).isPresent()) {
            ImpSoulGifts.decay(imp);
        }
    }

    public static boolean powered(final Mob imp) {
        return WarlockeryEntityData.get(imp).getLongOr(POWER, 0L) > System.currentTimeMillis() / 50L;
    }

    private static boolean cast(final String id, final ServerLevel level, final LivingEntity target) {
        switch (id) {
            case "ingredient_contract_resist_fire" -> target.addEffect(
                new MobEffectInstance(MobEffects.WATER_BREATHING, 15 * 60 * 20, 0));
            case "ingredient_contract_blaze" -> {
                return summonGuardian(level, target);
            }
            default -> {
                if (!(target instanceof ServerPlayer player)) return false;
                final String effect = switch (id) {
                    case "ingredient_contract_fiery_touch" -> FROSTBITE;
                    case "ingredient_contract_evaporate" -> UNDERTOW;
                    case "ingredient_contract_smelting" -> DEEP_SIGHT;
                    default -> "";
                };
                if (effect.isEmpty()) return false;
                final var data = WarlockeryEntityData.get(player);
                data.putInt(effect, TOUCH_TICKS);
                refreshWaterEffects(player, data);
            }
        }
        return true;
    }

    private static boolean summonGuardian(final ServerLevel level, final LivingEntity target) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        final Mob guardian = EntityTypes.GUARDIAN.create(level, EntitySpawnReason.EVENT);
        if (guardian == null) return false;
        BlockPos chosen = null;
        int best = -1;
        // Prefer water. A normal Guardian breaks off its beam within three blocks.
        for (final var pos : BlockPos.withinBoxByManhattanDistance(target.blockPosition(), 3, 1, 3)) {
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)
                || !level.getWorldBorder().isWithinBounds(pos)) continue;
            final boolean water = level.isWaterAt(pos);
            if (!water && (!level.isEmptyBlock(pos)
                || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP))) continue;
            final double x = pos.getX() + .5, y = pos.getY() + .05, z = pos.getZ() + .5;
            final int score = (water ? 2 : 0) + (target.distanceToSqr(x, y, z) > 9 ? 1 : 0);
            if (score <= best) continue;
            guardian.setPos(x, y, z);
            if (!level.noCollision(guardian) || !guardian.hasLineOfSight(target)
                || !level.getEntitiesOfClass(LivingEntity.class, guardian.getBoundingBox()).isEmpty()) continue;
            chosen = pos.immutable();
            best = score;
            if (score == 3) break;
        }
        if (chosen == null) return false;
        guardian.setPos(chosen.getX() + .5, chosen.getY() + .05, chosen.getZ() + .5);
        if (guardian.canAttack(target)) guardian.setTarget(target);
        if (!level.addFreshEntity(guardian)) return false;
        level.sendParticles(ParticleTypes.SPLASH, guardian.getX(), guardian.getY(), guardian.getZ(),
            24, .45, .55, .45, .1);
        return true;
    }

    // Each axis uses the old inner exclusion and outer radius. Never generate an unloaded column.
    public static boolean summon(final ServerLevel level, final LivingEntity center, final Mob mob,
        final int inner, final int outer) {
        final var column = center.blockPosition().offset(offset(level, inner, outer), 0, offset(level, inner, outer));
        if (!level.isLoaded(column) || !level.getWorldBorder().isWithinBounds(column)) return false;
        BlockPos pos = column;
        while (pos.getY() < column.getY() + 8 && !level.isEmptyBlock(pos)) pos = pos.above();
        while (pos.getY() > level.getMinY() && level.isEmptyBlock(pos.below())) pos = pos.below();
        if (pos.getY() <= level.getMinY() || !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) {
            return false;
        }
        mob.setPos(pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5);
        if (!level.addFreshEntity(mob)) return false;
        level.sendParticles(ParticleTypes.FLAME, mob.getX(), mob.getY(), mob.getZ(), 16, .45, .8, .45, .01);
        return true;
    }

    private static int offset(final ServerLevel level, final int inner, final int outer) {
        final int half = outer - inner;
        final int roll = level.getRandom().nextInt(2 * half + 1);
        return roll - outer + (roll > half ? inner * 2 : 0);
    }

    public static void clearTouchEffects(final ServerPlayer player) {
        final var data = WarlockeryEntityData.get(player);
        EFFECTS.forEach(data::remove);
        data.remove(LEGACY_MELTING);
        refreshWaterEffects(player, data);
    }

    static void onMelee(final ServerPlayer attacker, final LivingEntity victim) {
        if (WarlockeryEntityData.get(attacker).getIntOr(FROSTBITE, 0) <= 0 || attacker.isSpectator()
            || !InfusionAim.hostileTarget(attacker, victim) || victim.isInvulnerable()
            || victim instanceof Player player && player.getAbilities().invulnerable) return;
        NymphFrost.chill(victim, 4 * 20, -1);
    }

    public static void tick(final ServerPlayer player) {
        final var data = WarlockeryEntityData.get(player);
        if (data.contains(LEGACY_MELTING)) {
            final long remaining = data.getLongOr(LEGACY_MELTING, 0L) - player.level().getGameTime();
            if (remaining > 0 && !data.contains(DEEP_SIGHT)) {
                data.putInt(DEEP_SIGHT, (int) Math.min(TOUCH_TICKS, remaining));
            }
            data.remove(LEGACY_MELTING);
        }
        for (final String key : EFFECTS) {
            if (!data.contains(key)) continue;
            final int remaining = data.getIntOr(key, 0) - 1;
            if (remaining <= 0 || !player.isAlive()) data.remove(key);
            else data.putInt(key, remaining);
        }
        refreshWaterEffects(player, data);
    }

    private static void refreshWaterEffects(final ServerPlayer player, final CompoundTag data) {
        final boolean active = player.isAlive() && !player.isSpectator();
        waterEffect(player, data, GRACE_DURATION, MobEffects.DOLPHINS_GRACE,
            active && data.contains(UNDERTOW) && player.isSwimming() && player.isInWater());
        waterEffect(player, data, VISION_DURATION, MobEffects.NIGHT_VISION,
            active && data.contains(DEEP_SIGHT) && player.isUnderWater());
    }

    // Renew before Night Vision starts flashing. Never remove a potion or another source's longer effect.
    private static void waterEffect(final ServerPlayer player, final CompoundTag data, final String key,
                                    final Holder<MobEffect> effect, final boolean active) {
        final int previous = data.getIntOr(key, 0);
        if (!active && previous == 0) return;
        final var current = player.getEffect(effect);
        final boolean ours = current != null && previous > 0 && current.isAmbient() && !current.isVisible()
            && !current.showIcon() && current.getAmplifier() == 0
            && (current.getDuration() == previous || current.getDuration() == previous - 1);
        if (!active || current != null && !ours) {
            if (ours) player.removeEffect(effect);
            data.remove(key);
            return;
        }
        if (current == null || current.getDuration() <= 210) {
            if (player.addEffect(new MobEffectInstance(effect, 250, 0, true, false, false))) {
                data.putInt(key, 250);
            }
        } else {
            data.putInt(key, current.getDuration());
        }
    }

    private static void consume(final Player player, final ItemStack stack) {
        if (!player.hasInfiniteMaterials()) stack.shrink(1);
    }
}
