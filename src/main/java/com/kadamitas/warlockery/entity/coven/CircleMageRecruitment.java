package com.kadamitas.warlockery.entity.coven;

import com.kadamitas.warlockery.brew.BrewItem;
import com.kadamitas.warlockery.brew.BrewKind;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.entity.EntityPresence;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.item.CovenRosterData;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.ModSounds;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import com.kadamitas.warlockery.util.DataParsing;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** One offer per mage. Once accepted, only the player who took the task can hand in its goods. */
public final class CircleMageRecruitment {
    private static final String KEY = "WarlockeryCovenTrial";
    private static final String PROOF = "WarlockeryTrialMage";
    private static final String TEXT = "message.warlockery.coven.trial.";
    private static final Job[] JOBS = Job.values();

    enum Job {
        SPIDER("spider", 1, () -> Items.SPIDER_EYE, EntityTypes.SPIDER),
        ZOMBIE("zombie", 1, () -> Items.ROTTEN_FLESH, EntityTypes.ZOMBIE),
        HEART("heart", 1, () -> ModItems.ALL.get("demonheart").get(), null),
        BALL("ball", 1, () -> ModItems.ALL.get("crystalball").get(), null),
        BONES("bones", 30, () -> Items.BONE, null),
        BREW("brew", 5, () -> ModItems.ALL.get("brew_grotesque").get(), null),
        STONE("stone", 1, () -> ModItems.ALL.get("ingredient_necro_stone").get(), null);

        final String id;
        final int count;
        final Supplier<Item> item;
        final @Nullable EntityType<? extends Mob> pet;

        Job(String id, int count, Supplier<Item> item, @Nullable EntityType<? extends Mob> pet) {
            this.id = id;
            this.count = count;
            this.item = item;
            this.pet = pet;
        }

        Component goods() {
            return item.get().getDefaultInstance().getHoverName();
        }

        boolean matches(final CircleMageEntity mage, final ItemStack stack) {
            // Both versions of the bottled kettle ingredient have the same drink effect.
            if (this == BREW) return stack.getItem() instanceof BrewItem brew && brew.kind() == BrewKind.GROTESQUE;
            if (!stack.is(item.get())) return false;
            if (pet == null) return true;
            final var data = stack.get(DataComponents.CUSTOM_DATA);
            return data != null && mage.getStringUUID().equals(data.copyTag().getStringOr(PROOF, ""));
        }

        boolean start(final CircleMageEntity mage, final Player player, final ServerLevel level) {
            if (pet == null) return true;
            if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
            final Mob enemy = pet.create(level, EntitySpawnReason.EVENT);
            if (enemy == null) return false;
            enemy.snapTo(mage.getX(), mage.getY(), mage.getZ(), mage.getYRot(), 0.0F);
            enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
            enemy.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(5.0);
            enemy.setHealth(enemy.getMaxHealth());
            enemy.setPersistenceRequired();
            enemy.setCanPickUpLoot(false);
            enemy.setCustomName(Component.translatable(TEXT + "pet", mage.getDisplayName()));
            if (this == ZOMBIE) {
                enemy.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.SKELETON_SKULL));
                enemy.setDropChance(EquipmentSlot.HEAD, 0.0F);
            }
            // Vanilla persists guaranteed equipment drops across saves, including the mage's mark.
            final ItemStack proof = new ItemStack(item.get());
            proof.set(DataComponents.CUSTOM_NAME, Component.translatable(TEXT + "proof", mage.getDisplayName(), proof.getHoverName()));
            CustomData.update(DataComponents.CUSTOM_DATA, proof, tag -> tag.putString(PROOF, mage.getStringUUID()));
            enemy.setItemSlot(EquipmentSlot.OFFHAND, proof);
            enemy.setGuaranteedDrop(EquipmentSlot.OFFHAND);
            enemy.setTarget(player);
            if (!level.addFreshEntity(enemy)) return false;
            level.sendParticles(ParticleTypes.WITCH, enemy.getX(), enemy.getY(0.5), enemy.getZ(), 16, 0.4, 0.6, 0.4, 0);
            return true;
        }
    }

    private record Trial(UUID player, Job job, int left, boolean accepted) {}
    private @Nullable Trial trial;

    void save(final ValueOutput output) {
        if (trial == null) return;
        final var tag = new CompoundTag();
        tag.putString("Player", trial.player().toString());
        tag.putString("Job", trial.job().id);
        tag.putInt("Left", trial.left());
        tag.putBoolean("Accepted", trial.accepted());
        output.store(KEY, CompoundTag.CODEC, tag);
    }

    void load(final ValueInput input) {
        trial = input.read(KEY, CompoundTag.CODEC)
            .flatMap(tag -> DataParsing.uuid(tag.getStringOr("Player", "")).flatMap(owner ->
                Arrays.stream(JOBS).filter(job -> job.id.equals(tag.getStringOr("Job", ""))).findFirst()
                    .map(job -> new Trial(owner, job, Math.clamp(tag.getIntOr("Left", job.count), 1, job.count),
                        tag.getBooleanOr("Accepted", false)))))
            .orElse(null);
    }

    public static InteractionResult interact(final CircleMageEntity mage, final ServerLevel level,
                                             final Player player, final ItemStack held) {
        return mage.recruitment().talk(mage, level, player, held);
    }

    private static boolean hasFamiliar(final ServerLevel level, final Player player) {
        return EntityPresence.familiarBody(level, player.getUUID()).filter(EntityPresence::isBoundFamiliar).isPresent()
            || BoundedEntityQuery.any(level, Mob.class, player.getBoundingBox().inflate(12.0),
                body -> body.isAlive() && body.typeHolder().is(WarlockeryTags.EntityTypes.FAMILIARS)
                    && CreatureBehaviorState.isOwnedBy(body, player.getUUID()));
    }

    private InteractionResult talk(final CircleMageEntity mage, final ServerLevel level,
                                   final Player player, final ItemStack held) {
        final UUID playerId = player.getUUID();
        final CovenRosterData roster = CovenRosterData.get(level);
        final var owner = CreatureBehaviorState.owner(mage).or(() -> roster.ownerOf(mage.getUUID()));
        if (owner.isPresent()) {
            if (!owner.get().equals(playerId)) return CircleMageRuntime.rejectConflictingOwner(mage, level, player);
            return CircleMageRuntime.acknowledgeExistingBinding(mage, level, player);
        }
        if (SpiritWorldRuntime.isSpiritWorld(level)) return say(player, "spirit");
        if (!mage.isAlive() || mage.getTarget() != null || mage.isPassenger() || mage.isVehicle() || mage.isLeashed()) return say(player, "busy");
        level.playSound(null, mage.getX(), mage.getY(), mage.getZ(),
            ModSounds.voice(CreatureKind.CIRCLE_MAGE).ambient().get(), SoundSource.PLAYERS, 0.6F,
            trial == null ? 0.9F : trial.accepted() ? 1.0F : 1.1F);
        final boolean mine = trial != null && trial.player().equals(playerId);
        if (!mine && trial != null && trial.accepted()) return say(player, "busy");
        if (roster.count(playerId) >= CircleMageRules.MAX_COVEN_MAGES) {
            if (mine) trial = null;
            player.sendSystemMessage(Component.translatable("message.warlockery.creature.coven_full"));
            return InteractionResult.SUCCESS;
        }
        if (!mine) {
            if (!hasFamiliar(level, player)) {
                player.sendSystemMessage(Component.translatable("message.warlockery.creature.familiar_required", mage.getDisplayName()));
                return InteractionResult.SUCCESS;
            }
            final Job job = JOBS[mage.getRandom().nextInt(JOBS.length)];
            mage.setPersistenceRequired();
            trial = new Trial(playerId, job, job.count, false);
            return job.pet == null
                ? say(player, "offer", job.count, job.goods())
                : say(player, "challenge", job.pet.getDescription(), job.goods());
        }
        final Job job = trial.job();
        if (!trial.accepted()) {
            if (!job.start(mage, player, level)) return say(player, "cannot_start");
            trial = new Trial(playerId, job, trial.left(), true);
            return request(player, trial);
        }
        if (!job.matches(mage, held)) {
            return request(player, trial);
        }
        if (trial.left() > 1) {
            held.shrink(1);
            trial = new Trial(playerId, job, trial.left() - 1, true);
            return request(player, trial);
        }
        if (!roster.register(playerId, mage.getUUID())) return say(player, "busy");
        if (!CreatureBehaviorState.bind(mage, playerId)) {
            roster.unregister(mage.getUUID());
            return CircleMageRuntime.rejectConflictingOwner(mage, level, player);
        }
        held.shrink(1);
        trial = null;
        CircleMageRuntime.onRecruited(mage, level);
        mage.returnToCoven(level);
        return say(player, "joined", mage.getDisplayName());
    }

    private static InteractionResult request(final Player player, final Trial trial) {
        return trial.job().pet == null
            ? say(player, "bring", trial.left(), trial.job().goods())
            : say(player, "proof_needed", trial.job().goods());
    }

    private static InteractionResult say(final Player player, final String key, final Object... arguments) {
        player.sendSystemMessage(Component.translatable(TEXT + key, arguments));
        return InteractionResult.SUCCESS;
    }
}
