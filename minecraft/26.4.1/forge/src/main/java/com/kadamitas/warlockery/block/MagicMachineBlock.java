package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.brew.BrewItem;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.brew.KettleBrewing;
import com.kadamitas.warlockery.brew.custom.CauldronBatch;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.context.UseOnContext;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

public class MagicMachineBlock extends BaseEntityBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public MagicMachineBlock(final BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    protected RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new MagicMachineBlockEntity(pos, state);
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
        if (!(level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine)) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        final boolean cauldron = "cauldron".equals(machine.machineKind());
        final boolean kettle = "kettle".equals(machine.machineKind());
        // Falling through to a generic tank would discard the paid ingredients as plain colored water.
        if (!cauldron && CauldronBatch.isBrewBucket(itemStack)) return InteractionResult.FAIL;
        if ((cauldron || kettle) && itemStack.getItem() instanceof BrewItem brew && brew.kind() == BrewKind.ENDLESS_WATER
            && CustomBrewRuntime.read(itemStack).isEmpty()) {
            return brew.useOn(new UseOnContext(player, hand, hitResult));
        }
        if (kettle && itemStack.is(Items.GLASS_BOTTLE)) {
            if (level.isClientSide()) return InteractionResult.SUCCESS;
            if (level instanceof ServerLevel server && player instanceof ServerPlayer brewer) {
                final ItemStack result = KettleBrewing.draw(server, machine, brewer);
                if (!result.isEmpty()) {
                    player.setItemInHand(hand, ItemUtils.createFilledResult(itemStack, player, result));
                    return InteractionResult.SUCCESS_SERVER;
                }
            }
        }
        if (cauldron) {
            if (CauldronBatch.isBrewBucket(itemStack) || itemStack.is(Items.BUCKET) && machine.hasMixedBrew()) {
                if (level.isClientSide()) return InteractionResult.SUCCESS;
                if (!(player instanceof ServerPlayer brewer)) return InteractionResult.FAIL;
                final ItemStack result = machine.transferBrewBucket(brewer, itemStack);
                if (result.isEmpty()) return InteractionResult.FAIL;
                player.setItemInHand(hand, ItemUtils.createFilledResult(itemStack, player, result));
                return InteractionResult.SUCCESS_SERVER;
            }
            if (itemStack.is(Items.GLASS_BOTTLE)) {
                if (level.isClientSide()) return InteractionResult.SUCCESS;
                if (player instanceof ServerPlayer brewer) {
                    final ItemStack output = machine.bottleBrew(brewer);
                    if (!output.isEmpty()) {
                        // Block use does not apply the held-stack transformation returned by item use.
                        player.setItemInHand(hand, ItemUtils.createFilledResult(itemStack, player, output));
                        return InteractionResult.SUCCESS_SERVER;
                    }
                }
            }
        }
        if ("brazier".equals(machine.machineKind())) {
            return useBrazier(itemStack, level, player, hand, machine);
        }
        if (level.isClientSide()) {
            return itemStack.getItem() instanceof BucketItem || itemStack.is(Items.BUCKET)
                ? InteractionResult.SUCCESS
                : InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        return machine.getCapability(ForgeCapabilities.FLUID_HANDLER, hitResult.getDirection())
            .map(handler -> {
                final InteractionResult result = transferBucket(itemStack, handler, player, hand);
                if (result.consumesAction() && "kettle".equals(machine.machineKind())) {
                    machine.claimKettleBrewer(player);
                }
                return result;
            })
            .orElse(InteractionResult.TRY_WITH_EMPTY_HAND);
    }

    private static InteractionResult useBrazier(
        final ItemStack stack,
        final Level level,
        final Player player,
        final InteractionHand hand,
        final MagicMachineBlockEntity machine
    ) {
        final boolean waterBottle = isWaterBottle(stack);
        if (!stack.is(WarlockeryTags.Items.BRAZIER_IGNITERS)
            && !stack.is(Items.WATER_BUCKET)
            && !waterBottle) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (stack.is(Items.WATER_BUCKET) || waterBottle) {
            final int cleared = machine.extinguishBrazier();
            if (cleared < 0) {
                return InteractionResult.FAIL;
            }
            player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable(
                "message.warlockery.brazier.extinguished",
                cleared
            ));
            return InteractionResult.SUCCESS_SERVER.heldItemTransformedTo(new ItemStack(
                waterBottle ? Items.GLASS_BOTTLE : Items.BUCKET
            ));
        }
        if (!machine.igniteBrazier()) {
            return InteractionResult.FAIL;
        }
        if (stack.is(Items.FIRE_CHARGE)) {
            stack.consume(1, player);
        } else if (stack.isDamageableItem()) {
            stack.hurtAndBreak(1, player, hand);
        }
        player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.warlockery.brazier.ignited"));
        return InteractionResult.SUCCESS_SERVER;
    }

    private static boolean isWaterBottle(final ItemStack stack) {
        return stack.is(Items.POTION)
            && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
    }

    private static InteractionResult transferBucket(final ItemStack itemStack, final IFluidHandler handler,
                                                    final Player player, final InteractionHand hand) {
        if (itemStack.getItem() instanceof BucketItem bucket && bucket.getFluid() != net.minecraft.world.level.material.Fluids.EMPTY) {
            final FluidStack fluid = new FluidStack(bucket.getFluid(), FluidType.BUCKET_VOLUME);
            if (handler.fill(fluid, IFluidHandler.FluidAction.SIMULATE) == FluidType.BUCKET_VOLUME) {
                handler.fill(fluid, IFluidHandler.FluidAction.EXECUTE);
                player.setItemInHand(hand, ItemUtils.createFilledResult(itemStack, player, new ItemStack(Items.BUCKET)));
                return InteractionResult.SUCCESS_SERVER;
            }
            return InteractionResult.FAIL;
        }
        if (itemStack.is(Items.BUCKET)) {
            final FluidStack fluid = handler.drain(FluidType.BUCKET_VOLUME, IFluidHandler.FluidAction.SIMULATE);
            if (fluid.getAmount() == FluidType.BUCKET_VOLUME && fluid.getFluid().getBucket() != net.minecraft.references.BlockItemIds.AIR.item()) {
                handler.drain(FluidType.BUCKET_VOLUME, IFluidHandler.FluidAction.EXECUTE);
                final ItemStack filled = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(fluid.getFluid().getBucket()));
                player.setItemInHand(hand, ItemUtils.createFilledResult(itemStack, player, filled));
                return InteractionResult.SUCCESS_SERVER;
            }
            return InteractionResult.FAIL;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    public void onNeighborChange(final BlockState state, final LevelReader level, final BlockPos pos, final BlockPos neighbor) {
        if (level instanceof ServerLevel server && server.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
            machine.neighborOutputChanged(server, neighbor);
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
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
            player.openMenu(machine);
            machine.playOpenSound(level);
            player.awardStat(Stats.INTERACT_WITH_FURNACE);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void animateTick(final BlockState state, final Level level, final BlockPos pos, final RandomSource random) {
        if (!state.getValue(LIT)) {
            return;
        }
        final double x = pos.getX() + 0.5D;
        final double y = pos.getY() + 0.85D;
        final double z = pos.getZ() + 0.5D;
        if (!(level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine)) return;
        final double base = pos.getY();
        switch (machine.machineKind()) {
            case "spinningwheel" -> { /* The moving drive and thread show activity. */ }
            case "kettle" -> {
                level.addParticle(ParticleTypes.WHITE_SMOKE, x + 0.42, base + 0.7, z, 0.012, 0.024, 0);
                level.addParticle(ParticleTypes.BUBBLE_POP, x - 0.06, base + 0.635,
                    z + (random.nextBoolean() ? 0.125 : -0.125), 0, 0.01, 0);
            }
            case "cauldron", "silvervat" -> {
                final boolean vat = "silvervat".equals(machine.machineKind());
                final double surface = base + (vat ? 0.825 : 0.7625);
                final double px = x + (random.nextDouble() - 0.5) * 0.46;
                final double pz = z + (random.nextDouble() - 0.5) * 0.46;
                level.addParticle(ParticleTypes.BUBBLE_POP, px, surface, pz, 0, 0.024, 0);
                if (random.nextBoolean()) {
                    level.addParticle(vat ? ParticleTypes.WHITE_SMOKE : ParticleTypes.WITCH, px, surface, pz, 0, 0.02, 0);
                }
            }
            case "distillery" -> {
                level.addParticle(ParticleTypes.WHITE_SMOKE, x - 0.18, base + 1.0, z + 0.06, 0, 0.018, 0);
            }
            default -> {
                level.addParticle(ParticleTypes.SMOKE, x, y, z, 0, 0.025D, 0);
                if (random.nextBoolean()) {
                    final boolean oven = "alchemical_oven".equals(machine.machineKind());
                    final var facing = oven ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : null;
                    level.addParticle(ParticleTypes.FLAME, x + (oven ? facing.getStepX() * 0.48 : 0),
                        oven ? base + 0.44 : y - 0.1, z + (oven ? facing.getStepZ() * 0.48 : 0), 0, 0.012, 0);
                }
            }
        }
    }

    @Override
    protected boolean hasAnalogOutputSignal(final BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(
        final BlockState state,
        final Level level,
        final BlockPos pos,
        final net.minecraft.core.Direction direction
    ) {
        final BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof MagicMachineBlockEntity machine && "cauldron".equals(machine.machineKind())) {
            return machine.cauldronSignal();
        }
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(entity);
    }

    @Override
    protected void affectNeighborsAfterRemoval(
        final BlockState state,
        final ServerLevel level,
        final BlockPos pos,
        final boolean moved
    ) {
        if (level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
            net.minecraft.world.Containers.dropContents(level, pos, machine);
            machine.dropLegacyOverflow(level, pos);
        }
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
        final Level level,
        final BlockState state,
        final BlockEntityType<T> type
    ) {
        return level.isClientSide()
            ? null
            : createTickerHelper(type, ModBlockEntities.MAGIC_MACHINE.get(), MagicMachineBlockEntity::serverTick);
    }
}
