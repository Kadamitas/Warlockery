package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.util.EnumLookup;
import com.kadamitas.warlockery.util.StringIdentified;
import java.util.Optional;

public enum BrewMarkerKind implements StringIdentified {
    ABSORB_MAGIC("absorb_magic", 1_200),
    ATTRACT_ARROWS("attract_arrows", 900),
    BREW_GAS_IMMUNITY("brew_gas_immunity", 1_800),
    ENDER_INHIBITION("ender_inhibition", 1_800),
    ILL_FITTING("ill_fitting", 120),
    KEEP_EFFECTS("keep_effects", 7_200),
    KEEP_INVENTORY("keep_inventory", 7_200),
    POISON_WEAPON("poison_weapon", 1_800),
    REFLECT_ARROWS("reflect_arrows", 1_800),
    REFLECT_DAMAGE("reflect_damage", 1_800),
    REINCARNATE("reincarnate", 3_600),
    REPEL_ATTACKER("repel_attacker", 1_800),
    RESIZING("resizing", 400),
    TINT_SKIN("tint_skin", 1_800),
    WEREWOLF_LOCK("werewolf_lock", 1_200),
    VOLATILITY("volatility", 3_600),
    DISEASE("disease", 1_200),
    INFECTION("infection", 1_200),
    SINKING("sinking", 1_200),
    SUNLIGHT_CURSE("sunlight_curse", 1_200),
    CURSED_LEAPING("cursed_leaping", 1_200),
    EROSION("erosion", 600),
    FEAR("fear", 1_200),
    GRUES_PREY("grues_prey", 2_400),
    OVERHEATING("overheating", 1_200),
    SLEEPING("sleeping", 6_000),
    SNOW_TRAIL("snow_trail", 3_600),
    DEPTHS("depths", 3_600),
    MOONSHINE("moonshine", 1_800),
    SWIM_BOOST("swim_boost", 3_600),
    WRAPPED_IN_VINE("wrapped_in_vine", 1_800),
    SPIKED("spiked", 1_800),
    SPROUTING("sprouting", 300),
    INFERNO("inferno", 3_600),
    FORTUNE("fortune", 3_600),
    POISON_TOAD("poison_toad", 60),
    QUEASY("queasy", 14_400),
    EXTRA_JUMPS("extra_jumps", 7_200),
    FLOATING("floating", 1_800),
    FEATHER_FALL("feather_fall", 1_200),
    STOUT_BELLY("stout_belly", 1_800),
    PARALYSIS("paralysis", 200),
    CHILLED("chilled", 3_600),
    BREW_MASTERY("brew_mastery", 7_200),
    LOVING("loving", 200),
    WAKING_NIGHTMARE("waking_nightmare", 3_600),
    INSANITY("insanity", 3_600),
    SICKNESS("sickness", 3_600),
    HEAT("heat", 3_600),
    SINK("sink", 3_600),
    FRIGHT("fright", 3_600),
    GROTESQUE("grotesque", 1_200);

    private static final EnumLookup<BrewMarkerKind> LOOKUP = EnumLookup.create("brew marker", values());

    private final String id;
    private final int defaultDuration;

    BrewMarkerKind(final String id, final int defaultDuration) {
        this.id = id;
        this.defaultDuration = defaultDuration;
    }

    public String id() {
        return id;
    }

    public int defaultDuration() {
        return defaultDuration;
    }

    public static Optional<BrewMarkerKind> find(final String id) {
        return LOOKUP.find(id);
    }
}
