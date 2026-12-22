package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.block.entity.DollShelfBlockEntity;
import com.kadamitas.warlockery.registry.ModBlocks;
import java.util.Optional;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CompassItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

public final class ShelfCompassItem extends CompassItem {
    private static final String SIGNAL = "WarlockeryShelfSignal";

    public ShelfCompassItem(final Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(final ItemStack stack, final ServerLevel level, final Entity owner,
                              final @Nullable EquipmentSlot slot) {
        if (level.getRandom().nextInt(20) == 0) scan(stack, level, owner);
    }

    @Override
    public InteractionResult use(final Level level, final Player player, final InteractionHand hand) {
        if (level instanceof ServerLevel server) {
            final ItemStack stack = player.getItemInHand(hand);
            scan(stack, server, player);
            player.sendOverlayMessage(reading(signal(stack)));
        }
        return InteractionResult.SUCCESS;
    }

    private static void scan(final ItemStack stack, final ServerLevel level, final Entity owner) {
        final double distance = DollShelfBlockEntity.nearestHorizontalDistanceSquared(level, owner.getX(), owner.getZ());
        final int band = distance < 64 ? 5 : distance < 256 ? 4 : distance < 1_024 ? 3
            : distance < 4_096 ? 2 : distance < 16_384 ? 1 : 0;
        if (signal(stack) == band) return;
        if (band == 0) clearSignal(stack);
        else CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(SIGNAL, band));
    }

    private static int signal(final ItemStack stack) {
        final var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Math.clamp(data.copyTag().getIntOr(SIGNAL, 0), 0, 5);
    }

    public static void clearSignal(final ItemStack stack) {
        if (stack.has(DataComponents.CUSTOM_DATA)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(SIGNAL));
        }
    }

    private static Component reading(final int band) {
        return band == 0 ? Component.translatable("message.warlockery.shelf_compass.none")
            : Component.translatable("message.warlockery.shelf_compass.range", 256 >> band);
    }

    @Override
    public boolean isBarVisible(final ItemStack stack) {
        return signal(stack) != 0;
    }

    @Override
    public int getBarWidth(final ItemStack stack) {
        return Math.round(signal(stack) * 13.0F / 5.0F);
    }

    @Override
    public int getBarColor(final ItemStack stack) {
        return 0x63D7BE;
    }

    @Override
    public InteractionResult useOn(final UseOnContext context) {
        if (!context.getLevel().getBlockState(context.getClickedPos()).is(ModBlocks.ALL.get("doll_shelf").get())) {
            return InteractionResult.PASS;
        }
        final ItemStack stack = context.getItemInHand();
        stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(
            Optional.of(GlobalPos.of(context.getLevel().dimension(), context.getClickedPos().immutable())),
            false
        ));
        if (context.getPlayer() != null && !context.getLevel().isClientSide()) {
            context.getPlayer().sendSystemMessage(Component.translatable("message.warlockery.shelf_compass.bound"));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public Component getName(final ItemStack stack) {
        final var name = Component.translatable(getDescriptionId());
        final int band = signal(stack);
        return band == 0 ? name : name.append(" · ").append(reading(band));
    }
}
