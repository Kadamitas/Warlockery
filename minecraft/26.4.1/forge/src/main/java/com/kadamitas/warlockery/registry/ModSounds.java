package com.kadamitas.warlockery.registry;

import com.kadamitas.warlockery.Warlockery;
import com.kadamitas.warlockery.entity.ArcaneCreature.CreatureKind;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> REGISTRY = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Warlockery.MOD_ID);
    public static final RegistryObject<SoundEvent> CHALK = register("random.chalk");
    public static final RegistryObject<SoundEvent> HEARTBEAT = register("random.heartbeat");
    public static final RegistryObject<SoundEvent> HYPNOSIS = register("random.hypnosis");
    public static final RegistryObject<SoundEvent> DOLL_ACTIVATE = register("doll.activate");
    public static final RegistryObject<SoundEvent> MACHINE_OPEN = register("machine.open");
    public static final RegistryObject<SoundEvent> MACHINE_START = register("machine.start");
    public static final RegistryObject<SoundEvent> MACHINE_COMPLETE = register("machine.complete");
    public static final RegistryObject<SoundEvent> ALTAR_ATTUNE = register("altar.attune");
    public static final RegistryObject<SoundEvent> MANDRAKE_WAIL = register("entity.mandrake.wail");
    public static final RegistryObject<SoundEvent> MIRROR_SPLASH = register("mirror.splash");
    public static final RegistryObject<SoundEvent> MIRROR_SHIFT = register("mirror.shift");
    public static final RegistryObject<SoundEvent> MIRROR_SPEECH = register("mirror.speech");
    public static final RegistryObject<SoundEvent> REFLECTION_AMBIENT = register("entity.reflection.ambient");
    public static final RegistryObject<SoundEvent> REFLECTION_HURT = register("entity.reflection.hurt");
    public static final RegistryObject<SoundEvent> REFLECTION_DEATH = register("entity.reflection.death");
    public static final RegistryObject<SoundEvent> NIGHTMARE_AMBIENT = register("entity.nightmare.ambient");
    public static final RegistryObject<SoundEvent> NIGHTMARE_HURT = register("entity.nightmare.hurt");
    public static final RegistryObject<SoundEvent> NIGHTMARE_DEATH = register("entity.nightmare.death");
    public static final CreatureSoundSet GOBLIN = registerCreature("entity.goblin");
    public static final CreatureSoundSet HOBGOBLIN = registerCreature("entity.hobgoblin");

    public static final Voice NAMI = registerVoice("nami");
    public static final Voice VILLAGE_GUARD = registerVoice("village_guard");
    public static final Voice SEAWOLF = registerVoice("seawolf");
    public static final RegistryObject<SoundEvent> SEAWOLF_BARK = register("entity.seawolf.bark");
    public static final RegistryObject<SoundEvent> SEAWOLF_GROWL = register("entity.seawolf.growl");
    public static final RegistryObject<SoundEvent> SEAWOLF_EAT = register("entity.seawolf.eat");
    public static final RegistryObject<SoundEvent> SEAWOLF_SWIM = register("entity.seawolf.swim");
    public static final RegistryObject<SoundEvent> SEAWOLF_SPLASH = register("entity.seawolf.splash");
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
        RegistryObject<SoundEvent> ambient,
        RegistryObject<SoundEvent> hurt,
        RegistryObject<SoundEvent> death
    ) {}

    public record MachineSoundSet(
        RegistryObject<SoundEvent> open,
        RegistryObject<SoundEvent> start,
        RegistryObject<SoundEvent> work,
        RegistryObject<SoundEvent> complete
    ) {}

    private ModSounds() {
    }

    private static RegistryObject<SoundEvent> register(final String id) {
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
        RegistryObject<SoundEvent> ambient,
        RegistryObject<SoundEvent> hurt,
        RegistryObject<SoundEvent> death,
        RegistryObject<SoundEvent> trade,
        RegistryObject<SoundEvent> reject,
        RegistryObject<SoundEvent> work
    ) {
    }
}
