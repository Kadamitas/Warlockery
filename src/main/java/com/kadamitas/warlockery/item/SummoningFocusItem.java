package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.ritual.HuntsmanSummoningStructure;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

public final class SummoningFocusItem extends Item {
    private static final String OWNER = "WarlockerySummoningOwner";
    private final Supplier<? extends EntityType<?>> entityType;
    private final boolean toggle;

    public SummoningFocusItem(
        final Properties properties,
        final Supplier<? extends EntityType<?>> entityType,
        final boolean toggle
    ) {
        super(properties);
        this.entityType = entityType;
        this.toggle = toggle;
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (!toggle) {
            if (level instanceof ServerLevel server && HuntsmanSummoningStructure.hornSpawnPoint(
                server, player.blockPosition(), player.getDirection()).isEmpty()) return InteractionResult.FAIL;
            player.startUsingItem(hand);
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        final String owner = player.getUUID().toString();
        final var existing = serverLevel.getEntities(
            (Entity) null,
            new AABB(player.blockPosition()).inflate(64),
            entity -> entity.getType() == entityType()
                && owner.equals(WarlockeryEntityData.get(entity).getStringOr(OWNER, ""))
        );
        if (!existing.isEmpty()) {
            existing.forEach(Entity::discard);
            return InteractionResult.SUCCESS;
        }

        return summon(serverLevel, player, player.getItemInHand(hand), owner);
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity wearer) {
        return toggle ? super.getUseDuration(stack, wearer) : 40;
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return toggle ? super.getUseAnimation(stack) : ItemUseAnimation.TOOT_HORN;
    }

    @Override
    public ItemStack finishUsingItem(final ItemStack stack, final Level level, final LivingEntity user) {
        if (!toggle && user instanceof Player player && level instanceof ServerLevel server) {
            summon(server, player, stack, player.getUUID().toString());
        }
        return stack;
    }

    private InteractionResult summon(final ServerLevel serverLevel, final Player player, final ItemStack stack,
                                     final String owner) {
        final EntityType<?> type = entityType();
        final BlockPos spawn;
        if (type == ModEntities.ALL.get("thorned_pursuer").get()) {
            final var site = HuntsmanSummoningStructure.hornSpawnPoint(
                serverLevel, player.blockPosition(), player.getDirection());
            if (site.isEmpty()) return InteractionResult.FAIL;
            spawn = site.orElseThrow();
        } else {
            spawn = player.blockPosition().relative(player.getDirection(), 2).above();
        }
        final Entity summoned = type.spawn(serverLevel, spawn, EntitySpawnReason.EVENT);
        if (summoned == null) {
            return InteractionResult.FAIL;
        }
        WarlockeryEntityData.get(summoned).putString(OWNER, owner);
        if (!toggle) {
            if (summoned instanceof net.minecraft.world.entity.Mob mob) mob.setPersistenceRequired();
            serverLevel.playSound(null, player.blockPosition(), SoundEvents.GOAT_HORN_SOUND_VARIANTS.getFirst().value(),
                SoundSource.PLAYERS, 4.0F, 1.0F);
            if (!player.hasInfiniteMaterials()) stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    private EntityType<?> entityType() {
        return entityType.get();
    }
}
