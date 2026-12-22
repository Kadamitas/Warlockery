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
    public MinedrakeBulbItem(final Block block, final Properties properties) {
        super(block, properties);
    }

    @Override
    public boolean tickDroppedItem(final ItemStack stack, final ItemEntity entity) {
        if (!(entity.level() instanceof ServerLevel level)) return false;
        // Remember the toss before the player can leave the dimension. Never mark a picked-up stack.
        final var data = WarlockeryEntityData.get(entity);
        if (!data.contains("WarlockeryBulbThrower") && entity.getOwner() instanceof Player player) {
            data.store("WarlockeryBulbThrower", UUIDUtil.CODEC, player.getUUID());
        }
        if (!MinedrakeCombat.bulbReady(entity.getAge(), stack.getCount(), true)) return false;

        final UUID thrower = data.read("WarlockeryBulbThrower", UUIDUtil.CODEC).orElse(null);
        int spawned = 0;
        // Process the full stack when quota permits. Excess bulbs remain in the world for the next tick.
        for (int index = 0; index < stack.getCount() && LivingRootsRules.quota(level).bulb(); index++) {
            final Entity created = ModEntities.ALL.get("dreamroot").get().create(level, EntitySpawnReason.EVENT);
            if (!(created instanceof DreamrootEntity minedrake)) break;
            minedrake.snapTo(entity.getX(), entity.getY(), entity.getZ());
            if (thrower != null) minedrake.tameFromBulb(thrower);
            if (level.addFreshEntity(minedrake)) {
                spawned++;
            }
        }
        if (spawned == 0) {
            return false;
        }
        stack.shrink(spawned);
        if (stack.isEmpty()) {
            entity.discard();
        } else {
            entity.setItem(stack);
        }
        return true;
    }

}
