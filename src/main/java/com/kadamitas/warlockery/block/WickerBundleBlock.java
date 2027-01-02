package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.item.BloodGobletItem;
import com.kadamitas.warlockery.item.BloodGobletState;
import com.kadamitas.warlockery.item.ResourceCompatibilityTags;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.ritual.HuntsmanSummoningStructure;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public final class WickerBundleBlock extends Block {
    public static final BooleanProperty BLOODIED = BooleanProperty.create("bloodied");
    private static final String STORED_BLOODIED = "WarlockeryBloodiedWicker";

    public WickerBundleBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BLOODIED, false));
    }

    @Override
    public int getFireSpreadSpeed(final BlockState state, final BlockGetter level, final BlockPos pos,
                                  final Direction face) {
        return 20;
    }

    @Override
    public int getFlammability(final BlockState state, final BlockGetter level, final BlockPos pos,
                               final Direction face) {
        return 20;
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
        if (stack.is(Items.FLINT_AND_STEEL)) {
            return level instanceof ServerLevel server ? HuntsmanSummoningStructure.igniteEffigy(server, player, pos)
                : InteractionResult.SUCCESS_SERVER;
        }
        final boolean demonic = stack.is(ModItems.ALL.get("ingredient_infernal_blood").get());
        final boolean goblet = stack.getItem() instanceof BloodGobletItem;
        if (!demonic && (!stack.is(ResourceCompatibilityTags.Items.BLOOD_SOURCES) || goblet && !BloodGobletState.isFull(stack))) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable(state.getValue(BLOODIED)
                    ? "message.warlockery.wicker_bundle.bloodied"
                    : "message.warlockery.wicker_bundle.missing_blood"));
            }
            return InteractionResult.FAIL;
        }
        if (state.getValue(BLOODIED)) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.warlockery.wicker_bundle.already_bloodied"));
            }
            return InteractionResult.FAIL;
        }
        if (level instanceof ServerLevel server) {
            final boolean changed = demonic ? stainNearby(server, pos, player)
                : server.setBlockAndUpdate(pos, state.setValue(BLOODIED, true));
            if (!changed) return InteractionResult.FAIL;
            if (goblet) {
                if (!player.hasInfiniteMaterials()) BloodGobletState.setFull(stack, false);
            } else {
                stack.consume(1, player);
            }
            player.sendOverlayMessage(Component.translatable("message.warlockery.wicker_bundle.ready"));
        }
        return InteractionResult.SUCCESS;
    }

    private boolean stainNearby(final ServerLevel level, final BlockPos center, final Player player) {
        int stained = 0;
        // The order matters when more than five bundles compete for one dose.
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    final BlockPos pos = center.offset(x, y, z);
                    if (!level.isLoaded(pos)) continue;
                    final BlockState state = level.getBlockState(pos);
                    if (!state.is(this) || state.getValue(BLOODIED) || !MagicBlockProtection.mayReplace(level, pos, player)) continue;
                    if (level.setBlockAndUpdate(pos, state.setValue(BLOODIED, true)) && ++stained == 5) return true;
                }
            }
        }
        return stained > 0;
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
            player.sendOverlayMessage(Component.translatable(state.getValue(BLOODIED)
                ? "message.warlockery.wicker_bundle.ready"
                : "message.warlockery.wicker_bundle.missing_blood"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(final BlockPlaceContext context) {
        final CompoundTag data = context.getItemInHand()
            .getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .copyTag();
        return defaultBlockState().setValue(BLOODIED, data.getBooleanOr(STORED_BLOODIED, false));
    }

    @Override
    protected List<ItemStack> getDrops(final BlockState state, final LootParams.Builder params) {
        final List<ItemStack> drops = super.getDrops(state, params);
        if (state.getValue(BLOODIED)) {
            drops.forEach(stack -> CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                data -> data.putBoolean(STORED_BLOODIED, true)
            ));
        }
        return drops;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BLOODIED);
    }
}
