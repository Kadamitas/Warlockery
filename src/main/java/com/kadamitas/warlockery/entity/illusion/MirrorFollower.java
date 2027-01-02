package com.kadamitas.warlockery.entity.illusion;

import com.kadamitas.warlockery.item.SympatheticBinding;
import com.kadamitas.warlockery.registry.ModItems;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.util.Util;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** The mirror's four mortal rivals and its short-lived, equipment-bearing likeness. */
public final class MirrorFollower extends PathfinderMob {
    public static final int REPLICA = 5;
    private static final int LIFETIME = 200;
    private static final ResolvableProfile NONE = ResolvableProfile.createUnresolved(Util.NIL_UUID);
    private static final EntityDataAccessor<Integer> TYPE =
        SynchedEntityData.defineId(MirrorFollower.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ResolvableProfile> FACE =
        SynchedEntityData.defineId(MirrorFollower.class, EntityDataSerializers.RESOLVABLE_PROFILE);
    private static final List<EquipmentSlot> COPIED_SLOTS = List.of(
        EquipmentSlot.MAINHAND, EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
    private @Nullable UUID maker;
    private int remaining = -1;

    public MirrorFollower(final EntityType<? extends MirrorFollower> type, final Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.3).build();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MoveTowardsRestrictionGoal(this, 2.0));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(5, new RandomStrollGoal(this, 0.8));
    }

    @Override
    protected void defineSynchedData(final SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TYPE, 1);
        builder.define(FACE, NONE);
    }

    public int followerType() {
        return entityData.get(TYPE);
    }

    public ResolvableProfile face() {
        return entityData.get(FACE);
    }

    public void asRival(final int type, final String name) {
        entityData.set(TYPE, Math.clamp(type, 1, 4));
        setCustomName(Component.literal(name));
    }

    public void asReplica(final ServerLevel level, final @Nullable SympatheticBinding binding) {
        entityData.set(TYPE, REPLICA);
        remaining = LIFETIME;
        setCustomName(Component.literal(binding == null ? "Steve" : binding.targetName()));
        if (binding == null) return;
        maker = binding.targetId();
        final ServerPlayer player = level.getServer().getPlayerList().getPlayer(maker);
        // A charge is bound to its maker, even when they are wearing another face.
        if (player != null) entityData.set(FACE, ResolvableProfile.createResolved(player.getGameProfile()));
        else if (StringUtil.isValidPlayerName(binding.targetName())) {
            entityData.set(FACE, ResolvableProfile.createResolved(new GameProfile(maker, binding.targetName())));
        } else entityData.set(FACE, ResolvableProfile.createUnresolved(maker));
    }

    private @Nullable ServerPlayer makerIn(final ServerLevel level) {
        return maker != null && level.getEntity(maker) instanceof ServerPlayer player ? player : null;
    }

    /** A stolen charge still distracts monsters attacking its maker, never the thrower's pursuers. */
    public void attract(final ServerLevel level) {
        final ServerPlayer player = makerIn(level);
        if (player == null) return;
        for (Monster enemy : level.getEntitiesOfClass(Monster.class, getBoundingBox().inflate(16, 8, 16),
            mob -> mob.isAlive() && mob.getTarget() == player)) {
            enemy.setLastHurtByMob(this);
            enemy.setTarget(this);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive() || followerType() != REPLICA) return;
        if (remaining == LIFETIME) {
            final ServerPlayer player = makerIn(level);
            if (player != null) {
                for (EquipmentSlot slot : COPIED_SLOTS) {
                    setItemSlot(slot, player.getItemBySlot(slot).copy());
                    setDropChance(slot, 0.0F);
                }
            }
        }
        if (--remaining <= 0) discard();
        else if ((LIFETIME - remaining) % 40 == 5) attract(level);
    }

    @Override
    protected void dropCustomDeathLoot(final ServerLevel level, final DamageSource source, final boolean killedByPlayer) {
        // Never run normal mob equipment drops for a reflected outfit.
        if (followerType() != REPLICA) {
            spawnAtLocation(level, new ItemStack(ModItems.ALL.get("ingredient_heartofgold").get()), 0.1F);
        }
    }

    @Override
    protected void dropEquipment(final ServerLevel level) {}

    @Override
    protected int getBaseExperienceReward(final ServerLevel level) {
        return 0;
    }

    @Override
    protected void addAdditionalSaveData(final ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("FollowerType", followerType());
        if (followerType() == REPLICA) {
            output.putInt("TicksToLive", remaining);
            if (maker != null) output.store("Maker", UUIDUtil.CODEC, maker);
            output.store("Skin", ResolvableProfile.CODEC, face());
        }
    }

    @Override
    protected void readAdditionalSaveData(final ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(TYPE, Math.clamp(input.getIntOr("FollowerType", 1), 1, REPLICA));
        if (followerType() == REPLICA) {
            remaining = Math.clamp(input.getIntOr("TicksToLive", LIFETIME), 1, LIFETIME);
            maker = input.read("Maker", UUIDUtil.CODEC).orElse(null);
            entityData.set(FACE, input.read("Skin", ResolvableProfile.CODEC).orElse(NONE));
        }
    }
}
