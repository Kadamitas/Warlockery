package com.kadamitas.warlockery.entity;

import com.kadamitas.warlockery.brew.custom.CustomBrewCloudRuntime;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.kadamitas.warlockery.entity.familiar.FamiliarBondRules;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyEntity;
import com.kadamitas.warlockery.entity.infernal.InfernalHierarchyRules;
import com.kadamitas.warlockery.entity.lycan.WerewolfEntity;
import com.kadamitas.warlockery.transformation.SupernaturalSummons;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

/** Server-thread hints for sparse entity queries. No level or entity is kept alive by this index. */
public final class EntityPresence {
    private static final Map<ServerLevel, EntityPresence> LEVELS = new WeakHashMap<>();
    private final Set<AreaEffectCloud> clouds = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<WerewolfEntity> werewolves = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<InfernalHierarchyEntity> leaders = Collections.newSetFromMap(new WeakHashMap<>());
    private final Set<Mob> spectralFamiliars = Collections.newSetFromMap(new WeakHashMap<>());
    // Binding a replacement can precede addFreshEntity. Only commit it after the entity joins.
    private final Set<Entity> pendingBindings = Collections.newSetFromMap(new WeakHashMap<>());
    private final Map<Mob, String> summons = new WeakHashMap<>();

    private EntityPresence() {
    }

    public static void registerEvents() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDeathEvent event) -> onDeath(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> track(event.getEntity(), event.getLevel()));
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> untrack(event.getEntity(), event.getLevel()));
    }

    private static void onDeath(final Entity entity) {
        if (entity instanceof Player player && player.level() instanceof ServerLevel server) {
            ActiveFamiliarData.get(server).dismiss(server, player.getUUID());
        }
    }

    private static void track(final Entity entity, final Level level) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (entity instanceof AreaEffectCloud cloud) {
            updateCloud(server, cloud);
        } else if (entity instanceof WerewolfEntity wolf) {
            in(server).werewolves.add(wolf);
        } else if (entity instanceof Mob mob) {
            if (mob instanceof InfernalHierarchyEntity leader && leader.hierarchyRank() != InfernalHierarchyRules.Rank.DEMON) {
                in(server).leaders.add(leader);
            }
            if (mob instanceof com.kadamitas.warlockery.entity.spectral.SpectralFamiliarEntity) {
                in(server).spectralFamiliars.add(mob);
            }
            if (mob instanceof ArcaneCreature creature && FamiliarBondRules.isClassicFamiliar(creature.creatureKind())) {
                final EntityPresence presence = in(server);
                final boolean fresh = presence.pendingBindings.remove(mob);
                if (mob.isAlive()) {
                    CreatureBehaviorState.owner(mob).ifPresent(owner -> ActiveFamiliarData.get(server).observe(owner, mob, fresh));
                }
            } else {
                // Summon ownership is assigned before spawn and persisted through chunk reload.
                final String owner = SupernaturalSummons.owner(mob);
                if (!owner.isEmpty()) {
                    in(server).summons.put(mob, owner);
                }
            }
        }
    }

    private static void untrack(final Entity entity, final Level level) {
        // A hidden chunk may become visible again without another join event.
        if (!(level instanceof ServerLevel server) || !entity.isRemoved()) {
            return;
        }
        final EntityPresence present = LEVELS.get(server);
        if (present == null) {
            return;
        }
        if (entity instanceof AreaEffectCloud cloud) {
            present.clouds.remove(cloud);
        } else if (entity instanceof WerewolfEntity wolf) {
            present.werewolves.remove(wolf);
        } else if (entity instanceof Mob mob) {
            present.leaders.remove(mob);
            present.spectralFamiliars.remove(mob);
            present.summons.remove(mob);
        }
    }

    private static EntityPresence in(final ServerLevel level) {
        return LEVELS.computeIfAbsent(level, ignored -> new EntityPresence());
    }

    /** Called on join (including reload) and when a cloud is marked after joining. */
    public static void updateCloud(final ServerLevel level, final AreaEffectCloud cloud) {
        if (CustomBrewCloudRuntime.isLingering(cloud)) {
            in(level).clouds.add(cloud);
        } else {
            final EntityPresence present = LEVELS.get(level);
            if (present != null) present.clouds.remove(cloud);
        }
    }

    /** Snapshot before applying brews since an effect can remove a cloud during iteration. */
    public static List<AreaEffectCloud> brewClouds(final ServerLevel level) {
        final EntityPresence present = LEVELS.get(level);
        return present == null || present.clouds.isEmpty() ? List.of() : List.copyOf(present.clouds);
    }

    public static boolean hasInfernalLeaders(final ServerLevel level) {
        final EntityPresence present = LEVELS.get(level);
        return present != null && !present.leaders.isEmpty();
    }

    public static boolean hasWerewolves(final ServerLevel level) {
        final EntityPresence present = LEVELS.get(level);
        return present != null && !present.werewolves.isEmpty();
    }

    public static boolean hasSummons(final ServerLevel level, final Player player) {
        final EntityPresence present = LEVELS.get(level);
        return present != null && !present.summons.isEmpty() && present.summons.containsValue(player.getStringUUID());
    }

    public static void onBondChange(final Entity entity, final UUID owner, final boolean bound) {
        if (!(entity.level() instanceof ServerLevel server) || !(entity instanceof ArcaneCreature creature)
            || !FamiliarBondRules.isClassicFamiliar(creature.creatureKind())) {
            return;
        }
        final EntityPresence presence = in(server);
        if (!bound) {
            presence.pendingBindings.remove(entity);
            ActiveFamiliarData.get(server).unbind(owner, entity.getUUID());
        } else if (server.getEntity(entity.getUUID()) == entity && entity.isAlive()) {
            ActiveFamiliarData.get(server).observe(owner, entity, true);
        } else {
            presence.pendingBindings.add(entity);
        }
    }

    public static boolean isBoundFamiliar(final Mob body) {
        return body.level() instanceof ServerLevel level && CreatureBehaviorState.owner(body)
            .filter(owner -> ActiveFamiliarData.get(level).isBoundTo(owner, body.getUUID())).isPresent();
    }

    /** A slain familiar returns to its bond. If its owner is absent, spare it at one health. */
    public static boolean interceptFamiliarDeath(final Mob body) {
        if (!(body.level() instanceof ServerLevel level) || !isBoundFamiliar(body)) return false;
        final UUID owner = CreatureBehaviorState.owner(body).orElseThrow();
        body.setHealth(1.0F);
        final var player = level.getServer().getPlayerList().getPlayer(owner);
        if (player != null) {
            player.hurtServer(player.level(), player.damageSources().magic(), player.getMaxHealth() * 2.0F);
            ActiveFamiliarData.get(level).dismiss(level, owner);
        }
        return true;
    }

    public static java.util.Optional<Mob> familiarBody(final ServerLevel level, final UUID owner) {
        return ActiveFamiliarData.get(level).loaded(level, owner);
    }

    public static java.util.Optional<net.minecraft.network.chat.Component> familiarName(
        final ServerLevel level, final UUID owner
    ) {
        return ActiveFamiliarData.get(level).displayName(level, owner);
    }

    public static boolean canRecall(final ServerLevel level, final UUID owner) {
        final var data = ActiveFamiliarData.get(level);
        return data.stored(owner) || data.loaded(level, owner).isPresent();
    }

    public static boolean recallDismissed(final ServerLevel level, final UUID owner, final net.minecraft.core.BlockPos center) {
        return ActiveFamiliarData.get(level).recall(level, owner, center);
    }

    public static boolean hasActiveFamiliar(final Player owner, final EntityType<?> type) {
        return owner.level() instanceof ServerLevel source && hasActiveFamiliar(source, owner.getUUID(), type);
    }

    public static boolean hasActiveFamiliar(final ServerLevel level, final UUID owner, final EntityType<?> type) {
        return ActiveFamiliarData.get(level).active(level, owner, type);
    }

    static Iterable<Mob> spectralFamiliars(final ServerLevel level) {
        final EntityPresence present = LEVELS.get(level);
        return present == null ? Set.of() : present.spectralFamiliars;
    }
}
