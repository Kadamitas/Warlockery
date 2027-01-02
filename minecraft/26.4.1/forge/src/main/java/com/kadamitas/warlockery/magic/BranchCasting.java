package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.item.ArchfiendsUrnItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Both drawing a sign and tapping the selected shortcut enter through the same gates. */
public final class BranchCasting {
    private BranchCasting() {}

    public static boolean cast(final ServerPlayer player, final ItemStack branch, final BranchGestures.Sign drawn) {
        final SymbolSpell spell = drawn.spell();
        final var path = MagicPathState.selected(player);
        final boolean creative = player.hasInfiniteMaterials();
        if (!creative && (path.isEmpty() || spell.infernal() && path.get() != MagicPath.INFERNAL)) {
            SymbolMagicRuntime.fail(player, "message.warlockery.symbol.failure.no_infusion");
            return false;
        }
        if (!creative && !spell.unlocked(branch) && !SymbolMagicRuntime.knowsSoul(player, spell)) {
            SymbolMagicRuntime.fail(player, "message.warlockery.symbol.failure.soul_locked");
            return false;
        }
        if (!creative && spell == SymbolSpell.ABYSSAL_BANISHMENT) {
            final int remaining = BranchSouls.cooldownRemaining(player);
            if (remaining > 0) {
                SymbolMagicRuntime.fail(player, "message.warlockery.symbol.failure.cooldown", Math.ceilDiv(remaining, 20));
                return false;
            }
        }
        final var sign = drawn.rank() > BranchWorship.rank(player) ? new BranchGestures.Sign(spell, 1) : drawn;
        final int cost = spell.urnSlot() < 0 ? sign.cost() : ArchfiendsUrnItem.chargeCost(player, spell.urnSlot());
        if (!creative && MagicPathState.reserve(player, path.orElseThrow()) < cost) {
            SymbolMagicRuntime.fail(player, "message.warlockery.symbol.failure.reserve");
            return false;
        }

        // Charging follows the cast. Communion can refill up to the cap before paying its point.
        // A missed projectile or an empty urn still spends the spell's charge.
        final boolean success = perform(player, sign);
        if (!creative) MagicPathState.spend(player, path.orElseThrow(), cost);
        if (success) {
            SymbolMagicRuntime.flourish(player, spell);
        } else {
            SymbolMagicRuntime.fail(player, spell.urnSlot() >= 0
                ? "message.warlockery.symbol.failure.urn" : "message.warlockery.symbol.failure.aim");
        }
        return success;
    }

    private static boolean perform(final ServerPlayer player, final BranchGestures.Sign sign) {
        final ServerLevel level = (ServerLevel) player.level();
        final SymbolSpell spell = sign.spell();
        return switch (spell) {
            case URN_FIRST, URN_SECOND, URN_THIRD, URN_FOURTH ->
                ArchfiendsUrnItem.castSlot(level, player, spell.urnSlot());
            case RAVENOUS_COMMUNION -> BranchSouls.cast(spell, player, player.position(), player);
            case MEND_FLESH -> BranchEnchantments.cast(spell, player, player.position(), player, sign.rank(), Vec3.ZERO);
            case CALM_SKIES -> calmSkies(level);
            case SNUFF_LIGHT -> BranchTerrain.snuff(player);
            case INFERNAL_GLYPH, SENTINEL_WARD -> inscribe(level, player, sign);
            default -> BranchBolt.launch(player, sign);
        };
    }

    private static boolean inscribe(final ServerLevel level, final ServerPlayer player, final BranchGestures.Sign sign) {
        if (!(player.pick(4.0, 1.0F, true) instanceof BlockHitResult block)
                || block.getType() != HitResult.Type.BLOCK) return false;
        final Vec3 eye = player.getEyePosition();
        final Vec3 end = eye.add(player.getLookAngle().scale(4.0));
        final double limit = eye.distanceToSqr(block.getLocation());
        for (Entity other : level.getEntities(player, player.getBoundingBox().inflate(4.4),
                e -> e.isPickable() && !e.isSpectator())) {
            final var box = other.getBoundingBox().inflate(other.getPickRadius());
            final var hit = box.contains(eye) ? box.clip(end, eye) : box.clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < limit) return false;
        }
        return BranchTerrain.cast(sign.spell(), player, block, sign.rank());
    }

    static void impact(final ServerPlayer caster, final BranchGestures.Sign sign, final BranchBolt bolt,
                       final HitResult hit) {
        final Vec3 point = bolt.position();
        final LivingEntity target = hit instanceof EntityHitResult entity && entity.getEntity() instanceof LivingEntity living
            ? living : null;
        final SymbolSpell spell = sign.spell();
        final int rank = sign.rank();
        switch (spell) {
            case GRASP_OF_AIR -> gather((ServerLevel) caster.level(), caster, point, rank);
            case DEATH_KNELL, BEWILDER, AGONY, AWAKEN, DISARM, REPULSE, HOBBLE, STUN, BECKON, DOMINATE ->
                BranchEnchantments.castLiving(spell, caster, bolt, point, target, rank, bolt.getDeltaMovement());
            case SOULFIRE_LANCE, DREAD_SIGIL, ABYSSAL_BANISHMENT -> BranchSouls.cast(spell, caster, point, target);
            case KINDLE -> BranchTerrain.kindle(caster, bolt, point, hit, rank);
            case REINFORCE, WELLSPRING, DELVE, UNSEAL, SEAL, WARLOCKLIGHT -> {
                if (hit instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK) {
                    BranchTerrain.cast(spell, caster, block, rank);
                } else if (hit instanceof EntityHitResult struck && spell == SymbolSpell.WELLSPRING) {
                    BranchTerrain.waterEntity(caster, struck.getEntity(), rank);
                }
            }
            default -> throw new IllegalArgumentException("Unexpected spell projectile " + spell);
        }
    }

    private static boolean calmSkies(final ServerLevel level) {
        if (!level.isRaining()) return false;
        final var weather = level.getServer().overworld().getWeatherData();
        weather.setRaining(false);
        weather.setThundering(false);
        return true;
    }

    private static void gather(final ServerLevel level, final ServerPlayer player, final Vec3 point, final int rank) {
        final double radius = switch (rank) { case 2 -> 3.0; case 3 -> 9.0; default -> 0.8; };
        final var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(point, point).inflate(radius),
            item -> item.isAlive() && item.distanceToSqr(point) <= radius * radius);
        items.forEach(item -> item.teleportTo(player.getX(), player.getY() + 1, player.getZ()));
    }
}
