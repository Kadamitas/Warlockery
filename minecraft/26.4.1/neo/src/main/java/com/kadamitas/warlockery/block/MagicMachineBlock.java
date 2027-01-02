package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.brew.BrewItem;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.brew.KettleBrewing;
import com.kadamitas.warlockery.brew.custom.CauldronBatch;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities.Fluid;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import org.jspecify.annotations.Nullable;

public class MagicMachineBlock extends BaseEntityBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public MagicMachineBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MagicMachineBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useItemOn(
        ItemStack itemStack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult
    ) {
        // NeoForge's ItemAccess requires a nonempty stack. Let the normal
        // empty-hand interaction open the menu on the server instead.
        if (itemStack.isEmpty()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        if (level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
            boolean cauldron = "cauldron".equals(machine.machineKind());
            boolean kettle = "kettle".equals(machine.machineKind());
            if (!cauldron && CauldronBatch.isBrewBucket(itemStack)) {
                return InteractionResult.FAIL;
            }

            if ((cauldron || kettle)
                && itemStack.getItem() instanceof BrewItem brew
                && brew.kind() == BrewKind.ENDLESS_WATER
                && CustomBrewRuntime.read(itemStack).isEmpty()) {
                return brew.useOn(new UseOnContext(player, hand, hitResult));
            }

            if (kettle && itemStack.is(Items.GLASS_BOTTLE)) {
                if (level.isClientSide()) {
                    return InteractionResult.SUCCESS;
                }

                if (level instanceof ServerLevel server && player instanceof ServerPlayer brewer) {
                    ItemStack result = KettleBrewing.draw(server, machine, brewer);
                    if (!result.isEmpty()) {
                        player.setItemInHand(hand, ItemUtils.createFilledResult(itemStack, player, result));
                        return InteractionResult.SUCCESS_SERVER;
                    }
                }
            }

            if (cauldron) {
                if (CauldronBatch.isBrewBucket(itemStack) || itemStack.is(Items.BUCKET) && machine.hasMixedBrew()) {
                    if (level.isClientSide()) {
                        return InteractionResult.SUCCESS;
                    }

                    if (player instanceof ServerPlayer brewer) {
                        ItemStack result = machine.transferBrewBucket(brewer, itemStack);
                        if (result.isEmpty()) {
                            return InteractionResult.FAIL;
                        }

                        player.setItemInHand(hand, ItemUtils.createFilledResult(itemStack, player, result));
                        return InteractionResult.SUCCESS_SERVER;
                    } else {
                        return InteractionResult.FAIL;
                    }
                }

                if (itemStack.is(Items.GLASS_BOTTLE)) {
                    if (level.isClientSide()) {
                        return InteractionResult.SUCCESS;
                    }

                    if (player instanceof ServerPlayer brewer) {
                        ItemStack output = machine.bottleBrew(brewer);
                        if (!output.isEmpty()) {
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
                return ItemAccess.forStack(itemStack).oneByOne().getCapability(Fluid.ITEM) != null
                    ? InteractionResult.SUCCESS
                    : InteractionResult.TRY_WITH_EMPTY_HAND;
            }

            boolean transferred = FluidUtil.interactWithFluidHandler(player, hand, level, pos, hitResult.getDirection(), null);
            if (transferred && "kettle".equals(machine.machineKind())) {
                machine.claimKettleBrewer(player);
            }

            return transferred ? InteractionResult.SUCCESS_SERVER : InteractionResult.TRY_WITH_EMPTY_HAND;
        } else {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
    }

    private static InteractionResult useBrazier(ItemStack stack, Level level, Player player, InteractionHand hand, MagicMachineBlockEntity machine) {
        boolean waterBottle = isWaterBottle(stack);
        if (!stack.is(com.kadamitas.warlockery.registry.WarlockeryTags.Items.BRAZIER_IGNITERS) && !stack.is(Items.WATER_BUCKET) && !waterBottle) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        if (stack.is(Items.WATER_BUCKET) || waterBottle) {
            int cleared = machine.extinguishBrazier();
            if (cleared < 0) {
                return InteractionResult.FAIL;
            }

            player.sendOverlayMessage(Component.translatable("message.warlockery.brazier.extinguished", cleared));
            return InteractionResult.SUCCESS_SERVER.heldItemTransformedTo(new ItemStack(waterBottle ? Items.GLASS_BOTTLE : Items.BUCKET));
        } else {
            if (!machine.igniteBrazier()) {
                return InteractionResult.FAIL;
            }

            if (stack.is(Items.FIRE_CHARGE)) {
                stack.consume(1, player);
            } else if (stack.isDamageableItem()) {
                stack.hurtAndBreak(1, player, hand);
            }

            player.sendOverlayMessage(Component.translatable("message.warlockery.brazier.ignited"));
            return InteractionResult.SUCCESS_SERVER;
        }
    }

    private static boolean isWaterBottle(ItemStack stack) {
        return stack.is(Items.POTION) && stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER);
    }

    @Override
    public boolean handlesAnalogSignal(final BlockState state, final LevelReader level, final BlockPos pos,
                                       final Direction side, final boolean indirect) {
        return !indirect && side.getAxis().isHorizontal()
            && state.is(com.kadamitas.warlockery.registry.ModBlocks.ALL.get("silvervat").get());
    }

    @Override
    protected void neighborChanged(final BlockState state, final Level level, final BlockPos pos, final Block neighbor,
                                   final net.minecraft.world.level.redstone.@Nullable Orientation orientation, final boolean moved) {
        super.neighborChanged(state, level, pos, neighbor, orientation, moved);
        if (level instanceof ServerLevel server && server.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
            machine.neighborOutputChanged(server);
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
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT)) {
            double x = pos.getX() + 0.5;
            double y = pos.getY() + 0.85;
            double z = pos.getZ() + 0.5;
            if (level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
                double baseY = pos.getY();
                switch (machine.machineKind()) {
                    case "spinningwheel":
                        break;
                    case "kettle":
                        level.addParticle(ParticleTypes.WHITE_SMOKE, x + 0.42, baseY + 0.7, z, 0.012, 0.024, 0.0);
                        level.addParticle(ParticleTypes.BUBBLE_POP, x - 0.06, baseY + 0.635, z + (random.nextBoolean() ? 0.125 : -0.125), 0.0, 0.01, 0.0);
                        break;
                    case "cauldron":
                    case "silvervat":
                        boolean vat = "silvervat".equals(machine.machineKind());
                        double surface = baseY + (vat ? 0.825 : 0.7625);
                        double px = x + (random.nextDouble() - 0.5) * 0.46;
                        double pz = z + (random.nextDouble() - 0.5) * 0.46;
                        level.addParticle(ParticleTypes.BUBBLE_POP, px, surface, pz, 0.0, 0.024, 0.0);
                        if (random.nextBoolean()) {
                            level.addParticle(vat ? ParticleTypes.WHITE_SMOKE : ParticleTypes.WITCH, px, surface, pz, 0.0, 0.02, 0.0);
                        }
                        break;
                    case "distillery":
                        level.addParticle(ParticleTypes.WHITE_SMOKE, x - 0.18, baseY + 1.0, z + 0.06, 0.0, 0.018, 0.0);
                        break;
                    default:
                        level.addParticle(ParticleTypes.SMOKE, x, y, z, 0.0, 0.025, 0.0);
                        if (random.nextBoolean()) {
                            boolean oven = "alchemical_oven".equals(machine.machineKind());
                            Direction facing = oven ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : null;
                            level.addParticle(
                                ParticleTypes.FLAME,
                                x + (oven ? facing.getStepX() * 0.48 : 0.0),
                                oven ? baseY + 0.44 : y - 0.1,
                                z + (oven ? facing.getStepZ() * 0.48 : 0.0),
                                0.0,
                                0.012,
                                0.0
                            );
                        }
                }
            }
        }
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity instanceof MagicMachineBlockEntity machine && "cauldron".equals(machine.machineKind())
            ? machine.cauldronSignal()
            : AbstractContainerMenu.getRedstoneSignalFromBlockEntity(entity);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        if (level.getBlockEntity(pos) instanceof MagicMachineBlockEntity machine) {
            Containers.dropContents(level, pos, machine);
            machine.dropLegacyOverflow(level, pos);
        }

        super.affectNeighborsAfterRemoval(state, level, pos, moved);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide()
            ? null
            : createTickerHelper(type, (BlockEntityType<MagicMachineBlockEntity>)ModBlockEntities.MAGIC_MACHINE.get(), MagicMachineBlockEntity::serverTick);
    }
}
