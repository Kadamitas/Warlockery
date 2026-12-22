package com.kadamitas.warlockery.brew.custom;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.brew.BrewRuntime;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jspecify.annotations.Nullable;

public final class CustomBrewTriggerData extends SavedData {
    private static final Codec<CustomBrewTriggerData> CODEC = ArmedTrigger.CODEC.listOf()
        .xmap(CustomBrewTriggerData::new, data -> List.copyOf(data.triggers));
    public static final SavedDataType<CustomBrewTriggerData> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "custom_brew_triggers"),
        CustomBrewTriggerData::new,
        CODEC,
        DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final List<ArmedTrigger> triggers;
    private final Map<Long, PendingActivator> pendingActivators;

    public CustomBrewTriggerData() {
        triggers = new ArrayList<>();
        pendingActivators = new HashMap<>();
    }

    private CustomBrewTriggerData(final List<ArmedTrigger> triggers) {
        this.triggers = new ArrayList<>(triggers);
        pendingActivators = new HashMap<>();
    }

    public static CustomBrewTriggerData get(final ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public boolean arm(final ServerLevel level, final BlockPos position, final CustomBrewFormula formula) {
        return arm(level, position, formula, null);
    }

    public boolean arm(
        final ServerLevel level,
        final BlockPos position,
        final CustomBrewFormula formula,
        final @Nullable Entity armer
    ) {
        if (!MagicBlockProtection.accessible(level, position, armer)) return false;
        final BlockState state = level.getBlockState(position);
        if (!supports(state) || !MagicBlockProtection.mayReplace(level, position, armer)) {
            return false;
        }
        final long packed = triggerPosition(position, state).asLong();
        final Optional<UUID> owner = Optional.ofNullable(armer).map(Entity::getUUID);
        for (int index = 0; index < triggers.size(); index++) {
            final ArmedTrigger trigger = triggers.get(index);
            if (trigger.position() == packed) {
                triggers.set(index, trigger.formula().sameIngredients(formula) ? trigger.addCharge()
                    : new ArmedTrigger(packed, formula, 1, active(state), owner));
                setDirty();
                return true;
            }
        }
        triggers.add(new ArmedTrigger(packed, formula, 1, active(state), owner));
        setDirty();
        return true;
    }

    public static void handleBlockUse(final PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel() instanceof ServerLevel level) {
            get(level).noteActivator(level, event.getPos(), event.getEntity());
        }
    }

    private void noteActivator(
        final ServerLevel level,
        final BlockPos position,
        final LivingEntity activator
    ) {
        if (triggers.isEmpty()) {
            return;
        }
        final long center = triggerPosition(position, level.getBlockState(position)).asLong();
        final PendingActivator pending = new PendingActivator(activator.getUUID(), level.getGameTime() + 5L);
        for (ArmedTrigger trigger : triggers) {
            final long packed = trigger.position();
            if (packed == center) {
                pendingActivators.put(packed, pending);
            }
        }
    }

    public void tick(final ServerLevel level) {
        CustomBrewCloudRuntime.tick(level);
        if (!pendingActivators.isEmpty()) {
            final long now = level.getGameTime();
            pendingActivators.values().removeIf(pending -> pending.expiration() < now);
        }
        if (triggers.isEmpty()) {
            return;
        }
        boolean changed = false;
        final Set<Long> activatedPositions = new HashSet<>();
        final ListIterator<ArmedTrigger> iterator = triggers.listIterator();
        while (iterator.hasNext()) {
            final ArmedTrigger trigger = iterator.next();
            final BlockPos position = BlockPos.of(trigger.position());
            if (!level.isLoaded(position)) {
                continue;
            }
            final BlockState state = level.getBlockState(position);
            if (!supports(state)) {
                iterator.remove();
                changed = true;
                continue;
            }
            final boolean active = active(state);
            final boolean plate = state.is(BlockTags.PRESSURE_PLATES);
            if (active != trigger.active() && (active || !plate)) {
                final var target = activationTarget(level, position);
                // Wooden plates spend a charge even when an item supplies the rising edge.
                if (target.isPresent() || state.is(BlockTags.WOODEN_PRESSURE_PLATES)) {
                    target.ifPresent(living -> activate(level, position, trigger.formula(), living,
                        trigger.owner().map(level::getEntity).orElse(null)));
                    activatedPositions.add(trigger.position());
                    changed = true;
                    if (trigger.charges() <= 1) {
                        iterator.remove();
                    } else {
                        iterator.set(trigger.consume().withActive(active));
                    }
                    continue;
                }
            }
            if (active != trigger.active()) {
                iterator.set(trigger.withActive(active));
                changed = true;
            }
        }
        activatedPositions.forEach(pendingActivators::remove);
        if (changed) {
            setDirty();
        }
    }

    public int size() {
        return triggers.size();
    }

    private static BlockPos triggerPosition(final BlockPos pos, final BlockState state) {
        return state.is(BlockTags.WOODEN_DOORS) && state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
            && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
    }

    public static boolean supports(final BlockState state) {
        return state.is(BlockTags.BUTTONS) || state.is(Blocks.LEVER) || state.is(BlockTags.WOODEN_DOORS)
            || state.is(BlockTags.STONE_PRESSURE_PLATES) || state.is(BlockTags.WOODEN_PRESSURE_PLATES);
    }

    public static boolean active(final BlockState state) {
        if (state.hasProperty(BlockStateProperties.POWERED) && state.getValue(BlockStateProperties.POWERED)) {
            return true;
        }
        if (state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN)) {
            return true;
        }
        return state.hasProperty(BlockStateProperties.POWER) && state.getValue(BlockStateProperties.POWER) > 0;
    }

    private static java.util.Optional<LivingEntity> closestTarget(
        final ServerLevel level,
        final BlockPos position
    ) {
        final Vec3 center = Vec3.atCenterOf(position);
        return level.getEntitiesOfClass(
            LivingEntity.class,
            new AABB(position).deflate(0.0625, 0.0, 0.0625).contract(0.0, 0.75, 0.0),
            LivingEntity::isAlive
        ).stream().min(Comparator.comparingDouble(entity -> entity.distanceToSqr(center)));
    }

    private Optional<LivingEntity> activationTarget(final ServerLevel level, final BlockPos position) {
        if (level.getBlockState(position).is(BlockTags.PRESSURE_PLATES)) {
            return closestTarget(level, position);
        }
        final PendingActivator pending = pendingActivators.get(position.asLong());
        if (pending != null && pending.expiration() >= level.getGameTime()) {
            final Entity entity = level.getEntity(pending.entity());
            if (entity instanceof LivingEntity living && living.isAlive()) {
                return Optional.of(living);
            }
        }
        return Optional.empty();
    }

    private static void activate(
        final ServerLevel level,
        final BlockPos position,
        final CustomBrewFormula formula,
        final LivingEntity target,
        final @Nullable Entity owner
    ) {
        final BrewRuntime.ImpactResult result = CustomBrewRuntime.applyActions(
            level, formula, target, owner, owner, false, true
        );
        level.sendParticles(
            ParticleTypes.WITCH,
            target.getX(),
            target.getY() + target.getBbHeight() * 0.5,
            target.getZ(),
            12 + result.affectedEntities(),
            0.35,
            0.45,
            0.35,
            0.02
        );
        level.playSound(
            null,
            position,
            SoundEvents.BREWING_STAND_BREW,
            SoundSource.BLOCKS,
            0.8F,
            1.2F
        );
    }

    public record ArmedTrigger(
        long position,
        CustomBrewFormula formula,
        int charges,
        boolean active,
        Optional<UUID> owner
    ) {
        static final Codec<ArmedTrigger> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("position").forGetter(ArmedTrigger::position),
            CustomBrewFormula.CODEC.fieldOf("formula").forGetter(ArmedTrigger::formula),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("charges").forGetter(ArmedTrigger::charges),
            Codec.BOOL.optionalFieldOf("active", false).forGetter(ArmedTrigger::active),
            UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(ArmedTrigger::owner)
        ).apply(instance, ArmedTrigger::new));

        public ArmedTrigger(
            final long position,
            final CustomBrewFormula formula,
            final int charges,
            final boolean active
        ) {
            this(position, formula, charges, active, Optional.empty());
        }

        public ArmedTrigger addCharge() {
            // Recharging the same curse leaves the original caster responsible for it.
            return charges == Integer.MAX_VALUE ? this : new ArmedTrigger(position, formula, charges + 1, active, owner);
        }

        public ArmedTrigger consume() {
            return new ArmedTrigger(position, formula, Math.max(1, charges - 1), active, owner);
        }

        public ArmedTrigger withActive(final boolean active) {
            return new ArmedTrigger(position, formula, charges, active, owner);
        }
    }

    private record PendingActivator(UUID entity, long expiration) {
    }
}
