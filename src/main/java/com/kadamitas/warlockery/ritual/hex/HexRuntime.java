package com.kadamitas.warlockery.ritual.hex;

import com.kadamitas.warlockery.brew.BrewNightmare;
import com.kadamitas.warlockery.dream.SpiritWorldRuntime;
import com.kadamitas.warlockery.entity.spectral.SpectralSteedEntity;
import com.kadamitas.warlockery.entity.BoundedEntityQuery;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterEntity;
import com.kadamitas.warlockery.entity.lycan.WerewolfHunterRuntime;
import com.kadamitas.warlockery.item.DollItem;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jspecify.annotations.Nullable;

public final class HexRuntime {
    private static final List<EquipmentSlot> WORN = List.of(
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    );

    private static final String HUNTER_TRIGGER = "WarlockeryHunterTrigger";
    private static final List<Holder<MobEffect>> AILMENTS = List.of(
        MobEffects.POISON, MobEffects.WEAKNESS, MobEffects.BLINDNESS, MobEffects.MINING_FATIGUE, MobEffects.SLOWNESS
    );

    private HexRuntime() {
    }

    public static void tick(final EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity target)
            || !(target.level() instanceof ServerLevel level)) {
            return;
        }
        final var data = target.getPersistentData();
        if (data.isEmpty() || HexEntityMarkers.hasMarker(data) && tickTemporaryEntity(level, target)) {
            return;
        }
        if (target instanceof ServerPlayer player && player.tickCount % 100 == 1 && data.contains(HUNTER_TRIGGER)
            && level.getGameTime() >= data.getLongOr(HUNTER_TRIGGER, 0L) && level.getRandom().nextInt(100) == 0) {
            data.remove(HUNTER_TRIGGER);
            int spawned = 0;
            for (int i = 0; i < 3 && spawned < 2; i++) {
                if (spawnThreat(level, player, ModEntities.ALL.get("werewolf_hunter").get(), null, 3, 8)) spawned++;
            }
        }
        if (HexState.hasStoredHexes(data)) {
            HexState.removeExpired(target).forEach(kind -> clearEffects(target, kind));
            HexState.active(target).forEach(kind -> tickActiveHex(level, target, kind));
        }
    }

    public static void handleDrops(final LivingDropsEvent event) {
        if (HexEntityMarkers.isTemporary(event.getEntity())) {
            event.getDrops().clear();
        }
    }

    public static void apply(final LivingEntity target, final HexKind kind, final int durationTicks) {
        apply(target, kind, durationTicks, 1);
    }

    public static void apply(final LivingEntity target, final HexKind kind, final int durationTicks, final int rank) {
        HexState.apply(target, kind, durationTicks, rank);
        refreshMarkerEffects(target, kind);
    }

    public static void remove(final LivingEntity target, final HexKind kind) {
        HexState.remove(target, kind);
        clearEffects(target, kind);
    }

    public static void clearEffects(final LivingEntity target, final HexKind kind) {
        kind.markerEffects().forEach(effect -> target.removeEffect(effect.effect()));
        if (kind == HexKind.MISFORTUNE) cleanse(target);
    }

    public static void cleanse(final LivingEntity target) {
        AILMENTS.forEach(target::removeEffect);
    }

    public static void blackMagic(final @Nullable Player caster) {
        if (caster == null || caster.getRandom().nextInt(10) != 0) return;
        final var data = caster.getPersistentData();
        if (!data.contains(HUNTER_TRIGGER)) data.putLong(HUNTER_TRIGGER, caster.level().getGameTime() + 2400);
    }

    private static void tickActiveHex(final ServerLevel level, final LivingEntity target, final HexKind kind) {
        if (kind == HexKind.HEAT_METAL) {
            if (target.tickCount % 20 == 0) refreshMarkerEffects(target, kind);
            tickHeatMetal(level, target);
            return;
        }
        if (target.tickCount % 20 != 0 && !(kind == HexKind.SINKING && target instanceof Player)) return;
        final int rank = HexState.rank(target, kind);
        switch (kind) {
            case MISFORTUNE -> tickMisfortune(level, target, rank);
            case INSANITY, WAKING_NIGHTMARE -> {
                if (target instanceof ServerPlayer player) tickHallucinations(level, player, kind, rank);
            }
            case OVERHEATING -> {
                if (target.isOnFire() || level.getRandom().nextInt(rank > 2 ? 20 : rank > 1 ? 25 : 30) != 0) return;
                final var biome = level.getBiome(target.blockPosition()).value();
                if (biome.getBaseTemperature() >= 1.5F && (!biome.hasPrecipitation() || !level.isRaining())
                    && !target.isInWater()) target.igniteForSeconds(1 + level.getRandom().nextInt(rank < 4 ? 2 : rank - 1));
            }
            case SINKING -> sink(target, rank);
            default -> { }
        }
    }

    private static void sink(final LivingEntity target, final int rank) {
        // A player's descent is reported by the client. Server velocity alone misses ordinary swimming.
        final var movement = target instanceof ServerPlayer player ? player.getKnownMovement() : target.getDeltaMovement();
        final double vertical;
        if (target instanceof Player player) {
            if (player.isInWater()) {
                if (movement.y >= -0.03 || player.onGround()) return;
                vertical = movement.y * (1.5 + 0.05 * (rank - 1));
            } else {
                if (player.isCreative() || !player.getAbilities().flying || !player.getAbilities().mayfly) return;
                vertical = -0.2;
            }
        } else {
            if (!target.isInWater()) return;
            vertical = movement.y - Math.abs(movement.y) * 0.1 * rank;
        }
        target.setDeltaMovement(movement.x, vertical, movement.z);
        if (target instanceof ServerPlayer player) player.connection.send(new ClientboundSetEntityMotionPacket(player));
    }

    private static void refreshMarkerEffects(final LivingEntity target, final HexKind kind) {
        kind.markerEffects().forEach(effect -> target.addEffect(
            new MobEffectInstance(effect.effect(), 60, effect.amplifier(), true, false)
        ));
    }

    private static void tickMisfortune(final ServerLevel level, final LivingEntity target, final int rank) {
        if (AILMENTS.stream().anyMatch(target::hasEffect) || level.getRandom().nextInt(20) != 0) return;
        switch (level.getRandom().nextInt(rank + 1)) {
            case 0 -> target.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 600, rank - 1));
            case 1 -> target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 600, rank - 1));
            case 2 -> target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, (13 + 2 * rank) * 20, rank - 2));
            case 3 -> target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100 * rank));
            default -> { }
        }
    }

    public static void tickOverheating(final ServerLevel level, final LivingEntity target) {
        if (target.tickCount % 20 != 0) {
            return;
        }
        final var biome = level.getBiome(target.blockPosition());
        if (!(biome.is(WarlockeryTags.Biomes.OVERHEATING) || biome.value().getBaseTemperature() >= 1.0F)
            || target.isInWaterOrRain() || target.hasEffect(MobEffects.FIRE_RESISTANCE)) {
            return;
        }
        target.igniteForSeconds(3.0F);
        target.hurtServer(level, target.damageSources().onFire(), 1.0F);
    }

    private static void tickHeatMetal(final ServerLevel level, final LivingEntity target) {
        if (DollItem.tryBlockHex(target)) {
            HexState.remove(target, HexKind.HEAT_METAL);
            clearEffects(target, HexKind.HEAT_METAL);
            return;
        }
        if (target.tickCount % 20 != 0 || !carriesAffectedMetal(target)) {
            return;
        }
        target.igniteForSeconds(4.0F);
        target.hurtServer(level, target.damageSources().onFire(), 2.0F);
    }

    public static boolean tickSinking(final LivingEntity target) {
        if (!(sinkingFluidHeight(target) > 0.0)) {
            return false;
        }
        target.setSwimming(false);
        target.setSprinting(false);
        final var movement = target.getDeltaMovement();
        target.setDeltaMovement(movement.x * 0.65, Math.min(movement.y, -0.08), movement.z * 0.65);
        return true;
    }

    private static void tickHallucinations(
        final ServerLevel level, final ServerPlayer player, final HexKind kind, final int rank
    ) {
        final boolean nightmare = kind == HexKind.WAKING_NIGHTMARE;
        if (nightmare && SpiritWorldRuntime.isSpiritWorld(level)) {
            HexState.remove(player, kind);
            return;
        }
        final int interval = nightmare ? (rank > 2 ? 60 : 180) : (rank > 2 ? 25 : rank > 1 ? 30 : 35);
        if (level.getRandom().nextInt(interval) != 0) {
            if (!nightmare && rank >= 4 && level.getRandom().nextInt(20) == 0) {
                player.connection.send(new ClientboundSoundPacket(
                    level.getRandom().nextInt(3) == 1 ? Holder.direct(SoundEvents.ENDERMAN_AMBIENT)
                        : SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE,
                    player.getX(), player.getY(), player.getZ(), 1, 1, level.getRandom().nextLong()));
            }
            return;
        }
        if (nightmare) {
            final String tag = BrewNightmare.wakingTag(player);
            if (!BoundedEntityQuery.collect(
                level, Mob.class, player.getBoundingBox().inflate(16.0, 8.0, 16.0),
                entity -> entity.isAlive() && (entity.entityTags().contains(tag)
                    || HexEntityMarkers.threat(entity)
                        .filter(marker -> marker.kind() == kind && marker.targetId().equals(player.getUUID()))
                        .isPresent()), 1
            ).isEmpty()) return;
        }
        final TagKey<EntityType<?>> tag = nightmare
            ? WarlockeryTags.EntityTypes.WAKING_NIGHTMARE_THREATS
            : WarlockeryTags.EntityTypes.INSANITY_THREATS;
        BuiltInRegistries.ENTITY_TYPE.getRandomElementOf(tag, level.getRandom())
            .ifPresent(holder -> spawnThreat(level, player, holder.value(), kind, nightmare ? 2 : 4, nightmare ? 6 : 9));
    }

    private static int offset(final ServerLevel level, final int min, final int max) {
        final int n = level.getRandom().nextInt(2 * (max - min) + 1);
        return n - max + (n > max - min ? 2 * min : 0);
    }

    private static boolean spawnThreat(final ServerLevel level, final Player target, final EntityType<?> type,
                                       final @Nullable HexKind kind, final int min, final int max) {
        BlockPos pos = target.blockPosition().offset(offset(level, min, max), 0, offset(level, min, max));
        if (!level.isLoaded(pos)) return false;
        while (!level.isEmptyBlock(pos) && pos.getY() < target.getBlockY() + 8) pos = pos.above();
        while (level.isEmptyBlock(pos) && pos.getY() > level.getMinY()) pos = pos.below();
        if (level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above()) || !level.isEmptyBlock(pos.above(2))) return false;
        if (!(type.create(level, EntitySpawnReason.EVENT) instanceof Mob threat)) return false;
        if (kind == HexKind.WAKING_NIGHTMARE && threat instanceof SpectralSteedEntity nightmare) {
            // Initialize the smaller apparition body before the collision check.
            BrewNightmare.haunt(nightmare, target);
            nightmare.addTag(BrewNightmare.wakingTag(target));
        }
        threat.snapTo(pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5);
        if (!level.noCollision(threat)) return false;
        if (kind != null) {
            HexEntityMarkers.markThreat(threat, kind, target.getUUID(), Long.MAX_VALUE);
            if (kind == HexKind.INSANITY) threat.setSilent(true);
        } else if (threat instanceof WerewolfHunterEntity hunter) {
            hunter.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.EVENT, null);
            WerewolfHunterRuntime.assignHuntEvent(
                hunter, hunter.getUUID(), target.getUUID(), target.blockPosition(), level.getGameTime()
            );
        }
        if (threat.getTarget() != target) threat.setTarget(target);
        return level.addFreshEntity(threat);
    }

    private static boolean tickTemporaryEntity(final ServerLevel level, final LivingEntity entity) {
        final var threat = HexEntityMarkers.threat(entity);
        if (threat.isPresent()) {
            tickThreat(level, entity, threat.orElseThrow());
            return true;
        }
        final var toad = HexEntityMarkers.toad(entity);
        if (toad.isPresent()) {
            tickToad(level, entity, toad.orElseThrow());
            return true;
        }
        return false;
    }

    private static void tickThreat(
        final ServerLevel level,
        final LivingEntity entity,
        final HexEntityMarkers.ThreatMarker marker
    ) {
        final Entity resolved = level.getEntity(marker.targetId());
        if (level.getGameTime() >= marker.expiration()
            || !(resolved instanceof LivingEntity target)
            || !target.isAlive()
            || marker.kind() == HexKind.WAKING_NIGHTMARE && (target.distanceToSqr(entity) > 256
                || !BrewNightmare.isHauntedWhileAwake(target))) {
            entity.discard();
            return;
        }
        if (marker.kind() == HexKind.INSANITY && level.getRandom().nextInt(15) == 0) {
            if (entity.getHealth() <= 1.5F) {
                entity.discard();
                return;
            }
            entity.setHealth(entity.getHealth() - 1);
        }
        if (marker.kind() == HexKind.INSANITY && entity instanceof Mob illusion) {
            illusion.getLookControl().setLookAt(target, 30, 30);
            if (illusion.tickCount % 10 == 0) illusion.getNavigation().moveTo(target, 1.0);
            if (target instanceof ServerPlayer player && illusion.distanceToSqr(player) < 64
                && level.getRandom().nextInt(40) == 0) {
                final var sound = illusion.getType() == ModEntities.ALL.get("illusion_spider").get()
                    ? SoundEvents.SPIDER_AMBIENT : illusion.getType() == ModEntities.ALL.get("illusion_zombie").get()
                    ? SoundEvents.ZOMBIE_AMBIENT : null;
                if (sound != null) player.connection.send(new ClientboundSoundPacket(
                    Holder.direct(sound), SoundSource.HOSTILE, illusion.getX(), illusion.getY(), illusion.getZ(),
                    1, 1, level.getRandom().nextLong()));
            }
            return;
        }
        if (entity instanceof SpectralSteedEntity nightmare && marker.kind() == HexKind.WAKING_NIGHTMARE) {
            // Upgrade an existing curse apparition loaded from a pre-haunting save.
            if (!nightmare.isHaunting()) {
                BrewNightmare.haunt(nightmare, target);
                nightmare.addTag(BrewNightmare.wakingTag(target));
            }
        } else if (entity instanceof Mob mob) {
            mob.setTarget(target);
        }
    }

    private static void tickToad(
        final ServerLevel level,
        final LivingEntity toad,
        final HexEntityMarkers.ToadMarker marker
    ) {
        final long gameTime = level.getGameTime();
        if (gameTime >= marker.expiration()) {
            toad.discard();
            return;
        }
        if (marker.role() == ToadRainHex.ToadRole.EXPLOSIVE && gameTime >= marker.detonation()) {
            level.explode(
                toad,
                toad.getX(),
                toad.getY(),
                toad.getZ(),
                1.5F,
                Level.ExplosionInteraction.NONE
            );
            toad.discard();
            return;
        }
        if (marker.role() == ToadRainHex.ToadRole.POISONOUS && toad.tickCount % 20 == 0) {
            level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(toad.blockPosition()).inflate(2.0),
                target -> target != toad && HexEntityMarkers.toad(target).isEmpty()
            ).forEach(target -> target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0)));
        }
    }

    private static boolean carriesAffectedMetal(final LivingEntity target) {
        return affectedByHeat(target.getMainHandItem())
            || affectedByHeat(target.getOffhandItem())
            || WORN.stream().map(target::getItemBySlot).anyMatch(HexRuntime::affectedByHeat);
    }

    private static boolean affectedByHeat(final ItemStack stack) {
        return stack.is(WarlockeryTags.Items.HEAT_METAL_EQUIPMENT)
            && !stack.is(WarlockeryTags.Items.HEAT_METAL_EXEMPT);
    }

    private static double sinkingFluidHeight(final LivingEntity target) {
        final AABB contact = target.getFluidInteractionBox();
        if (contact == null) {
            return 0.0;
        }
        final Level level = target.level();
        final int minX = Mth.floor(contact.minX);
        final int minY = Mth.floor(contact.minY);
        final int minZ = Mth.floor(contact.minZ);
        final int maxX = Mth.ceil(contact.maxX) - 1;
        final int maxY = Mth.ceil(contact.maxY) - 1;
        final int maxZ = Mth.ceil(contact.maxZ) - 1;
        if (!hasLoadedContactArea(level, minX - 1, minZ - 1, maxX + 1, maxZ + 1)) {
            return 0.0;
        }
        final double feet = target.getBoundingBox().minY;
        final BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        double height = 0.0;
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    position.set(x, y, z);
                    final var fluid = level.getFluidState(position);
                    if (!fluid.isEmpty() && fluid.is(WarlockeryTags.Fluids.SINKING_FLUIDS)) {
                        final double surface = y + fluid.getHeight(level, position);
                        if (surface >= contact.minY) {
                            height = Math.max(height, surface - feet);
                        }
                    }
                }
            }
        }
        return height;
    }

    private static boolean hasLoadedContactArea(
        final Level level, final int minX, final int minZ, final int maxX, final int maxZ
    ) {
        for (int chunkX = SectionPos.blockToSectionCoord(minX);
            chunkX <= SectionPos.blockToSectionCoord(maxX); chunkX++) {
            for (int chunkZ = SectionPos.blockToSectionCoord(minZ);
                chunkZ <= SectionPos.blockToSectionCoord(maxZ); chunkZ++) {
                if (level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) == null) {
                    return false;
                }
            }
        }
        return true;
    }
}
