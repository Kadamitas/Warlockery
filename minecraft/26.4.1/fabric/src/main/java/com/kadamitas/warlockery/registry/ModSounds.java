package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import java.util.EnumMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
    private static final List<RegistrationHandle<SoundEvent>> ALL = new ArrayList<>();
    public static final RegistrationHandle<SoundEvent> CHALK = create("random.chalk");
    public static final RegistrationHandle<SoundEvent> HEARTBEAT = create("random.heartbeat");
    public static final RegistrationHandle<SoundEvent> HYPNOSIS = create("random.hypnosis");
    public static final RegistrationHandle<SoundEvent> DOLL_ACTIVATE = create("doll.activate");
    public static final RegistrationHandle<SoundEvent> MACHINE_OPEN = create("machine.open");
    public static final RegistrationHandle<SoundEvent> MACHINE_START = create("machine.start");
    public static final RegistrationHandle<SoundEvent> MACHINE_COMPLETE = create("machine.complete");
    public static final RegistrationHandle<SoundEvent> ALTAR_ATTUNE = create("altar.attune");
    public static final RegistrationHandle<SoundEvent> MANDRAKE_WAIL = create("entity.mandrake.wail");
    public static final RegistrationHandle<SoundEvent> MIRROR_SPLASH = create("mirror.splash");
    public static final RegistrationHandle<SoundEvent> MIRROR_SHIFT = create("mirror.shift");
    public static final RegistrationHandle<SoundEvent> MIRROR_SPEECH = create("mirror.speech");
    public static final RegistrationHandle<SoundEvent> REFLECTION_AMBIENT = create("entity.reflection.ambient");
    public static final RegistrationHandle<SoundEvent> REFLECTION_HURT = create("entity.reflection.hurt");
    public static final RegistrationHandle<SoundEvent> REFLECTION_DEATH = create("entity.reflection.death");
    public static final RegistrationHandle<SoundEvent> NIGHTMARE_AMBIENT = create("entity.nightmare.ambient");
    public static final RegistrationHandle<SoundEvent> NIGHTMARE_HURT = create("entity.nightmare.hurt");
    public static final RegistrationHandle<SoundEvent> NIGHTMARE_DEATH = create("entity.nightmare.death");
    public static final CreatureSoundSet GOBLIN = registerCreature("entity.goblin");
    public static final CreatureSoundSet HOBGOBLIN = registerCreature("entity.hobgoblin");

    public static final Voice NAMI = registerVoice("nami");
    public static final Voice VILLAGE_GUARD = registerVoice("village_guard");
    public static final Voice SEAWOLF = registerVoice("seawolf");
    public static final RegistrationHandle<SoundEvent> SEAWOLF_BARK = create("entity.seawolf.bark");
    public static final RegistrationHandle<SoundEvent> SEAWOLF_GROWL = create("entity.seawolf.growl");
    public static final RegistrationHandle<SoundEvent> SEAWOLF_EAT = create("entity.seawolf.eat");
    public static final RegistrationHandle<SoundEvent> SEAWOLF_SWIM = create("entity.seawolf.swim");
    public static final RegistrationHandle<SoundEvent> SEAWOLF_SPLASH = create("entity.seawolf.splash");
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
            create(id + ".open"), create(id + ".start"), create(id + ".work"), create(id + ".complete"));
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
        return new Voice(create(id + ".ambient"), create(id + ".hurt"), create(id + ".death"));
    }

    public record Voice(
        RegistrationHandle<SoundEvent> ambient,
        RegistrationHandle<SoundEvent> hurt,
        RegistrationHandle<SoundEvent> death
    ) {}

    public record MachineSoundSet(
        RegistrationHandle<SoundEvent> open,
        RegistrationHandle<SoundEvent> start,
        RegistrationHandle<SoundEvent> work,
        RegistrationHandle<SoundEvent> complete
    ) {}

    private ModSounds() {
    }

    private static RegistrationHandle<SoundEvent> create(final String id) {
        final RegistrationHandle<SoundEvent> handle = RegistrationHandle.create(
            id,
            () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Warlockery.MOD_ID, id))
        );
        ALL.add(handle);
        return handle;
    }

    private static CreatureSoundSet registerCreature(final String id) {
        return new CreatureSoundSet(
            create(id + ".ambient"),
            create(id + ".hurt"),
            create(id + ".death"),
            create(id + ".trade"),
            create(id + ".reject"),
            create(id + ".work")
        );
    }

    public static void register() {
        ALL.forEach(handle -> handle.register(BuiltInRegistries.SOUND_EVENT));
    }

    public record CreatureSoundSet(
        RegistrationHandle<SoundEvent> ambient,
        RegistrationHandle<SoundEvent> hurt,
        RegistrationHandle<SoundEvent> death,
        RegistrationHandle<SoundEvent> trade,
        RegistrationHandle<SoundEvent> reject,
        RegistrationHandle<SoundEvent> work
    ) {
    }
}
