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
import net.minecraft.core.registries.BuiltInRegistries;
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
    private final KettleBottleRolls rolls = new KettleBottleRolls();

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
        if (!bottleable(result)) return;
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

    private static boolean bottleable(final ItemStack stack) {
        return stack.getItem() instanceof BrewItem
            || stack.getItem() instanceof com.kadamitas.warlockery.item.InfernalAnimusItem
            || stack.is(ModItems.ALL.get("ingredient_mysticunguent").get())
            || stack.is(ModItems.ALL.get("ingredient_redstone_soup").get())
            || stack.is(ModItems.ALL.get("ingredient_infusion_base").get())
            || stack.is(ModItems.ALL.get("ingredient_brew_congealed_spirit").get())
            || stack.is(ModItems.ALL.get("ingredient_flying_ointment").get())
            || stack.is(ModItems.ALL.get("ingredient_happenstance_oil").get())
            || stack.is(ModItems.ALL.get("ingredient_ghost_of_the_light").get())
            || stack.is(ModItems.ALL.get("ingredient_soul_of_the_world").get())
            || stack.is(ModItems.ALL.get("ingredient_spirit_of_the_veil").get());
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
            || !bottleable(kettle.getItem(slot))) return ItemStack.EMPTY;
        final ItemStack stored = kettle.getItem(slot);
        if (stored.getItem() instanceof BrewItem || stored.is(ModItems.ALL.get("ingredient_infusion_base").get())) {
            final var chance = chances(player, stored.getItem() instanceof BrewItem brew ? brew.kind() : null);
            final int adjustment = kettle.kettleBrewing().rolls.collect(stored.getCount(), chance.first(), chance.second());
            if (adjustment < 0) stored.shrink(-adjustment);
            if (adjustment > 0) addBonus(level, kettle, stored, adjustment);
            kettle.kettleBrewing().rolls.afterBatch(stored.getCount() - 1);
        }
        final ItemStack result = kettle.removeItem(slot, 1);
        level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.7F, 1.0F);
        return result;
    }

    private record Chance(int first, int second) {}

    private static Chance chances(final @org.jspecify.annotations.Nullable ServerPlayer brewer,
                                  final @org.jspecify.annotations.Nullable BrewKind kind) {
        if (brewer == null || !brewer.isAlive()) return new Chance(0, 0);
        final ItemStack hat = brewer.getItemBySlot(EquipmentSlot.HEAD);
        final ItemStack robe = brewer.getItemBySlot(EquipmentSlot.CHEST);
        final boolean crone = hat.is(ModItems.ALL.get("hedge_crones_hat").get());
        final int hatChance = crone ? 25 : hat.is(ModItems.ALL.get("warlockhat").get()) ? 35 : 0;
        final int toad = EntityPresence.hasActiveFamiliar(brewer, ModEntities.ALL.get("toad").get()) ? 5 : 0;
        final String robes = kind == BrewKind.RAISING ? "necromancerrobe" : "warlockrobe";
        return new Chance(hatChance + toad + (robe.is(ModItems.ALL.get(robes).get()) ? 35 : 0), crone ? 25 + toad : 0);
    }

    /** Menu and hopper collections keep the brewer's award. A hand draw substitutes the collector on the same roll. */
    public static void award(final ServerLevel level, final MagicMachineBlockEntity kettle, final List<ItemStack> outputs) {
        final ServerPlayer brewer = kettle.kettleBrewer(level);
        for (int index = 0; index < outputs.size(); index++) {
            final ItemStack output = outputs.get(index);
            final ItemStack stored = kettle.getItem(kettle.machineProfile().outputStart() + index);
            final var ledger = kettle.kettleBrewing().rolls;
            if (index == 0) ledger.reconcile(stored.getCount() - output.getCount());
            if (BrewFactory.supportsLegacy(BuiltInRegistries.ITEM.getKey(output.getItem()).getPath())) continue;
            final BrewKind kind = output.getItem() instanceof BrewItem brew ? brew.kind() : null;
            if (kind == null && !output.is(ModItems.ALL.get("ingredient_infusion_base").get())
                || kind == BrewKind.INFECTION || kind == BrewKind.FLOWING_SPIRIT || output.getMaxStackSize() < 2) continue;
            final var chance = chances(brewer, kind);
            // Infused Brew Base uses the same equipment rolls as a finished brew.
            for (int bottle = 0; bottle < output.getCount(); bottle++) {
                final int roll = level.getRandom().nextInt(10_000);
                final int extra = KettleBottleRolls.copies(roll, chance.first(), chance.second());
                final boolean fits = stored.getCount() + extra <= stored.getMaxStackSize();
                if (extra > 0) addBonus(level, kettle, stored, extra);
                if (index == 0 && fits) ledger.record(roll, extra);
            }
            if (index == 0) ledger.afterBatch(stored.getCount());
        }
    }

    private static void addBonus(final ServerLevel level, final MagicMachineBlockEntity kettle, final ItemStack stored,
                                 final int extra) {
        final int room = Math.max(0, stored.getMaxStackSize() - stored.getCount());
        stored.grow(Math.min(room, extra));
        if (extra > room) {
            final BlockPos pos = kettle.getBlockPos();
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                stored.copyWithCount(extra - room));
        }
    }

    public void load(final ValueInput input) {
        rolls.load(input.getIntArray("KettleBottleRolls").orElse(new int[0]));
        glass = input.read("KettleBottles", ItemStack.CODEC)
            .filter(stack -> stack.is(Items.GLASS_BOTTLE)).orElse(ItemStack.EMPTY);
    }

    public void save(final ValueOutput output) {
        if (!rolls.isEmpty()) output.putIntArray("KettleBottleRolls", rolls.save());
        if (!glass.isEmpty()) output.store("KettleBottles", ItemStack.CODEC, glass);
    }

    public void release(final ServerLevel level, final BlockPos pos) {
        if (!glass.isEmpty()) Block.popResource(level, pos, glass);
        glass = ItemStack.EMPTY;
    }
}
