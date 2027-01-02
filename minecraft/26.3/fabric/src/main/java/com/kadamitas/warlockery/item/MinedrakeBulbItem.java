package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.wildlife.MinedrakeCombat;
import com.kadamitas.warlockery.entity.plant.DreamrootEntity;
import com.kadamitas.warlockery.entity.plant.LivingRootsRules;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public final class MinedrakeBulbItem extends BlockItem implements DroppedItemBehavior {
    // Vanilla ItemEntity.LIFETIME is private. Forge and NeoForge expose a per-entity lifespan.
    private static final int NATURAL_LIFESPAN = 6_000;

    public MinedrakeBulbItem(final Block block, final Properties properties) {
        super(block, properties);
    }

    @Override
    public boolean tickDroppedItem(final ItemStack stack, final ItemEntity entity) {
        if (!(entity.level() instanceof ServerLevel level) || stack.isEmpty() || !entity.isAlive()) return false;
        // Remember the toss before the player can leave the dimension. Never mark a picked-up stack.
        final var data = WarlockeryEntityData.get(entity);
        if (!data.contains("WarlockeryBulbThrower") && entity.getOwner() instanceof Player player) {
            data.store("WarlockeryBulbThrower", UUIDUtil.CODEC, player.getUUID());
        }
        // This hook runs before vanilla advances the age and expires the item.
        final UUID thrower = data.read("WarlockeryBulbThrower", UUIDUtil.CODEC).orElse(null);
        final int nextAge = entity.getAge() + 1;
        if (thrower == null) {
            if (nextAge < NATURAL_LIFESPAN) return false;
        } else if (!MinedrakeCombat.bulbReady(nextAge, stack.getCount(), true)) {
            return false;
        }

        final var quota = LivingRootsRules.quota(level);
        int spawned = 0;
        boolean deferred = false;
        for (int index = 0; index < stack.getCount(); index++) {
            if (!quota.bulb()) {
                deferred = true;
                break;
            }
            final Entity created = ModEntities.ALL.get("dreamroot").get().create(level, EntitySpawnReason.EVENT);
            if (!(created instanceof DreamrootEntity minedrake)) break;
            minedrake.snapTo(entity.getX(), entity.getY(), entity.getZ());
            if (thrower != null) minedrake.tameFromBulb(thrower);
            if (level.addFreshEntity(minedrake)) {
                spawned++;
            }
        }
        // Skip vanilla expiry while a full per-level quota defers this stack.
        if (spawned == 0) return deferred;
        stack.shrink(spawned);
        if (stack.isEmpty()) {
            entity.discard();
        } else {
            entity.setItem(stack);
        }
        return true;
    }

}
