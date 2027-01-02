package com.kadamitas.warlockery.block.entity;

import static com.kadamitas.warlockery.crafting.MachineProfile.INVENTORY_SIZE;

import com.kadamitas.warlockery.crafting.MachineRecipeDefinition;
import com.kadamitas.warlockery.crafting.KettleBrewerContext;
import com.kadamitas.warlockery.brew.KettleBrewing;
import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.crafting.BrazierEffectRuntime;
import com.kadamitas.warlockery.crafting.MachineRecipeManager;
import com.kadamitas.warlockery.crafting.MachineDisplay;
import com.kadamitas.warlockery.crafting.MachineInventoryMigration;
import com.kadamitas.warlockery.crafting.MachineProfile;
import com.kadamitas.warlockery.crafting.MachineProfiles;
import com.kadamitas.warlockery.crafting.MachineStatus;
import com.kadamitas.warlockery.crafting.MachineUpgradeRules;
import com.kadamitas.warlockery.crafting.OvenSmelting;
import com.kadamitas.warlockery.crafting.PowerMode;
import com.kadamitas.warlockery.crafting.ArchfiendBrewingRisk;
import com.kadamitas.warlockery.crafting.SilverVatFurnaceObserver;
import com.kadamitas.warlockery.block.MagicMachineBlock;
import com.kadamitas.warlockery.registry.ModBlockEntities;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.item.EquipmentSetEffects;
import com.kadamitas.warlockery.menu.MachineMenu;
import com.kadamitas.warlockery.brew.custom.CustomBrewBottling;
import com.kadamitas.warlockery.brew.custom.CustomBrewCauldronState;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.brew.BrewExplosion;
import com.kadamitas.warlockery.brew.custom.CauldronBatch;
import com.kadamitas.warlockery.brew.custom.CustomBrewDefinitionManager;
import com.kadamitas.warlockery.brew.custom.CustomBrewFailure;
import com.kadamitas.warlockery.brew.custom.CustomBrewRuntime;
import com.kadamitas.warlockery.brew.BodegaBrewingRules;
import com.kadamitas.warlockery.brew.CauldronChalkCircles;
import com.kadamitas.warlockery.brew.BrewRitual;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class MagicMachineBlockEntity extends BaseContainerBlockEntity implements WorldlyContainer {
    private static final int FLUID_CAPACITY = 4_000;

    private NonNullList<ItemStack> items = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
    private int burnTime;
    private int progress;
    // Transient sound clocks never gate recipe progress or survive a chunk reload.
    private long nextOpenSound;
    private long nextStartSound;
    private long nextWorkSound;
    private long nextDepositSound;
    private String activeRecipe = "";
    private long cachedRevision = -1;
    private boolean recipeDirty = true;
    private Optional<MachineRecipeManager.Match> cachedRecipe = Optional.empty();
    private Optional<OvenSmelting> ovenBatch = Optional.empty();
    private float ovenExperiencePerItem;
    private int ovenProducts;
    private MachineDisplay machineDisplay = MachineDisplay.EMPTY;
    private OpenMachineContents visibleContents = OpenMachineContents.EMPTY;
    private CustomBrewCauldronState customBrewState = CustomBrewCauldronState.EMPTY;
    private CauldronChalkCircles.State cauldronChalkCircles = CauldronChalkCircles.State.EMPTY;
    private final CauldronBatch cauldron = new CauldronBatch();
    private @Nullable UUID customBottler;
    private long bottlerUntil;
    private int ritualTicks;
    private boolean brazierIgnited;
    private boolean brazierRedstonePowered;
    private int brazierBurnExtension;
    private final SilverVatFurnaceObserver silverVatFurnaceObserver = new SilverVatFurnaceObserver();
    private final int[] observedGold = {-1, -1, -1, -1};
    private int pendingSilverDeposits;
    private List<ItemStack> legacyMachineOverflow = List.of();
    private boolean pendingInventoryMigrationSave;
    private KettleBrewerContext kettleBrewer = KettleBrewerContext.EMPTY;
    private final KettleBrewing kettle = new KettleBrewing();
    private Block profileBlock;
    private MachineProfile cachedProfile;
    private final FluidStacksResourceHandler fluidTank = new FluidStacksResourceHandler(
        1, "cauldron".equals(machineKind()) ? CustomBrewBottling.CAPACITY : FLUID_CAPACITY
    ) {
        @Override
        protected void onContentsChanged(final int index, final FluidStack previousContents) {
            if (getFluidAmount() == 0) cauldron.empty();
            invalidateRecipeCache();
            setChanged();
        }
    };
    private final ResourceHandler<FluidResource> fluidPort = new FluidPort(true);
    private final ResourceHandler<FluidResource> legacyFluidHandler = new FluidPort(false);
    private long menuSnapshotTick = Long.MIN_VALUE;
    private MachineMenuSnapshot menuSnapshot;

    public MagicMachineBlockEntity(final BlockPos pos, final BlockState state) {
        super(ModBlockEntities.MAGIC_MACHINE.get(), pos, state);
    }

    public static void serverTick(
        final Level level,
        final BlockPos pos,
        final BlockState state,
        final MagicMachineBlockEntity machine
    ) {
        machine.persistCompletedInventoryMigration();
        final OpenMachineContents contents = machine.sampleVisibleContents();
        if (contents != machine.visibleContents) {
            machine.visibleContents = contents;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
        if (machine.burnTime > 0) {
            machine.burnTime--;
        }

        final MachineProfile profile = machine.machineProfile();
        if ("kettle".equals(profile.recipeType()) && level instanceof ServerLevel server) {
            machine.kettle.tick(server, machine, machine.cauldronWater());
        }
        if ("alchemical_oven".equals(profile.recipeType()) && level instanceof ServerLevel server) {
            machine.tickOven(server, pos, state, profile);
            return;
        }
        if ("silvervat".equals(profile.recipeType()) && level instanceof ServerLevel serverLevel) {
            machine.tickSilverVatFurnaces(serverLevel, pos, profile);
        }
        if ("cauldron".equals(profile.recipeType())) {
            machine.updateCauldronChalkCircles(level, pos, state);
        }
        if ("brazier".equals(profile.recipeType())) {
            final boolean redstonePowered = level.hasNeighborSignal(pos);
            if (machine.brazierRedstonePowered != redstonePowered) {
                if (BrazierEffectRuntime.isRisingEdge(
                    machine.brazierRedstonePowered,
                    redstonePowered
                )) {
                    machine.igniteBrazier();
                }
                machine.brazierRedstonePowered = redstonePowered;
                machine.setChanged();
            }
            if (!BrazierEffectRuntime.canContinueBurn(
                machine.brazierIgnited,
                machine.hasBrazierAsh(profile)
            )) {
                if (machine.brazierIgnited) {
                    machine.brazierIgnited = false;
                    machine.setChanged();
                }
                machine.resetProgress();
                setLit(level, pos, state, false);
                machine.updateMachineDisplay(level, pos, state);
                return;
            }
        }
        if ("cauldron".equals(profile.recipeType()) && machine.tickCustomBrew(level, pos, state, profile)) {
            return;
        }
        if (profile.requiresExternalHeat() && !isHeated(level, pos)) {
            machine.resetProgress();
            setLit(level, pos, state, false);
            machine.updateMachineDisplay(level, pos, state);
            return;
        }

        final var match = machine.findRecipe(profile);
        if (match.isEmpty()) {
            if ("brazier".equals(profile.recipeType()) && machine.brazierIgnited) {
                machine.extinguishBrazier();
            }
            machine.resetProgress();
            setLit(level, pos, state, machine.burnTime > 0);
            machine.updateMachineDisplay(level, pos, state);
            return;
        }

        final MachineRecipeDefinition recipe = match.get().recipe();
        if (level instanceof ServerLevel serverLevel
            && !BodegaBrewingRules.allows(
                serverLevel,
                pos,
                match.get().id(),
                machine.kettleBrewerId(level.getGameTime())
            )) {
            machine.resetProgress();
            setLit(level, pos, state, false);
            machine.updateMachineDisplay(level, pos, state);
            return;
        }
        if (!MachineRecipeManager.allowsDimension(match.get().id(), level.dimension().identifier())) {
            machine.resetProgress();
            setLit(level, pos, state, false);
            machine.updateMachineDisplay(level, pos, state);
            return;
        }
        final List<ItemStack> baseOutputs = MachineRecipeManager.INSTANCE.createOutputs(recipe);
        final List<ItemStack> outputs;
        if (level instanceof ServerLevel serverLevel) {
            outputs = "kettle".equals(profile.recipeType())
                ? baseOutputs
                : EquipmentSetEffects.enhanceNearbyMachineOutputs(
                    serverLevel,
                    pos,
                    profile.recipeType(),
                    baseOutputs
                );
        } else {
            outputs = baseOutputs;
        }
        if (outputs.stream().anyMatch(ItemStack::isEmpty) || !machine.canAccept(outputs, profile)) {
            machine.resetProgress();
            setLit(level, pos, state, machine.burnTime > 0);
            machine.updateMachineDisplay(level, pos, state);
            return;
        }

        if (level instanceof ServerLevel serverLevel
            && AltarPowerNetwork.available(serverLevel, pos)
                < recipe.powerMode().requiredAvailablePower(recipe.altarPower())) {
            if (recipe.powerMode() != PowerMode.CONTINUOUS) {
                machine.resetProgress();
            }
            setLit(level, pos, state, false);
            machine.updateMachineDisplay(level, pos, state);
            return;
        }

        if (recipe.requiresFuel() && machine.burnTime <= 0 && !machine.consumeFuel(level, profile)) {
            machine.resetProgress();
            setLit(level, pos, state, false);
            machine.updateMachineDisplay(level, pos, state);
            return;
        }

        final String recipeId = match.get().id().toString();
        if (!recipeId.equals(machine.activeRecipe)) {
            machine.progress = 0;
            machine.activeRecipe = recipeId;
            machine.brazierBurnExtension = 0;
        }

        if (machine.progress == 0) {
            machine.beginKettleCycle(level.getGameTime());
        }
        final int previousProgress = machine.progress;
        final int processingTarget = machine.processingTarget(recipe);
        final int nextProgress = Math.min(
            processingTarget,
            (int) Math.min(Integer.MAX_VALUE, (long) previousProgress + 1)
        );
        final int continuousPower = recipe.powerMode().powerForAdvance(
            recipe.altarPower(),
            recipe.processingTime(),
            previousProgress,
            nextProgress
        );
        if (level instanceof ServerLevel serverLevel
            && !AltarPowerNetwork.consume(serverLevel, pos, continuousPower)) {
            setLit(level, pos, state, false);
            machine.invalidateRecipeCache();
            machine.updateMachineDisplay(level, pos, state);
            return;
        }
        machine.progress = nextProgress;
        if (nextProgress > previousProgress) {
            machine.playProcessingSound(level, previousProgress == 0,
                processingTarget - nextProgress > 12);
        }
        if (level instanceof ServerLevel serverLevel
            && "brazier".equals(profile.recipeType())
            && nextProgress < processingTarget) {
            final int cropsDrained = BrazierEffectRuntime.applyDuringBurn(
                serverLevel,
                pos,
                match.get().id(),
                previousProgress,
                nextProgress
            );
            machine.extendBrazierBurn(cropsDrained);
        }
        setLit(level, pos, state, true);

        if (machine.progress >= processingTarget) {
            if (level instanceof ServerLevel serverLevel
                && !AltarPowerNetwork.consume(
                    serverLevel,
                    pos,
                    recipe.powerMode().completionCost(recipe.altarPower())
                )) {
                machine.resetProgress();
                machine.invalidateRecipeCache();
                machine.updateMachineDisplay(level, pos, state);
                return;
            }
            MachineRecipeManager.INSTANCE.consumeInputs(recipe, machine.items, profile.inputSlots());
            MachineRecipeManager.INSTANCE.consumeFluid(recipe, machine.fluidTank);
            if (!"brazier".equals(profile.recipeType())) {
                machine.insertOutputs(outputs, profile);
                if ("kettle".equals(profile.recipeType()) && level instanceof ServerLevel server) {
                    KettleBrewing.award(server, machine, outputs);
                }
            }
            if (level instanceof ServerLevel serverLevel && "cauldron".equals(profile.recipeType())) {
                ArchfiendBrewingRisk.apply(serverLevel, pos, machine.cauldronChalkCircles);
            }
            if (level instanceof ServerLevel serverLevel && "brazier".equals(profile.recipeType())) {
                BrazierEffectRuntime.apply(serverLevel, pos, match.get().id());
                machine.brazierIgnited = false;
            }
            machine.progress = 0;
            machine.activeRecipe = "";
            machine.brazierBurnExtension = 0;
            machine.recipeDirty = true;
            machine.clearKettleCycle();
            machine.playCompletionSound(level, 0.75F, 1.0F);
        }
        machine.setChanged();
        machine.updateMachineDisplay(level, pos, state);
    }

    public void playOpenSound(final Level level) {
        final long now = level.getGameTime();
        if (now >= nextOpenSound) {
            nextOpenSound = now + 8;
            playMachineSound(level, ModSounds.machine(machineKind()).open().get(), 0.45F, 1.0F);
        }
    }

    private void playProcessingSound(final Level level, final boolean starting, final boolean allowWork) {
        final long now = level.getGameTime();
        if (starting || nextWorkSound == 0) {
            nextWorkSound = now + 48 + (worldPosition.hashCode() & 15);
            if (starting && now >= nextStartSound) {
                nextStartSound = now + 24;
                playMachineSound(level, ModSounds.machine(machineKind()).start().get(), 0.55F, 1.0F);
            }
        } else if (allowWork && now >= nextWorkSound) {
            nextWorkSound = now + 90 + (worldPosition.hashCode() & 15);
            playMachineSound(level, ModSounds.machine(machineKind()).work().get(), 0.24F, 1.0F);
        }
    }

    private void playCompletionSound(final Level level, final float volume, final float pitch) {
        playMachineSound(level, ModSounds.machine(machineKind()).complete().get(), volume, pitch);
    }

    private void playMachineSound(final Level level, final SoundEvent sound, final float volume, final float pitch) {
        // Give neighbouring machines distinct variations without advancing the world's random source.
        level.playSeededSound(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
            sound, SoundSource.BLOCKS, volume, pitch, worldPosition.asLong() ^ Long.rotateLeft(level.getGameTime(), 21));
    }

    private static void setLit(final Level level, final BlockPos pos, final BlockState state, final boolean lit) {
        if (state.hasProperty(MagicMachineBlock.LIT) && state.getValue(MagicMachineBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(MagicMachineBlock.LIT, lit), Block.UPDATE_CLIENTS);
        }
    }

    private @Nullable ServerPlayer bottler(final ServerLevel server) {
        if (customBottler == null) {
            return null;
        }
        final ServerPlayer player = server.getServer().getPlayerList().getPlayer(customBottler);
        final boolean present = player != null && player.isAlive() && player.level() == server && stillValid(player);
        if (present && player.containerMenu instanceof MachineMenu menu && menu.getSlot(0).container == this) {
            return player;
        }
        // Closing the menu can finish the current batch, but cannot train a player from a hopper indefinitely.
        customBottler = null;
        return present && server.getGameTime() <= bottlerUntil ? player : null;
    }

    public int cauldronSignal() {
        return cauldron.signal(getFluidAmount() > 0, customBrewState);
    }

    public boolean fillFromEndlessWater() {
        if ("kettle".equals(machineKind())) {
            final int amount = Math.min(1_000, 4_000 - getFluidAmount());
            return amount > 0 && insertWater(amount);
        }
        final int amount = CustomBrewBottling.CAPACITY - getFluidAmount();
        return "cauldron".equals(machineKind()) && !cauldron.mixed() && amount > 0 && insertWater(amount);
    }

    public boolean hasMixedBrew() {
        return cauldron.mixed();
    }

    /** Transfer the paid ingredients with a bucket, without bottling or training the player. */
    public ItemStack transferBrewBucket(final ServerPlayer player, final ItemStack stack) {
        if (!(level instanceof ServerLevel server) || !"cauldron".equals(machineKind())
            || !MagicBlockProtection.accessible(server, worldPosition, player)) return ItemStack.EMPTY;
        final int before = getFluidAmount();
        final int measure = 1_000;
        final ItemStack result;
        if (stack.is(Items.BUCKET)) {
            if (before < measure || !cauldronWater()) return ItemStack.EMPTY;
            result = cauldron.bucket(server);
            if (result.isEmpty()) return ItemStack.EMPTY;
            extractFluid(measure);
            if (getFluidAmount() != before - measure) return ItemStack.EMPTY;
        } else {
            if (before + measure > CustomBrewBottling.CAPACITY || before > 0 && (!cauldronWater() || !cauldron.mixed())) {
                return ItemStack.EMPTY;
            }
            final var ingredients = cauldron.compatibleContents(server, stack);
            if (ingredients.isEmpty()) return ItemStack.EMPTY;
            if (!insertWater(measure)) return ItemStack.EMPTY;
            cauldron.restoreContents(ingredients.orElseThrow());
            result = new ItemStack(Items.BUCKET);
        }
        ritualTicks = 0;
        setChanged();
        server.playSound(null, worldPosition, stack.is(Items.BUCKET) ? SoundEvents.BUCKET_FILL : SoundEvents.BUCKET_EMPTY,
            SoundSource.BLOCKS, 1.0F, 1.0F);
        return result;
    }

    private boolean insertWater(final int amount) {
        try (var transaction = Transaction.openRoot()) {
            if (fluidTank.insert(0, FluidResource.of(Fluids.WATER), amount, transaction) != amount) return false;
            transaction.commit();
            return true;
        }
    }

    private boolean cauldronWater() {
        final var fluid = fluidStack();
        return !fluid.isEmpty() && BuiltInRegistries.FLUID.wrapAsHolder(fluid.getFluid()).is(net.minecraft.tags.FluidTags.WATER);
    }

    /** A dropped stack contacts the upper surface of the model, just above the block's collision box. */
    private void catchIngredients(final ServerLevel server, final BlockPos pos) {
        final var drops = server.getEntitiesOfClass(ItemEntity.class, new AABB(pos).expandTowards(0, 0.2, 0));
        if (drops.isEmpty()) return;
        drops.sort(Comparator.comparingInt(ItemEntity::getId));
        for (ItemEntity drop : drops) {
            if (!drop.isAlive() || !MagicBlockProtection.accessible(server, pos, drop.getOwner())) continue;
            final ItemStack stack = drop.getItem();
            final boolean gypsum = stack.is(ModItems.ALL.get("ingredient_gypsum").get());
            final boolean quicklime = stack.is(ModItems.ALL.get("ingredient_quicklime").get());
            final Vec3 center = Vec3.atCenterOf(pos).add(0, 1, 0);
            if (gypsum || quicklime) {
                if (quicklime) {
                    if (!cauldron.mixed()) continue;
                    final ServerPlayer nearest = server.getEntitiesOfClass(ServerPlayer.class, drop.getBoundingBox().inflate(5),
                        player -> player.isAlive() && !player.isSpectator()).stream()
                        .min(Comparator.comparingDouble(player -> player.distanceToSqr(drop))).orElse(null);
                    if (nearest == null) continue;
                    BrewExplosion.detonate(server, nearest, nearest, center, cauldron.blastPower(), Level.ExplosionInteraction.NONE);
                } else {
                    server.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 2.0F);
                }
                server.sendParticles(ParticleTypes.SMOKE, center.x, center.y, center.z, 8, 0.3, 0.2, 0.3, 0.02);
                extractFluid(getFluidAmount());
                ritualTicks = 0;
            } else {
                if (!cauldron.boiling() || !cauldronWater() || !cauldron.dissolve(stack, getFluidAmount())) continue;
                final ItemStackTemplate remainder = stack.getCraftingRemainder();
                if (remainder != null) Block.popResource(server, pos.above(), remainder.create());
                server.sendParticles(ParticleTypes.SPLASH, center.x, center.y, center.z, 8, 0.3, 0.1, 0.3, 0.02);
            }
            stack.shrink(1);
            if (stack.isEmpty()) drop.discard();
            else drop.setItem(stack.copy());
            setChanged();
            if (getFluidAmount() == 0) break;
        }
    }

    /** Hand bottling draws one measure. The inventory route can draw several measures at once. */
    public ItemStack bottleBrew(final ServerPlayer player) {
        if (!(level instanceof ServerLevel server) || !"cauldron".equals(machineKind()) || !cauldron.boiling()
            || !MagicBlockProtection.accessible(server, worldPosition, player)) return ItemStack.EMPTY;
        final List<ItemStack> additions = items.subList(0, machineProfile().inputSlots());
        final NonNullList<ItemStack> inputs = cauldron.inputs(additions);
        if (cauldron.itemRitual().isPresent() || BrewRitual.matches(inputs)) return ItemStack.EMPTY;
        final ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        inputs.add(bottle);
        final var brew = CustomBrewDefinitionManager.INSTANCE.inspect(inputs, inputs.size(), fluidStack(),
            AltarPowerNetwork.available(server, worldPosition), true, true, cauldron.mixed());
        final var state = CustomBrewBottling.checkLiquid(player, brew.state(), getFluidAmount());
        if (state.failure() == CustomBrewFailure.MISSING_WATER) {
            player.sendOverlayMessage(Component.translatable("overlay.warlockery.custom_brew.failure.missing_water", state.detail()));
        }
        return drawBrew(server, additions, bottle, player, state);
    }

    private ItemStack drawBrew(final ServerLevel server, final List<ItemStack> additions, final ItemStack bottles,
                               final @Nullable ServerPlayer player, final CustomBrewCauldronState state) {
        if (!state.ready()) return ItemStack.EMPTY;
        final ItemStack output = state.formula()
            .map(CustomBrewRuntime::createOutput)
            .orElse(ItemStack.EMPTY);
        final int liquid = getFluidAmount();
        final int used = CustomBrewBottling.fill(player, state, liquid, bottles, output,
            amount -> AltarPowerNetwork.consume(server, worldPosition, amount));
        if (used == 0) return ItemStack.EMPTY;
        cauldron.payIngredients(additions, used < liquid);
        extractFluid(used);
        ArchfiendBrewingRisk.apply(server, worldPosition, cauldronChalkCircles);
        recipeDirty = true;
        setChanged();
        playCompletionSound(server, 0.8F, 1.1F);
        return output;
    }

    private boolean tickCustomBrew(
        final Level level,
        final BlockPos pos,
        final BlockState state,
        final MachineProfile profile
    ) {
        if (!(level instanceof ServerLevel serverLevel)) return false;
        final boolean filled = getFluidAmount() > 0;
        final boolean heating = cauldron.heat(filled && level.getBlockState(pos.below()).is(Blocks.FIRE));
        if (heating) setChanged();
        if (cauldron.boiling()) {
            playProcessingSound(level, heating, true);
            if (level.getGameTime() % 5 == 0) {
                serverLevel.sendParticles(ParticleTypes.BUBBLE_POP,
                    pos.getX() + 0.5, pos.getY() + 1.01, pos.getZ() + 0.5, 3, 0.18, 0.02, 0.18, 0.01);
            }
        }
        if (filled) catchIngredients(serverLevel, pos);
        final int altarPower = AltarPowerNetwork.available(serverLevel, pos);
        final List<ItemStack> additions = items.subList(0, profile.inputSlots());
        final NonNullList<ItemStack> inputs = cauldron.inputs(additions);
        final var offering = cauldron.itemRitual();
        if (offering.isPresent()) {
            // Only the loose items in the liquid were offered. Leave inventory slots untouched.
            final var plan = BrewRitual.prepareItem(offering.get(), getFluidAmount(), cauldronWater(),
                cauldron.boiling(), altarPower, cauldronChalkCircles);
            tickBrewRitual(serverLevel, pos, state, cauldron.inputs(List.of()), plan);
            return true;
        }
        if (BrewRitual.matches(inputs)) {
            final var plan = BrewRitual.prepare(inputs, getFluidAmount(), cauldronWater(), cauldron.boiling(),
                altarPower, cauldronChalkCircles);
            tickBrewRitual(serverLevel, pos, state, inputs, plan);
            return true;
        }
        ritualTicks = 0;
        // A complete menu recipe takes priority over its individual reagents until the cauldron is mixed.
        if (!cauldron.mixed() && findRecipe(profile).isPresent()) {
            updateCustomBrewState(level, pos, state, CustomBrewCauldronState.EMPTY);
            return false;
        }
        final var inspection = CustomBrewDefinitionManager.INSTANCE.inspect(inputs, inputs.size(), fluidStack(),
            altarPower, cauldron.boiling(), items.get(profile.outputStart()).isEmpty(), cauldron.mixed() || customBrewState.engaged());
        if (!inspection.engaged()) {
            updateCustomBrewState(level, pos, state, CustomBrewCauldronState.EMPTY);
            return false;
        }

        resetProgress();
        machineDisplay = MachineDisplay.EMPTY;
        setLit(level, pos, state, cauldron.boiling());
        // A partial item offering (for example dirt for a pit) is not an invalid potion.
        // Keep real bottle diagnostics when the player is also using the inventory.
        if (cauldron.mixed() && additions.stream().allMatch(ItemStack::isEmpty)
            && (inspection.state().failure() == CustomBrewFailure.INVALID_INPUT
                || inspection.state().failure() == CustomBrewFailure.WRONG_ORDER
                || inspection.state().failure() == CustomBrewFailure.OVER_CAPACITY)
            && MachineRecipeManager.INSTANCE.itemRitual(inputs, false).isPresent()) {
            updateCustomBrewState(level, pos, state, CustomBrewCauldronState.EMPTY);
            return true;
        }
        final ServerPlayer brewer = inspection.state().ready() ? bottler(serverLevel) : null;
        CustomBrewCauldronState next = CustomBrewBottling.checkLiquid(brewer, inspection.state(), getFluidAmount());
        if (next.ready()) {
            final List<ItemStack> slots = additions.stream().filter(stack -> !stack.isEmpty()).toList();
            final ItemStack output = drawBrew(serverLevel, slots.subList(0, slots.size() - 1), slots.getLast(),
                brewer, next);
            if (!output.isEmpty()) {
                items.set(profile.outputStart(), output);
                next = CustomBrewCauldronState.EMPTY;
            }
        }
        updateCustomBrewState(level, pos, state, next);
        return true;
    }

    private void tickBrewRitual(final ServerLevel level, final BlockPos pos, final BlockState state,
                                final List<ItemStack> inputs, final BrewRitual.Plan plan) {
        resetProgress();
        machineDisplay = MachineDisplay.EMPTY;
        if (!plan.ready()) {
            ritualTicks = 0;
            setLit(level, pos, state, false);
            updateCustomBrewState(level, pos, state, plan.state());
            return;
        }
        setLit(level, pos, state, true);
        ritualTicks++;
        setChanged();
        if (ritualTicks <= BrewRitual.WARMUP || ritualTicks % BrewRitual.INTERVAL != 0) {
            playProcessingSound(level, ritualTicks == 1, true);
            final int progress = Math.min(100, ritualTicks / BrewRitual.INTERVAL * 5);
            updateCustomBrewState(level, pos, state, plan.state().withProgress(progress));
            return;
        }
        final int power = plan.powerUsed();
        if (power > 0 && !AltarPowerNetwork.consume(level, pos, power)) {
            ritualTicks = 0;
            return;
        }
        final int pulse = (ritualTicks - BrewRitual.WARMUP) / BrewRitual.INTERVAL;
        final var result = BrewRitual.cast(level, pos, plan, pulse);
        if (result == BrewRitual.Status.FAILED) {
            // A failed target returns the trigger and leaves the underlying batch intact.
            for (int slot = inputs.size() - 1; slot >= 0; slot--) {
                final ItemStack trigger = inputs.get(slot);
                if (!trigger.isEmpty()) {
                    Block.popResource(level, pos.above().east(), trigger.split(1));
                    cauldron.removeSpentTrigger();
                    break;
                }
            }
        } else {
            ArchfiendBrewingRisk.apply(level, pos, cauldronChalkCircles);
            if (result == BrewRitual.Status.ONGOING) return;
            inputs.stream().filter(stack -> !stack.isEmpty()).forEach(stack -> stack.shrink(1));
            extractFluid(BrewRitual.WATER);
            playCompletionSound(level, 0.8F, 1.1F);
        }
        ritualTicks = 0;
        recipeDirty = true;
        updateCustomBrewState(level, pos, state, CustomBrewCauldronState.EMPTY);
    }

    private void updateCustomBrewState(
        final Level level,
        final BlockPos pos,
        final BlockState state,
        final CustomBrewCauldronState next
    ) {
        if (!next.equals(customBrewState)) {
            customBrewState = next;
            setChanged();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    private void tickOven(final ServerLevel server, final BlockPos pos, final BlockState state, final MachineProfile profile) {
        final MachineRecipeManager manager = MachineRecipeManager.INSTANCE;
        if (recipeDirty || cachedRevision != manager.revision()) {
            ovenBatch = OvenSmelting.find(server, profile, items);
            cachedRevision = manager.revision();
            recipeDirty = false;
        }
        if (ovenBatch.isEmpty()) {
            resetProgress();
            setLit(server, pos, state, burnTime > 0);
            boolean invalid = false;
            for (int slot = 0; slot < profile.dedicatedInputSlot(); slot++) invalid |= !items.get(slot).isEmpty();
            setMachineDisplay(server, pos, state, invalid
                ? new MachineDisplay(MachineRecipeManager.Diagnostic.EMPTY, MachineStatus.INVALID, 0)
                : MachineDisplay.EMPTY);
            return;
        }
        final OvenSmelting batch = ovenBatch.orElseThrow();
        final MachineUpgradeRules.Upgrade vents = MachineUpgradeRules.around(server, pos, state);
        final MachineStatus status;
        if (!batch.fits(items.get(profile.outputStart()))) {
            resetProgress();
            status = MachineStatus.OUTPUT_BLOCKED;
        } else if (burnTime <= 0 && !consumeFuel(server, profile)) {
            resetProgress();
            status = MachineStatus.NO_FUEL;
        } else {
            // The timer survives a direct swap between two cookable inputs.
            activeRecipe = batch.id();
            progress++;
            playProcessingSound(server, progress == 1, vents.cookTicks() - progress > 12);
            if (progress >= vents.cookTicks()) {
                final int previous = Math.min(ovenProducts, items.get(profile.outputStart()).getCount());
                batch.finish(items, profile, vents.captures(server.getRandom().nextDouble()));
                ovenProducts = previous + batch.result().getCount();
                ovenExperiencePerItem = (previous * ovenExperiencePerItem + batch.experience() * batch.result().getCount())
                    / ovenProducts;
                playCompletionSound(server, 0.75F, 1.0F);
                resetProgress();
                invalidateRecipeCache();
                status = MachineStatus.READY;
            } else {
                status = MachineStatus.PROCESSING;
            }
        }
        setLit(server, pos, state, burnTime > 0);
        setMachineDisplay(server, pos, state, new MachineDisplay(
            batch.diagnostic(vents.cookTicks()), status, progress * 100 / vents.cookTicks() / 5 * 5,
            status == MachineStatus.PROCESSING && batch.canCollect(items, profile)));
    }

    private boolean consumeFuel(final Level level, final MachineProfile profile) {
        if (!profile.hasFuelSlot()) {
            return false;
        }
        final ItemStack fuel = items.get(profile.fuelSlot());
        final int duration = burnDuration(level, fuel);
        if (duration <= 0) {
            return false;
        }
        burnTime = duration;
        final ItemStackTemplate remainder = fuel.getCraftingRemainder();
        if (fuel.getCount() == 1 && remainder != null) {
            items.set(profile.fuelSlot(), remainder.create());
        } else {
            fuel.shrink(1);
        }
        return true;
    }

    private static boolean isHeated(final Level level, final BlockPos pos) {
        final BlockState heat = level.getBlockState(pos.below());
        return heat.is(WarlockeryTags.Blocks.MACHINE_HEAT_SOURCES)
            && (!heat.hasProperty(BlockStateProperties.LIT) || heat.getValue(BlockStateProperties.LIT));
    }

    /** Observe the output before a hopper can take it. Polling also covers silent inventory changes. */
    public void neighborOutputChanged(final ServerLevel level, final BlockPos source) {
        if (source.getY() == worldPosition.getY() && "silvervat".equals(machineKind())) {
            watchGoldOutputs(level, worldPosition, source);
        }
    }

    private void watchGoldOutputs(final ServerLevel level, final BlockPos vatPos, final @Nullable BlockPos source) {
        int side = 0;
        for (final Direction direction : Direction.Plane.HORIZONTAL) {
            final int index = side++;
            final BlockPos pos = vatPos.relative(direction);
            if ((source != null && !source.equals(pos)) || !level.isLoaded(pos)) continue;
            int count = 0;
            if (level.getBlockEntity(pos) instanceof WorldlyContainer inventory) {
                final Direction face = direction.getOpposite();
                for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                    final ItemStack stack = inventory.getItem(slot);
                    if (stack.is(Items.GOLD_INGOT) && inventory.canTakeItemThroughFace(slot, stack, face)
                        && !inventory.canPlaceItemThroughFace(slot, stack, face)) count += stack.getCount();
                }
            }
            if (observedGold[index] == count) continue;
            if (SilverVatFurnaceObserver.outputIncreased(observedGold[index], count)
                && level.getRandom().nextInt(5) == 0 && pendingSilverDeposits < Integer.MAX_VALUE) {
                pendingSilverDeposits++;
            }
            observedGold[index] = count;
            setChanged();
        }
    }

    private void tickSilverVatFurnaces(
        final ServerLevel level,
        final BlockPos vatPos,
        final MachineProfile profile
    ) {
        // The horizontal sides use actual output increases. Retain the extra vertical ore route.
        final List<SilverVatFurnaceObserver.FurnaceCycle> furnaces = Stream.of(Direction.UP, Direction.DOWN)
            .map(vatPos::relative)
            .filter(level::isLoaded)
            .map(pos -> furnaceCycle(level, pos))
            .flatMap(Optional::stream)
            .toList();
        final Map<Long, Integer> previousProgress = silverVatFurnaceObserver.snapshot();
        watchGoldOutputs(level, vatPos, null);
        final int generated = silverVatFurnaceObserver.observe(furnaces);
        pendingSilverDeposits = (int) Math.min(Integer.MAX_VALUE, (long) pendingSilverDeposits + generated);
        final int inserted = insertSilverDeposits(pendingSilverDeposits, profile);
        if (inserted > 0) {
            pendingSilverDeposits -= inserted;
            invalidateRecipeCache();
            if (level.getGameTime() >= nextDepositSound) {
                nextDepositSound = level.getGameTime() + 20;
                playCompletionSound(level, 0.55F, 1.0F);
            }
        } else if (progress == 0 && pendingSilverDeposits == 0) {
            // A vat can also recover silver from several adjacent furnaces. Give the vat one voice.
            for (int i = 0; i < furnaces.size(); i++) {
                final var furnace = furnaces.get(i);
                if (furnace.active()) {
                    final int elapsed = previousProgress.getOrDefault(furnace.position(), 0);
                    playProcessingSound(level, elapsed == 0, furnace.cookingTime() - elapsed > 12);
                    break;
                }
            }
        }
        if (generated > 0 || inserted > 0 || !previousProgress.equals(silverVatFurnaceObserver.snapshot())) {
            setChanged();
        }
    }

    private static Optional<SilverVatFurnaceObserver.FurnaceCycle> furnaceCycle(
        final ServerLevel level,
        final BlockPos furnacePos
    ) {
        if (!(level.getBlockEntity(furnacePos) instanceof AbstractFurnaceBlockEntity furnace)) {
            return Optional.empty();
        }
        final ItemStack input = furnace.getItem(0);
        final SingleRecipeInput recipeInput = new SingleRecipeInput(input);
        final Optional<? extends AbstractCookingRecipe> recipe = furnace instanceof BlastFurnaceBlockEntity
            ? level.recipeAccess().getRecipeFor(RecipeType.BLASTING, recipeInput, level).map(holder -> holder.value())
            : level.recipeAccess().getRecipeFor(RecipeType.SMELTING, recipeInput, level).map(holder -> holder.value());
        final FurnaceProcess fallback = new FurnaceProcess(
            ItemStack.EMPTY,
            furnace instanceof BlastFurnaceBlockEntity ? 100 : 200
        );
        final FurnaceProcess process = recipe.map(value -> new FurnaceProcess(
            value.assemble(recipeInput),
            value.cookingTime()
        )).orElse(fallback);
        final boolean goldOre = input.is(Tags.Items.ORES_GOLD);
        final boolean goldResult = process.result().is(Tags.Items.INGOTS_GOLD) || process.result().is(Items.GOLD_INGOT);
        final ItemStack output = furnace.getItem(2);
        final boolean outputAvailable = output.isEmpty()
            || ItemStack.isSameItemSameComponents(output, process.result())
                && output.getCount() + process.result().getCount() <= output.getMaxStackSize();
        final BlockState furnaceState = level.getBlockState(furnacePos);
        final boolean lit = furnaceState.hasProperty(BlockStateProperties.LIT)
            && furnaceState.getValue(BlockStateProperties.LIT);
        return Optional.of(new SilverVatFurnaceObserver.FurnaceCycle(
            furnacePos.asLong(),
            lit && goldOre && goldResult && outputAvailable,
            input.isEmpty(),
            process.cookingTime()
        ));
    }

    private int insertSilverDeposits(final int deposits, final MachineProfile profile) {
        if (deposits <= 0) {
            return 0;
        }
        final var silverDeposit = ModItems.ALL.get("ingredient_silverdust").get();
        int remaining = deposits;
        for (int slot = profile.outputStart(); slot < INVENTORY_SIZE && remaining > 0; slot++) {
            final ItemStack existing = items.get(slot);
            if (!existing.isEmpty() && !existing.is(silverDeposit)) {
                continue;
            }
            final int capacity = existing.isEmpty() ? silverDeposit.getDefaultMaxStackSize() : existing.getMaxStackSize();
            final int accepted = Math.min(remaining, capacity - existing.getCount());
            if (accepted <= 0) {
                continue;
            }
            if (existing.isEmpty()) {
                items.set(slot, new ItemStack(silverDeposit, accepted));
            } else {
                existing.grow(accepted);
            }
            remaining -= accepted;
        }
        return deposits - remaining;
    }

    private record FurnaceProcess(ItemStack result, int cookingTime) {
    }

    private boolean canAccept(final List<ItemStack> outputs, final MachineProfile profile) {
        final int outputStart = profile.outputStart();
        if (outputs.size() > profile.outputSlots()) {
            return false;
        }
        for (int index = 0; index < outputs.size(); index++) {
            final ItemStack existing = items.get(outputStart + index);
            final ItemStack output = outputs.get(index);
            if (!existing.isEmpty()
                && (!ItemStack.isSameItemSameComponents(existing, output)
                    || existing.getCount() + output.getCount() > existing.getMaxStackSize())) {
                return false;
            }
        }
        return true;
    }

    private void insertOutputs(final List<ItemStack> outputs, final MachineProfile profile) {
        final int outputStart = profile.outputStart();
        for (int index = 0; index < outputs.size(); index++) {
            final int slot = outputStart + index;
            final ItemStack output = outputs.get(index);
            if (items.get(slot).isEmpty()) {
                items.set(slot, output.copy());
            } else {
                items.get(slot).grow(output.getCount());
            }
        }
    }

    private void resetProgress() {
        if (progress != 0 || !activeRecipe.isEmpty() || brazierBurnExtension != 0) {
            progress = 0;
            activeRecipe = "";
            brazierBurnExtension = 0;
            clearKettleCycle();
            setChanged();
        }
    }

    private Optional<MachineRecipeManager.Match> findRecipe(final MachineProfile profile) {
        final MachineRecipeManager manager = MachineRecipeManager.INSTANCE;
        if (recipeDirty || cachedRevision != manager.revision()) {
            // Cache only ingredient selection. Live altar power is checked before every processing tick.
            cachedRecipe = manager.find(
                profile,
                items,
                profile.supportsFluids() ? fluidStack() : FluidStack.EMPTY
            );
            cachedRevision = manager.revision();
            recipeDirty = false;
        }
        return cachedRecipe;
    }

    private void invalidateRecipeCache() {
        ritualTicks = 0;
        recipeDirty = true;
    }

    private FluidStack fluidStack() {
        return FluidUtil.getStack(fluidTank, 0);
    }

    private void extractFluid(final int amount) {
        final FluidResource resource = fluidTank.getResource(0);
        if (resource.isEmpty()) {
            return;
        }
        try (var transaction = Transaction.openRoot()) {
            if (fluidTank.extract(0, resource, amount, transaction) == amount) {
                transaction.commit();
            }
        }
    }

    public String machineKind() {
        return machineProfile().recipeType();
    }

    public MachineProfile machineProfile() {
        final Block block = getBlockState().getBlock();
        if (block != profileBlock) {
            final Identifier id = BuiltInRegistries.BLOCK.getKey(block);
            cachedProfile = MachineProfiles.forBlock(id == null ? "unknown" : id.getPath());
            profileBlock = block;
        }
        return cachedProfile;
    }

    public int getProgress() {
        return progress;
    }

    public int getBurnTime() {
        return burnTime;
    }

    public int getFluidAmount() {
        return fluidStack().getAmount();
    }

    public int getAvailableAltarPower() {
        return level instanceof ServerLevel serverLevel
            ? AltarPowerNetwork.available(serverLevel, worldPosition)
            : 0;
    }

    public int getRequiredAltarPower() {
        return powerRecipe()
            .map(recipe -> recipe.powerMode().requiredAvailablePower(recipe.altarPower()))
            .orElse(0);
    }

    public int getTotalAltarPower() {
        return powerRecipe().map(MachineRecipeDefinition::altarPower).orElse(0);
    }

    public int getAltarMillipowerPerTick() {
        return powerRecipe()
            .map(recipe -> recipe.powerMode().millipowerPerTick(recipe.altarPower(), recipe.processingTime()))
            .orElse(0);
    }

    public int getPowerModeOrdinal() {
        return powerRecipe().map(MachineRecipeDefinition::powerMode).orElse(PowerMode.NONE).ordinal();
    }

    public MachineMenuSnapshot getMachineMenuSnapshot() {
        final long gameTime = level == null ? Long.MIN_VALUE : level.getGameTime();
        if (menuSnapshot != null && menuSnapshotTick == gameTime) {
            return menuSnapshot;
        }
        final Optional<MachineRecipeDefinition> recipe = powerRecipe();
        // Open menus can show each percent without sending block updates to every nearby player.
        final int target = "alchemical_oven".equals(machineKind())
            ? machineDisplay.diagnostic().processingTime() : recipe.map(this::processingTarget).orElse(0);
        final int menuProgress = !activeRecipe.isEmpty() && target > 0
            ? Math.clamp((long) progress * 100 / target, 0, 100)
            : machineDisplay.progressPercent();
        menuSnapshot = new MachineMenuSnapshot(
            menuProgress,
            machineDisplay.status().ordinal(),
            getFluidAmount(),
            getAvailableAltarPower(),
            recipe.map(value -> value.powerMode().requiredAvailablePower(value.altarPower())).orElse(0),
            recipe.map(MachineRecipeDefinition::altarPower).orElse(0),
            recipe.map(value -> value.powerMode().millipowerPerTick(value.altarPower(), value.processingTime()))
                .orElse(0),
            recipe.map(MachineRecipeDefinition::powerMode).orElse(PowerMode.NONE).ordinal()
        );
        menuSnapshotTick = gameTime;
        return menuSnapshot;
    }

    private Optional<MachineRecipeDefinition> powerRecipe() {
        final String recipe = activeRecipe.isEmpty() ? machineDisplay.diagnostic().recipe() : activeRecipe;
        return Optional.ofNullable(Identifier.tryParse(recipe))
            .flatMap(MachineRecipeManager.INSTANCE::byId)
            .map(MachineRecipeManager.Match::recipe);
    }

    public OpenMachineContents getVisibleContents() {
        return visibleContents;
    }

    private OpenMachineContents sampleVisibleContents() {
        final MachineProfile profile = machineProfile();
        return switch (profile.recipeType()) {
            case "cauldron", "kettle" -> {
                final var fluid = fluidStack();
                yield visibleContents.sample(items, profile.inputSlots(), fluid.getFluid(), fluid.getAmount());
            }
            case "brazier", "silvervat" -> visibleContents.sample(
                items, profile.inputSlots(), net.minecraft.world.level.material.Fluids.EMPTY, 0
            );
            default -> OpenMachineContents.EMPTY;
        };
    }

    public MachineDisplay getMachineDisplay() {
        return machineDisplay;
    }

    public Optional<UUID> kettleBrewerId(final long gameTime) {
        return "kettle".equals(machineKind()) ? kettleBrewer.brewer(gameTime) : Optional.empty();
    }

    public KettleBrewing kettleBrewing() {
        return kettle;
    }

    public void claimKettleBrewer(final Player player) {
        if ("kettle".equals(machineKind()) && level != null && progress == 0 && activeRecipe.isEmpty()) {
            kettleBrewer = kettleBrewer.claim(player.getUUID(), level.getGameTime());
        }
    }

    public @Nullable ServerPlayer kettleBrewer(final ServerLevel level) {
        return kettleBrewerId(level.getGameTime())
            .map(level.getServer().getPlayerList()::getPlayer)
            .orElse(null);
    }

    public void beginKettleCycle(final long gameTime) {
        if ("kettle".equals(machineKind())) {
            kettleBrewer = kettleBrewer.begin(gameTime);
        }
    }

    public void clearKettleCycle() {
        if (!kettleBrewer.equals(KettleBrewerContext.EMPTY)) {
            kettleBrewer = kettleBrewer.clear();
            setChanged();
        }
    }

    public CustomBrewCauldronState getCustomBrewState() {
        return customBrewState;
    }

    public CauldronChalkCircles.State getCauldronChalkCircles() {
        return cauldronChalkCircles;
    }

    private void updateCauldronChalkCircles(
        final Level level,
        final BlockPos pos,
        final BlockState state
    ) {
        final CauldronChalkCircles.State next = CauldronChalkCircles.inspect(level, pos);
        if (!next.equals(cauldronChalkCircles)) {
            cauldronChalkCircles = next;
            setChanged();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    private void updateMachineDisplay(final Level level, final BlockPos pos, final BlockState state) {
        final MachineProfile profile = machineProfile();
        final var fluid = profile.supportsFluids() ? fluidStack() : FluidStack.EMPTY;
        if (fluid.isEmpty() && !hasRecipeInput(profile)) {
            setMachineDisplay(level, pos, state, MachineDisplay.EMPTY);
            return;
        }
        final MachineRecipeManager.Diagnostic diagnostic = MachineRecipeManager.INSTANCE.diagnose(
            profile, items, fluid,
            level instanceof ServerLevel serverLevel ? AltarPowerNetwork.available(serverLevel, pos) : 0
        );
        boolean missingAltarPower = false;
        boolean missingSomethingElse = profile.rejectsUnexpectedInputs() && !diagnostic.wrong().isEmpty();
        for (final var missing : diagnostic.missing()) {
            if ("warlockery:altar_power".equals(missing.ingredient())) missingAltarPower = true;
            else missingSomethingElse = true;
        }
        final MachineStatus status;
        if (diagnostic.isEmpty()) {
            status = MachineStatus.EMPTY;
        } else if (diagnostic.recipe().isEmpty()) {
            status = MachineStatus.INVALID;
        } else if (missingAltarPower && !missingSomethingElse) {
            status = MachineStatus.NO_ALTAR_POWER;
        } else if (!diagnostic.inputsReady(profile)) {
            status = MachineStatus.INCOMPLETE;
        } else if (profile.requiresExternalHeat() && !isHeated(level, pos)) {
            status = MachineStatus.NO_HEAT;
        } else if (level instanceof ServerLevel serverLevel
            && !diagnostic.recipe().isEmpty()
            && !BodegaBrewingRules.allows(
                serverLevel,
                pos,
                Identifier.parse(diagnostic.recipe()),
                kettleBrewerId(level.getGameTime())
            )) {
            status = MachineStatus.NO_FAMILIAR;
        } else if ("brazier".equals(profile.recipeType()) && !brazierIgnited) {
            status = MachineStatus.NO_IGNITION;
        } else {
            final Optional<MachineRecipeManager.Match> recipe = MachineRecipeManager.INSTANCE.byId(Identifier.parse(diagnostic.recipe()));
            final List<ItemStack> outputs = recipe
                .map(MachineRecipeManager.Match::recipe)
                .map(MachineRecipeManager.INSTANCE::createOutputs)
                .orElseGet(List::of);
            if (outputs.isEmpty() || outputs.stream().anyMatch(ItemStack::isEmpty) || !canAccept(outputs, profile)) {
                status = MachineStatus.OUTPUT_BLOCKED;
            } else if (profile.hasFuelSlot() && burnTime <= 0
                && burnDuration(level, items.get(profile.fuelSlot())) <= 0) {
                status = MachineStatus.NO_FUEL;
            } else if (diagnostic.recipe().equals(activeRecipe) && progress > 0) {
                status = MachineStatus.PROCESSING;
            } else {
                status = MachineStatus.READY;
            }
        }
        final int displayProcessingTime = activeRecipe.equals(diagnostic.recipe())
            ? powerRecipe().map(this::processingTarget).orElse(diagnostic.processingTime())
            : diagnostic.processingTime();
        final int percent = displayProcessingTime <= 0
            ? 0
            : Math.clamp((int) ((long) progress * 100L / displayProcessingTime) / 5 * 5, 0, 100);
        setMachineDisplay(level, pos, state, new MachineDisplay(diagnostic, status, percent));
    }

    private boolean hasRecipeInput(final MachineProfile profile) {
        for (int i = 0; i < profile.inputSlots(); i++) {
            if (!items.get(i).isEmpty()) return true;
        }
        return false;
    }

    private void setMachineDisplay(
        final Level level, final BlockPos pos, final BlockState state, final MachineDisplay next
    ) {
        if (!next.equals(machineDisplay)) {
            machineDisplay = next;
            setChanged();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.warlockery." + machineKind());
    }

    @Override
    public int getContainerSize() {
        return INVENTORY_SIZE;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(final NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    public boolean canPlaceItem(final int slot, final ItemStack stack) {
        final MachineProfile profile = machineProfile();
        return profile.acceptsItem(
            slot,
            stack,
            level == null || !level.isClientSide(),
            candidate -> "alchemical_oven".equals(profile.recipeType())
                ? profile.isDedicatedInputSlot(slot) == MachineRecipeManager.matchesDedicatedIngredient(profile, candidate)
                : MachineRecipeManager.INSTANCE.acceptsInput(profile, slot, candidate),
            candidate -> level != null && com.kadamitas.warlockery.block.entity.CookingFuels.isFuel(candidate)
        );
    }

    // A player's result slot pays for the items actually removed. A hopper never triggers this path,
    // and its earlier withdrawals are discarded when a player collects or the next batch finishes.
    public void awardOvenExperience(final Player player, final int slot, final int taken) {
        if (ovenProducts <= 0 || taken <= 0 || !(level instanceof ServerLevel server)
            || !"alchemical_oven".equals(machineKind()) || slot != machineProfile().outputStart()) return;
        final int remaining = items.get(slot).getCount();
        final int eligible = Math.min(taken, ovenProducts - remaining);
        if (eligible <= 0) return;
        ovenProducts = remaining;
        setChanged();
        final float earned = eligible * ovenExperiencePerItem;
        int whole = (int) earned;
        if (earned > whole && server.getRandom().nextFloat() < earned - whole) whole++;
        if (whole > 0) net.minecraft.world.entity.ExperienceOrb.award(server, player.position(), whole);
    }

    // The original hopper accepts any non-jar from above. Keep player transfers selective so fuel and
    // unsupported materials never get shift-clicked into a cooking slot.
    public boolean canPlaceFromMenu(final int slot, final ItemStack stack) {
        if (!canPlaceItem(slot, stack)) return false;
        final MachineProfile profile = machineProfile();
        return !"alchemical_oven".equals(profile.recipeType()) || slot >= profile.dedicatedInputSlot()
            || !(level instanceof ServerLevel server) || OvenSmelting.canCook(server, stack);
    }

    @Override
    public int[] getSlotsForFace(final Direction direction) {
        return machineProfile().slotsFor(direction);
    }

    @Override
    public boolean canPlaceItemThroughFace(
        final int slot,
        final ItemStack stack,
        final @Nullable Direction direction
    ) {
        return direction != null && machineProfile().accepts(direction, slot) && canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(final int slot, final ItemStack stack, final Direction direction) {
        final MachineProfile profile = machineProfile();
        if (profile.extractsOutput(direction, slot)) {
            return true;
        }
        if ("alchemical_oven".equals(profile.recipeType())) {
            return profile.extractsFuelRemainder(direction, slot) && stack.is(Items.BUCKET);
        }
        return profile.extractsFuelRemainder(direction, slot)
            && (level == null || burnDuration(level, stack) <= 0);
    }

    private int burnDuration(final Level level, final ItemStack stack) {
        return CookingFuels.burnDuration(level, stack, this);
    }

    public static void registerCapabilities(final RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
            Capabilities.Item.BLOCK,
            ModBlockEntities.MAGIC_MACHINE.get(),
            WorldlyContainerWrapper::new
        );
        event.registerBlockEntity(
            Capabilities.Fluid.BLOCK,
            ModBlockEntities.MAGIC_MACHINE.get(),
            (machine, side) -> {
                if (machine.machineProfile().supportsFluids()) {
                    return machine.fluidPort;
                }
                return ResourceHandlerUtil.isEmpty(machine.fluidTank) ? null : machine.legacyFluidHandler;
            }
        );
    }

    @Override
    public void setItem(final int slot, final ItemStack stack) {
        setItem(slot, stack, false);
    }

    @Override
    public void setItem(final int slot, final ItemStack stack, final boolean insideTransaction) {
        super.setItem(slot, stack, insideTransaction);
        if (ovenProducts > 0 && slot == machineProfile().outputStart() && !stack.isEmpty()) {
            ovenProducts = Math.min(ovenProducts, stack.getCount());
        }
        invalidateRecipeCache();
    }

    @Override
    public ItemStack removeItem(final int slot, final int count) {
        final ItemStack removed = super.removeItem(slot, count);
        if (!removed.isEmpty()) {
            invalidateRecipeCache();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(final int slot) {
        final ItemStack removed = super.removeItemNoUpdate(slot);
        if (!removed.isEmpty()) {
            invalidateRecipeCache();
        }
        return removed;
    }

    @Override
    public void preRemoveSideEffects(final BlockPos pos, final BlockState state) {
        if (level instanceof ServerLevel server) kettle.release(server, pos);
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    public void clearContent() {
        super.clearContent();
        ovenProducts = 0;
        invalidateRecipeCache();
    }

    public boolean igniteBrazier() {
        if (!"brazier".equals(machineKind())) {
            return false;
        }
        final MachineProfile profile = machineProfile();
        final boolean hasIngredient = items.stream().limit(profile.inputSlots()).anyMatch(stack -> !stack.isEmpty());
        final ItemStack ash = new ItemStack(ModItems.ALL.get("ingredient_ash_wood").get());
        final ItemStack output = items.get(profile.outputStart());
        final boolean outputAcceptsAsh = output.isEmpty()
            || ItemStack.isSameItemSameComponents(output, ash) && output.getCount() == 1;
        if (!BrazierEffectRuntime.canIgnite(
            hasIngredient,
            outputAcceptsAsh,
            brazierIgnited
        )) {
            return false;
        }
        if (output.isEmpty()) {
            items.set(profile.outputStart(), ash);
        }
        brazierIgnited = true;
        invalidateRecipeCache();
        setChanged();
        if (level != null) {
            updateMachineDisplay(level, worldPosition, getBlockState());
        }
        return true;
    }

    private boolean hasBrazierAsh(final MachineProfile profile) {
        final ItemStack output = items.get(profile.outputStart());
        return output.is(ModItems.ALL.get("ingredient_ash_wood").get()) && !output.isEmpty();
    }

    public int extinguishBrazier() {
        if (!"brazier".equals(machineKind())) {
            return 0;
        }
        final MachineProfile profile = machineProfile();
        final boolean hasContents = brazierIgnited || items.stream().anyMatch(stack -> !stack.isEmpty());
        if (!hasContents) {
            return -1;
        }
        final int cleared = (int) items.stream().filter(stack -> !stack.isEmpty()).count();
        java.util.stream.IntStream.range(0, getContainerSize()).forEach(slot -> items.set(slot, ItemStack.EMPTY));
        brazierIgnited = false;
        brazierBurnExtension = 0;
        resetProgress();
        invalidateRecipeCache();
        setChanged();
        if (level != null) {
            updateMachineDisplay(level, worldPosition, getBlockState());
        }
        return cleared;
    }

    @Override
    protected AbstractContainerMenu createMenu(final int containerId, final Inventory inventory) {
        recoverLegacyOverflow(inventory.player);
        claimKettleBrewer(inventory.player);
        if ("cauldron".equals(machineKind()) && level instanceof ServerLevel server) {
            customBottler = inventory.player.getUUID();
            bottlerUntil = server.getGameTime() + KettleBrewerContext.CLAIM_WINDOW_TICKS;
        }
        return new MachineMenu(containerId, inventory, this, machineKind());
    }

    @Override
    protected void loadAdditional(final ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        final MachineInventoryMigration.Result migration = MachineInventoryMigration.migrate(
            machineKind(),
            input.getIntOr("MachineInventoryVersion", 0),
            items,
            (slot, stack) -> MachineRecipeManager.INSTANCE.acceptsInput(machineProfile(), slot, stack)
        );
        items = migration.inventory();
        pendingInventoryMigrationSave = migration.migrated();
        legacyMachineOverflow = Stream.concat(
            input.read("LegacyMachineOverflow", ItemStack.CODEC.listOf()).orElse(List.of()).stream(),
            migration.overflow().stream()
        ).map(ItemStack::copy).toList();
        burnTime = input.getIntOr("BurnTime", 0);
        if ("alchemical_oven".equals(machineKind())) {
            ovenProducts = Math.clamp(input.getIntOr("OvenProducts", 0), 0, items.get(machineProfile().outputStart()).getCount());
            ovenExperiencePerItem = input.getFloatOr("OvenExperiencePerItem", 0);
        }
        progress = input.getIntOr("Progress", 0);
        activeRecipe = input.getStringOr("ActiveRecipe", "");
        brazierBurnExtension = Math.max(0, input.getIntOr("BrazierBurnExtension", 0));
        if (migration.migrated()) {
            burnTime = 0;
            progress = 0;
            activeRecipe = "";
            brazierBurnExtension = 0;
        }
        visibleContents = input.read("OpenContents", OpenMachineContents.CODEC).orElse(OpenMachineContents.EMPTY);
        machineDisplay = input.read("MachineDisplay", MachineDisplay.CODEC)
            .orElseGet(() -> readLegacyMachineDisplay(input));
        customBrewState = input.read("CustomBrewState", CustomBrewCauldronState.CODEC)
            .orElse(CustomBrewCauldronState.EMPTY);
        cauldronChalkCircles = input.read("CauldronChalkCircles", CauldronChalkCircles.State.CODEC)
            .orElse(CauldronChalkCircles.State.EMPTY);
        brazierIgnited = BrazierEffectRuntime.restoreIgnitionAfterMigration(
            input.getBooleanOr("BrazierIgnited", false),
            migration.migrated()
        );
        brazierRedstonePowered = input.getBooleanOr("BrazierRedstonePowered", false);
        fluidTank.deserialize(input.childOrEmpty("FluidTank"));
        if (ResourceHandlerUtil.isEmpty(fluidTank)) {
            input.read("FluidTank", FluidStack.CODEC).ifPresent(stack ->
                fluidTank.set(0, FluidResource.of(stack), Math.min(stack.getAmount(), FLUID_CAPACITY))
            );
        }
        pendingSilverDeposits = input.getIntOr("PendingSilverDeposits", 0);
        input.getIntArray("ObservedGold").filter(saved -> saved.length == observedGold.length)
            .ifPresent(saved -> System.arraycopy(saved, 0, observedGold, 0, saved.length));
        kettleBrewer = KettleBrewerContext.restored(input.read("KettleBrewer", UUIDUtil.CODEC));
        kettle.load(input);
        silverVatFurnaceObserver.restore(input.childrenListOrEmpty("SilverVatFurnaces").stream().collect(
            java.util.stream.Collectors.toMap(
                entry -> entry.getLongOr("Position", 0L),
                entry -> entry.getIntOr("Progress", 0),
                Math::max
            )
        ));
        invalidateRecipeCache();
        cauldron.load(input);
        if (getFluidAmount() == 0) cauldron.empty();
        ritualTicks = Math.clamp(input.getIntOr("BrewRitualTicks", 0), 0, 10_000);
    }

    @Override
    protected void saveAdditional(final ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("MachineInventoryVersion", MachineInventoryMigration.CURRENT_VERSION);
        output.putInt("BurnTime", burnTime);
        if (ovenProducts > 0) {
            output.putInt("OvenProducts", Math.min(ovenProducts, items.get(machineProfile().outputStart()).getCount()));
            output.putFloat("OvenExperiencePerItem", ovenExperiencePerItem);
        }
        output.putInt("Progress", progress);
        output.putString("ActiveRecipe", activeRecipe);
        output.putInt("BrazierBurnExtension", brazierBurnExtension);
        if (!legacyMachineOverflow.isEmpty()) {
            output.store("LegacyMachineOverflow", ItemStack.CODEC.listOf(), legacyMachineOverflow);
        }
        output.store("MachineDisplay", MachineDisplay.CODEC, machineDisplay);
        output.store("CustomBrewState", CustomBrewCauldronState.CODEC, customBrewState);
        output.store("CauldronChalkCircles", CauldronChalkCircles.State.CODEC, cauldronChalkCircles);
        cauldron.save(output);
        output.putInt("BrewRitualTicks", ritualTicks);
        output.putBoolean("BrazierIgnited", brazierIgnited);
        output.putBoolean("BrazierRedstonePowered", brazierRedstonePowered);
        output.putInt("PendingSilverDeposits", pendingSilverDeposits);
        if (observedGold[0] >= 0 || observedGold[1] >= 0 || observedGold[2] >= 0 || observedGold[3] >= 0) {
            output.putIntArray("ObservedGold", observedGold.clone());
        }
        kettleBrewer.activeBrewer().ifPresent(brewer -> output.store("KettleBrewer", UUIDUtil.CODEC, brewer));
        kettle.save(output);
        final ValueOutput.ValueOutputList observedFurnaces = output.childrenList("SilverVatFurnaces");
        silverVatFurnaceObserver.snapshot().forEach((position, observedProgress) -> {
            final ValueOutput observed = observedFurnaces.addChild();
            observed.putLong("Position", position);
            observed.putInt("Progress", observedProgress);
        });
        if (!ResourceHandlerUtil.isEmpty(fluidTank)) {
            fluidTank.serialize(output.child("FluidTank"));
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(final HolderLookup.Provider registries) {
        final CompoundTag tag = new CompoundTag();
        final OpenMachineContents contents = sampleVisibleContents();
        if (!contents.equals(OpenMachineContents.EMPTY)) {
            tag.store("OpenContents", OpenMachineContents.CODEC, contents);
        }
        tag.store("MachineDisplay", MachineDisplay.CODEC, machineDisplay);
        tag.store("CustomBrewState", CustomBrewCauldronState.CODEC, customBrewState);
        tag.store("CauldronChalkCircles", CauldronChalkCircles.State.CODEC, cauldronChalkCircles);
        return tag;
    }

    private static MachineDisplay readLegacyMachineDisplay(final ValueInput input) {
        final int missingSize = Math.clamp(input.getIntOr("CauldronMissingSize", 0), 0, 6);
        final int wrongSize = Math.clamp(input.getIntOr("CauldronWrongSize", 0), 0, 6);
        final List<MachineRecipeManager.MissingInput> missing = java.util.stream.IntStream.range(0, missingSize)
            .mapToObj(index -> new MachineRecipeManager.MissingInput(
                input.getStringOr("CauldronMissingId" + index, ""),
                input.getIntOr("CauldronMissingCount" + index, 0)
            ))
            .filter(entry -> !entry.ingredient().isBlank() && entry.count() > 0)
            .toList();
        final List<MachineRecipeManager.WrongInput> wrong = java.util.stream.IntStream.range(0, wrongSize)
            .mapToObj(index -> new MachineRecipeManager.WrongInput(
                input.getStringOr("CauldronWrongId" + index, ""),
                input.getIntOr("CauldronWrongCount" + index, 0)
            ))
            .filter(entry -> !entry.item().isBlank() && entry.count() > 0)
            .toList();
        final MachineRecipeManager.Diagnostic diagnostic = new MachineRecipeManager.Diagnostic(
            input.getStringOr("CauldronRecipe", ""),
            input.getStringOr("CauldronOutput", ""),
            input.getIntOr("CauldronTime", 0),
            missing,
            wrong
        );
        return new MachineDisplay(
            diagnostic,
            MachineStatus.fromId(input.getStringOr("CauldronStatus", "empty")),
            input.getIntOr("CauldronProgress", 0)
        );
    }

    private int processingTarget(final MachineRecipeDefinition recipe) {
        return (int) Math.min(
            Integer.MAX_VALUE,
            (long) recipe.processingTime() + Math.max(0, brazierBurnExtension)
        );
    }

    private void extendBrazierBurn(final int cropsDrained) {
        if (cropsDrained <= 0) {
            return;
        }
        final long extension = (long) brazierBurnExtension + cropsDrained * 800L;
        brazierBurnExtension = (int) Math.min(Integer.MAX_VALUE, extension);
        setChanged();
    }

    private void recoverLegacyOverflow(final Player player) {
        if (legacyMachineOverflow.isEmpty()) {
            return;
        }
        final List<ItemStack> recovered = legacyMachineOverflow;
        legacyMachineOverflow = List.of();
        setChanged();
        recovered.stream().map(ItemStack::copy).forEach(stack -> {
            player.getInventory().add(stack);
            if (!stack.isEmpty()) {
                player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        });
    }

    public void dropLegacyOverflow(final Level level, final BlockPos pos) {
        if (legacyMachineOverflow.isEmpty()) {
            return;
        }
        legacyMachineOverflow.forEach(stack -> Containers.dropItemStack(
            level,
            pos.getX() + 0.5,
            pos.getY() + 1.0,
            pos.getZ() + 0.5,
            stack.copy()
        ));
        legacyMachineOverflow = List.of();
        setChanged();
    }

    private void persistCompletedInventoryMigration() {
        if (!pendingInventoryMigrationSave) {
            return;
        }
        pendingInventoryMigrationSave = false;
        setChanged();
    }

    public record MachineMenuSnapshot(
        int progressPercent,
        int statusOrdinal,
        int fluidAmount,
        int availableAltarPower,
        int requiredAltarPower,
        int totalAltarPower,
        int altarMillipowerPerTick,
        int powerModeOrdinal
    ) {
    }

    // The tank stores liquid volume separately from the paid ingredients. Cached pipe handles must
    // never see a mixed brew as water, even when attached before the first ingredient dissolved.
    private final class FluidPort implements ResourceHandler<FluidResource> {
        private final boolean acceptsInput;

        private FluidPort(final boolean acceptsInput) {
            this.acceptsInput = acceptsInput;
        }

        @Override
        public int size() {
            return fluidTank.size();
        }

        @Override
        public FluidResource getResource(final int tank) {
            return cauldron.mixed() ? FluidResource.EMPTY : fluidTank.getResource(tank);
        }

        @Override
        public long getAmountAsLong(final int tank) {
            return cauldron.mixed() ? 0 : fluidTank.getAmountAsLong(tank);
        }

        @Override
        public long getCapacityAsLong(final int tank, final FluidResource resource) {
            return fluidTank.getCapacityAsLong(tank, resource);
        }

        @Override
        public boolean isValid(final int tank, final FluidResource resource) {
            return acceptsInput && !cauldron.mixed() && fluidTank.isValid(tank, resource);
        }

        @Override
        public int insert(
            final int tank,
            final FluidResource resource,
            final int amount,
            final TransactionContext transaction
        ) {
            return acceptsInput && !cauldron.mixed() ? fluidTank.insert(tank, resource, amount, transaction) : 0;
        }

        @Override
        public int extract(
            final int tank,
            final FluidResource resource,
            final int amount,
            final TransactionContext transaction
        ) {
            return cauldron.mixed() ? 0 : fluidTank.extract(tank, resource, amount, transaction);
        }
    }
}
