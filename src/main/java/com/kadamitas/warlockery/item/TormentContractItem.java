package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.brew.BrewExplosion;
import com.kadamitas.warlockery.magic.ImpContractRuntime;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

/** Torment is a personal invocation. It never goes through the Nymph's spell or favor path. */
public final class TormentContractItem extends Item {
    private static final int DURATION = 1200;
    private static final int RELEASE = 280;
    private static final int PULSE = 40;
    private static final int COST = 10;
    // The bits in each column specify solids at foot, chest and overhead height.
    // An unmarked cell is outside the circle. A zero is a clear column on solid ground.
    private static final String[] ROWS = {
        "....747....", "..7400047..", ".700000007.", ".400000004.", "70001110007",
        "40001010004", "70001110007", ".400000004.", ".700000007.", "..7400047..", "....747...."
    };

    public TormentContractItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResult.SUCCESS;
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return DURATION;
    }

    @Override
    public ItemUseAnimation getUseAnimation(final ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public void onUseTick(final Level world, final LivingEntity user, final ItemStack stack, final int remaining) {
        if (!(user instanceof ServerPlayer player) || !(world instanceof ServerLevel level)) return;
        final int elapsed = DURATION - remaining;
        if (elapsed > RELEASE || elapsed % PULSE != 0) return;
        final var path = MagicPathState.selected(player);
        if (path.isEmpty() || (!player.hasInfiniteMaterials() && !MagicPathState.spend(player, path.get(), COST))) {
            // Missed pulses leave the paper in hand. Only the eighth can release the Regent.
            player.sendSystemMessage(Component.translatable("message.warlockery.imp_contract.torment_energy"));
            return;
        }
        if ((elapsed == 0 || elapsed == RELEASE) && !circle(level, player.blockPosition())) {
            stop(player, "torment_circle");
            return;
        }
        if (elapsed >= 80) {
            level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1, player.getZ(), 16, .5, 1, .5, .1);
        }
        if (elapsed >= 160) {
            level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1, player.getZ(), 16, .5, 1, .5, .01);
        }
        if (elapsed != RELEASE) return;
        final var created = ModEntities.ALL.get("abyssal_regent").get().create(level, EntitySpawnReason.EVENT);
        if (!(created instanceof Mob regent) || !ImpContractRuntime.summon(level, player, regent, 2, 4)) {
            stop(player, "failed");
            return;
        }
        regent.setPersistenceRequired();
        if (!player.hasInfiniteMaterials()) stack.shrink(1);
        player.stopUsingItem();
        BrewExplosion.detonate(level, regent, player, regent.getEyePosition(), 7.0F, Level.ExplosionInteraction.MOB);
    }

    private static void stop(final ServerPlayer player, final String reason) {
        player.sendSystemMessage(Component.translatable("message.warlockery.imp_contract." + reason));
        player.stopUsingItem();
    }

    private static boolean circle(final ServerLevel level, final BlockPos center) {
        // The original walk stops one row before the southern edge.
        for (int z = -5; z < 5; z++) {
            for (int x = -5; x <= 5; x++) {
                final char code = ROWS[z + 5].charAt(x + 5);
                if (code == '.') continue;
                final BlockPos foot = center.offset(x, 0, z);
                if (!level.isLoaded(foot) || !level.getBlockState(foot.below()).isSolid()) return false;
                final int mask = code - '0';
                for (int dy = 0; dy <= 3; dy++) {
                    if (level.getBlockState(foot.above(dy)).isSolid() != ((mask & (1 << dy)) != 0)) return false;
                }
            }
        }
        return true;
    }
}
