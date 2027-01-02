package com.kadamitas.warlockery.ritual;

import com.kadamitas.warlockery.item.DollItem;
import com.kadamitas.warlockery.ritual.hex.HexKind;
import com.kadamitas.warlockery.ritual.hex.HexRuntime;
import com.kadamitas.warlockery.ritual.hex.HexState;
import com.kadamitas.warlockery.util.EnumLookup;
import com.kadamitas.warlockery.util.StringIdentified;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public enum HexBehavior implements StringIdentified {
    MISFORTUNE(HexKind.MISFORTUNE),
    INSANITY(HexKind.INSANITY),
    SINKING(HexKind.SINKING),
    OVERHEATING(HexKind.OVERHEATING),
    HEAT_METAL(HexKind.HEAT_METAL),
    NIGHTMARE(HexKind.WAKING_NIGHTMARE),
    BLINDNESS("blindness"),
    CORRUPT_DOLL("corrupt_doll");

    private static final EnumLookup<HexBehavior> LOOKUP = EnumLookup.create("hex behavior", values());
    private final String id;
    private final HexKind kind;

    HexBehavior(final HexKind kind) {
        this.id = kind.id();
        this.kind = kind;
    }

    HexBehavior(final String id) {
        this.id = id;
        this.kind = null;
    }

    public String id() {
        return id;
    }

    public static Optional<HexBehavior> find(final String target) {
        return LOOKUP.find(target);
    }

    public static HexBehavior require(final String target) {
        return find(target).orElseThrow(() -> new IllegalArgumentException("Unknown hex target: " + target));
    }

    public static boolean supports(final String target) {
        return find(target).isPresent();
    }

    public static List<String> registeredTargets() {
        return LOOKUP.byId().keySet().stream().sorted().toList();
    }

    public static boolean isPersistent(final String target) {
        return HexKind.find(target).isPresent();
    }

    public static boolean isActive(final LivingEntity target, final String id) {
        return HexKind.find(id).map(kind -> HexState.isActive(target, kind)).orElse(false);
    }

    public void apply(final LivingEntity target, final int duration) {
        if (kind != null) {
            HexRuntime.apply(target, kind, duration);
        } else if (this == BLINDNESS) {
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, duration, 0));
        } else if (target instanceof ServerPlayer player) {
            DollItem.corruptProtectiveDolls(player);
        }
    }

    public void remove(final LivingEntity target) {
        if (kind != null) {
            HexRuntime.remove(target, kind);
        } else if (this == BLINDNESS) {
            target.removeEffect(MobEffects.BLINDNESS);
        }
    }
}
