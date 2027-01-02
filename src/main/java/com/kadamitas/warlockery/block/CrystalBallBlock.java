package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.item.SympatheticVialItem;
import com.kadamitas.warlockery.item.UtilityDecision;
import com.kadamitas.warlockery.item.WaystoneItem;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.item.divination.DivinationRules;
import com.kadamitas.warlockery.item.divination.Fortunes;
import com.kadamitas.warlockery.item.divination.ScryingEye;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class CrystalBallBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.or(
        Block.box(3.0, 0.0, 3.0, 13.0, 3.0, 13.0),
        Block.box(5.0, 3.0, 5.0, 11.0, 6.0, 11.0),
        Block.box(3.0, 6.0, 3.0, 13.0, 14.0, 13.0)
    );

    public CrystalBallBlock(final BlockBehaviour.Properties properties) {
        super(properties);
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
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (random.nextInt(3) != 0) return;
        // Move the glint around the exposed equator, staggered between adjacent globes.
        final double phase = Math.floorMod(level.getGameTime() + pos.asLong(), 84L) * (2 * Math.PI / 84);
        final double x = Math.cos(phase);
        final double z = Math.sin(phase);
        level.addParticle(
            new DustColorTransitionOptions(0xB8FFFF, 0x8556E8, 0.58F),
            pos.getX() + 0.5 + 0.39 * x, pos.getY() + 0.62 + 0.12 * Math.sin(2 * phase),
            pos.getZ() + 0.5 + 0.39 * z, -0.012 * z, 0.009, 0.012 * x
        );
    }

    @Override
    protected InteractionResult useItemOn(
        final ItemStack stack,
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final InteractionHand hand,
        final BlockHitResult hit
    ) {
        if (player.isSecondaryUseActive() && stack.is(WarlockeryTags.Items.BABA_YAGA_SUMMONERS)) {
            final long time = Math.floorMod(level.getOverworldClockTime(), 24_000L);
            final boolean night = time >= 13_000L && time <= 23_000L;
            final boolean present = level.getEntities(
                (net.minecraft.world.entity.Entity) null,
                new AABB(pos).inflate(32.0),
                entity -> entity.getType() == ModEntities.ALL.get("hedge_crone").get()
            ).stream().findAny().isPresent();
            final UtilityDecision decision = DivinationRules.babaYagaEncounter(true, night, present);
            if (decision.success() && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                ModEntities.ALL.get("hedge_crone").get().spawn(
                    serverLevel, pos.relative(player.getDirection(), 4).above(), EntitySpawnReason.EVENT
                );
                if (!player.hasInfiniteMaterials()) {
                    stack.shrink(1);
                }
            }
            show(player, decision);
            return decision.success() ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        if (stack.getItem() instanceof SympatheticVialItem
                || stack.getItem() instanceof WaystoneItem stone && stone.kind() == WaystoneItem.Kind.POSITION) {
            return scry(player, hand, stack, pos);
        }
        return stack.is(WarlockeryTags.Items.DIVINATION_CATALYSTS)
            ? read(player, pos) : InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final BlockHitResult hit
    ) {
        return read(player, pos);
    }

    public static InteractionResult scry(final Player player, final InteractionHand hand, final ItemStack stack,
                                         final BlockPos pos) {
        // Only the server starts use. Its synced hand flags authorize the client's remote camera.
        if (!(player instanceof ServerPlayer reader) || reader.isUsingItem() || reader.getCamera() != reader
                || reader.containerMenu != reader.inventoryMenu || !reader.isAlive() || reader.isSpectator()) {
            return InteractionResult.SUCCESS;
        }
        final var level = reader.level();
        if (stack.getItem() instanceof SympatheticVialItem) {
            final var sample = SympatheticBinding.read(stack).orElse(null);
            final var subject = sample == null ? null : ScryingEye.vialTarget(reader, sample);
            if (sample == null) {
                reader.sendOverlayMessage(Component.translatable("message.warlockery.divination.missing_vial"));
            } else if (subject == null || !ScryingEye.tracked(reader, subject)) {
                reader.sendOverlayMessage(Component.translatable("message.warlockery.divination.unseen"));
            } else if (!AltarPowerNetwork.consume(level, pos, 500)) {
                reader.sendOverlayMessage(Component.translatable("message.warlockery.divination.no_power"));
            } else {
                reader.startUsingItem(hand);
            }
            return InteractionResult.SUCCESS;
        }
        final var target = WaystoneState.read(stack).orElse(null);
        if (target != null) {
            reader.sendSystemMessage(Component.translatable("message.warlockery.divination.remote_view",
                target.dimension().toString(), target.position().getX(), target.position().getY(), target.position().getZ())
                .withStyle(ChatFormatting.AQUA));
        }
        if (!AltarPowerNetwork.consume(level, pos, 500)) {
            reader.sendOverlayMessage(Component.translatable("message.warlockery.divination.no_power"));
        } else if (target == null || !DivinationRules.inSight(level.dimension().identifier(), reader.position(), target)) {
            reader.sendOverlayMessage(Component.translatable("message.warlockery.divination.out_of_range"));
        } else {
            reader.startUsingItem(hand);
        }
        return InteractionResult.SUCCESS;
    }

    private InteractionResult read(final Player player, final BlockPos pos) {
        if (!(player instanceof ServerPlayer reader)) return InteractionResult.SUCCESS;
        final var level = reader.level();
        // A scheduled block tick survives a save and expires without requiring a block entity.
        if (level.getBlockTicks().hasScheduledTick(pos, this)) {
            reader.sendOverlayMessage(Component.translatable("message.warlockery.divination.recharging"));
            return InteractionResult.FAIL;
        }
        if (!Fortunes.read(reader, pos)) return InteractionResult.FAIL;
        level.scheduleTick(pos, this, 101);
        return InteractionResult.SUCCESS;
    }

    private static void show(final Player player, final UtilityDecision decision) {
        if (!player.level().isClientSide()) {
            player.sendOverlayMessage(Component.translatable(decision.messageKey("divination"))
                .withStyle(decision.success() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
    }
}
