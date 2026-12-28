# Warlockery 2.0.1 for Minecraft 26.4.1

This directory contains the Java sources changed for the hotfix and a build script for all four loaders. The complete 26.4.1 source tree was unavailable at release time. The Gradle project at the repository root still builds the older 26.3 line.

The build starts from the published [Forge](https://www.curseforge.com/minecraft/mc-mods/warlockery/files/10535891), [NeoForge](https://www.curseforge.com/minecraft/mc-mods/warlockery/files/10535893) and [Fabric](https://www.curseforge.com/minecraft/mc-mods/warlockery/files/10535894) 2.0.0 JARs. Their SHA-256 digests match the original GitHub release assets. The changed Warlockery sources were recovered with Vineflower 1.12.0 and cross-checked against the shipped bytecode and the older source. Unchanged classes, data and other assets come from the corresponding 2.0.0 JAR. The icon comes from this repository.

## Build and verify

Use Python 3.11 or newer, JDK 25 and curl. Run these commands from the repository root.

```sh
python3 patches/26.4.1/build_patch.py
python3 patches/26.4.1/tests/verify_release.py
python3 tools/test_release_compatibility.py
```

The script downloads the inputs listed in `dependencies.json`, checks their SHA-256 digests and runs the official NeoForge installer in a dedicated build directory. It compiles only the changed Java sources and produces JARs and SHA-256 files in `patches/26.4.1/build/release/`. The build cache and test companion stay out of the release.

## What changed

- NeoForge handles each client registry in its own RegisterEvent. Renderer and screen IDs come from deferred holders, so no game object has to be bound early. Each registration has a distinct provider.
- Forge, Fabric and Quilt allocate a new screen constructor for each machine menu. Reusing a constructor reference can register the same object twice.
- Fabric and Quilt target submitPlayerArm and its 26.4.1 InteractionHand parameter for the transformed arm animation.
- The NeoForge machine block sends an empty stack to the vanilla empty-hand path before checking fluid capabilities.
- Quilt uses the Fabric-compatible entry points and a Quilt-specific initializer. Quilt Loader 0.30.2 provides Fabric Loader 0.19.5 compatibility. Stock Fabric API for 26.4.1 requires 0.20.0. The Quilt JAR includes the modules listed in `quilt-modules.json` from Fabric API 0.170.1+26.4.1. Only their metadata changes for Quilt. Each module keeps its Apache 2.0 license, includes a modification notice and retains the original class files. The verification script checks these files against the upstream archive. Install the Quilt JAR by itself.

## Startup regression checks

Launch each production JAR in a clean Minecraft 26.4.1 profile with Java 25. Check for the title screen, Warlockery 2.0.1 in the mod list and no registry or mixin failures.

| Loader | Tested version | Additional mods |
| --- | --- | --- |
| Forge | 68.0.1 | None |
| NeoForge | 26.4.1.5-beta and 26.4.1.7-beta | None |
| Fabric | 0.20.1 | Fabric API 0.170.1+26.4.1 |
| Quilt | 0.30.2 | None |

For an additional NeoForge check, build a separate test-only mod from `tests/ClientProbe.java` and `tests/neoforge.mods.toml`. From this directory, after building the release, run the following on macOS or Linux.

```sh
mkdir -p build/probe/META-INF
cp tests/neoforge.mods.toml build/probe/META-INF/
libs=$(find build/cache/neo/libraries/net/neoforged -name '*.jar' | paste -sd: -)
javac -proc:none -cp "$libs:build/cache/*" -d build/probe tests/ClientProbe.java
jar cf build/probe.jar -C build/probe .
```

Add `build/probe.jar` beside the NeoForge release JAR in a temporary test instance and check the log for `Warlockery client checks passed`. The probe checks the live client registries for 55 entity renderers, seven block entity renderers and eight menu constructors. It also calls the Runed Cauldron's interaction handler with an empty stack and checks that it delegates to the empty-hand path. It does not simulate a complete world interaction.

Thanks to [Lawkh](https://github.com/Kadamitas/Warlockery/issues/1) for the reports, registration analysis and isolated reproduction.
