package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.CoffinBlock;
import com.kadamitas.warlockery.block.CrystalBallBlock;
import com.kadamitas.warlockery.entity.guardian.BrambleColossusEntity;
import com.kadamitas.warlockery.entity.infernal.ImpEntity;
import com.kadamitas.warlockery.item.divination.ScryingEye;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

public final class SympatheticVialItem extends Item {
    public SympatheticVialItem(final Properties properties) {
        super(properties.stacksTo(16));
    }

    @Override
    public InteractionResult interactLivingEntity(
        final ItemStack stack, final Player player, final LivingEntity target, final InteractionHand hand
    ) {
        if (!target.isAlive() || target instanceof ImpEntity || target instanceof BrambleColossusEntity) {
            return InteractionResult.PASS;
        }
        if (player.level() instanceof ServerLevel level) {
            if (target instanceof ServerPlayer other && player != other
                && (!allowed(level, player, other) || level.getRandom().nextDouble() >= DollRules.sampleChance(
                    player.getYHeadRot(), other.getYHeadRot(), player.isShiftKeyDown(), player.isInvisible()))) {
                player.sendOverlayMessage(Component.translatable("message.warlockery.sympathetic_vial.failed"));
                other.sendSystemMessage(Component.translatable("message.warlockery.sympathetic_vial.discovered"));
                return InteractionResult.FAIL;
            }
            collect(stack, player, SympatheticBinding.from(target));
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean allowed(final ServerLevel level, final Player player, final ServerPlayer target) {
        return player == target || ((!Boolean.getBoolean("warlockery.restrictTaglockCollectionOnNonPVPServers")
            || level.isPvpAllowed()) && (!Boolean.getBoolean("warlockery.restrictTaglockCollectionForOPs")
            || !level.getServer().getPlayerList().isOp(target.nameAndId())));
    }

    @Override
    public int getUseDuration(final ItemStack stack, final LivingEntity user) {
        return ScryingEye.DURATION;
    }

    @Override
    public void onUseTick(final Level level, final LivingEntity user, final ItemStack stack, final int remaining) {
        if (!(user instanceof ServerPlayer player)) return;
        final var sample = SympatheticBinding.read(stack).orElse(null);
        final var target = sample == null ? null : ScryingEye.vialTarget(player, sample);
        // As in Witchery, refresh the full tracking check once a second. Loss of the target cancels immediately.
        if (player.getCamera() != player || player.containerMenu != player.inventoryMenu || player.hurtTime > 0
                || target == null || remaining % 20 == 0 && !ScryingEye.tracked(player, target)) {
            player.stopUsingItem();
        }
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        if (context.getPlayer() != null
                && context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof CrystalBallBlock) {
            return CrystalBallBlock.scry(context.getPlayer(), context.getHand(), context.getItemInHand(), context.getClickedPos());
        }
        return context.getPlayer() != null
            && sampleBed(context.getPlayer(), context.getItemInHand(), context.getClickedPos())
            ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    public static boolean sampleBed(final Player player, final ItemStack stack, final BlockPos pos) {
        if (!(stack.getItem() instanceof SympatheticVialItem)) return false;
        final var state = player.level().getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock || state.getBlock() instanceof CoffinBlock)) return false;
        if (!(player.level() instanceof ServerLevel level) || player.isSpectator()) return true;
        if (player.isShiftKeyDown()) {
            collect(stack, player, SympatheticBinding.from(player));
            return true;
        }
        final BlockPos head = bedHead(state, pos);
        final var owners = level.getServer().getPlayerList().getPlayers().stream()
            .filter(owner -> ownsBed(owner, level, head) && allowed(level, player, owner))
            .sorted(Comparator.comparing(owner -> owner.nameAndId().name())).toList();
        if (owners.isEmpty()) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.sympathetic_vial.bed_unclaimed"));
            return true;
        }
        final var current = SympatheticBinding.read(stack);
        final int index = current.map(binding -> owners.stream().filter(binding::targets).findFirst()
            .map(owners::indexOf).orElse(-1)).orElse(-1);
        collect(stack, player, SympatheticBinding.from(owners.get((index + 1) % owners.size())));
        return true;
    }

    @Override
    public boolean isFoil(final ItemStack stack) {
        return SympatheticBinding.read(stack).isPresent() || super.isFoil(stack);
    }

    static boolean ownsBed(final ServerPlayer player, final ServerLevel level, final BlockPos bedHead) {
        final ServerPlayer.RespawnConfig config = player.getRespawnConfig();
        return config != null
            && config.respawnData().dimension().equals(level.dimension())
            && config.respawnData().pos().equals(bedHead);
    }

    private static BlockPos bedHead(final BlockState state, final BlockPos clicked) {
        if (state.getBlock() instanceof CoffinBlock) return CoffinBlock.headPosition(state, clicked);
        return state.getValue(BedBlock.PART) == BedPart.HEAD ? clicked : clicked.relative(state.getValue(BedBlock.FACING));
    }

    /** Fill just one vial, even when a collecting device receives a stack of empty ones. */
    public static void collect(final ItemStack stack, final Player player, final SympatheticBinding binding) {
        final ItemStack sample = stack.getCount() > 1 ? stack.split(1) : stack;
        binding.write(sample);
        sample.set(DataComponents.LORE, new ItemLore(List.of(
            Component.translatable("tooltip.warlockery.sympathetic_vial.bound", binding.targetName())
        )));
        if (sample != stack && !player.getInventory().add(sample)) player.drop(sample, false, net.minecraft.util.Prediction.SERVER_ONLY);
        player.sendOverlayMessage(Component.translatable("message.warlockery.sympathetic_vial.bound", binding.targetName()));
    }
}
