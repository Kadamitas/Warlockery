package com.kadamitas.warlockery.block;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.crafting.AltarPowerNetwork;
import com.kadamitas.warlockery.entity.illusion.MimicEntity;
import com.kadamitas.warlockery.registry.ModEntities;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MirrorWorld {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION,
        Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, "mirror"));
    private static final String GUARDIAN = "warlockery.mirror_guardian";
    private static final String ROOM = "WarlockeryMirrorRoom";
    private static final int PASSAGE_COST = 3000;

    private MirrorWorld() {}

    static void unlink(final ServerLevel level, final BlockPos pos) {
        if (!level.dimension().equals(DIMENSION)) {
            MirrorRooms.get(level).detach(GlobalPos.of(level.dimension(), pos.immutable()), level.getGameTime());
        }
    }

    static boolean inhabited(final ServerLevel level, final BlockPos pos) {
        if (level.dimension().equals(DIMENSION)) return false;
        final var room = MirrorRooms.get(level).from(GlobalPos.of(level.dimension(), pos.immutable()));
        return room == null || !room.defeated();
    }

    static InteractionResult enter(final Entity entity, final BlockPos pos) {
        if (!(entity.level() instanceof ServerLevel level) || entity.isSpectator()) return InteractionResult.PASS;
        final var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof MirrorBlock) || MirrorBlock.wall(state)) return InteractionResult.PASS;
        final Direction face = state.getValue(MirrorBlock.FACING);
        final MirrorRooms rooms = MirrorRooms.get(level);
        final boolean inside = level.dimension().equals(DIMENSION);
        if (inside && MirrorBlock.sealed(state)) {
            return entity instanceof ServerPlayer player ? exit(level, rooms, player, pos) : InteractionResult.PASS;
        }
        final GlobalPos source = GlobalPos.of(level.dimension(), pos.immutable());
        final MirrorRooms.Link link = rooms.from(source);
        if (inside || link != null && link.defeated()) {
            final BlockPos pair = aligned(entity, level, pos, face, inside);
            if (pair != null) {
                if (inside && foreign(rooms, entity, MirrorRooms.doorOf(pair))) return problem(entity, "foreign");
                final Direction out = level.getBlockState(pair).getValue(MirrorBlock.FACING);
                if (move(entity, level, pair.relative(out), out)) return InteractionResult.SUCCESS;
                return problem(entity, "blocked");
            }
            if (inside) return passage(level, rooms, entity, pos, face.getOpposite());
        }
        if (!(entity instanceof ServerPlayer player)) return InteractionResult.PASS;
        final ServerLevel destination = level.getServer().getLevel(DIMENSION);
        if (destination == null) return problem(player, "blocked");
        final MirrorRooms.Link room = link == null ? rooms.allocate(destination, source) : link;
        final BlockPos door = room.door();
        destination.getChunkAt(door);
        if (!move(player, destination, door.east(), Direction.EAST)) return problem(player, "blocked");
        if (rooms.entry(player.getStringUUID()) == null) {
            player.sendSystemMessage(Component.translatable("message.warlockery.mirror.arrival")
                .append(" Mirror, mirror, send me home"));
        }
        rooms.remember(player.getStringUUID(), door);
        if (link == null) {
            // A freshly allocated chamber cannot have a saved guardian.
            reflect(destination, door, player);
        } else if (!room.defeated()) {
            // Entity storage can still be loading when block data first becomes available.
            destination.scheduleTick(door, destination.getBlockState(door).getBlock(), 1);
        }
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult exit(final ServerLevel level, final MirrorRooms rooms, final ServerPlayer player,
                                          final BlockPos door) {
        final var link = rooms.at(door);
        final BlockPos entry = rooms.entry(player.getStringUUID());
        if (link == null || entry != null && !entry.equals(door)) return problem(player, "foreign");
        if (link.detached()) {
            for (final ServerPlayer carrier : level.getServer().getPlayerList().getPlayers()) {
                if (carrier.level().dimension().equals(DIMENSION)) continue;
                if (carrier.getInventory().getNonEquipmentItems().stream().anyMatch(stack -> MirrorBlock.linkedTo(stack, door))
                    && move(player, carrier.level(), carrier.blockPosition(), carrier.getDirection())) {
                    rooms.leave(player.getStringUUID());
                    return InteractionResult.SUCCESS;
                }
            }
        }
        final var target = level.getServer().getLevel(link.source().dimension());
        final BlockPos origin = link.source().pos();
        if (target == null) return problem(player, "blocked");
        target.getChunkAt(origin);
        final var state = target.getBlockState(origin);
        final Direction face = state.getBlock() instanceof MirrorBlock ? state.getValue(MirrorBlock.FACING) : Direction.NORTH;
        if (!move(player, target, origin.relative(face), face)
            && !move(player, target, origin.above(), face) && !move(player, target, origin, face)) {
            return problem(player, "blocked");
        }
        rooms.leave(player.getStringUUID());
        return InteractionResult.SUCCESS;
    }

    private static BlockPos aligned(final Entity entity, final ServerLevel level, final BlockPos pos, final Direction face, final boolean inside) {
        for (int i = 1; i < 32; i++) {
            final BlockPos other = pos.relative(face.getOpposite(), i);
            if (!level.isLoaded(other)) break;
            if (matches(entity, level, other, face.getOpposite())) return other;
        }
        if (!inside) {
            for (int dy = 2; dy < 16; dy++) {
                if (matches(entity, level, pos.above(dy), face)) return pos.above(dy);
            }
            for (int dy = 2; dy < 16; dy++) {
                if (matches(entity, level, pos.below(dy), face)) return pos.below(dy);
            }
        }
        return null;
    }

    private static boolean matches(final Entity entity, final ServerLevel level, final BlockPos pos, final Direction facing) {
        final var state = level.getBlockState(pos);
        return state.getBlock() instanceof MirrorBlock && !MirrorBlock.sealed(state)
            && state.getValue(MirrorBlock.PART) != MirrorBlock.Part.UPPER
            && state.getValue(MirrorBlock.FACING) == facing && clear(entity, level, pos.relative(facing));
    }

    private static boolean foreign(final MirrorRooms rooms, final Entity entity, final BlockPos door) {
        return rooms.at(door) != null && !door.equals(rooms.entry(entity.getStringUUID()));
    }

    private static InteractionResult passage(final ServerLevel level, final MirrorRooms rooms, final Entity entity,
                                             final BlockPos pos, final Direction direction) {
        for (int distance = 1; distance < 10; distance++) {
            final BlockPos next = pos.relative(direction, distance);
            // A compact mirror in an older chamber can be one block below the new mosaic floor.
            final BlockPos landing = (next.getY() & 15) == 6 ? next.above() : next;
            final BlockPos door = MirrorRooms.doorOf(landing);
            final int x = landing.getX() & 15;
            final int z = landing.getZ() & 15;
            if (x < 4 || x > 12 || z < 4 || z > 12) continue;
            if (foreign(rooms, entity, door)) break;
            if (!level.isEmptyBlock(landing) || !level.isEmptyBlock(landing.above())) continue;
            if (!clear(entity, level, landing)) continue;
            if (AltarPowerNetwork.available(level, pos) < PASSAGE_COST) return problem(entity, "passage_power");
            rooms.prepare(level, door);
            // The first open square can become a pillar or a barrel as the gallery is built.
            if (!clear(entity, level, landing)) continue;
            if (!AltarPowerNetwork.consume(level, pos, PASSAGE_COST)) return problem(entity, "passage_power");
            if (move(entity, level, landing, direction)) return InteractionResult.SUCCESS;
            break;
        }
        return problem(entity, "blocked");
    }

    private static boolean clear(final Entity entity, final ServerLevel level, final BlockPos feet) {
        return level.getWorldBorder().isWithinBounds(feet) && level.isInWorldBounds(feet.above())
            && level.noCollision(entity, entity.getBoundingBox().move(Vec3.atBottomCenterOf(feet).subtract(entity.position())))
            && level.getFluidState(feet).isEmpty() && level.getFluidState(feet.above()).isEmpty();
    }

    private static boolean move(final Entity entity, final ServerLevel level, final BlockPos feet, final Direction facing) {
        if (!clear(entity, level, feet)) return false;
        if (entity.level() instanceof ServerLevel origin) MirrorSounds.crossing(origin, entity.position());
        entity.stopRiding();
        if (!entity.teleportTo(level, feet.getX() + 0.5, feet.getY() + 0.01, feet.getZ() + 0.5,
                Set.of(), facing.toYRot(), entity.getXRot(), false)) return false;
        entity.fallDistance = 0;
        entity.setPortalCooldown(60);
        MirrorSounds.crossing(level, Vec3.atBottomCenterOf(feet));
        return true;
    }

    static void awaken(final ServerLevel level, final BlockPos door) {
        final MirrorRooms rooms = MirrorRooms.get(level);
        final MirrorRooms.Link room = rooms.at(door);
        if (room == null || room.defeated()) return;
        for (final ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || !door.equals(rooms.entry(player.getStringUUID()))
                || !door.equals(MirrorRooms.doorOf(player.blockPosition()))) continue;
            if (!level.areEntitiesLoaded(player.chunkPosition().pack())) {
                level.scheduleTick(door, level.getBlockState(door).getBlock(), 2);
                return;
            }
            reflect(level, door, player);
            return;
        }
    }

    private static void reflect(final ServerLevel level, final BlockPos door, final ServerPlayer player) {
        final BlockPos center = door.east(4);
        for (final var existing : level.getEntitiesOfClass(MimicEntity.class, new AABB(center).inflate(7, 6, 7),
                mob -> mob.isAlive() && mob.entityTags().contains(GUARDIAN))) {
            WarlockeryEntityData.get(existing).putString("WarlockeryReflectedTarget", player.getStringUUID());
            existing.setTarget(player);
            return;
        }
        final var type = ModEntities.ALL.get("glass_doppelganger").get();
        if (!(type.create(level, EntitySpawnReason.EVENT) instanceof MimicEntity mob)) return;
        mob.snapTo(center.getX() + 0.5, center.getY() + 2.1, center.getZ() + 0.5);
        mob.setCustomName(Component.translatable("entity.warlockery.reflection_of", player.getName()));
        WarlockeryEntityData.get(mob).putString("WarlockeryReflectedTarget", player.getStringUUID());
        WarlockeryEntityData.get(mob).putLong(ROOM, door.asLong());
        mob.addTag(GUARDIAN);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
        mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.35);
        mob.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(2.0);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
        mob.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(50.0);
        mob.setHealth(mob.getMaxHealth());
        mob.setTarget(player);
        mob.setPersistenceRequired();
        if (level.addFreshEntity(mob)) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.mirror.reflection_emerged"));
        }
    }

    public static void defeated(final MimicEntity mob) {
        if (mob.level() instanceof ServerLevel level && level.dimension().equals(DIMENSION)
            && mob.entityTags().contains(GUARDIAN) && WarlockeryEntityData.get(mob).contains(ROOM)) {
            MirrorRooms.get(level).defeat(BlockPos.of(WarlockeryEntityData.get(mob).getLongOr(ROOM, 0)));
        }
    }

    public static boolean speak(final ServerPlayer player, final String message) {
        final ServerLevel level = (ServerLevel) player.level();
        if (!level.dimension().equals(DIMENSION)) return false;
        final String words = message.toLowerCase(Locale.ROOT).replace("'", "").replace(",", "").trim();
        final boolean home = words.startsWith("mirror mirror send me home");
        if (!home && !words.startsWith("mirror mirror i give up")) return false;
        final MirrorRooms rooms = MirrorRooms.get(level);
        final String key = home ? "WarlockeryMirrorRecall" : "WarlockeryMirrorEscape";
        final long now = level.getServer().overworld().getGameTime();
        final long remaining = WarlockeryEntityData.get(player).getLongOr(key, 0L) - now;
        if (remaining > 0) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.mirror.cooldown", (remaining + 19) / 20));
            return true;
        }
        if (home) {
            final BlockPos door = rooms.entry(player.getStringUUID());
            if (door == null || !move(player, level, door.east(), Direction.EAST)) {
                problem(player, "blocked");
                return true;
            }
        } else {
            var spawn = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.PLAY_PORTAL_SOUND);
            if (!spawn.newLevel().dimension().equals(Level.OVERWORLD)) {
                spawn = TeleportTransition.createDefault(player, TeleportTransition.PLAY_PORTAL_SOUND);
            }
            if (player.teleport(spawn) == null) {
                problem(player, "blocked");
                return true;
            }
            rooms.leave(player.getStringUUID());
        }
        WarlockeryEntityData.get(player).putLong(key, now + (home ? 5L : 60L) * 60 * 20);
        return true;
    }

    private static InteractionResult problem(final Entity entity, final String key) {
        if (entity instanceof ServerPlayer player) {
            player.sendOverlayMessage(Component.translatable("message.warlockery.mirror." + key));
        }
        return InteractionResult.FAIL;
    }
}
