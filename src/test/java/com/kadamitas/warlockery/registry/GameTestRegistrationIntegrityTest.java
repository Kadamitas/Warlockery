package com.kadamitas.warlockery.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

final class GameTestRegistrationIntegrityTest {
    private static final Path ROOT = Path.of("src/serverGameTest");
    private static final Path REGISTRY = ROOT.resolve("java/com/kadamitas/warlockery/registry/ModGameTests.java");
    private static final Path DATA = ROOT.resolve("resources/data/warlockery");
    private static final Pattern REGISTRATION = Pattern.compile("REGISTRY\\.register\\(\\s*\"([^\"]+)\"");

    @Test
    void eachRegisteredFunctionHasOneIsolatedFixture() throws IOException {
        final Set<String> pending = new HashSet<>();
        final var matches = REGISTRATION.matcher(Files.readString(REGISTRY));
        while (matches.find()) {
            final String id = matches.group(1);
            assertTrue(pending.add(id), () -> "Duplicate registration: " + id);
        }
        assertFalse(pending.isEmpty(), "No GameTests registered");

        try (var fixtures = Files.newDirectoryStream(DATA.resolve("test_instance"), "*.json")) {
            for (final Path path : fixtures) {
                final String id = path.getFileName().toString().replaceFirst("\\.json$", "");
                assertTrue(pending.remove(id), () -> "Unregistered fixture: " + path);
                final var fixture = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                assertEquals("warlockery:" + id, fixture.get("function").getAsString(), id);
                final var environment = fixture.getAsJsonObject("environment");
                assertEquals("warlockery:isolated", environment.get("type").getAsString(), id);
                assertEquals(id, environment.get("id").getAsString(), id);
                assertTrue(environment.has("delegate"), id);
                final String delegate = environment.get("delegate").getAsString();
                if (delegate.startsWith("warlockery:")) {
                    final String name = delegate.substring("warlockery:".length());
                    assertTrue(Files.isRegularFile(DATA.resolve("test_environment/" + name + ".json")),
                        () -> id + " references missing environment " + delegate);
                }
            }
        }
        assertTrue(pending.isEmpty(), () -> "Missing fixtures: " + pending);
    }
}
