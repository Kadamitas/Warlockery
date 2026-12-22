package com.kadamitas.warlockery.client;

import java.nio.file.Path;

final class ClientEvidence {
    private ClientEvidence() {
    }

    static Path root() {
        return Path.of(System.getProperty("warlockery.clientEvidence", "client-acceptance"));
    }
}
