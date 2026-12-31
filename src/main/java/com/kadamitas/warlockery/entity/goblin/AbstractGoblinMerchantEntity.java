package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.entity.ArcaneCreature;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.EntityPresentationSync;
import com.kadamitas.warlockery.entity.behavior.RouteRequest;
import com.kadamitas.warlockery.entity.behavior.ScanEnvelope;
import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Shared trading and combat for goblin merchants. Each family controls navigation and targets. */
public abstract class AbstractGoblinMerchantEntity extends AbstractVillager implements ArcaneCreature {
    public static final float BABY_RENDER_SCALE = 0.62F;
    private static final float BABY_DIMENSION_SCALE = 0.55F;
    protected static final String PROFESSION_KEY = "WarlockeryGoblinProfession";

    private int tradeRecovery;
    private final GoblinColony colony = new GoblinColony();
    private final GoblinRescue rescue = new GoblinRescue();

    public final GoblinColony colony() { return colony; }
    final GoblinRescue rescue() { return rescue; }

    public enum WorkGesture { NONE, EARTH, TIMBER, FIT, PASS, GREET }

    private static final int WORK_TICKS = 10;
    private static final int PICK_IMPACT_TICK = 8;
    private static final int PICK_END_TICK = 15;
    private static final int PICK_APPROACH_TICKS = 12;
    private static final EntityDataAccessor<Byte> DATA_PRESENTATION_PROFESSION =
        SynchedEntityData.defineId(AbstractGoblinMerchantEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> DATA_PICK_START =
        SynchedEntityData.defineId(AbstractGoblinMerchantEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<BlockPos> DATA_PICK_TARGET =
        SynchedEntityData.defineId(AbstractGoblinMerchantEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Boolean> DATA_PICK_HIT =
        SynchedEntityData.defineId(AbstractGoblinMerchantEntity.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Byte> DATA_WORK_GESTURE =
        SynchedEntityData.defineId(AbstractGoblinMerchantEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> DATA_WORK_START =
        SynchedEntityData.defineId(AbstractGoblinMerchantEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<BlockPos> DATA_WORK_TARGET =
        SynchedEntityData.defineId(AbstractGoblinMerchantEntity.class, EntityDataSerializers.BLOCK_POS);

    private static final EntityDataAccessor<Byte> DATA_COLONY_ROLE =
        SynchedEntityData.defineId(AbstractGoblinMerchantEntity.class, EntityDataSerializers.BYTE);

    private int pickApproachTicks;
    private @Nullable BlockState miningBlock;
    private ItemStack miningTool = ItemStack.EMPTY;
    private long miningCheckedAt = -1L;

    private GoblinProfession goblinProfession = GoblinProfession.FALLBACK;

    private int prayerTicks;
    private int prayerDuration;
    private @Nullable BlockPos prayerStatue;

    public final boolean isWorshipping() {
        return prayerTicks > 0;
    }

    public final boolean isPrayingTo(final BlockPos statue) {
        return isWorshipping() && statue.equals(prayerStatue);
    }

    public final void endPrayer() {
        prayerTicks = 0;
        prayerStatue = null;
    }

    /** Assigned prayer replaces the ordinary AI tick. Renew it without the random invitation delay. */
    public final void sustainPrayer(final BlockPos statue) {
        tickPrayer();
        if (!isPrayingTo(statue)) {
            prayerStatue = statue.immutable();
            prayerTicks = 600;
        }
    }

    public final void inviteToPrayer(final BlockPos statue) {
        if (!(this instanceof GoblinEntity || this instanceof HobgoblinEntity)
            || colony().assigned() || isWorshipping() || getRandom().nextInt(3) == 0) return;
        if (prayerDuration == 0) prayerDuration = 601 + getRandom().nextInt(10);
        prayerTicks = prayerDuration;
        prayerStatue = statue.immutable();
        getNavigation().moveTo(statue.getX(), statue.getY(), statue.getZ(), .4);
    }

    protected final boolean tickPrayer() {
        if (!isWorshipping()) {
            return false;
        }
        if (prayerTicks > 1 || getRandom().nextInt(3) != 0) {
            prayerTicks--;
        }
        return true;
    }

    protected AbstractGoblinMerchantEntity(
        final EntityType<? extends AbstractVillager> type,
        final Level level
    ) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PRESENTATION_PROFESSION, EntityPresentationSync.encode(GoblinProfession.FALLBACK));
        builder.define(DATA_PICK_START, -1L);
        builder.define(DATA_PICK_TARGET, BlockPos.ZERO);
        builder.define(DATA_PICK_HIT, false);
        builder.define(DATA_WORK_GESTURE, EntityPresentationSync.encode(WorkGesture.NONE));
        builder.define(DATA_WORK_START, -1L);
        builder.define(DATA_WORK_TARGET, BlockPos.ZERO);
        builder.define(DATA_COLONY_ROLE, EntityPresentationSync.encode(GoblinColony.Role.FREE));
    }

    /** Temporary vanilla geometry has no inventory, collision, loot or saved counterpart. */
    public static final class WorkPreview extends Display.BlockDisplay {
        private final AbstractGoblinMerchantEntity builder;
        private final long expires;

        public WorkPreview(final ServerLevel level, final AbstractGoblinMerchantEntity builder,
                           final BlockPos position, final BlockState state, final int duration) {
            super(EntityTypes.BLOCK_DISPLAY, level);
            this.builder = builder;
            expires = level.getGameTime() + duration;
            final var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            output.store(TAG_BLOCK_STATE, BlockState.CODEC, state);
            readAdditionalSaveData(TagValueInput.create(
                ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult()));
            setPos(position.getX(), position.getY(), position.getZ());
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        public void tick() {
            super.tick();
            if (!builder.isAlive() || builder.isNoAi() || builder.isWorshipping() || builder.level() != level()
                || level().getGameTime() >= expires) {
                discard();
            }
        }
    }

    /** Start a single work stage. The reach makes contact on tick five, then withdraws. */
    public final void showWork(final WorkGesture gesture, final BlockPos target) {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (gesture == WorkGesture.NONE || !canShowWork()) {
            clearWork();
            return;
        }
        entityData.set(DATA_WORK_TARGET, target.immutable());
        EntityPresentationSync.setPhase(entityData, DATA_WORK_GESTURE, gesture);
        entityData.set(DATA_WORK_START, level.getGameTime());
    }

    public final WorkGesture workGesture() {
        return workAge(0.0F) < 0.0F ? WorkGesture.NONE
            : EntityPresentationSync.decode(entityData.get(DATA_WORK_GESTURE), WorkGesture.NONE);
    }

    public final float workAge(final float partialTicks) {
        final long start = entityData.get(DATA_WORK_START);
        if (start < 0L) {
            return -1.0F;
        }
        final float age = Math.max(0.0F, level().getGameTime() - start + partialTicks);
        return age < WORK_TICKS ? age : -1.0F;
    }

    public final @Nullable BlockPos workTarget() {
        return workAge(0.0F) < 0.0F ? null : entityData.get(DATA_WORK_TARGET);
    }

    private boolean canShowWork() {
        return isAlive() && hurtTime <= 0 && getTarget() == null && !isWorshipping() && miningAge(0.0F) < 0.0F;
    }

    private void clearWork() {
        if (entityData.get(DATA_WORK_START) >= 0L) {
            entityData.set(DATA_WORK_START, -1L);
            EntityPresentationSync.setPhase(entityData, DATA_WORK_GESTURE, WorkGesture.NONE);
            entityData.set(DATA_WORK_TARGET, BlockPos.ZERO);
        }
    }

    @Override
    public boolean hurtServer(final ServerLevel level, final DamageSource source, final float amount) {
        final boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && amount > 0.0F) {
            clearWork();
        }
        return hurt;
    }

    /** The work clock is shared by all trackers. Only a confirmed break can show the follow-through. */
    public final float miningAge(final float partialTicks) {
        final long start = entityData.get(DATA_PICK_START);
        if (start < 0L) {
            return -1.0F;
        }
        final float age = Math.max(0.0F, level().getGameTime() - start + partialTicks);
        if (age >= PICK_END_TICK) {
            return -1.0F;
        }
        return entityData.get(DATA_PICK_HIT) ? Math.max(PICK_IMPACT_TICK, age)
            : Math.min(Math.nextDown((float) PICK_IMPACT_TICK), age);
    }

    public final @Nullable BlockPos miningTarget() {
        return miningAge(0.0F) < 0.0F ? null : entityData.get(DATA_PICK_TARGET);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        if (tradeRecovery > 0 && !isTrading() && isAlive() && --tradeRecovery == 0) {
            GoblinExchange.recover(getOffers(), getRandom());
            addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200));
        }
        if (entityData.get(DATA_WORK_START) >= 0L) {
            final WorkGesture gesture = workGesture();
            if (gesture == WorkGesture.NONE || !canShowWork()) {
                clearWork();
            } else {
                final Vec3 center = Vec3.atCenterOf(entityData.get(DATA_WORK_TARGET));
                aimAt(gesture == WorkGesture.GREET || gesture == WorkGesture.PASS
                    ? center.add(0.0D, 0.4D, 0.0D) : center);
            }
        }
        if (miningCheckedAt >= 0L) {
            // Disabled AI, prayer and other skipped work ticks cannot put a swing on hold.
            if (miningBlock != null ? miningCheckedAt != level.getGameTime()
                : level.getGameTime() - entityData.get(DATA_PICK_START) >= PICK_END_TICK) {
                clearMining();
            }
        }
    }

    /** Give an existing work route time to bring the pick closer, without stranding a valid job. */
    final boolean approachMiningTarget(final BlockPos position, final int leaseTicks) {
        final double dx = position.getX() + 0.5D - getX();
        final double dz = position.getZ() + 0.5D - getZ();
        if (windingPick() || dx * dx + dz * dz <= 1.5D * 1.5D || leaseTicks <= PICK_IMPACT_TICK + 2
            || pickApproachTicks >= PICK_APPROACH_TICKS || (pickApproachTicks > 0 && getNavigation().isDone())) {
            return false;
        }
        pickApproachTicks++;
        return true;
    }

    final boolean windingPick() {
        return miningBlock != null;
    }

    enum PickStep { WINDUP, STRIKE, CANCEL }

    /** Called only after the owning job validates its claim, authority, reach and target each tick. */
    final PickStep advancePick(final ServerLevel level, final BlockPos position, final BlockState block) {
        final long now = level.getGameTime();
        if (miningBlock == null) {
            clearWork();
            miningBlock = block;
            miningTool = getMainHandItem().copy();
            entityData.set(DATA_PICK_TARGET, position.immutable());
            entityData.set(DATA_PICK_START, now);
            entityData.set(DATA_PICK_HIT, false);
        } else if (!position.equals(entityData.get(DATA_PICK_TARGET)) || block != miningBlock
            || !ItemStack.matches(miningTool, getMainHandItem()) || now > miningCheckedAt + 1L) {
            return PickStep.CANCEL;
        }
        miningCheckedAt = now;
        getNavigation().stop();
        aimAt(Vec3.atCenterOf(position));
        return now - entityData.get(DATA_PICK_START) >= PICK_IMPACT_TICK ? PickStep.STRIKE : PickStep.WINDUP;
    }

    private void aimAt(final Vec3 center) {
        final double dx = center.x - getX();
        final double dz = center.z - getZ();
        if (dx * dx + dz * dz > 1.0E-4D) {
            final float facing = (float) Math.toDegrees(Math.atan2(-dx, dz));
            setYRot(Mth.approachDegrees(getYRot(), facing, 40.0F));
            setYBodyRot(getYRot());
        }
        getLookControl().setLookAt(center.x, center.y, center.z, 40.0F, 40.0F);
    }

    final void confirmPickHit() {
        entityData.set(DATA_PICK_HIT, true);
        miningBlock = null;
        miningTool = ItemStack.EMPTY;
    }

    final void interruptMining() {
        pickApproachTicks = 0;
        if (miningBlock != null) {
            clearMining();
        }
    }

    private void clearMining() {
        pickApproachTicks = 0;
        miningCheckedAt = -1L;
        miningBlock = null;
        miningTool = ItemStack.EMPTY;
        entityData.set(DATA_PICK_START, -1L);
        entityData.set(DATA_PICK_TARGET, BlockPos.ZERO);
        entityData.set(DATA_PICK_HIT, false);
    }

    // ---------------------------------------------------------------- profession

    public GoblinProfession goblinProfession() {
        return goblinProfession;
    }

    /** Names can be changed with a name tag. The profession always comes from the merchant's job. */
    public final GoblinProfession presentationProfession() {
        return EntityPresentationSync.decode(entityData.get(DATA_PRESENTATION_PROFESSION), GoblinProfession.FALLBACK);
    }

    final void syncColonyRole() {
        EntityPresentationSync.setPhase(entityData, DATA_COLONY_ROLE, colony.role());
    }

    private GoblinColony.Role colonyRole() {
        return EntityPresentationSync.decode(entityData.get(DATA_COLONY_ROLE), GoblinColony.Role.FREE);
    }

    /** The collar changes the visible job without replacing the merchant's name tag or trade data. */
    @Override
    public Component getName() {
        final String key = switch (colonyRole()) {
            case FREE -> null;
            case PRAY -> "message.warlockery.colony." + speciesTranslationKey() + "_prayer";
            case PROCESS -> "message.warlockery.colony.smelter";
            case MINE -> getMainHandItem().is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS)
                ? professionDisplayNameKey("goblin", GoblinProfession.MINER) : "message.warlockery.colony.hauler";
        };
        if (key == null) return super.getName();
        final var job = Component.translatable(key);
        final var label = isProfessionDisplayName(getCustomName(), speciesTranslationKey())
            ? job : super.getName().copy().append(" · ").append(job);
        if (this instanceof GoblinEntity goblin && goblin.returningLoad()) {
            label.append(" · ").append(Component.translatable("message.warlockery.colony.returning"));
        }
        return label;
    }

    final boolean canAcceptMiningTool() {
        final GoblinProfession job = level().isClientSide() ? presentationProfession() : goblinProfession();
        final var role = colonyRole();
        return isAlive() && !isBaby() && (role == GoblinColony.Role.FREE
            ? job == GoblinProfession.MINER : role == GoblinColony.Role.MINE);
    }

    /**
     * Changing the profession invalidates the seeded offer list, which is rebuilt lazily.
     *
     * <p>The displayed name is refreshed unconditionally, including when the requested profession
     * equals the current field value. The field initialises to {@link GoblinProfession#FALLBACK} and
     * finalizeSpawn rolls uniformly over four values, so an early return here would leave one
     * spawned Goblin in four with no custom name at all - the retained 1.4 body named every Goblin
     * unconditionally, and the displayed name is an immutable public invariant.</p>
     */
    public void setGoblinProfession(final GoblinProfession profession) {
        final GoblinProfession updated = profession == null ? GoblinProfession.FALLBACK : profession;
        if (updated != goblinProfession) {
            interruptMining();
            goblinProfession = updated;
            EntityPresentationSync.setPhase(entityData, DATA_PRESENTATION_PROFESSION, updated);
            // Null, not clear(): AbstractVillager.getOffers() only reseeds when the field is null,
            // so clearing it would leave the merchant permanently empty instead of rebuilding.
            offers = null;
            tradeRecovery = 0;
        }
        refreshDisplayName();
    }

    /**
     * The exact existing displayed profession name. Localization keys are immutable public surface.
     *
     * <p>A name the player assigned, with a name tag or an anvil, is never overwritten. Only a name
     * this class itself wrote, or no name at all, is refreshed, so a renamed Goblin keeps its name
     * across profession changes and across every reload.</p>
     */
    protected void refreshDisplayName() {
        if (!isProfessionDisplayName(getCustomName(), speciesTranslationKey())) {
            return;
        }
        setCustomName(professionDisplayName());
        setCustomNameVisible(true);
    }

    protected Component professionDisplayName() {
        return Component.translatable(professionDisplayNameKey(speciesTranslationKey(), goblinProfession));
    }

    static String professionDisplayNameKey(final String species, final GoblinProfession profession) {
        return "entity.warlockery." + species + ".profession." + profession.id();
    }

    /**
     * True when the given name is absent or is one this class wrote, that is a name the body owns
     * and may replace. A literal name, or any translatable key outside this species' own profession
     * family, belongs to the player and is left alone.
     */
    static boolean isProfessionDisplayName(final @Nullable Component name, final String species) {
        if (name == null) {
            return true;
        }
        if (!(name.getContents() instanceof TranslatableContents contents)) {
            return false;
        }
        for (final GoblinProfession profession : GoblinProfession.values()) {
            if (contents.getKey().equals(professionDisplayNameKey(species, profession))) {
                return true;
            }
        }
        return false;
    }

    /** State snapshots change much more often than the profession or the displayed name. */
    final void syncStateProfession(final GoblinProfession profession) {
        if (profession != goblinProfession || !hasCustomName()) {
            setGoblinProfession(profession);
        }
    }

    /** Keep the active path and its speed update when a work or travel request repeats. */
    final boolean navigateToBlock(final BlockPos destination, final double speed) {
        final var navigation = getNavigation();
        if (RouteRequest.continuePath(this, destination, speed)) return true;
        final double x = destination.getX() + 0.5D;
        final double z = destination.getZ() + 0.5D;
        if (navigation.isDone() && onGround() && distanceToSqr(x, destination.getY(), z) <= 0.25D) {
            return true;
        }
        return navigation.moveTo(x, destination.getY(), z, speed);
    }

    final Optional<ItemEntity> nearestLooseItem(
        final ServerLevel level, final double radius, final double vertical, final int limit
    ) {
        ItemEntity nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (final ItemEntity item : BoundedEntityQuery.collect(
            level, ItemEntity.class, getBoundingBox().inflate(radius, vertical, radius),
            item -> item.isAlive() && wantsToPickUp(level, item.getItem()), limit
        )) {
            final double distance = distanceToSqr(item);
            if (nearest == null || Double.compare(distance, best) < 0) {
                nearest = item;
                best = distance;
            }
        }
        return Optional.ofNullable(nearest);
    }

    /** Each job rotates independently, even when two jobs use the same survey budget. */
    enum WorkScan {
        MINING(5, 2), DEPOSIT(6, 3), FLOWER(4, 1), LOG(6, 4), BED(8, 4), CAMP(6, 2);

        private static final int COUNT = values().length;
        private final ScanEnvelope envelope;

        WorkScan(final int horizontal, final int vertical) {
            envelope = ScanEnvelope.of(horizontal, vertical);
        }

        static int[] newCursors() {
            final int[] cursors = new int[COUNT];
            java.util.Arrays.fill(cursors, -1);
            return cursors;
        }

        Optional<BlockPos> find(
            final AbstractGoblinMerchantEntity merchant, final ServerLevel level,
            final int[] cursors, final int readCap, final Predicate<BlockPos> accepts
        ) {
            final int cursor = cursors[ordinal()] < 0
                ? envelope.seedCursor(merchant.getUUID(), readCap) : cursors[ordinal()];
            final Optional<BlockPos> result = merchant.nearestScannedBlock(
                level, envelope, cursor, readCap, readCap, accepts);
            cursors[ordinal()] = envelope.advanceCursor(readCap, cursor);
            return result;
        }
    }

    final Optional<BlockPos> nearestScannedBlock(
        final ServerLevel level, final ScanEnvelope envelope, final int cursor, final int readCap,
        final int retentionCap, final Predicate<BlockPos> accepts
    ) {
        final BlockPos origin = blockPosition();
        BlockPos nearest = null;
        double best = Double.POSITIVE_INFINITY;
        int reads = 0;
        int retained = 0;
        for (final BlockPos offset : envelope.window(readCap, cursor)) {
            final BlockPos candidate = origin.offset(offset);
            if (!level.getWorldBorder().isWithinBounds(candidate) || !level.isLoaded(candidate)) {
                continue;
            }
            reads++;
            if (accepts.test(candidate)) {
                final double distance = candidate.distToCenterSqr(position());
                if (nearest == null || Double.compare(distance, best) < 0) {
                    nearest = candidate.immutable();
                    best = distance;
                }
                if (++retained >= retentionCap) {
                    break;
                }
            }
        }
        if (this instanceof GoblinEntity goblin) {
            goblin.goblinCounters().chargedBlockReads += reads;
        }
        return Optional.ofNullable(nearest);
    }

    protected abstract String speciesTranslationKey();

    protected abstract ModSounds.CreatureSoundSet soundSet();

    // ---------------------------------------------------------------- merchant progression

    /** Merchant level 1-5, owned by the concrete body's own versioned state. */
    public abstract int merchantLevel();

    /** Records earned merchant XP; the concrete body decides how it maps to a level. */
    protected abstract void awardMerchantXp(int xp);

    /** True only when the body's runtime says a trade may currently start or continue. */
    protected abstract boolean safeToTrade();

    @Override
    public void notifyTrade(final MerchantOffer offer) {
        super.notifyTrade(offer);
        if (!(level() instanceof ServerLevel) || !ordinaryMerchant()) return;
        final Player buyer = getTradingPlayer();
        if (buyer != null) {
            if (this instanceof GoblinEntity resident) GoblinEnclaveRuntime.onTradeCompleted(resident, buyer);
            if (this instanceof HobgoblinEntity traveler) HobgoblinJourneyRuntime.onTradeCompleted(traveler, buyer);
        }
        if (!getOffers().isEmpty() && getOffers().getLast() == offer) {
            tradeRecovery = GoblinExchange.RECOVERY_TICKS;
        }
    }

    private boolean ordinaryMerchant() {
        return this instanceof GoblinEntity || this instanceof HobgoblinEntity;
    }

    @Override
    protected void rewardTradeXp(final MerchantOffer offer) {
        if (offer.shouldRewardExp()) {
            awardMerchantXp(offer.getXp());
        }
    }

    @Override
    protected void updateTrades(final ServerLevel level) {
        getOffers().addAll(GoblinTradeCatalog.createOffers(
            creatureKind(),
            goblinProfession,
            GoblinEnclaveRules.offerSeed(getUUID(), goblinProfession, merchantLevel()),
            merchantLevel()
        ));
        if (ordinaryMerchant()) GoblinExchange.initialize(goblinProfession, getOffers());
    }

    /**
     * Ordinary merchant interaction only. There is no gossip pricing, no Hero discount, and no
     * requirement to own a workstation POI: a trade opens when the body is alive, adult, not
     * already trading, and its runtime considers the moment safe.
     */
    @Override
    protected InteractionResult mobInteract(final Player player, final InteractionHand hand) {
        final ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.VILLAGER_SPAWN_EGG) || !isAlive() || isTrading()
            || player.isSecondaryUseActive()) {
            return super.mobInteract(player, hand);
        }
        if (isBaby() || isWorshipping() || !safeToTrade()) {
            setUnhappyCounter(40);
            return InteractionResult.SUCCESS;
        }
        if (level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (getOffers().isEmpty()) {
            setUnhappyCounter(40);
            if (hand == InteractionHand.MAIN_HAND) {
                player.awardStat(Stats.TALKED_TO_VILLAGER);
            }
            return InteractionResult.CONSUME;
        }
        if (hand == InteractionHand.MAIN_HAND) {
            player.awardStat(Stats.TALKED_TO_VILLAGER);
        }
        if (this instanceof HobgoblinEntity traveler) HobgoblinJourneyRuntime.preparePrices(traveler, player);
        setTradingPlayer(player);
        openTradingScreen(player, getDisplayName(), merchantLevel());
        return InteractionResult.SUCCESS;
    }

    // ---------------------------------------------------------------- body

    @Override
    public EntityDimensions getDefaultDimensions(final Pose pose) {
        final EntityDimensions dimensions = getType().getDimensions();
        return isBaby() ? dimensions.scale(BABY_DIMENSION_SCALE) : dimensions;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isTrading() ? soundSet().trade().get() : ModSounds.voice(creatureKind()).ambient().get();
    }

    @Override
    protected SoundEvent getHurtSound(final DamageSource source) {
        return ModSounds.voice(creatureKind()).hurt().get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.voice(creatureKind()).death().get();
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return soundSet().trade().get();
    }

    @Override
    protected SoundEvent getTradeUpdatedSound(final boolean validTrade) {
        return (validTrade ? soundSet().trade() : soundSet().reject()).get();
    }

    /** The existing work sound event, emitted only through the owning runtime's rate limiter. */
    public void playWorkSound() {
        makeSound(soundSet().work().get());
    }

    // ---------------------------------------------------------------- persistence

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        colony.save(output);
        output.putString(PROFESSION_KEY, goblinProfession.id());
        output.putInt("WarlockeryPrayerTicks", prayerTicks);
        if (isWorshipping() && prayerStatue != null) output.store("WarlockeryPrayerStatue", BlockPos.CODEC, prayerStatue);
        if (tradeRecovery > 0) output.putInt("WarlockeryTradeRecovery", tradeRecovery);
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        colony.load(input);
        syncColonyRole();
        clearMining();
        clearWork();
        prayerStatue = input.read("WarlockeryPrayerStatue", BlockPos.CODEC).orElse(null);
        // Old saves had no prayer destination. Let the next pulse invite the worker again.
        prayerTicks = prayerStatue == null ? 0 : Math.clamp(input.getIntOr("WarlockeryPrayerTicks", 0), 0, 610);
        goblinProfession = GoblinProfession.byId(
            input.getStringOr(PROFESSION_KEY, GoblinProfession.FALLBACK.id())
        );
        EntityPresentationSync.setPhase(entityData, DATA_PRESENTATION_PROFESSION, goblinProfession);
        if (ordinaryMerchant()) {
            tradeRecovery = Math.clamp(input.getIntOr("WarlockeryTradeRecovery", 0), 0, GoblinExchange.RECOVERY_TICKS);
            if (offers != null) GoblinExchange.initialize(goblinProfession, offers);
        }
        // refreshDisplayName is already a no-op for a player-assigned name; the explicit guard
            // keeps the intent obvious at the reload seam, which is where a rename gets clobbered.
        if (!hasCustomName()) {
            refreshDisplayName();
        }
    }

    int firstCollectibleSlot() {
        final var inventory = getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.is(WarlockeryTags.Items.HOBGOBLIN_COLLECTIBLES)) {
                return slot;
            }
        }
        return -1;
    }

    Stream<ItemStack> inventoryStacks() {
        final var inventory = getInventory();
        return IntStream.range(0, inventory.getContainerSize())
            .mapToObj(inventory::getItem)
            .filter(stack -> !stack.isEmpty());
    }

    int countInventory(final Predicate<ItemStack> predicate) {
        final var inventory = getInventory();
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            final ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && predicate.test(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    void consumeInventory(final Predicate<ItemStack> predicate, final int amount) {
        final var inventory = getInventory();
        int remaining = amount;
        for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
            final ItemStack stack = inventory.getItem(slot);
            if (predicate.test(stack)) {
                final int consumed = Math.min(stack.getCount(), remaining);
                stack.shrink(consumed);
                remaining -= consumed;
            }
        }
    }

    static int miningCooldown(final boolean enhancedTool) {
        return enhancedTool ? 4 : 60;
    }

    @Override
    protected void registerGoals() {
        final float lookRange = this instanceof GoblinPatronEntity ? 12.0F : 8.0F;
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new AttackOnlyMeleeGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, lookRange));
        goalSelector.addGoal(9, ArcaneCreature.lookOnly(this));
    }

    protected boolean meleeEnabled() {
        return true;
    }

    public int operationalTargetGoalCount() {
        return targetSelector.getAvailableGoals().size();
    }

    public List<String> operationalGoalNames() {
        return goalSelector.getAvailableGoals().stream()
            .map(goal -> goal.getGoal().getClass().getSimpleName())
            .toList();
    }

    /** Face the target without requesting a path. Recheck permission before each hit. */
    private static final class AttackOnlyMeleeGoal extends Goal {
        private static final int COOLDOWN_TICKS = 20;
        private final AbstractGoblinMerchantEntity goblin;
        private int cooldown;

        private AttackOnlyMeleeGoal(final AbstractGoblinMerchantEntity goblin) {
            this.goblin = goblin;
            setFlags(EnumSet.of(Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            final LivingEntity target = goblin.getTarget();
            return target != null && target.isAlive() && goblin.meleeEnabled() && goblin.canAttack(target);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void stop() {
            cooldown = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            final LivingEntity target = goblin.getTarget();
            if (target == null || !(goblin.level() instanceof ServerLevel level)) {
                return;
            }
            goblin.getLookControl().setLookAt(target, 30.0F, 30.0F);
            if (cooldown > 0) {
                cooldown--;
                return;
            }
            if (!goblin.isWithinMeleeAttackRange(target)) {
                return;
            }
            // Second revalidation immediately before the commit.
            if (!target.isAlive() || !goblin.canAttack(target)) {
                goblin.setTarget(null);
                return;
            }
            cooldown = COOLDOWN_TICKS;
            goblin.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            goblin.doHurtTarget(level, target);
        }
    }

    @Override
    protected void checkSupportingBlock(final boolean grounded, final @Nullable Vec3 movement) {
        if (!grounded || !ArcaneCreature.stillSupported(this)) {
            super.checkSupportingBlock(grounded, movement);
        }
    }
}
