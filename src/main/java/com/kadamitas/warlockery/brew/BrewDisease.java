package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.block.MagicBlockProtection;
import com.kadamitas.warlockery.magic.MagicPath;
import com.kadamitas.warlockery.magic.MagicPathState;
import com.kadamitas.warlockery.registry.ModBlocks;
import com.kadamitas.warlockery.registry.WarlockeryTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.player.Player;

/** A sick creature contaminates its footing. Only contact with the resulting patch spreads the brew. */
public final class BrewDisease {
    private BrewDisease() {}

    static boolean immune(final LivingEntity target) {
        return target instanceof AbstractGolem || target.getType() == EntityTypes.WITHER
            || target.getType() == EntityTypes.ENDER_DRAGON
            || target.typeHolder().is(WarlockeryTags.EntityTypes.DISEASE_IMMUNE)
            || target.typeHolder().is(EntityTypeTags.SENSITIVE_TO_SMITE)
            || target.getType() == EntityTypes.BLAZE || target.getType() == EntityTypes.GHAST
            || target.getType() == EntityTypes.MAGMA_CUBE
            || BrewTargeting.matches(target, BrewTargeting.Target.DEMON)
            || BrewTargeting.matches(target, BrewTargeting.Target.WEREWOLF)
            || BrewTargeting.matches(target, BrewTargeting.Target.VAMPIRE)
            || target instanceof Player player && MagicPathState.has(player, MagicPath.GRAVE);
    }

    static void leaveTrail(final ServerLevel level, final LivingEntity carrier) {
        if (level.getRandom().nextInt(3) != 0) return;
        final BlockPos pos = carrier.blockPosition();
        if (level.isEmptyBlock(pos) && level.getBlockState(pos.below()).isSolid()
            && MagicBlockProtection.mayReplace(level, pos, carrier)) {
            level.setBlockAndUpdate(pos, ModBlocks.ALL.get("disease").get().defaultBlockState());
        }
    }

    public static void contact(final ServerLevel level, final LivingEntity target) {
        if (!BrewMarkerState.isActive(target, BrewMarkerKind.SICKNESS)
            && !immune(target) && level.getRandom().nextInt(3) == 0) {
            BrewMarkerState.apply(target, BrewMarkerKind.SICKNESS, (1 + level.getRandom().nextInt(4)) * 1_200, 0);
        }
    }
}
