package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.entity.guardian.EldritchWatcherEntity;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class AlluringSkullBlock extends Block {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final int LURE_INTERVAL = 100;
    private static final int LURE_RADIUS = 64;
    private static final VoxelShape SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 12.0, 13.0);

    public AlluringSkullBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(ACTIVE, false));
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (state.getValue(ACTIVE) && random.nextInt(3) == 0) {
            final double eye = random.nextBoolean() ? 5.86 : 10.14;
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + eye / 16.0,
                pos.getY() + 7.28 / 16.0, pos.getZ() + 0.20, 0.0, 0.012, -0.01);
        }
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    @Override
    protected VoxelShape getShape(
        final BlockState state,
        final BlockGetter level,
        final BlockPos pos,
        final CollisionContext context
    ) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useItemOn(
        final ItemStack itemStack,
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final InteractionHand hand,
        final BlockHitResult hitResult
    ) {
        final boolean activator = itemStack.is(WarlockeryTags.Items.ALLURING_SKULL_ACTIVATORS);
        if (level.isClientSide()) {
            return activator ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        if (!activator) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.alluring_skull.wrong_focus")
                .withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        final boolean active = !state.getValue(ACTIVE);
        if (!active && !player.isSecondaryUseActive()) {
            if (!level.mayInteract(player, pos)) return InteractionResult.FAIL;
            if (level.removeBlock(pos, false)) Block.popResource(level, pos, new ItemStack(this));
            return InteractionResult.SUCCESS;
        }
        level.setBlockAndUpdate(pos, state.setValue(ACTIVE, active));
        if (active) {
            level.scheduleTick(pos, this, LURE_INTERVAL);
        }
        level.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 0.8F, active ? 1.2F : 0.7F);
        show(player, active, true);
        return InteractionResult.SUCCESS;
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
            show(player, state.getValue(ACTIVE), false);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void tick(
        final BlockState state,
        final ServerLevel level,
        final BlockPos pos,
        final RandomSource random
    ) {
        if (!state.getValue(ACTIVE)) {
            return;
        }
        final var targets = level.getEntitiesOfClass(Mob.class, lureBounds(pos, (int) ((level.getGameTime() / LURE_INTERVAL) & 7L)), mob ->
            mob.isAlive() && (mob.typeHolder().is(net.minecraft.tags.EntityTypeTags.UNDEAD)
                || mob.typeHolder().is(WarlockeryTags.EntityTypes.ALLURING_SKULL_TARGETS))
        );
        targets.forEach(mob -> {
            if (mob instanceof EldritchWatcherEntity watcher) {
                watcher.acceptExternalLure(level, pos);
                return;
            }
            mob.getNavigation().moveTo(
                pos.getX() + 0.5,
                pos.getY() + 0.25,
                pos.getZ() + 0.5,
                1.0
            );
        });
        if (!targets.isEmpty()) {
            level.sendParticles(
                ParticleTypes.SOUL,
                pos.getX() + 0.5,
                pos.getY() + 0.8,
                pos.getZ() + 0.5,
                Math.min(12, targets.size() * 2),
                0.3,
                0.25,
                0.3,
                0.01
            );
        }
        level.scheduleTick(pos, this, LURE_INTERVAL);
    }

    static AABB lureBounds(final BlockPos pos, final int sector) {
        final int dx = switch (sector) {
            case 0, 2, 5, 7 -> LURE_RADIUS;
            default -> -LURE_RADIUS;
        };
        final int dz = switch (sector) {
            case 0, 1, 4, 7 -> -LURE_RADIUS;
            default -> LURE_RADIUS;
        };
        return new AABB(pos.getX(), pos.getY() + (sector < 4 ? -10 : 1), pos.getZ(),
            pos.getX() + dx, pos.getY() + (sector < 4 ? 0 : 10), pos.getZ() + dz);
    }

    private static void show(final Player player, final boolean active, final boolean changed) {
        final String key = changed
            ? active ? "message.warlockery.alluring_skull.enabled" : "message.warlockery.alluring_skull.disabled"
            : active ? "message.warlockery.alluring_skull.active" : "message.warlockery.alluring_skull.inactive";
        player.sendOverlayMessage(Component.translatable(key)
            .withStyle(active ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
    }
}
