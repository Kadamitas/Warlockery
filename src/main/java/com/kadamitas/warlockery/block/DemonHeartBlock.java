package com.kadamitas.warlockery.block;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class DemonHeartBlock extends Block {
    private static final int DURATION = 2_400;

    public DemonHeartBlock(final BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        // A stronger beat followed by a short echo. Follow the two chambers, then rest.
        final int phase = Math.floorMod(level.getGameTime() + pos.asLong(), 28);
        if (phase >= 13 || (phase >= 5 && phase < 8)) return;
        final boolean first = phase < 5;
        final var glow = first ? new DustColorTransitionOptions(0xFF705A, 0xB01542, 0.68F)
            : new DustColorTransitionOptions(0x8CFFFB, 0x2354C9, 0.48F);
        final double x = pos.getX() + (first ? 0.35 : 0.59);
        final double y = pos.getY() + (first ? 0.56 : 0.58);
        for (int side = -1; side <= 1; side += 2) {
            level.addParticle(glow, x, y, pos.getZ() + 0.5 + side * 0.26, 0, 0.004, side * 0.018);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final BlockHitResult hitResult
    ) {
        if (!level.isClientSide()) {
            effects().forEach(player::addEffect);
            player.igniteForSeconds(8.0F);
            level.removeBlock(pos, false);
            player.sendOverlayMessage(Component.translatable("message.warlockery.demon_heart.consumed"));
        }
        return InteractionResult.SUCCESS;
    }

    public static List<MobEffectInstance> effects() {
        return List.of(
            new MobEffectInstance(MobEffects.HUNGER, DURATION, 1),
            new MobEffectInstance(MobEffects.SPEED, DURATION, 2),
            new MobEffectInstance(MobEffects.HEALTH_BOOST, DURATION, 0),
            new MobEffectInstance(MobEffects.STRENGTH, DURATION, 2),
            new MobEffectInstance(MobEffects.NAUSEA, DURATION, 0),
            new MobEffectInstance(MobEffects.REGENERATION, DURATION, 1),
            new MobEffectInstance(MobEffects.FIRE_RESISTANCE, DURATION, 0)
        );
    }
}
