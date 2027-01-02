package com.kadamitas.warlockery.brew;

import com.kadamitas.warlockery.Warlockery;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Optional reserve sources for Drain Magic. No third-party classes are required to load a world. */
public final class BrewMagicCompatibility {
    @FunctionalInterface
    public interface Reserve {
        boolean drain(LivingEntity target, float fraction) throws ReflectiveOperationException;
    }

    @FunctionalInterface
    private interface Connector {
        Reserve connect() throws ReflectiveOperationException;
    }

    private static final Map<String, Reserve> RESERVES = new ConcurrentHashMap<>();

    private BrewMagicCompatibility() {
    }

    /** A port can supply its native API here, replacing any matching legacy connector. */
    public static void register(final String id, final Reserve reserve) {
        RESERVES.put(id, Objects.requireNonNull(reserve));
    }

    public static float remainingMana(final float current, final float maximum, final float fraction) {
        return maximum > 0 && current > 0 ? Math.max(0, current - Math.max(1, maximum * fraction)) : current;
    }

    public static int remainingEssence(final int essence, final float fraction) {
        final int tier = essence <= 5_000 ? 5_000 : essence <= 25_000 ? 25_000
            : essence <= 150_000 ? 150_000 : essence <= 1_000_000 ? 1_000_000
            : essence <= 10_000_000 ? 10_000_000 : Integer.MAX_VALUE;
        return Math.max(0, (int) (essence - Math.max(1, tier * fraction)));
    }

    public static int visAttempts(final float fraction) {
        // The original inventory consumer ran before the countdown check.
        return 1 + (fraction == 1 ? 1000 : (int) Math.max(1, 150 * fraction));
    }

    static boolean drain(final LivingEntity target, final float fraction) {
        Legacy.connect();
        boolean changed = false;
        for (final var entry : RESERVES.entrySet()) {
            try {
                changed |= entry.getValue().drain(target, fraction);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                RESERVES.remove(entry.getKey(), entry.getValue());
                Warlockery.LOGGER.warn("Disabling incompatible Drain Magic integration {}", entry.getKey(), failure);
            }
        }
        return changed;
    }

    // Resolve optional public APIs once on first use, after mod initialization.
    private static final class Legacy {
        static {
            optional("arsmagica2", Legacy::mana);
            optional("bloodmagic", Legacy::soulNetwork);
            optional("thaumcraft", Legacy::vis);
        }

        static void connect() {
            // Triggers the holder's static initializer.
        }

        private static void optional(final String name, final Connector connector) {
            if (RESERVES.containsKey(name)) {
                return;
            }
            try {
                RESERVES.putIfAbsent(name, connector.connect());
            } catch (ClassNotFoundException absent) {
                // No matching compatibility API installed.
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                Warlockery.LOGGER.warn("Unsupported Drain Magic API for {}", name, failure);
            }
        }

        private static Reserve mana() throws ReflectiveOperationException {
            final var api = Class.forName("am2.api.ArsMagicaApi");
            final var properties = Class.forName("am2.api.IExtendedProperties");
            final var instance = api.getField("instance");
            final var lookup = api.getMethod("getExtendedProperties", LivingEntity.class);
            final var maximum = properties.getMethod("getMaxMana");
            final var current = properties.getMethod("getCurrentMana");
            final var write = properties.getMethod("setCurrentMana", float.class);
            return (target, fraction) -> {
                final var stats = lookup.invoke(instance.get(null), target);
                if (stats == null) {
                    return false;
                }
                final float before = ((Number) current.invoke(stats)).floatValue();
                final float after = remainingMana(before, ((Number) maximum.invoke(stats)).floatValue(), fraction);
                if (after >= before) {
                    return false;
                }
                write.invoke(stats, after);
                return true;
            };
        }

        private static Reserve soulNetwork() throws ReflectiveOperationException {
            final var api = Class.forName("WayofTime.alchemicalWizardry.api.soulNetwork.SoulNetworkHandler");
            final var read = api.getMethod("getCurrentEssence", String.class);
            final var write = api.getMethod("setCurrentEssence", String.class, int.class);
            return (target, fraction) -> {
                if (!(target instanceof Player player)) {
                    return false;
                }
                final String name = player.getGameProfile().name();
                final int before = ((Number) read.invoke(null, name)).intValue();
                final int after = remainingEssence(before, fraction);
                if (after >= before) {
                    return false;
                }
                write.invoke(null, name, after);
                return true;
            };
        }

        private static Reserve vis() throws ReflectiveOperationException {
            final var api = Class.forName("thaumcraft.api.ThaumcraftApiHelper");
            final var aspect = Class.forName("thaumcraft.api.aspects.Aspect");
            final var list = Class.forName("thaumcraft.api.aspects.AspectList");
            final var registry = aspect.getField("aspects");
            final var create = list.getConstructor();
            final var add = list.getMethod("add", aspect, int.class);
            final var consume = api.getMethod("consumeVisFromInventory", Player.class, list);
            return (target, fraction) -> {
                if (!(target instanceof Player player)) {
                    return false;
                }
                boolean changed = false;
                for (final Object type : ((Map<?, ?>) registry.get(null)).values()) {
                    final Object cost = add.invoke(create.newInstance(), type, 100);
                    for (int remaining = visAttempts(fraction); remaining > 0; remaining--) {
                        if (!Boolean.TRUE.equals(consume.invoke(null, player, cost))) {
                            break;
                        }
                        changed = true;
                    }
                }
                return changed;
            };
        }
    }
}
