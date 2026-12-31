package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.entity.behavior.CreatureBehavior;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;

public final class ImpContractRuntime {
    private static final int BINDING_LEVEL_COST = 25;
    private static final int TOUCH_TICKS = 10 * 60 * 20;
    private static final String MELTING = "WarlockeryImpMeltingTicks";
    private static final String LEGACY_MELTING = "WarlockeryImpMeltingExpiration";
    private static final String FIRE = "WarlockeryImpFireTicks";
    private static final String DRY = "WarlockeryImpDryTicks";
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
                new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 15 * 60 * 20, 0));
            case "ingredient_contract_blaze" -> {
                final Mob blaze = EntityTypes.BLAZE.create(level, EntitySpawnReason.EVENT);
                if (blaze == null) return false;
                blaze.getAttribute(Attributes.MAX_HEALTH).setBaseValue(50.0);
                blaze.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(7.0);
                return summon(level, target, blaze, 1, 2);
            }
            default -> {
                if (!(target instanceof ServerPlayer player)) return false;
                final String effect = switch (id) {
                    case "ingredient_contract_fiery_touch" -> FIRE;
                    case "ingredient_contract_evaporate" -> DRY;
                    case "ingredient_contract_smelting" -> MELTING;
                    default -> "";
                };
                if (effect.isEmpty()) return false;
                WarlockeryEntityData.get(player).putInt(effect, TOUCH_TICKS);
            }
        }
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
    }

    public static void tick(final ServerPlayer player) {
        final var data = WarlockeryEntityData.get(player);
        if (data.contains(LEGACY_MELTING)) {
            final long remaining = data.getLongOr(LEGACY_MELTING, 0L) - player.level().getGameTime();
            if (remaining > 0 && !data.contains(MELTING)) data.putInt(MELTING, (int) Math.min(TOUCH_TICKS, remaining));
            data.remove(LEGACY_MELTING);
        }
        if (player.tickCount % 20 != 0) return;
        for (final String key : EFFECTS) {
            if (!data.contains(key)) continue;
            final int remaining = data.getIntOr(key, 0) - 20;
            if (remaining <= 0 || !player.isAlive()) data.remove(key);
            else {
                data.putInt(key, remaining);
                if (key.equals(DRY) && player.getRandom().nextInt(5) == 0) evaporate(player);
            }
        }
    }

    private static final List<String> EFFECTS = List.of(MELTING, FIRE, DRY);

    private static void evaporate(final ServerPlayer player) {
        final ServerLevel level = player.level();
        final BlockPos center = player.blockPosition();
        for (int dx = -3; dx <= 3; ++dx) {
            for (int dz = -3; dz <= 3; ++dz) {
                for (int dy = 2; dy >= -1; --dy) {
                    final BlockPos pos = center.offset(dx, dy, dz);
                    if (player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) > 9.0 || !level.isLoaded(pos)
                        || !level.getBlockState(pos).is(Blocks.WATER) || !level.isEmptyBlock(pos.above())
                        || !MagicBlockProtection.mayReplace(level, pos, player)) continue;
                    if (level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())) {
                        level.sendParticles(ParticleTypes.CLOUD, pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5,
                            4, .25, .2, .25, .01);
                    }
                }
            }
        }
    }

    public static void touch(final ServerPlayer player, final BlockPos clicked, final Direction face, final boolean left) {
        if (!WarlockeryEntityData.get(player).contains(FIRE) || player.isSpectator()) return;
        final ServerLevel level = player.level();
        if (!level.isLoaded(clicked) || level.isEmptyBlock(clicked) || player.getRandom().nextDouble() >= .2) return;
        BlockPos pos = clicked.relative(face);
        if (left) pos = pos.offset(player.getRandom().nextInt(3) - 1, 0, player.getRandom().nextInt(3) - 1);
        if (!level.isLoaded(pos) || !level.isEmptyBlock(pos) || level.isEmptyBlock(pos.below())
            || !MagicBlockProtection.mayReplace(level, pos, player)) return;
        level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
    }

    public static List<ItemStack> melt(final ServerPlayer player, final List<ItemStack> drops) {
        if (!WarlockeryEntityData.get(player).contains(MELTING) || drops.isEmpty()) return drops;
        final ServerLevel level = player.level();
        final List<ItemStack> converted = new ArrayList<>(drops.size());
        for (final ItemStack drop : drops) {
            if (drop.isEmpty()) continue;
            final SingleRecipeInput input = new SingleRecipeInput(drop.copyWithCount(1));
            final ItemStack output = level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level)
                .map(recipe -> recipe.value().assemble(input)).orElse(ItemStack.EMPTY);
            if (output.isEmpty()) converted.add(drop);
            else {
                if (player.getRandom().nextDouble() < .25) output.grow(1);
                converted.add(output);
            }
        }
        return converted;
    }

    private static void consume(final Player player, final ItemStack stack) {
        if (!player.hasInfiniteMaterials()) stack.shrink(1);
    }
}
