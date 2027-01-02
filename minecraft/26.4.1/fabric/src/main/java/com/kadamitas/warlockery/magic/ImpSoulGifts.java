package com.kadamitas.warlockery.magic;

import com.kadamitas.warlockery.data.WarlockeryEntityData;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import com.kadamitas.warlockery.registry.ModItems;
import com.kadamitas.warlockery.registry.ModSounds;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Gifts and contracts use one affection pool and the same three-minute recovery time. */
final class ImpSoulGifts {
    private static final String AFFECTION = "WarlockeryImpAffection";
    private static final String SECRETS = "WarlockeryImpSecrets";
    private static final String LAST_GIFT = "WarlockeryImpLastGift";
    private static final long GIFT_DELAY_TICKS = 3 * 60 * 20;
    private static final Map<Item, Integer> SHINIES = Map.ofEntries(
        Map.entry(Items.BLAZE_ROD, 1),
        Map.entry(Items.DIAMOND, 8),
        Map.entry(Items.DIAMOND_AXE, 24),
        Map.entry(Items.DIAMOND_BLOCK, 72),
        Map.entry(Items.DIAMOND_HOE, 16),
        Map.entry(Items.DIAMOND_PICKAXE, 24),
        Map.entry(Items.DIAMOND_SHOVEL, 8),
        Map.entry(Items.DIAMOND_SWORD, 16),
        Map.entry(Items.EMERALD, 3),
        Map.entry(Items.EMERALD_BLOCK, 27),
        Map.entry(Items.GHAST_TEAR, 4),
        Map.entry(Items.GOLD_BLOCK, 9),
        Map.entry(Items.GOLD_INGOT, 1),
        Map.entry(Items.GOLDEN_AXE, 3),
        Map.entry(Items.GOLDEN_HOE, 2),
        Map.entry(Items.GOLDEN_PICKAXE, 3),
        Map.entry(Items.GOLDEN_SHOVEL, 1),
        Map.entry(Items.GOLDEN_SWORD, 2),
        Map.entry(Items.LAPIS_BLOCK, 7),
        Map.entry(Items.NETHER_STAR, 16),
        Map.entry(Items.REDSTONE_BLOCK, 5)
    );
    private static final List<String> LESSONS = List.of(
        "ingredient_brew_soul_hunger", "ingredient_brew_soul_fear", "ingredient_brew_soul_anguish",
        "ingredient_contract_torment"
    );

    private record Gift(String id, int count) {
    }

    private static final List<Gift> EXTRAS = List.of(
        new Gift("ingredient_bat_wool", 5), new Gift("ingredient_dog_tongue", 5),
        new Gift("ingredient_toe_of_frog", 2), new Gift("ingredient_owlets_wing", 2),
        new Gift("ingredient_heartwood_splinter", 1), new Gift("ingredient_infernal_blood", 2),
        new Gift("ingredient_creeper_heart", 2)
    );

    private ImpSoulGifts() {
    }

    static int affection(final Mob imp) {
        return WarlockeryEntityData.get(imp).getIntOr(AFFECTION, 0);
    }

    static void decay(final Mob imp) {
        final int favor = affection(imp);
        if (favor > 0) WarlockeryEntityData.get(imp).putInt(AFFECTION, favor - 1);
    }

    static boolean recovering(final Mob imp) {
        return System.currentTimeMillis() / 50L <= WarlockeryEntityData.get(imp).getLongOr(LAST_GIFT, 0L) + GIFT_DELAY_TICKS;
    }

    static void markCast(final Mob imp) {
        WarlockeryEntityData.get(imp).putLong(LAST_GIFT, System.currentTimeMillis() / 50L);
    }

    static boolean accepts(final ItemStack item) {
        return !item.isDamaged() && SHINIES.containsKey(item.getItem());
    }

    static void offer(final Mob imp, final Player player, final ItemStack held) {
        final int weight = SHINIES.getOrDefault(held.getItem(), 0);
        if (weight == 0 || !(imp.level() instanceof ServerLevel level)) {
            return;
        }
        final var data = WarlockeryEntityData.get(imp);
        // Favor banks during the shared cooldown. Offline time counts towards the delay.
        final int affection = Math.clamp((long) affection(imp) + weight, 0, Integer.MAX_VALUE);
        final long now = System.currentTimeMillis() / 50L;
        if (affection < 20 || (!player.hasInfiniteMaterials() && now <= data.getLongOr(LAST_GIFT, 0L) + GIFT_DELAY_TICKS)
            || imp.getRandom().nextInt(Math.max(1, 30 - affection)) != 0) {
            data.putInt(AFFECTION, affection);
            return;
        }
        final int index = Math.clamp(data.getIntOr(SECRETS, 0), 0, LESSONS.size());
        final Gift gift = index < LESSONS.size() ? new Gift(LESSONS.get(index), 1)
            : EXTRAS.get(imp.getRandom().nextInt(EXTRAS.size()));
        final ItemStack reward = new ItemStack(ModItems.ALL.get(gift.id()).get(), gift.count());
        if (level.addFreshEntity(new ItemEntity(level, imp.getX(), imp.getY(), imp.getZ(), reward))) {
            data.putLong(LAST_GIFT, now);
            data.putInt(AFFECTION, 0);
            data.putInt(SECRETS, Math.min(index + 1, LESSONS.size()));
            level.playSound(null, imp.blockPosition(), ModSounds.voice(CreatureKind.IMP).ambient().get(), SoundSource.HOSTILE, 1, 1);
            level.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F),
                imp.getX(), imp.getY() + .5, imp.getZ(), 16, .5, .5, .5, 0);
        }
    }
}
