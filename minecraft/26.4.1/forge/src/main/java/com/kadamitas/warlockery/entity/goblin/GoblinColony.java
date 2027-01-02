package com.kadamitas.warlockery.entity.goblin;

import com.kadamitas.warlockery.block.BoundStatueData;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.StatueBlock;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.item.WaystoneState;
import com.kadamitas.warlockery.magic.BranchWorship;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/** A removable assignment. Fitting a collar never creates a permanent merchant contract. */
public final class GoblinColony {
    enum Role { FREE, PRAY, MINE, PROCESS, LOG }

    final HobgoblinTimber timber = new HobgoblinTimber();
    private Role role = Role.FREE;
    private Optional<UUID> owner = Optional.empty();
    private BlockPos heart = BlockPos.ZERO;
    private String dimension = "";

    Role role() { return role; }
    public boolean assigned() { return role != Role.FREE; }
    public boolean prayingAt(final BlockPos pos) { return role == Role.PRAY && heart.equals(pos); }
    boolean mining() { return role == Role.MINE; }
    Optional<UUID> owner() { return owner; }

    private static InteractionResult tell(final Player player, final String key) {
        player.sendOverlayMessage(Component.translatable("message.warlockery.colony." + key));
        return InteractionResult.SUCCESS;
    }

    /** Empty-hand inspection is read-only. Only the patron can see crew problems and reserve. */
    public static boolean inspect(final ServerLevel level, final BlockPos heart, final Player player) {
        final BoundStatueData data = BoundStatueData.get(level);
        if (data.binding(heart).filter(b -> b.targets(player)).isEmpty()) return false;
        final var built = HollowCrown.find(level, heart);
        final var guide = HollowCrown.guide(level, heart, built);
        player.sendSystemMessage(guide.next().copy().withStyle(ChatFormatting.AQUA));
        if (guide.repair().isPresent()) {
            player.sendSystemMessage(guide.repair().get().copy().withStyle(ChatFormatting.YELLOW));
        }
        final String problem = issue(level, heart, player, built);
        final boolean working = switch (problem) {
            case "ok", "bottom", "carrying", "bringing" -> true;
            default -> false;
        };
        player.sendOverlayMessage(Component.translatable("message.warlockery.colony." + problem)
            .withStyle(working ? ChatFormatting.GREEN : ChatFormatting.GOLD)
            .append(Component.literal("   " + data.quarryMana(heart) + "/" + BoundStatueData.MAX_QUARRY_MANA)
                .withStyle(ChatFormatting.AQUA)));
        return true;
    }

    static String issue(final ServerLevel level, final BlockPos heart, final Player owner,
                        final Optional<HollowCrown> built) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return "griefing";
        // Only inspect loaded members. The quarry can reach the world floor, far below the statue.
        final int radius = GoblinQuarryPlan.MAX_WIDTH / 2 + 12;
        final var crew = BoundedEntityQuery.collect(level, AbstractGoblinMerchantEntity.class,
            new AABB(heart.getX() - radius, level.getMinY(), heart.getZ() - radius,
                heart.getX() + radius + 1, heart.getY() + 33, heart.getZ() + radius + 1),
            worker -> worker.isAlive() && worker.colony().assigned() && worker.colony().heart.equals(heart)
                && worker.colony().owner.filter(owner.getUUID()::equals).isPresent(), 64);
        if (built.isPresent() && crew.stream().anyMatch(w -> w.colony().mining())
            && GoblinQuarryPlan.markedWidth(level, built.get()) == 0) return "markers";
        if (crew.stream().noneMatch(w -> w.colony().prayingAt(heart) && w.isPrayingTo(heart))) return "prayer";
        if (crew.stream().allMatch(w -> w.colony().prayingAt(heart))) return "worker";
        if (!BoundStatueData.get(level).spendQuarryMana(heart, 0)) return "power";
        String result = "ok";
        for (final var worker : crew) {
            if (worker.colony().prayingAt(heart)) continue;
            final String issue = switch (worker.colony().role) {
                case MINE -> ((GoblinEntity) worker).quarry().issue((GoblinEntity) worker, level);
                case PROCESS -> HobgoblinProcessing.issue(worker, level, heart);
                case LOG -> HobgoblinTimber.issue((HobgoblinEntity) worker, level, heart);
                default -> "ok";
            };
            // A fault anywhere in the crew takes priority over a routine delivery.
            switch (issue) {
                case "ok" -> { }
                case "bringing" -> result = issue;
                case "carrying" -> { if (!result.equals("bringing")) result = issue; }
                case "bottom" -> { if (result.equals("ok")) result = issue; }
                default -> { return issue; }
            }
        }
        return result;
    }

    public static InteractionResult interactStatue(final ServerLevel level, final BlockPos heart,
                                                   final Player player, final ItemStack stack) {
        final BoundStatueData data = BoundStatueData.get(level);
        final boolean stop = stack.is(Items.STICK) && data.isQuarryEnabled(heart);
        if (!stop && !stack.is(WarlockeryTags.Items.SERVITUDE_COLLARS)) return InteractionResult.PASS;
        if (player.isSpectator() || data.binding(heart).filter(b -> b.targets(player)).isEmpty()
            || !MagicBlockProtection.mayUse(level, heart, player)) return tell(player, "attune");
        if (stop) {
            data.disableQuarry(heart);
            return tell(player, "stop");
        }
        WaystoneState.write(stack, level.dimension().identifier(), heart);
        return tell(player, "ready");
    }

    InteractionResult interact(final AbstractGoblinMerchantEntity worker, final Player player,
                               final InteractionHand hand) {
        final ItemStack item = player.getItemInHand(hand);
        final boolean fitting = item.is(WarlockeryTags.Items.SERVITUDE_COLLARS);
        if (!fitting && !worker.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.SERVITUDE_COLLARS)
            && !assigned()) return InteractionResult.PASS;
        if (player.isSpectator()) return InteractionResult.FAIL;
        if (!(worker.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (item.is(Items.SHEARS)) {
            release(worker);
            item.hurtAndBreak(1, player, hand.asEquipmentSlot());
            return tell(player, "free");
        }
        if (assigned()) {
            if (owner.filter(player.getUUID()::equals).isPresent() && worker.isAlive() && !worker.isBaby()) {
                final boolean pick = mining() && worker instanceof GoblinEntity
                    && item.is(WarlockeryTags.Items.HOBGOBLIN_MINING_TOOLS);
                if (pick || role == Role.LOG && worker instanceof HobgoblinEntity && item.is(ItemTags.AXES)) {
                    final ItemStack previous = worker.getMainHandItem().copy();
                    worker.interruptMining();
                    worker.equipToolSlot(item.consumeAndReturn(1, player));
                    if (!previous.isEmpty()) worker.spawnAtLocation(level, previous);
                    if (pick) worker.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
                    return InteractionResult.SUCCESS;
                }
                if (mining() && worker instanceof GoblinEntity miner && item.is(Items.COBBLESTONE)) {
                    GoblinQuarrySupplies.offer(miner, player, item);
                    return InteractionResult.SUCCESS;
                }
            }
            return tell(player, role.name().toLowerCase(Locale.ROOT));
        }
        if (!fitting) return InteractionResult.PASS;
        final var target = WaystoneState.read(item).filter(p -> p.dimension().equals(level.dimension().identifier()));
        if (target.isEmpty()) return tell(player, "attune");
        final BlockPos statue = target.get().position();
        final Optional<BlockPos> furnace = player.isSecondaryUseActive() && worker instanceof GoblinEntity goblin
            ? HobgoblinProcessing.nearbyFurnace(goblin, level, statue) : Optional.empty();
        final Role order = !player.isSecondaryUseActive() ? Role.PRAY
            : worker instanceof HobgoblinEntity ? Role.LOG : furnace.isPresent() ? Role.PROCESS : Role.MINE;
        if (!MagicBlockProtection.mayUse(level, statue, player)
            || !bind(worker, level, statue, player.getUUID(), order, item)) return tell(player, "refused");
        furnace.ifPresent(pos -> HobgoblinProcessing.assign(worker, level, pos));
        if (!player.hasInfiniteMaterials()) item.shrink(1);
        return tell(player, role.name().toLowerCase(Locale.ROOT));
    }

    boolean bind(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final BlockPos statue,
                 final UUID patron, final Role job) {
        return bind(worker, level, statue, patron, job, new ItemStack(ModItems.ALL.get("servitude_collar").get()));
    }

    private boolean bind(final AbstractGoblinMerchantEntity worker, final ServerLevel level, final BlockPos statue,
                         final UUID patron, final Role job, final ItemStack collar) {
        final BoundStatueData data = BoundStatueData.get(level);
        if (assigned() || job == Role.FREE || !worker.isAlive() || worker.isTrading() || worker.isBaby()
            || worker.getTarget() != null || !worker.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
            || CreatureBehaviorState.owner(worker).isPresent() || !level.isLoaded(statue)
            || !statue.closerToCenterThan(worker.position(), 32)
            || !(level.getBlockState(statue).getBlock() instanceof StatueBlock)
            || data.binding(statue).filter(b -> b.targetId().equals(patron)).isEmpty()) return false;
        if (worker instanceof GoblinEntity goblin) {
            if (job == Role.LOG || goblin.isAssaultMember()
                || job == Role.MINE && !goblin.quarry().start(level, statue, goblin)) return false;
            GoblinEnclaveRuntime.cancelAction(goblin, level, "collar");
        } else if (worker instanceof HobgoblinEntity traveler) {
            if (job != Role.PRAY && job != Role.LOG) return false;
            HobgoblinJourneyRuntime.cancelJob(traveler, level, "collar");
        } else return false;
        worker.endPrayer();
        worker.interruptMining();
        worker.getNavigation().stop();
        worker.setItemSlot(EquipmentSlot.CHEST, collar.copyWithCount(1));
        role = job;
        worker.syncColonyRole();
        owner = Optional.of(patron);
        dimension = level.dimension().identifier().toString();
        heart = statue.immutable();
        data.enableQuarry(heart);
        return true;
    }

    void release(final AbstractGoblinMerchantEntity worker) {
        if (!assigned() && !worker.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.SERVITUDE_COLLARS)) return;
        if (role == Role.PROCESS) HobgoblinProcessing.release(worker);
        if (role == Role.LOG && worker instanceof HobgoblinEntity logger) {
            HobgoblinForestry.release(logger);
            HobgoblinTimber.release(logger);
        }
        role = Role.FREE;
        worker.syncColonyRole();
        owner = Optional.empty();
        worker.endPrayer();
        worker.interruptMining();
        worker.getNavigation().stop();
        if (worker instanceof GoblinEntity goblin) goblin.quarry().clear(goblin);
        final ItemStack collar = worker.getItemBySlot(EquipmentSlot.CHEST);
        if (collar.is(WarlockeryTags.Items.SERVITUDE_COLLARS) && worker.level() instanceof ServerLevel level) {
            worker.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            worker.spawnAtLocation(level, collar);
            worker.playSound(SoundEvents.SHEEP_SHEAR, 1, 1);
        }
    }

    void tick(final AbstractGoblinMerchantEntity worker, final ServerLevel level) {
        final BoundStatueData data = BoundStatueData.get(level);
        if (owner.isEmpty() || !dimension.equals(level.dimension().identifier().toString()) || worker.isBaby()
            || !worker.getItemBySlot(EquipmentSlot.CHEST).is(WarlockeryTags.Items.SERVITUDE_COLLARS)
            || !data.isQuarryEnabled(heart) || data.binding(heart).map(b -> b.targetId()).filter(owner.get()::equals).isEmpty()) {
            release(worker);
            return;
        }
        if (!level.isLoaded(heart)) {
            if (worker instanceof GoblinEntity goblin) goblin.setReturningLoad(false);
            worker.endPrayer();
            worker.interruptMining();
            return;
        }
        if (role == Role.PRAY) {
            BranchWorship.tickPrayer(worker, level, heart);
        } else if (worker instanceof GoblinEntity miner && role == Role.MINE) {
            miner.quarry().tick(miner, level);
        } else if (level.getGameRules().get(GameRules.MOB_GRIEFING) && level.getPlayerByUUID(owner.get()) != null) {
            if (role == Role.PROCESS) {
                // Existing Hobgoblin furnace crews keep their station and any unfinished batch until released.
                HobgoblinProcessing.tick(worker, level, heart);
            } else if (role == Role.LOG && worker instanceof HobgoblinEntity logger
                && logger.tickCount % GoblinEnclaveRules.NAVIGATION_INTERVAL_TICKS == 0
                && logger.isAlive() && !logger.isTrading() && logger.getTarget() == null
                && !logger.isOnFire() && !logger.isInLava() && !HobgoblinTimber.deliver(logger, level, heart)) {
                HobgoblinForestry.tick(logger, level, heart);
            }
        }
    }

    void save(final ValueOutput out) {
        if (!assigned()) return;
        out.store("WarlockeryColonyOwner", UUIDUtil.CODEC, owner.get());
        out.store("WarlockeryColonyHeart", BlockPos.CODEC, heart);
        out.putString("WarlockeryColonyWorld", dimension);
        out.putString("WarlockeryColonyJob", role.name());
        if (role == Role.LOG) timber.save(out);
    }

    void load(final ValueInput input) {
        role = Role.FREE;
        timber.load(input);
        owner = input.read("WarlockeryColonyOwner", UUIDUtil.CODEC);
        final var pos = input.read("WarlockeryColonyHeart", BlockPos.CODEC);
        if (owner.isEmpty() || pos.isEmpty()) return;
        dimension = input.getStringOr("WarlockeryColonyWorld", "");
        heart = pos.get();
        final String job = input.getStringOr("WarlockeryColonyJob", "");
        for (final Role candidate : Role.values()) {
            if (candidate.name().equals(job)) role = candidate;
        }
    }
}
