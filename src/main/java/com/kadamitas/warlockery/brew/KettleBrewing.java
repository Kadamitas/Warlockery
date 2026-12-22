package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.entity.MagicMachineBlockEntity;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.ModItems;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/** The open kettle shares its ingredient and result slots with the menu and hoppers. */
public final class KettleBrewing {
    private ItemStack glass = ItemStack.EMPTY;

    public void tick(final ServerLevel level, final MagicMachineBlockEntity kettle, final boolean filled) {
        final BlockPos pos = kettle.getBlockPos();
        final var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).expandTowards(0, 0.2, 0));
        if (!drops.isEmpty()) {
            drops.sort(Comparator.comparingInt(ItemEntity::getId));
            for (ItemEntity drop : drops) {
                // Only a deliberate toss goes into the kettle. This also excludes ejected results and block drops.
                if (!drop.isAlive() || !(drop.getOwner() instanceof ServerPlayer player)
                    || Math.abs(drop.getX() - pos.getX() - 0.5) > 0.5 || Math.abs(drop.getZ() - pos.getZ() - 0.5) > 0.5
                    || !MagicBlockProtection.accessible(level, pos, player)) continue;
                final ItemStack input = drop.getItem();
                if (input.is(Items.GLASS_BOTTLE)) {
                    if (!glass.isEmpty() && (!ItemStack.isSameItemSameComponents(glass, input)
                        || glass.getCount() + input.getCount() > glass.getMaxStackSize())) continue;
                    if (glass.isEmpty()) glass = input.copy();
                    else glass.grow(input.getCount());
                } else {
                    if (!filled || !insert(kettle, input)) continue;
                    kettle.claimKettleBrewer(player);
                    level.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 1.1,
                        pos.getZ() + 0.5, 5, 0.2, 0.1, 0.2, 0.02);
                }
                drop.discard();
                kettle.setChanged();
            }
        }
        if (glass.isEmpty()) return;
        final int slot = kettle.machineProfile().outputStart();
        final ItemStack result = kettle.getItem(slot);
        if (!(result.getItem() instanceof BrewItem)) return;
        final ItemEntity bottle = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.25,
            pos.getZ() + 0.5, result.copyWithCount(1));
        bottle.setDefaultPickUpDelay();
        if (level.addFreshEntity(bottle)) {
            kettle.removeItem(slot, 1);
            glass.shrink(1);
            kettle.setChanged();
            level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.7F, 1.0F);
        }
    }

    private static boolean insert(final MagicMachineBlockEntity kettle, final ItemStack input) {
        for (int slot = 0; slot < kettle.machineProfile().inputSlots(); slot++) {
            if (!kettle.getItem(slot).isEmpty() || !kettle.canPlaceItem(slot, input)) continue;
            kettle.setItem(slot, input.copy());
            return true;
        }
        return false;
    }

    public static ItemStack draw(final ServerLevel level, final MagicMachineBlockEntity kettle, final ServerPlayer player) {
        final BlockPos pos = kettle.getBlockPos();
        final int slot = kettle.machineProfile().outputStart();
        if (!"kettle".equals(kettle.machineKind()) || !MagicBlockProtection.accessible(level, pos, player)
            || !(kettle.getItem(slot).getItem() instanceof BrewItem)) return ItemStack.EMPTY;
        final ItemStack result = kettle.removeItem(slot, 1);
        level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.7F, 1.0F);
        return result;
    }

    /** Roll exactly once per base bottle when the paid batch completes, regardless of how it is collected. */
    public static void award(final ServerLevel level, final MagicMachineBlockEntity kettle, final List<ItemStack> outputs) {
        final ServerPlayer brewer = kettle.kettleBrewer(level);
        if (brewer == null || !brewer.isAlive()) return;
        final ItemStack hat = brewer.getItemBySlot(EquipmentSlot.HEAD);
        final ItemStack robe = brewer.getItemBySlot(EquipmentSlot.CHEST);
        final boolean crone = hat.is(ModItems.ALL.get("hedge_crones_hat").get());
        final int hatChance = crone ? 25 : hat.is(ModItems.ALL.get("witchhat").get()) ? 35 : 0;
        final int toad = EntityPresence.hasActiveFamiliar(brewer, ModEntities.ALL.get("toad").get()) ? 5 : 0;
        for (int index = 0; index < outputs.size(); index++) {
            final ItemStack output = outputs.get(index);
            final BrewKind kind = output.getItem() instanceof BrewItem brew ? brew.kind() : null;
            if (kind == null && !output.is(ModItems.ALL.get("ingredient_infusion_base").get())
                || kind == BrewKind.INFECTION || kind == BrewKind.FLOWING_SPIRIT || output.getMaxStackSize() < 2) continue;
            final String robes = kind == BrewKind.RAISING ? "necromancerrobe" : "witchrobe";
            final int chance = hatChance + toad + (robe.is(ModItems.ALL.get(robes).get()) ? 35 : 0);
            int extra = 0;
            for (int bottle = 0; bottle < output.getCount(); bottle++) {
                if (chance > 0 && level.getRandom().nextInt(100) < chance) extra++;
                if (crone && level.getRandom().nextInt(100) < 25 + toad) extra++;
            }
            if (extra == 0) continue;
            final ItemStack stored = kettle.getItem(kettle.machineProfile().outputStart() + index);
            final int room = Math.max(0, stored.getMaxStackSize() - stored.getCount());
            stored.grow(Math.min(room, extra));
            if (extra > room) {
                final BlockPos pos = kettle.getBlockPos();
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                    output.copyWithCount(extra - room));
            }
        }
    }

    public void load(final ValueInput input) {
        glass = input.read("KettleBottles", ItemStack.CODEC)
            .filter(stack -> stack.is(Items.GLASS_BOTTLE)).orElse(ItemStack.EMPTY);
    }

    public void save(final ValueOutput output) {
        if (!glass.isEmpty()) output.store("KettleBottles", ItemStack.CODEC, glass);
    }

    public void release(final ServerLevel level, final BlockPos pos) {
        if (!glass.isEmpty()) Block.popResource(level, pos, glass);
        glass = ItemStack.EMPTY;
    }
}
