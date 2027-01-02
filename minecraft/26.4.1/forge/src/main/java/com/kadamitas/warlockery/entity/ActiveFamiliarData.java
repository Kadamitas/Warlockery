package com.kadamitas.warlockery.entity;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.entity.behavior.CreatureBehaviorState;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.DropChances;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** One active familiar per player. Storage is shared across dimensions and survives ordinary chunk unloads. */
final class ActiveFamiliarData extends SavedData {
    private record Bond(UUID owner, UUID familiar, Identifier type, boolean dismissed, Optional<CompoundTag> body) {
        private static final Codec<Bond> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("owner").forGetter(Bond::owner),
            UUIDUtil.CODEC.fieldOf("familiar").forGetter(Bond::familiar),
            Identifier.CODEC.fieldOf("type").forGetter(Bond::type),
            Codec.BOOL.optionalFieldOf("dismissed", false).forGetter(Bond::dismissed),
            CompoundTag.CODEC.optionalFieldOf("body").forGetter(Bond::body)
        ).apply(instance, Bond::new));
    }

    private static final SavedDataType<ActiveFamiliarData> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "active_familiars"),
        ActiveFamiliarData::new,
        Bond.CODEC.listOf().xmap(ActiveFamiliarData::new, data -> List.copyOf(data.active.values())),
        DataFixTypes.SAVED_DATA_COMMAND_STORAGE
    );

    private final Map<UUID, Bond> active = new HashMap<>();

    private ActiveFamiliarData() {
    }

    private ActiveFamiliarData(final List<Bond> bonds) {
        for (Bond bond : bonds) {
            active.put(bond.owner(), bond);
        }
    }

    static ActiveFamiliarData get(final ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    void observe(final UUID owner, final Entity familiar, final boolean newBinding) {
        final Bond old = active.get(owner);
        // A chunk load can restore attributes but must never claim a different animal's bond.
        if (!newBinding && old != null && (old.dismissed() || !old.familiar().equals(familiar.getUUID()))) return;
        if (newBinding && old != null && !old.familiar().equals(familiar.getUUID())) {
            loaded((ServerLevel) familiar.level(), owner).ifPresent(previous -> {
                previous.getAttribute(Attributes.MAX_HEALTH).setBaseValue(10);
                previous.getAttribute(Attributes.ARMOR).setBaseValue(0);
                previous.setHealth(10);
            });
        }
        if (familiar instanceof Mob animal) {
            animal.getAttribute(Attributes.MAX_HEALTH).setBaseValue(50);
            animal.getAttribute(Attributes.ARMOR).setBaseValue(5);
            if (newBinding) animal.setHealth(50);
        }
        if (!newBinding && old != null) return;
        final Bond bond = new Bond(owner, familiar.getUUID(), BuiltInRegistries.ENTITY_TYPE.getKey(familiar.getType()), false, Optional.empty());
        if (!bond.equals(old)) {
            active.put(owner, bond);
            setDirty();
            // Recalling the same animal restores its equipment in load(). Replacing a
            // dismissed animal destroys its only snapshot, so return the hat exactly once.
            if (old != null && old.dismissed() && !old.familiar().equals(bond.familiar())) {
                old.body().ifPresent(snapshot -> returnHeadgear(owner, familiar, snapshot));
            }
        }
    }

    private static void returnHeadgear(final UUID owner, final Entity replacement, final CompoundTag snapshot) {
        final ServerLevel level = (ServerLevel) replacement.level();
        final var input = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), snapshot);
        // Do not turn randomly generated zombie equipment into guaranteed rewards.
        if (!input.read("drop_chances", DropChances.CODEC).orElse(DropChances.DEFAULT).isPreserved(EquipmentSlot.HEAD)) {
            return;
        }
        final ItemStack hat = input.read("equipment", EntityEquipment.CODEC)
            .map(equipment -> equipment.get(EquipmentSlot.HEAD)).orElse(ItemStack.EMPTY);
        if (hat.isEmpty()) return;
        final var player = level.getServer().getPlayerList().getPlayer(owner);
        if (player != null && player.isAlive()) {
            player.getInventory().placeItemBackInInventory(hat, Prediction.SERVER_ONLY);
        } else {
            replacement.spawnAtLocation(level, hat);
        }
    }

    boolean hasBond(final UUID owner) {
        return active.containsKey(owner);
    }

    boolean isBoundTo(final UUID owner, final UUID familiar) {
        final Bond bond = active.get(owner);
        return bond != null && !bond.dismissed() && bond.familiar().equals(familiar);
    }

    Optional<Mob> loaded(final ServerLevel source, final UUID owner) {
        final Bond bond = active.get(owner);
        for (ServerLevel level : source.getServer().getAllLevels()) {
            if (bond != null) {
                if (level.getEntity(bond.familiar()) instanceof Mob body && body.isAlive()
                    && CreatureBehaviorState.isOwnedBy(body, owner)) return Optional.of(body);
            } else {
                // An ore-finding familiar belongs to its summoner independently of an animal bond.
                for (Mob body : EntityPresence.spectralFamiliars(level)) {
                    if (body.isAlive() && CreatureBehaviorState.isOwnedBy(body, owner)) return Optional.of(body);
                }
            }
        }
        return Optional.empty();
    }

    Optional<Component> displayName(final ServerLevel source, final UUID owner) {
        final var live = loaded(source, owner);
        if (live.isPresent()) return live.map(Entity::getDisplayName);
        final Bond bond = active.get(owner);
        if (bond == null) return Optional.empty();
        // A reading must not recall a dismissed familiar or load the chunk of a distant one.
        return bond.body().flatMap(snapshot -> TagValueInput.create(
            ProblemReporter.DISCARDING, source.registryAccess(), snapshot
        ).read("CustomName", ComponentSerialization.CODEC))
            .or(() -> Optional.of(Component.translatable(bond.type().toLanguageKey("entity"))));
    }

    void dismiss(final ServerLevel source, final UUID owner) {
        final Bond bond = active.get(owner);
        if (bond == null || bond.dismissed()) return;
        final var body = loaded(source, owner);
        final Optional<CompoundTag> snapshot = body.filter(mob ->
            !mob.isPassenger() && !mob.isVehicle() && !mob.isLeashed()
        ).map(mob -> {
            final var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, mob.registryAccess());
            mob.saveWithoutId(output);
            final CompoundTag saved = output.buildResult();
            mob.discard();
            return saved;
        });
        active.put(owner, new Bond(owner, bond.familiar(), bond.type(), true, snapshot));
        setDirty();
    }

    boolean stored(final UUID owner) {
        final Bond bond = active.get(owner);
        return bond != null && bond.dismissed() && bond.body().isPresent();
    }

    boolean recall(final ServerLevel level, final UUID owner, final BlockPos center) {
        if (!stored(owner)) return false;
        final Bond bond = active.get(owner);
        // Only instantiate a body we deliberately removed. An unloaded or migrating entity is never copied.
        for (ServerLevel other : level.getServer().getAllLevels()) {
            if (other.getEntity(bond.familiar()) != null) return false;
        }
        final var type = BuiltInRegistries.ENTITY_TYPE.get(bond.type());
        if (type.isEmpty() || !(type.get().value().create(level, EntitySpawnReason.LOAD) instanceof Mob body)) return false;
        body.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), bond.body().orElseThrow().copy()));
        if (!body.getUUID().equals(bond.familiar()) || !CreatureBehaviorState.isOwnedBy(body, owner)) return false;
        body.snapTo(center.getX() + 0.5, center.getY() + 0.001, center.getZ() + 0.5, 0, 0);
        body.setDeltaMovement(0, 0, 0);
        body.fallDistance = 0;
        body.setHealth(body.getMaxHealth());
        if (!level.addFreshEntity(body)) return false;
        observe(owner, body, true);
        return true;
    }

    void unbind(final UUID owner, final UUID familiar) {
        final Bond bond = active.get(owner);
        if (bond != null && bond.familiar().equals(familiar)) {
            active.remove(owner);
            setDirty();
        }
    }

    boolean active(final ServerLevel source, final UUID owner, final EntityType<?> type) {
        final Bond bond = active.get(owner);
        if (bond == null || bond.dismissed() || !bond.type().equals(BuiltInRegistries.ENTITY_TYPE.getKey(type))) {
            return false;
        }
        for (ServerLevel level : source.getServer().getAllLevels()) {
            final Entity body = level.getEntity(bond.familiar());
            if (body != null) {
                return body.isAlive() && body.getType() == type
                    && CreatureBehaviorState.isOwnedBy(body, owner);
            }
        }
        return true;
    }
}
