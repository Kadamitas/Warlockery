package com.kadamitas.warlockery.world;

import com.kadamitas.warlockery.entity.guard.VillageGuardEntity;
import com.kadamitas.warlockery.entity.guard.VillageReputation;
import com.kadamitas.warlockery.registry.ModEntities;
import com.kadamitas.warlockery.world.VillageAssaultRules.SettlementKind;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/** Human village watch. Only Warlockery's old, explicitly marked human sentries migrate. */
final class VillageGuardDuty {
    private VillageGuardDuty() {}

    static @Nullable VillageGuardEntity create(ServerLevel level, EntitySpawnReason reason) {
        var guard = ModEntities.VILLAGE_GUARD.get().create(level, reason);
        if (guard != null) {
            VillageAssaultRuntime.markSettlementGuard(guard, SettlementKind.HUMAN);
            guard.equipForDuty();
        }
        return guard;
    }

    static void migrate(ServerLevel level, IronGolem old, Optional<BlockPos> center, int radius) {
        if (old.getType() != EntityTypes.IRON_GOLEM || old.isPlayerCreated() || !old.isAlive()
            || old.isPassenger() || old.isVehicle() || old.isLeashed() || old.isNoAi()
            || !VillageGuardRuntime.isHumanSettlementGuard(old) || VillageGuardRuntime.isHobgoblinSettlementGuard(old)) return;
        var guard = create(level, EntitySpawnReason.CONVERSION);
        if (guard == null) return;
        copyIdentity(old, guard);
        for (String tag : old.entityTags()) guard.addTag(tag);
        guard.setHealth(guard.getMaxHealth() * old.getHealth() / old.getMaxHealth());
        center.ifPresent(home -> guard.setHomeTo(home, (int) (radius * 1.5)));
        if (old.getTarget() != null) guard.setTarget(old.getTarget());
        if (level.addFreshEntity(guard)) old.discard();
    }

    private static void copyIdentity(Mob old, VillageGuardEntity guard) {
        guard.snapTo(old.getX(), old.getY(), old.getZ(), old.getYRot(), old.getXRot());
        guard.setCustomName(old.getCustomName());
        guard.setCustomNameVisible(old.isCustomNameVisible());
    }

    static boolean recruit(ServerPlayer player, Villager villager, ItemStack offer) {
        if (!player.isShiftKeyDown() || !offer.is(Items.LEATHER_CHESTPLATE) || !villager.isAlive()
            || villager.isBaby()
            || !VillageGuardRuntime.isCommissionableTarget(villager)) return false;
        ServerLevel level = player.level();
        var site = VillageReputation.villageAt(level, villager.blockPosition());
        if (site.isEmpty()) return false;
        var village = site.get();
        if (!VillageReputation.trusted(level, village, player)) return decline(player, "guard_reputation");
        AABB bounds = village.bounds();
        int residents = level.getEntitiesOfClass(Villager.class, bounds, Villager::isAlive).size();
        if (residents <= 8) return decline(player, "guard_small");
        if (level.getEntitiesOfClass(VillageGuardEntity.class, bounds, VillageGuardEntity::isAlive).size() >= residents / 4) {
            return decline(player, "guard_full");
        }
        if (WerewolfVillagerInfectionRuntime.isInfected(villager)
            || level.getRandom().nextInt(2 * tradeCount(villager) + 1) != 0) {
            player.sendSystemMessage(Component.translatable("message.warlockery.village.guard_refused")
                .withStyle(ChatFormatting.RED));
            villager.playSound(SoundEvents.VILLAGER_NO, 1.0F, voicePitch(level));
            return true;
        }
        var guard = create(level, EntitySpawnReason.CONVERSION);
        if (guard == null) return false;
        copyIdentity(villager, guard);
        guard.setHomeTo(village.center(), (int) (village.radius() * 1.5));
        if (!level.addFreshEntity(guard)) return false;
        villager.discard();
        guard.playSound(SoundEvents.VILLAGER_YES, 1.0F, voicePitch(level));
        level.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFFFF, 1.0F),
            guard.getX(), guard.getY() + 1, guard.getZ(), 16, 0.3, 0.65, 0.3, 0.0);
        player.sendSystemMessage(Component.translatable("message.warlockery.village.guard_commissioned")
            .withStyle(ChatFormatting.GREEN));
        // The breastplate is a token of office and remains in the player's hand.
        return true;
    }

    private static int tradeCount(Villager villager) {
        // Calling getOffers on an unvisited villager generates and locks its first trades.
        // The save path only writes Offers when the list has already been initialized.
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, villager.registryAccess());
        villager.saveWithoutId(output);
        return output.buildResult().contains("Offers") ? villager.getOffers().size() : 1;
    }

    private static float voicePitch(ServerLevel level) {
        return 1.0F + (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.2F;
    }

    private static boolean decline(ServerPlayer player, String message) {
        player.sendSystemMessage(Component.translatable("message.warlockery.village." + message)
            .withStyle(ChatFormatting.BLUE));
        float pitch = 0.4F / ((float) player.getRandom().nextDouble() * 0.4F + 0.8F);
        if (player.connection != null) {
            player.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_SNARE, SoundSource.PLAYERS,
                player.getX(), player.getY(), player.getZ(), 0.5F, pitch, player.getRandom().nextLong()));
        }
        return true;
    }
}
