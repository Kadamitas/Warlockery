package com.kadamitas.warlockery.block.entity;

import com.kadamitas.warlockery.block.AltarBlock;
import com.kadamitas.warlockery.block.AltarNatureRules;
import com.kadamitas.warlockery.crafting.AltarUpgradeResolver;
import com.kadamitas.warlockery.crafting.AltarUpgradeResolver.Modifiers;
import com.kadamitas.warlockery.crafting.AltarUpgradeResolver.UpgradeClass;
import com.kadamitas.warlockery.crafting.AltarRangeIndex;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.ritual.RitualSessionData;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class AltarBlockEntity extends BlockEntity {
    static final int ATTACHMENT_CAPACITY = 4;
    private static final int RECHARGE_INTERVAL = 20;
    private static final int SCAN_INTERVAL = 100;
    private BlockPos corePosition;
    private long lastCycle = Long.MIN_VALUE;
    private long lastScan = Long.MIN_VALUE;
    private AltarNatureRules.Tally nature;
    private AltarGardenScan pendingScan;
    private boolean focused;
    private int enhancementLevel;
    private final Object rangeIndexIdentity = new Object();
    private int power;
    private int escrowed;
    private int capacity;
    private boolean multiblockValid;
    private int connectedBlocks;
    private int environmentalPower;
    private double capacityMultiplier = 1.0;
    private int rechargeMultiplier = 1;
    private int activeUpgradeCount;
    private NonNullList<ItemStack> attachments = NonNullList.withSize(
        ATTACHMENT_CAPACITY,
        ItemStack.EMPTY
    );

    public AltarBlockEntity(final BlockPos pos, final BlockState state) {
        super(ModBlockEntities.ALTAR.get(), pos, state);
        corePosition = pos.immutable();
    }

    // The sixth tile placed by a player determines the center of the garden and the artifact order.
    public void completePlacement() {
        if (!(level instanceof ServerLevel server)) return;
        final var surface = AltarSurface.connected(this);
        if (!AltarSurface.complete(surface)) return;
        for (final var point : surface) {
            if (server.getBlockEntity(point) instanceof AltarBlockEntity part) {
                if (!part.corePosition.equals(worldPosition)) part.invalidateGarden();
                part.corePosition = worldPosition;
                part.publish();
            }
        }
    }

    public static void serverTick(
        final Level level,
        final BlockPos pos,
        final BlockState state,
        final AltarBlockEntity altar
    ) {
        final long now = level.getGameTime();
        if (!(level instanceof ServerLevel server)) return;
        if (altar.pendingScan != null) AltarGardenScan.tick(server, now);
        if (now % RECHARGE_INTERVAL != 0 || altar.lastCycle == now) return;
        final Set<BlockPos> surface = AltarSurface.connected(altar);
        if (surface.isEmpty()) return;
        final boolean valid = AltarSurface.complete(surface);
        // A table straddling an unloaded chunk has not necessarily been broken.
        if (!valid && altar.multiblockValid) {
            for (final var tile : surface) {
                for (final Direction side : Direction.Plane.HORIZONTAL) {
                    if (!server.hasChunkAt(tile.relative(side))) return;
                }
            }
        }
        final List<AltarBlockEntity> parts = new ArrayList<>(surface.size());
        // Generated tables and saves predating shared cores have no agreed owner yet.
        final BlockPos center = valid && surface.contains(altar.corePosition) && surface.stream().allMatch(point ->
            server.getBlockEntity(point) instanceof AltarBlockEntity part && part.corePosition.equals(altar.corePosition))
                ? altar.corePosition : surface.stream().min(BlockPos::compareTo).orElseThrow();
        final var ordered = valid && !center.equals(pos) && server.getBlockEntity(center) instanceof AltarBlockEntity first
            ? AltarSurface.connected(first) : surface;
        for (final BlockPos point : ordered) {
            if (!(server.getBlockEntity(point) instanceof AltarBlockEntity part)) return;
            parts.add(part);
        }
        final AltarBlockEntity core = parts.getFirst();
        final AltarDisplay previous = core.getDisplay();
        final boolean focused = valid && parts.stream().anyMatch(AltarBlockEntity::localRangeFocus);
        final RitualSessionData sessions = RitualSessionData.get(server);
        final int claimed = parts.stream().mapToInt(part -> sessions.escrowedAt(part.worldPosition)).sum();
        // Older saves charged each tile independently. Preserve the highest single balance and
        // back any promises recorded against other tiles without multiplying the new reservoir.
        final int stored = parts.stream().mapToInt(part -> part.power).max().orElse(0);
        for (final AltarBlockEntity part : parts) {
            final BlockPos owner = valid ? core.worldPosition : part.worldPosition;
            final boolean changed = part.multiblockValid != valid || !part.corePosition.equals(owner)
                || part.connectedBlocks != parts.size() || part.focused != focused;
            part.lastCycle = now;
            part.connectedBlocks = parts.size();
            part.multiblockValid = valid;
            if (!part.corePosition.equals(owner)) part.invalidateGarden();
            part.corePosition = owner;
            part.focused = focused;
            if (part.getBlockState().getBlock() instanceof AltarBlock block) {
                block.refreshConnections(server, part.worldPosition, part.getBlockState());
            }
            if (!valid || part != core) part.clearReservoir();
            if (changed) {
                part.registerRangeIndex();
                part.publish();
            }
        }
        if (!valid) return;
        final int previousEscrow = core.escrowed;
        core.escrowed = claimed;
        core.charge(server, parts, stored, now);
        if (previousEscrow != core.escrowed || !previous.equals(core.getDisplay())) core.publish();
    }

    private void clearReservoir() {
        invalidateGarden();
        environmentalPower = 0;
        capacity = 0;
        power = 0;
        escrowed = 0;
        capacityMultiplier = 1.0;
        rechargeMultiplier = 1;
        activeUpgradeCount = 0;
        enhancementLevel = 0;
    }

    private void charge(final ServerLevel server, final List<AltarBlockEntity> parts, final int stored, final long now) {
        if (now < lastScan) invalidateGarden();
        if (pendingScan == null && (nature == null || now - lastScan >= SCAN_INTERVAL)) {
            pendingScan = AltarGardenScan.start(server, this);
            lastScan = now;
        }
        // Preserve saved balances until a new core has measured its garden. A partial sweep
        // must never reduce the reservoir or expose power from an unfinished structure.
        if (nature == null && capacity == 0) {
            power = Math.max(escrowed, stored);
            return;
        }
        final Modifiers modifiers = AltarUpgradeResolver.resolve(parts.stream()
            .flatMap(part -> Stream.concat(
                AltarUpgradeResolver.classes(server.getBlockState(part.worldPosition.above())),
                part.attachmentUpgrades()
            )));
        if (nature != null) environmentalPower = nature.capacity(modifiers.activeClasses().contains(UpgradeClass.PARADOX_EGG));
        capacityMultiplier = modifiers.capacityMultiplier();
        rechargeMultiplier = modifiers.rechargeMultiplier();
        activeUpgradeCount = modifiers.activeClasses().size();
        enhancementLevel = modifiers.activeClasses().contains(UpgradeClass.BRANCH) ? 1 : 0;
        capacity = modifiers.applyCapacity(environmentalPower);
        // A reduced garden must not release energy already held for an active ritual.
        power = Math.max(escrowed, (int) Math.min(capacity, (long) stored + modifiers.applyRecharge(10)));
    }

    /** Every table tile is an access point. Only the core stores or promises power. */
    public AltarBlockEntity powerSource() {
        if (corePosition.equals(worldPosition) || level == null || !level.hasChunkAt(corePosition)) return this;
        return level.getBlockEntity(corePosition) instanceof AltarBlockEntity owner
            && !owner.isRemoved() && owner.corePosition.equals(corePosition) ? owner : this;
    }

    public int getEnhancementLevel() {
        return powerSource().enhancementLevel;
    }

    @Override
    public void setLevel(final Level level) {
        if (this.level instanceof ServerLevel previousLevel && previousLevel != level) {
            invalidateGarden();
            AltarRangeIndex.remove(previousLevel, worldPosition, rangeIndexIdentity);
        }
        super.setLevel(level);
        registerRangeIndex();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        registerRangeIndex();
    }

    private void registerRangeIndex() {
        if (level instanceof ServerLevel serverLevel && !isRemoved()) {
            AltarRangeIndex.update(serverLevel, worldPosition, hasRangeFocus(), rangeIndexIdentity);
        }
    }

    @Override
    public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
        // The block entity is already gone by the time the block notifies its neighbors.
        if (level instanceof ServerLevel serverLevel) {
            drainAttachments().forEach(stack -> Block.popResource(serverLevel, pos, stack));
        }
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    public void setRemoved() {
        invalidateGarden();
        if (level instanceof ServerLevel serverLevel) {
            AltarRangeIndex.remove(serverLevel, worldPosition, rangeIndexIdentity);
        }
        super.setRemoved();
    }

    private void invalidateGarden() {
        pendingScan = null;
        nature = null;
        lastScan = Long.MIN_VALUE;
    }

    boolean acceptsScan(final ServerLevel server, final AltarGardenScan scan, final long now) {
        if (pendingScan != scan) return false;
        if (level != server || !multiblockValid || !worldPosition.equals(corePosition)
            || now < lastScan || now - lastCycle > RECHARGE_INTERVAL || !MachineOwnership.isCurrent(this)) {
            pendingScan = null;
            return false;
        }
        return true;
    }

    void finishScan(final AltarGardenScan scan) {
        if (pendingScan != scan) return;
        nature = scan.result();
        pendingScan = null;
    }

    public boolean consumePower(final int requested) {
        final AltarBlockEntity owner = powerSource();
        if (owner != this) return owner.consumePower(requested);
        if (!multiblockValid || requested < 0 || availablePower() < requested) {
            return false;
        }
        power -= requested;
        publish();
        return true;
    }

    /**
     * Power this altar has promised to a cast that has not finished. It is still physically here, which is why
     * the altar display keeps showing it, but nothing else may spend or promise it.
     */
    public int getEscrowedPower() {
        return powerSource().escrowed;
    }

    /** Power free to be spent or promised right now. */
    public int availablePower() {
        final AltarBlockEntity owner = powerSource();
        return Math.max(0, owner.power - owner.escrowed);
    }

    /**
     * Promises power to a cast about to begin, or refuses. Nothing drains: a cast that never finishes has
     * taken nothing, and a cast that does finish settles the promise then.
     */
    public boolean escrowPower(final int requested) {
        final AltarBlockEntity owner = powerSource();
        if (owner != this) return owner.escrowPower(requested);
        if (!multiblockValid || requested < 0 || availablePower() < requested) {
            return false;
        }
        escrowed += requested;
        publish();
        return true;
    }

    /** Turns a promise into the real drain a finished cast has earned. */
    public void settleEscrow(final int amount) {
        final AltarBlockEntity owner = powerSource();
        if (owner != this) {
            owner.settleEscrow(amount);
            return;
        }
        final int settled = Math.clamp(amount, 0, escrowed);
        escrowed -= settled;
        power = Math.max(0, power - settled);
        publish();
    }

    /** Hands a promise back untouched, for a cast that ended without finishing. */
    public void releaseEscrow(final int amount) {
        final AltarBlockEntity owner = powerSource();
        if (owner != this) {
            owner.releaseEscrow(amount);
            return;
        }
        escrowed = Math.max(0, escrowed - Math.max(0, amount));
        publish();
    }

    /**
     * Brings this altar's promises back in line with what live sessions actually claim.
     *
     * <p>Altars and ritual sessions are saved independently, so a world that stopped between the two writes,
     * or a session dropped on load for an unreadable id, can leave a promise with nobody behind it. Nothing
     * else would ever release it and the altar would look permanently poorer, so the sessions are treated as
     * the authority on what is owed.</p>
     */
    public void reconcileEscrow(final int claimed) {
        final AltarBlockEntity owner = powerSource();
        if (owner != this) {
            owner.reconcileEscrow(claimed);
            return;
        }
        final int corrected = Math.clamp(claimed, 0, power);
        if (corrected != escrowed) {
            escrowed = corrected;
            publish();
        }
    }

    private void publish() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public int receivePower(final int offered) {
        final AltarBlockEntity owner = powerSource();
        if (owner != this) return owner.receivePower(offered);
        if (!multiblockValid || offered <= 0 || power >= capacity) {
            return 0;
        }
        final int accepted = Math.min(offered, capacity - power);
        power += accepted;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        return accepted;
    }

    public int getPower() {
        return powerSource().power;
    }

    public int getCapacity() {
        return powerSource().capacity;
    }

    public boolean isMultiblockValid() {
        final AltarBlockEntity owner = powerSource();
        return multiblockValid && owner.worldPosition.equals(corePosition) && owner.multiblockValid;
    }

    public boolean hasRangeFocus() {
        return focused || localRangeFocus();
    }

    private boolean localRangeFocus() {
        for (ItemStack stack : attachments) {
            if (stack.is(WarlockeryTags.Items.ALTAR_RANGE_FOCI)) {
                return true;
            }
        }
        return false;
    }

    public boolean installRangeFocus(final ItemStack stack) {
        return stack.is(WarlockeryTags.Items.ALTAR_RANGE_FOCI) && installAttachment(stack);
    }

    public ItemStack removeRangeFocus() {
        return IntStream.range(0, attachments.size())
            .filter(slot -> attachments.get(slot).is(WarlockeryTags.Items.ALTAR_RANGE_FOCI))
            .findFirst()
            .stream()
            .mapToObj(this::removeAttachment)
            .findFirst()
            .orElse(ItemStack.EMPTY);
    }

    public boolean supportsAttachment(final ItemStack stack) {
        return stack.is(WarlockeryTags.Items.ALTAR_ATTACHMENTS)
            || stack.is(WarlockeryTags.Items.ALTAR_RANGE_FOCI)
            || AltarUpgradeResolver.classes(stack).findAny().isPresent();
    }

    public boolean installAttachment(final ItemStack stack) {
        if (!supportsAttachment(stack) || conflictsWithInstalledAttachment(stack)) {
            return false;
        }
        for (int slot = 0; slot < attachments.size(); slot++) {
            if (attachments.get(slot).isEmpty()) {
                attachments.set(slot, stack.copyWithCount(1));
                synchronizeAttachments();
                return true;
            }
        }
        return false;
    }

    public ItemStack removeLastAttachment() {
        for (int slot = attachments.size() - 1; slot >= 0; slot--) {
            if (!attachments.get(slot).isEmpty()) {
                return removeAttachment(slot);
            }
        }
        return ItemStack.EMPTY;
    }

    public List<ItemStack> removeAllAttachments() {
        final List<ItemStack> removed = drainAttachments();
        synchronizeAttachments();
        return removed;
    }

    private List<ItemStack> drainAttachments() {
        final List<ItemStack> removed = attachmentStacks();
        attachments.clear();
        return removed;
    }

    public List<ItemStack> attachmentStacks() {
        return attachments.stream()
            .filter(stack -> !stack.isEmpty())
            .map(ItemStack::copy)
            .toList();
    }

    public int attachmentCount() {
        return (int) attachments.stream().filter(stack -> !stack.isEmpty()).count();
    }

    public Stream<UpgradeClass> attachmentUpgrades() {
        return attachments.stream().flatMap(AltarUpgradeResolver::classes);
    }

    ItemStack attachment(final int slot) {
        return attachments.get(slot);
    }

    ItemStack removeAttachment(final int slot) {
        final ItemStack removed = attachments.set(slot, ItemStack.EMPTY);
        synchronizeAttachments();
        return removed;
    }

    private boolean conflictsWithInstalledAttachment(final ItemStack candidate) {
        if (candidate.is(WarlockeryTags.Items.ALTAR_RANGE_FOCI) && hasRangeFocus()) {
            return true;
        }
        final Set<AltarUpgradeResolver.UpgradeFamily> candidateFamilies = AltarUpgradeResolver.classes(candidate)
            .map(UpgradeClass::family)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
        return attachments.stream()
            .filter(stack -> !stack.isEmpty())
            .anyMatch(stack -> stack.is(candidate.getItem())
                || AltarUpgradeResolver.classes(stack).map(UpgradeClass::family).anyMatch(candidateFamilies::contains));
    }

    private void synchronizeAttachments() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            final var positions = AltarSurface.connected(this);
            final var tiles = AltarSurface.complete(positions)
                ? positions.stream().map(serverLevel::getBlockEntity)
                    .filter(AltarBlockEntity.class::isInstance).map(AltarBlockEntity.class::cast).toList()
                : List.of(this);
            final boolean range = tiles.stream().anyMatch(AltarBlockEntity::localRangeFocus);
            for (final AltarBlockEntity tile : tiles) {
                if (tile != this && tile.focused == range) continue;
                tile.focused = range;
                tile.registerRangeIndex();
                tile.publish();
            }
        }
    }

    public AltarDisplay getDisplay() {
        final AltarBlockEntity owner = powerSource();
        if (owner != this) return owner.getDisplay();
        return new AltarDisplay(
            connectedBlocks,
            multiblockValid,
            environmentalPower,
            power,
            capacity,
            capacityMultiplier,
            rechargeMultiplier,
            activeUpgradeCount,
            hasRangeFocus()
        );
    }

    @Override
    protected void loadAdditional(final ValueInput input) {
        super.loadAdditional(input);
        corePosition = BlockPos.of(input.getLongOr("AltarCore", worldPosition.asLong()));
        focused = input.getBooleanOr("AltarFocused", false);
        enhancementLevel = input.getIntOr("EnhancementLevel", 0);
        invalidateGarden();
        lastCycle = Long.MIN_VALUE;
        power = input.getIntOr("Power", 0);
        escrowed = input.getIntOr("Escrowed", 0);
        capacity = input.getIntOr("Capacity", 0);
        multiblockValid = input.getBooleanOr("MultiblockValid", false);
        connectedBlocks = input.getIntOr("ConnectedBlocks", 0);
        environmentalPower = input.getIntOr("EnvironmentalPower", 0);
        capacityMultiplier = input.getDoubleOr("CapacityMultiplier", 1.0);
        rechargeMultiplier = input.getIntOr("RechargeMultiplier", 1);
        activeUpgradeCount = input.getIntOr("ActiveUpgradeCount", 0);
        attachments = NonNullList.withSize(ATTACHMENT_CAPACITY, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, attachments);
        if (attachments.stream().allMatch(ItemStack::isEmpty)) {
            input.read("RangeFocus", ItemStack.CODEC)
                .filter(stack -> !stack.isEmpty())
                .ifPresent(stack -> attachments.set(0, stack));
        }
        if (level instanceof ServerLevel server && !isRemoved() && server.hasChunkAt(worldPosition)
            && server.getBlockEntity(worldPosition) == this) {
            synchronizeAttachments();
        } else {
            registerRangeIndex();
        }
    }

    @Override
    protected void saveAdditional(final ValueOutput output) {
        super.saveAdditional(output);
        output.putLong("AltarCore", corePosition.asLong());
        output.putBoolean("AltarFocused", focused);
        output.putInt("EnhancementLevel", enhancementLevel);
        output.putInt("Power", power);
        output.putInt("Escrowed", escrowed);
        output.putInt("Capacity", capacity);
        output.putBoolean("MultiblockValid", multiblockValid);
        output.putInt("ConnectedBlocks", connectedBlocks);
        output.putInt("EnvironmentalPower", environmentalPower);
        output.putDouble("CapacityMultiplier", capacityMultiplier);
        output.putInt("RechargeMultiplier", rechargeMultiplier);
        output.putInt("ActiveUpgradeCount", activeUpgradeCount);
        ContainerHelper.saveAllItems(output, attachments);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(final net.minecraft.core.HolderGetter.Provider registries) {
        return saveCustomOnly(registries);
    }

    public record AltarDisplay(
        int connectedBlocks,
        boolean valid,
        int environmentalPower,
        int power,
        int capacity,
        double capacityMultiplier,
        int rechargeMultiplier,
        int activeUpgradeCount,
        boolean rangeFocused
    ) {
    }
}
