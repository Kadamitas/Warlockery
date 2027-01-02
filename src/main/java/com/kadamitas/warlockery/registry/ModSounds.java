package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> REGISTRY = DeferredRegister.create(Registries.SOUND_EVENT, Warlockery.MOD_ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> CHALK = register("random.chalk");
    public static final DeferredHolder<SoundEvent, SoundEvent> HEARTBEAT = register("random.heartbeat");
    public static final DeferredHolder<SoundEvent, SoundEvent> HYPNOSIS = register("random.hypnosis");
    public static final DeferredHolder<SoundEvent, SoundEvent> DOLL_ACTIVATE = register("doll.activate");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_OPEN = register("machine.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_START = register("machine.start");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_COMPLETE = register("machine.complete");
    public static final DeferredHolder<SoundEvent, SoundEvent> ALTAR_ATTUNE = register("altar.attune");
    public static final DeferredHolder<SoundEvent, SoundEvent> MANDRAKE_WAIL = register("entity.mandrake.wail");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRROR_SPLASH = register("mirror.splash");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRROR_SHIFT = register("mirror.shift");
    public static final DeferredHolder<SoundEvent, SoundEvent> MIRROR_SPEECH = register("mirror.speech");
    public static final DeferredHolder<SoundEvent, SoundEvent> REFLECTION_AMBIENT = register("entity.reflection.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> REFLECTION_HURT = register("entity.reflection.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> REFLECTION_DEATH = register("entity.reflection.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> NIGHTMARE_AMBIENT = register("entity.nightmare.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> NIGHTMARE_HURT = register("entity.nightmare.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> NIGHTMARE_DEATH = register("entity.nightmare.death");
    public static final CreatureSoundSet GOBLIN = registerCreature("entity.goblin");
    public static final CreatureSoundSet HOBGOBLIN = registerCreature("entity.hobgoblin");

    public static final Voice NAMI = registerVoice("nami");
    public static final Voice VILLAGE_GUARD = registerVoice("village_guard");
    public static final Voice SEAWOLF = registerVoice("seawolf");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEAWOLF_BARK = register("entity.seawolf.bark");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEAWOLF_GROWL = register("entity.seawolf.growl");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEAWOLF_EAT = register("entity.seawolf.eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEAWOLF_SWIM = register("entity.seawolf.swim");
    public static final DeferredHolder<SoundEvent, SoundEvent> SEAWOLF_SPLASH = register("entity.seawolf.splash");
    private static final Map<CreatureKind, Voice> VOICES = registerVoices();
    private static final Map<String, MachineSoundSet> MACHINES = Map.of(
        "alchemical_oven", registerMachine("machine.alchemical_oven"),
        "distillery", registerMachine("machine.distillery"),
        "kettle", registerMachine("machine.kettle"),
        "cauldron", registerMachine("machine.cauldron"),
        "silvervat", registerMachine("machine.silvervat"),
        "spinningwheel", registerMachine("machine.spinningwheel"),
        "brazier", registerMachine("machine.brazier")
    );
    private static final MachineSoundSet DEFAULT_MACHINE = new MachineSoundSet(
        MACHINE_OPEN, MACHINE_START, MACHINE_START, MACHINE_COMPLETE);

    public static MachineSoundSet machine(final String recipeType) {
        return MACHINES.getOrDefault(recipeType, DEFAULT_MACHINE);
    }

    private static MachineSoundSet registerMachine(final String id) {
        return new MachineSoundSet(
            register(id + ".open"), register(id + ".start"), register(id + ".work"), register(id + ".complete"));
    }

    public static Voice voice(final CreatureKind kind) {
        return VOICES.get(kind);
    }

    private static Map<CreatureKind, Voice> registerVoices() {
        final Map<CreatureKind, Voice> voices = new EnumMap<>(CreatureKind.class);
        for (final CreatureKind kind : CreatureKind.values()) {
            final Voice voice = switch (kind) {
                case GOBLIN -> new Voice(GOBLIN.ambient(), GOBLIN.hurt(), GOBLIN.death());
                case HOBGOBLIN -> new Voice(HOBGOBLIN.ambient(), HOBGOBLIN.hurt(), HOBGOBLIN.death());
                case NIGHTMARE -> new Voice(NIGHTMARE_AMBIENT, NIGHTMARE_HURT, NIGHTMARE_DEATH);
                case GLASS_DOPPELGANGER -> new Voice(REFLECTION_AMBIENT, REFLECTION_HURT, REFLECTION_DEATH);
                case FAMILIAR -> registerVoice("spectral_familiar");
                case CAT -> registerVoice("familiar_cat");
                case LOUSE -> registerVoice("parasytic_louse");
                // Illusions imitate their vanilla species and supply their own sound hooks.
                case ILLUSION_CREEPER, ILLUSION_SPIDER, ILLUSION_ZOMBIE -> null;
                default -> registerVoice(kind.name().toLowerCase(java.util.Locale.ROOT));
            };
            if (voice != null) voices.put(kind, voice);
        }
        return voices;
    }

    private static Voice registerVoice(final String path) {
        final String id = "entity." + path;
        return new Voice(register(id + ".ambient"), register(id + ".hurt"), register(id + ".death"));
    }

    public record Voice(
        DeferredHolder<SoundEvent, SoundEvent> ambient,
        DeferredHolder<SoundEvent, SoundEvent> hurt,
        DeferredHolder<SoundEvent, SoundEvent> death
    ) {}

    public record MachineSoundSet(
        DeferredHolder<SoundEvent, SoundEvent> open,
        DeferredHolder<SoundEvent, SoundEvent> start,
        DeferredHolder<SoundEvent, SoundEvent> work,
        DeferredHolder<SoundEvent, SoundEvent> complete
    ) {}

    private ModSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(final String id) {
        return REGISTRY.register(id, () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, id)));
    }

    private static CreatureSoundSet registerCreature(final String id) {
        return new CreatureSoundSet(
            register(id + ".ambient"),
            register(id + ".hurt"),
            register(id + ".death"),
            register(id + ".trade"),
            register(id + ".reject"),
            register(id + ".work")
        );
    }

    public record CreatureSoundSet(
        DeferredHolder<SoundEvent, SoundEvent> ambient,
        DeferredHolder<SoundEvent, SoundEvent> hurt,
        DeferredHolder<SoundEvent, SoundEvent> death,
        DeferredHolder<SoundEvent, SoundEvent> trade,
        DeferredHolder<SoundEvent, SoundEvent> reject,
        DeferredHolder<SoundEvent, SoundEvent> work
    ) {
    }
}
