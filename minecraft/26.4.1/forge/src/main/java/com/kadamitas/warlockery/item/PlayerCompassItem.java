package com.kadamitas.warlockery.item;

import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CompassItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

public final class PlayerCompassItem extends CompassItem {
    public PlayerCompassItem(final Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(
        final ItemStack stack,
        final Player player,
        final LivingEntity target,
        final InteractionHand hand
    ) {
        if (!(target instanceof ServerPlayer tracked)) {
            return InteractionResult.PASS;
        }
        bind(stack, SympatheticBinding.from(tracked));
        point(stack, tracked.level(), tracked);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(
        final ItemStack stack,
        final ServerLevel level,
        final Entity owner,
        final @Nullable EquipmentSlot slot
    ) {
        if (level.getGameTime() % 10L != 2L) return;
        SympatheticBinding.read(stack).ifPresent(binding ->
            point(stack, level, binding.resolve(level.getServer()).filter(LivingEntity::isAlive).orElse(null))
        );
    }

    @Override
    public Component getName(final ItemStack stack) {
        return Component.translatable(getDescriptionId());
    }

    static void bind(final ItemStack stack, final SympatheticBinding binding) {
        binding.write(stack);
        stack.set(DataComponents.LORE, new ItemLore(List.of(
            Component.translatable("tooltip.warlockery.player_compass.bound", binding.targetName())
        )));
        stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.empty(), false));
    }

    private static void point(final ItemStack stack, final ServerLevel level, final @Nullable LivingEntity target) {
        // An empty lodestone target makes the vanilla needle spin. Removing the component
        // instead would silently turn an unavailable subject into a world-spawn reading.
        final boolean reachable = target != null && (target.level() == level
            || SpiritWorldRuntime.isSpiritWorld(level) && target.level().dimension().equals(Level.OVERWORLD));
        final Optional<GlobalPos> bearing = reachable
            ? Optional.of(GlobalPos.of(level.dimension(), target.blockPosition())) : Optional.empty();
        final LodestoneTracker current = stack.get(DataComponents.LODESTONE_TRACKER);
        if (current == null || current.tracked() || !current.target().equals(bearing)) {
            stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(bearing, false));
        }
    }
}
