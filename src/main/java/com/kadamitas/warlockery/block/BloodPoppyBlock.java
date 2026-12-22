package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.BloodPoppyBlockEntity;
import com.kadamitas.warlockery.item.ResourceCompatibilityTags;
import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public final class BloodPoppyBlock extends BushBlock implements EntityBlock {
    public BloodPoppyBlock(final BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new BloodPoppyBlockEntity(pos, state);
    }

    @Override
    protected void entityInside(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Entity entity,
        final InsideBlockEffectApplier effectApplier,
        final boolean isPrecise
    ) {
        if (level instanceof ServerLevel && entity instanceof Player player
            && level.getBlockEntity(pos) instanceof BloodPoppyBlockEntity flower) {
            flower.recordVisit(player);
        }
    }

    @Override
    protected InteractionResult useItemOn(
        final ItemStack stack,
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final Player player,
        final InteractionHand hand,
        final BlockHitResult hitResult
    ) {
        if (!stack.is(ModItems.ALL.get("sympathetic_vial").get())) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        if (!(serverLevel.getBlockEntity(pos) instanceof BloodPoppyBlockEntity flower)) {
            return InteractionResult.FAIL;
        }
        final Player target = flower.sample(serverLevel);
        if (target == null) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.blood_poppy.missing_sample"));
            return InteractionResult.FAIL;
        }
        SympatheticBinding.from(target).write(stack);
        flower.clearSample();
        stack.set(DataComponents.LORE, new ItemLore(java.util.List.of(
            Component.translatable("tooltip.warlockery.blood_poppy.sample", target.getDisplayName())
        )));
        player.sendOverlayMessage(Component.translatable(
            "message.warlockery.blood_poppy.collected",
            target.getDisplayName()
        ));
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
            final boolean ready = level instanceof ServerLevel serverLevel
                && level.getBlockEntity(pos) instanceof BloodPoppyBlockEntity flower
                && flower.sample(serverLevel) != null;
            player.sendOverlayMessage(Component.translatable(ready
                ? "message.warlockery.blood_poppy.ready"
                : "message.warlockery.blood_poppy.missing_sample"));
        }
        return InteractionResult.SUCCESS;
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
        if (destroyedWith.is(ResourceCompatibilityTags.Items.SAFE_MAGICAL_PLANT_TOOLS)) {
            super.playerDestroy(level, player, pos, state, blockEntity, destroyedWith);
            return;
        }
        player.causeFoodExhaustion(0.05F);
        {
            player.hurtServer(serverLevel, player.damageSources().sweetBerryBush(), 2.0F);
            player.sendOverlayMessage(Component.translatable("message.warlockery.blood_poppy.unsafe_harvest"));
        }
    }
}
