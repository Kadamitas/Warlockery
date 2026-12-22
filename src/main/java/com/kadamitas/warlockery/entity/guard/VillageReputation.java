package com.kadamitas.warlockery.entity.guard;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.world.SettlementFortificationData;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** The old village, rather than any single resident, remembered a player's standing. */
public final class VillageReputation extends SavedData {
    private record Key(long center, UUID player) {}
    private record Standing(long center, UUID player, int score) {}
    private static final Codec<Standing> STANDING = RecordCodecBuilder.create(instance -> instance.group(
        Codec.LONG.fieldOf("center").forGetter(Standing::center),
        UUIDUtil.CODEC.fieldOf("player").forGetter(Standing::player),
        Codec.INT.fieldOf("score").forGetter(Standing::score)
    ).apply(instance, Standing::new));
    private static final SavedDataType<VillageReputation> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "village_reputation"),
        VillageReputation::new, STANDING.listOf().xmap(VillageReputation::new, VillageReputation::entries),
        DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final Map<Key, Integer> scores = new HashMap<>();
    // A village remembers attacks for 300 ticks, even if the victim dies or unloads.
    private final Map<Long, Map<UUID, Long>> aggressors = new HashMap<>();

    private VillageReputation() {}
    private VillageReputation(List<Standing> entries) {
        entries.forEach(s -> scores.put(new Key(s.center, s.player), s.score));
    }

    private List<Standing> entries() {
        return scores.entrySet().stream()
            .map(e -> new Standing(e.getKey().center, e.getKey().player, e.getValue())).toList();
    }

    static VillageReputation get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public record Village(BlockPos center, int radius) {
        public AABB bounds() {
            return new AABB(center.getX() - radius, center.getY() - 4, center.getZ() - radius,
                center.getX() + radius, center.getY() + 4, center.getZ() + radius);
        }
    }

    public static Optional<Village> villageAt(ServerLevel level, BlockPos pos) {
        var site = SettlementFortificationData.get(level).layouts().stream()
            .filter(s -> {
                int reach = Math.max(32, s.radius()) + 32;
                return s.kind() == SettlementKind.HUMAN && s.center().distSqr(pos) <= reach * reach;
            })
            .min(Comparator.comparingDouble(s -> s.center().distSqr(pos)));
        if (site.isPresent()) return site.map(s -> new Village(s.center(), Math.max(32, s.radius())));
        if (!level.isCloseToVillage(pos, 2)) return Optional.empty();
        var poi = level.getPoiManager();
        return poi.findClosest(type -> type.is(PoiTypes.MEETING), pos, 64, PoiManager.Occupancy.ANY)
            .or(() -> poi.findClosest(type -> type.is(PoiTypes.HOME), pos, 64, PoiManager.Occupancy.IS_OCCUPIED))
            .map(home -> new Village(home, 32));
    }

    private static Village home(VillageGuardEntity guard) {
        return new Village(guard.getHomePosition(), Math.max(32, (int) Math.round(guard.getHomeRadius() / 1.5)));
    }

    // Migrate standing once, before the first trade or injury alters modern gossip. A
    // resident's later departure or gossip decay cannot undo a village-level penalty.
    private int score(ServerLevel level, Village village, Player player, boolean rememberNeutral) {
        Key key = new Key(village.center.asLong(), player.getUUID());
        Integer stored = scores.get(key);
        if (stored != null) return stored;
        int initial = 0;
        for (Villager resident : level.getEntitiesOfClass(Villager.class, village.bounds(), Villager::isAlive)) {
            int reputation = resident.getPlayerReputation(player);
            if (Math.abs(reputation) > Math.abs(initial)) initial = reputation;
        }
        initial = Math.clamp(initial, -30, 10);
        if (rememberNeutral || initial != 0) save(key, initial);
        return initial;
    }

    private void save(Key key, int score) {
        Integer previous = scores.put(key, score);
        if (previous == null || previous != score) setDirty();
    }

    private void adjust(ServerLevel level, Village village, Player player, int amount) {
        int score = score(level, village, player, false);
        save(new Key(village.center.asLong(), player.getUUID()), Math.clamp(score + amount, -30, 10));
    }

    public static boolean trusted(ServerLevel level, Village village, Player player) {
        return get(level).score(level, village, player, false) == 10;
    }

    public static void guardKilled(ServerLevel level, VillageGuardEntity guard, Player killer) {
        if (guard.hasHome()) get(level).adjust(level, home(guard), killer, -5);
    }

    public static boolean opposesAlly(VillageGuardEntity guard, Player suspect) {
        // The original selector reads the player's revenge target.
        return guard.hasHome() && guard.level() instanceof ServerLevel level
            && suspect.getLastHurtByMob() instanceof Player rival
            && suspect.tickCount - suspect.getLastHurtByMobTimestamp() <= 100
            && trusted(level, home(guard), rival);
    }

    public static void villagerHurt(ServerLevel level, Villager victim, LivingEntity attacker) {
        villageAt(level, victim.blockPosition()).ifPresent(village -> {
            VillageReputation data = get(level);
            data.aggressors.computeIfAbsent(village.center.asLong(), k -> new HashMap<>())
                .put(attacker.getUUID(), level.getGameTime() + 300);
            if (attacker instanceof Player player) data.adjust(level, village, player, victim.isBaby() ? -3 : -1);
        });
    }

    public static void villagerKilled(ServerLevel level, Villager victim, Player killer) {
        villageAt(level, victim.blockPosition()).ifPresent(village -> get(level).adjust(level, village, killer, -2));
    }

    public static void beginTrade(ServerLevel level, Villager villager, Player player) {
        villageAt(level, villager.blockPosition()).ifPresent(village -> get(level).score(level, village, player, true));
    }

    public static void finishTrade(ServerLevel level, Villager villager, UUID player) {
        villageAt(level, villager.blockPosition()).ifPresent(village -> {
            VillageReputation data = get(level);
            Key key = new Key(village.center.asLong(), player);
            data.save(key, Math.min(10, data.scores.getOrDefault(key, 0) + 1));
        });
    }

    public static void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (now % 300 != 0) return;
        get(level).aggressors.values().removeIf(entries -> {
            entries.values().removeIf(until -> until < now);
            return entries.isEmpty();
        });
    }

    @Nullable LivingEntity nearestAggressor(ServerLevel level, VillageGuardEntity guard) {
        var attacks = aggressors.get(guard.getHomePosition().asLong());
        if (attacks == null) return null;
        LivingEntity nearest = null;
        for (var entry : attacks.entrySet()) {
            if (entry.getValue() >= level.getGameTime() && level.getEntity(entry.getKey()) instanceof LivingEntity enemy
                && enemy.isAlive() && (nearest == null || guard.distanceToSqr(enemy) <= guard.distanceToSqr(nearest))) {
                nearest = enemy;
            }
        }
        return nearest;
    }

    @Nullable Player nearestOutlaw(ServerLevel level, VillageGuardEntity guard) {
        Village village = home(guard);
        Player nearest = null;
        for (var player : level.players()) {
            if (guard.isWithinHome(player.blockPosition()) && score(level, village, player, false) <= -15
                && (nearest == null || guard.distanceToSqr(player) <= guard.distanceToSqr(nearest))) nearest = player;
        }
        return nearest;
    }
}
