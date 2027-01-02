package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.ritual.hex.HexKind;
import com.kadamitas.warlockery.ritual.hex.HexState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

public final class DisturbedCottonBlock extends Block {
    public static final BooleanProperty NIGHT = BooleanProperty.create("night");

    public DisturbedCottonBlock(final BlockBehaviour.Properties properties) {
        super(properties.randomTicks());
        registerDefaultState(defaultBlockState().setValue(NIGHT, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NIGHT);
    }

    @Override
    protected void onPlace(
        final BlockState state, final Level level, final BlockPos pos, final BlockState previous, final boolean moving
    ) {
        if (level instanceof ServerLevel server && !previous.is(this)) {
            server.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void randomTick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        // Older plants in saved chunks have no scheduled tick yet.
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) {
            tick(state, level, pos, random);
        }
    }

    @Override
    protected void tick(final BlockState state, final ServerLevel level, final BlockPos pos, final RandomSource random) {
        // Only shared darkness changes the bolls. Personal afflictions are evaluated at harvest.
        final boolean dark = level.isDarkOutside();
        if (state.getValue(NIGHT) != dark) {
            level.setBlock(pos, state.setValue(NIGHT, dark), Block.UPDATE_CLIENTS);
        }
        level.scheduleTick(pos, this, 40 + Math.floorMod(pos.hashCode(), 20));
    }

    @Override
    public void playerDestroy(
        final net.minecraft.server.level.ServerLevel level,
        final net.minecraft.server.level.ServerPlayer player,
        final BlockPos pos,
        final BlockState state,
        final @Nullable BlockEntity blockEntity,
        final ItemStack destroyedWith
    ) {
        final var serverLevel = level;
        if (!level.isClientSide() && qualifies(player, level)) {
            player.awardStat(Stats.BLOCK_MINED.get(this));
            player.causeFoodExhaustion(0.005F);
            popResource(level, pos, new ItemStack(ModItems.ALL.get("ingredient_disturbed_cotton").get()));
            player.sendOverlayMessage(Component.translatable("message.warlockery.disturbed_cotton.harvested"));
            return;
        }
        super.playerDestroy(level, player, pos, state, blockEntity, destroyedWith);
        if (!level.isClientSide()) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.disturbed_cotton.dormant"));
        }
    }

    public static boolean qualifies(final Player player, final Level level) {
        return level.isDarkOutside()
            || HexState.isActive(player, HexKind.WAKING_NIGHTMARE)
            || player.hasEffect(MobEffects.DARKNESS)
            || !level.getEntitiesOfClass(
                Mob.class,
                new AABB(player.blockPosition()).inflate(24.0),
                entity -> entity.typeHolder().is(WarlockeryTags.EntityTypes.NIGHTMARES)
            ).isEmpty();
    }
}
