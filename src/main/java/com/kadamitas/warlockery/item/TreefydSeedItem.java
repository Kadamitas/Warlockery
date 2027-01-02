package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.entity.guardian.BrambleColossusEntity;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

public final class TreefydSeedItem extends Item {
    public TreefydSeedItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        if (context.getClickedFace() != Direction.UP || context.getPlayer() == null) return InteractionResult.FAIL;
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        final var spawn = context.getClickedPos().above();
        final var sprout = Blocks.SHORT_GRASS.defaultBlockState();
        final var previous = level.getBlockState(spawn);
        if (!previous.canBeReplaced() || !previous.getFluidState().isEmpty() || !sprout.canSurvive(level, spawn)
            || !MagicBlockProtection.mayReplace(level, spawn, context.getPlayer())) {
            if (context.getPlayer() != null) context.getPlayer().sendOverlayMessage(Component.translatable("message.warlockery.treefyd.missing_space"));
            return InteractionResult.FAIL;
        }
        final var treefyd = ModEntities.ALL.get("bramble_colossus").get().create(level, EntitySpawnReason.EVENT);
        if (treefyd == null) {
            if (context.getPlayer() != null) context.getPlayer().sendOverlayMessage(Component.translatable("message.warlockery.treefyd.failed"));
            return InteractionResult.FAIL;
        }
        treefyd.snapTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
        if (treefyd instanceof BrambleColossusEntity colossus) colossus.recordPost(spawn);
        CreatureBehaviorState.bind(treefyd, context.getPlayer().getUUID());
        if (!previous.is(Blocks.SHORT_GRASS) && !level.setBlockAndUpdate(spawn, sprout)) return InteractionResult.FAIL;
        if (!level.addFreshEntity(treefyd)) {
            level.setBlockAndUpdate(spawn, previous);
            return InteractionResult.FAIL;
        }
        level.sendParticles(ParticleTypes.ITEM_SLIME, treefyd.getX(), treefyd.getY(), treefyd.getZ(),
            16, 0.5, 1.0, 0.5, 0.03);
        level.sendParticles(ParticleTypes.EXPLOSION, treefyd.getX(), treefyd.getY(), treefyd.getZ(),
            2, 0.5, 1.0, 0.5, 0.03);
        treefyd.playSound(SoundEvents.SILVERFISH_DEATH, 1.0F, 1.0F);
        context.getItemInHand().consume(1, context.getPlayer());
        context.getPlayer().sendOverlayMessage(Component.translatable("message.warlockery.treefyd.awakened"));
        return InteractionResult.SUCCESS;
    }
}
