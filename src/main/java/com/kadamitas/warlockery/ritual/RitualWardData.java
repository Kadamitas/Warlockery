package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.block.entity.SentinelBarrierBlockEntity;
import com.kadamitas.warlockery.brew.BrewArea;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.util.DataParsing;
import java.util.Optional;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.magic.MagicPathRuntime;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

public final class RitualWardData extends SavedData {
    private static final TagKey<EntityType<?>> WARD_IMMUNE = entity("ritual_ward_immune");
    private static final TagKey<EntityType<?>> IMPRISONABLE = entity("ritual_imprisonable");
    private static final TagKey<EntityType<?>> SANCTITY_REPELLED = entity("ritual_sanctity_repelled");

    private static final Codec<RitualWardData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Ward.CODEC.listOf().optionalFieldOf("wards", List.of()).forGetter(data -> data.wards)
    ).apply(instance, RitualWardData::new));

    public static final SavedDataType<RitualWardData> TYPE = new SavedDataType<>(
        Identifier.parse(Warlockery.MOD_ID + ":ritual_wards"),
        RitualWardData::new,
        CODEC,
        DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final List<Ward> wards;

    public RitualWardData() {
        wards = new ArrayList<>();
    }

    private RitualWardData(final List<Ward> wards) {
        this.wards = new ArrayList<>(wards);
    }

    public static RitualWardData get(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public void place(
        final ServerLevel level,
        final RitualWardType type,
        final BlockPos center,
        final int radius,
        final long expiration
    ) {
        place(level, type, center, radius, expiration, false);
    }

    public void place(
        final ServerLevel level,
        final RitualWardType type,
        final BlockPos center,
        final int radius,
        final long expiration,
        final boolean powered
    ) {
        wards.removeIf(ward -> ward.center() == center.asLong() && ward.type() == type);
        final Ward ward = new Ward(type, center.asLong(), Math.clamp(radius, 1, 32), expiration, powered);
        wards.add(ward);
        setDirty();
        tickWard(level, ward);
    }

    boolean placeRitual(final ServerLevel level, final RitualWardType type, final BlockPos center,
                        final BlockPos source, final @Nullable Player caster, final RitualDefinition def) {
        final int height = type == RitualWardType.PROTECTION ? Math.clamp(def.count(), 4, 6) : 0;
        final long now = level.getGameTime();
        // Activation counts as the first second. The last count ends a portable wall without renewing it.
        final long duration = height > 0 && def.power() == 0 ? Math.max(1, def.duration() - 20) : def.duration();
        final Ward ward = new Ward(type, center.asLong(), Math.clamp(def.radius(), 1, 32),
            now + duration, def.power() > 0, Optional.of(source.asLong()),
            caster == null ? "" : caster.getStringUUID(), height, now);
        if (!payUpkeep(level, ward, 0)) return false;
        wards.removeIf(old -> old.center() == ward.center() && old.type() == type
            || old.source().equals(ward.source()) && old.type() == type);
        wards.add(ward);
        setDirty();
        tickWard(level, ward);
        return true;
    }

    public boolean contains(final RitualWardType type, final Vec3 position, final long gameTime) {
        for (Ward ward : wards) {
            if (ward.height() == 0 && ward.type() == type && ward.expiration() > gameTime
                && contains(Vec3.atCenterOf(BlockPos.of(ward.center())), ward.radius(), position)) {
                return true;
            }
        }
        return false;
    }

    public void tick(final ServerLevel level) {
        if (wards.isEmpty()) {
            return;
        }
        final long now = level.getGameTime();
        final var iterator = wards.iterator();
        while (iterator.hasNext()) {
            final Ward ward = iterator.next();
            final boolean ritual = ward.source().isPresent();
            final long elapsed = now - ward.started();
            final BlockPos source = BlockPos.of(ward.source().orElse(ward.center()));
            final boolean loaded = level.isLoaded(source);
            // placeRitual has already charged and applied the first pulse during this server tick.
            if (ritual && elapsed == 0) continue;
            if (ward.expiration() <= now || loaded && (ritual && !RitualManager.isCircleCenter(level, source)
                    || !payUpkeep(level, ward, elapsed))) {
                iterator.remove();
                setDirty();
                continue;
            }
            if (!loaded || !level.isLoaded(BlockPos.of(ward.center())) || !ritual && now % 2 != 0) continue;
            if (ward.height() == 0 || elapsed % 20 == 0) tickWard(level, ward);
            if (elapsed % 20 == 0) particles(level, ward);
        }
    }

    private static boolean payUpkeep(ServerLevel level, Ward ward, long elapsed) {
        if (!ward.powered()) return true;
        final int rate = ward.type().powerPerSecond(ward.radius());
        if (ward.source().isEmpty()) {
            return elapsed % 20 != 0 || AltarPowerNetwork.consume(level, BlockPos.of(ward.center()), rate);
        }
        // Altars store whole units. Charge the change in rounded cumulative cost on each tick.
        final int phase = Math.floorMod(elapsed, 20);
        final int due = ((phase + 1) * rate + 19) / 20 - (phase * rate + 19) / 20;
        final BlockPos source = BlockPos.of(ward.source().orElseThrow());
        return due == 0 ? AltarPowerNetwork.best(level, source).isPresent()
            : AltarPowerNetwork.consume(level, source, due);
    }

    private static void tickWard(final ServerLevel level, final Ward ward) {
        if (ward.height() > 0) {
            barrier(level, ward);
            return;
        }
        if (ward.source().isPresent() && (ward.type() == RitualWardType.IMPRISONMENT
            || ward.type() == RitualWardType.SANCTITY)) {
            moveCreatures(level, ward);
            return;
        }
        switch (ward.type()) {
            case IMPRISONMENT -> tickImprisonment(level, ward);
            case SANCTITY -> tickSanctity(level, ward);
            case PROTECTION -> tickProtection(level, ward);
            case RECHARGE -> tickRecharge(level, ward);
        }
    }

    private static void moveCreatures(final ServerLevel level, final Ward ward) {
        final Vec3 origin = Vec3.atLowerCornerOf(BlockPos.of(ward.center()));
        final double radius = ward.radius();
        final boolean pull = ward.type() == RitualWardType.IMPRISONMENT;
        for (final var mob : level.getEntitiesOfClass(PathfinderMob.class,
                new AABB(BlockPos.of(ward.center())).inflate(radius), Entity::isAlive)) {
            final Vec3 delta = mob.position().subtract(origin);
            final double squared = delta.lengthSqr();
            if (squared >= radius * radius || squared < 1.0E-8) continue;
            final double x = Math.signum(delta.x) * 0.22;
            final double z = Math.signum(delta.z) * 0.22;
            if (pull) {
                if (delta.add(mob.getDeltaMovement()).length() < radius - 1.0) continue;
                // The original turns the horizontal impulse by 180 radians.
                mob.setDeltaMovement(new Vec3(x, 0.0, z).yRot(180.0F));
            } else {
                final double lift = delta.y * 4.32 / (squared * squared);
                mob.setDeltaMovement(mob.getDeltaMovement().add(x, lift > 0.2 || lift < -0.1 ? 0.12 : lift, z));
            }
            mob.syncVelocity = true;
        }
    }

    private static void barrier(final ServerLevel level, final Ward ward) {
        final BlockPos center = BlockPos.of(ward.center());
        final Player caster = DataParsing.uuid(ward.caster()).map(level::getPlayerByUUID).orElse(null);
        final boolean open = ward.height() == 5;
        BrewArea.rim(center, ward.radius()).distinct().forEach(pos -> {
            for (int i = 0; i < ward.height(); i++) barrierCell(level, pos.above(i), caster, open);
        });
        BrewArea.circle(center, ward.radius() + 1).distinct().forEach(pos -> {
            barrierCell(level, pos.below(), caster, open);
            barrierCell(level, pos.above(ward.height()), caster, open);
        });
    }

    private static void barrierCell(final ServerLevel level, final BlockPos pos,
                                    final @Nullable Player caster, final boolean open) {
        if (!level.isLoaded(pos)) return;
        final var state = level.getBlockState(pos);
        if (state.is(ModBlocks.ALL.get("barrier").get())) {
            if (level.getBlockEntity(pos) instanceof SentinelBarrierBlockEntity cell && cell.isWard()) {
                cell.refreshWard(open);
            }
            return;
        }
        if (caster == null || !(state.isAir() || state.liquid()) || !MagicBlockProtection.mayReplace(level, pos, caster)) return;
        if (level.setBlockAndUpdate(pos, ModBlocks.ALL.get("barrier").get().defaultBlockState())
            && level.getBlockEntity(pos) instanceof SentinelBarrierBlockEntity cell) cell.refreshWard(open);
    }

    private static void tickRecharge(final ServerLevel level, final Ward ward) {
        if (level.getGameTime() % 20 != 0) {
            return;
        }
        final List<net.minecraft.world.entity.player.Player> infused = level.getEntitiesOfClass(
            net.minecraft.world.entity.player.Player.class,
            new AABB(BlockPos.of(ward.center())).inflate(ward.radius()),
            player -> !MagicPathState.active(player).isEmpty()
        );
        MagicPathRuntime.recharge(infused, 40);
        infused.forEach(player -> player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0)));
    }

    private static void tickProtection(final ServerLevel level, final Ward ward) {
        final Vec3 center = Vec3.atCenterOf(BlockPos.of(ward.center()));
        final AABB area = AABB.ofSize(
            center,
            ward.radius() * 2.0 + 4.0,
            ward.radius() * 2.0 + 4.0,
            ward.radius() * 2.0 + 4.0
        );
        level.getEntities((Entity) null, area, Entity::isAlive).forEach(entity -> {
            final Vec3 corrected = boundaryVelocity(
                center,
                ward.radius(),
                entity.position(),
                entity.getDeltaMovement()
            );
            if (!corrected.equals(entity.getDeltaMovement())) {
                entity.setDeltaMovement(corrected);
                entity.syncVelocity = true;
            }
        });
    }

    public static void handleDamage(final LivingDamageEvent.Pre event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)
            || event.getNewDamage() <= 0.0F
            || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        if (get(level).contains(RitualWardType.PROTECTION, event.getEntity().position(), level.getGameTime())) {
            event.setNewDamage(0.0F);
            level.sendParticles(
                ParticleTypes.ENCHANT,
                event.getEntity().getX(),
                event.getEntity().getY() + 1.0,
                event.getEntity().getZ(),
                8,
                0.4,
                0.6,
                0.4,
                0.02
            );
        }
    }

    private static void tickImprisonment(final ServerLevel level, final Ward ward) {
        final Vec3 center = Vec3.atCenterOf(BlockPos.of(ward.center()));
        final AABB area = AABB.ofSize(center, ward.radius() * 2.0 + 4.0, ward.radius() * 2.0 + 4.0, ward.radius() * 2.0 + 4.0);
        level.getEntitiesOfClass(LivingEntity.class, area, entity -> shouldRepel(entity, IMPRISONABLE)).forEach(entity -> {
            final double distance = entity.position().distanceTo(center);
            if (distance >= ward.radius() - 1.0) {
                entity.setDeltaMovement(inwardVelocity(center, entity.position(), entity.getDeltaMovement()));
                entity.syncVelocity = true;
            }
            entity.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 4, true, true));
        });
    }

    private static void tickSanctity(final ServerLevel level, final Ward ward) {
        final Vec3 center = Vec3.atCenterOf(BlockPos.of(ward.center()));
        final AABB area = AABB.ofSize(center, ward.radius() * 2.0, ward.radius() * 2.0, ward.radius() * 2.0);
        level.getEntitiesOfClass(Mob.class, area, mob -> shouldRepel(mob, SANCTITY_REPELLED)).forEach(mob -> {
            mob.setTarget(null);
            mob.getNavigation().stop();
            mob.setDeltaMovement(outwardVelocity(center, mob.position(), mob.getDeltaMovement()));
            mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 2, true, true));
            mob.syncVelocity = true;
        });
    }

    private static void particles(final ServerLevel level, final Ward ward) {
        final BlockPos center = BlockPos.of(ward.center());
        for (int index = 0; index < 12; index++) {
            final double angle = Math.PI * 2.0 * index / 12.0;
            level.sendParticles(
                ParticleTypes.ENCHANT,
                center.getX() + 0.5 + Math.cos(angle) * ward.radius(),
                center.getY() + 0.5,
                center.getZ() + 0.5 + Math.sin(angle) * ward.radius(),
                1,
                0.0,
                0.2,
                0.0,
                0.0
            );
        }
    }

    public record Ward(RitualWardType type, long center, int radius, long expiration, boolean powered,
                       Optional<Long> source, String caster, int height, long started) {
        public Ward(final RitualWardType type, final long center, final int radius, final long expiration, final boolean powered) {
            this(type, center, radius, expiration, powered, Optional.empty(), "", 0, 0L);
        }

        private static final Codec<Ward> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            RitualWardType.CODEC.fieldOf("type").forGetter(Ward::type),
            Codec.LONG.fieldOf("center").forGetter(Ward::center),
            Codec.intRange(1, 32).fieldOf("radius").forGetter(Ward::radius),
            Codec.LONG.fieldOf("expiration").forGetter(Ward::expiration),
            Codec.BOOL.optionalFieldOf("powered", false).forGetter(Ward::powered),
            Codec.LONG.optionalFieldOf("source").forGetter(Ward::source),
            Codec.STRING.optionalFieldOf("caster", "").forGetter(Ward::caster),
            Codec.intRange(0, 6).optionalFieldOf("height", 0).forGetter(Ward::height),
            Codec.LONG.optionalFieldOf("started", 0L).forGetter(Ward::started)
        ).apply(instance, Ward::new));
    }

    private static TagKey<EntityType<?>> entity(final String path) {
        return TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, path));
    }

    private static boolean contains(final Vec3 center, final int radius, final Vec3 position) {
        return radius > 0 && center.distanceToSqr(position) <= (double) radius * radius;
    }

    private static Vec3 inwardVelocity(final Vec3 center, final Vec3 position, final Vec3 velocity) {
        final Vec3 inward = center.subtract(position);
        if (inward.lengthSqr() < 0.0001) {
            return new Vec3(0.0, Math.min(velocity.y, 0.0), 0.0);
        }
        final Vec3 correction = inward.normalize().scale(0.45);
        return velocity.scale(0.2).add(correction.x, Math.min(correction.y, 0.15), correction.z);
    }

    private static Vec3 outwardVelocity(final Vec3 center, final Vec3 position, final Vec3 velocity) {
        final Vec3 outward = position.subtract(center);
        if (outward.lengthSqr() < 0.0001) {
            return new Vec3(0.0, Math.max(velocity.y, 0.0), 0.45);
        }
        final Vec3 correction = outward.normalize().scale(0.45);
        return velocity.scale(0.2).add(correction.x, Math.max(correction.y, -0.15), correction.z);
    }

    private static Vec3 boundaryVelocity(
        final Vec3 center,
        final int radius,
        final Vec3 position,
        final Vec3 velocity
    ) {
        final Vec3 radial = position.subtract(center);
        final double distance = radial.length();
        if (radius <= 0 || distance < 0.0001 || Math.abs(distance - radius) > 1.25) {
            return velocity;
        }
        final double outwardMotion = velocity.dot(radial.scale(1.0 / distance));
        if (distance <= radius && outwardMotion > 0.0) {
            return inwardVelocity(center, position, velocity);
        }
        if (distance > radius && outwardMotion < 0.0) {
            return outwardVelocity(center, position, velocity);
        }
        return velocity;
    }

    private static boolean shouldRepel(final LivingEntity target, final TagKey<EntityType<?>> tagged) {
        return target.isAlive() && !target.typeHolder().is(WARD_IMMUNE)
            && (target.getType().getCategory() == MobCategory.MONSTER || target.typeHolder().is(tagged));
    }
}
