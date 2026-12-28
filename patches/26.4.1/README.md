# Warlockery 2.0.2 for Minecraft 26.4.1

This directory contains the Java sources changed since 2.0.0 and a build script for all four loaders. The Gradle project at the repository root still builds the older 26.3 line.

The build starts from the published [Forge](https://www.curseforge.com/minecraft/mc-mods/warlockery/files/10535891), [NeoForge](https://www.curseforge.com/minecraft/mc-mods/warlockery/files/10535893) and [Fabric](https://www.curseforge.com/minecraft/mc-mods/warlockery/files/10535894) 2.0.0 JARs. Their SHA-256 digests match the original GitHub release assets. The 2.0.1 fixes used sources recovered with Vineflower 1.12.0 and cross-checked against the shipped bytecode. The 2.0.2 changes use the original 26.4.1 development sources. Unchanged classes, data and other assets come from the corresponding 2.0.0 JAR. The icon comes from this repository.

## Build and verify

Use Python 3.11 or newer, JDK 25 and curl. Run these commands from the repository root.

```sh
python3 patches/26.4.1/build_patch.py
python3 patches/26.4.1/tests/verify_release.py
python3 tools/test_release_compatibility.py
```

The script downloads the inputs listed in `dependencies.json`, checks their SHA-256 digests and runs the official NeoForge installer in a dedicated build directory. It compiles only the changed Java sources and produces JARs and SHA-256 files in `patches/26.4.1/build/release/`. The build cache and test companion stay out of the release.

## Changes in 2.0.2

- Village Guards skip peaceful Circle Mages, including recruited Mages fighting hostile mobs. A Mage actively targeting a villager, Hobgoblin, Village Guard or Iron Golem can still trigger a defense. Warlockery's settlement golem logic checks the same rule before keeping or choosing a target. Thanks to [Lawkh for reporting this](https://github.com/Kadamitas/Warlockery/issues/3).
- On NeoForge, Nami can lose the food in her hand while walking to a furnace. Both the availability check and insertion now reject an empty input before querying a modded furnace.

The shared guard class lives in `common/`. Forge, NeoForge and Fabric each compile it against their own dependencies. Quilt uses the Fabric implementation with its own initializer.

### Repeating the gameplay checks

The optional fixtures in `tests/` use the 26.4.1 development project's server test harness. Keep them in the server test source set. Its isolated environments and mock-player cleanup are required. Copy the two JSON files into the test resource directory `data/warlockery/test_instance/`. Register the following functions once using the IDs from those files.

| Test ID | Function | Coverage |
| --- | --- | --- |
| `settlement_guards_spare_peaceful_circle_mages` | `com.kadamitas.warlockery.world.GuardTargets::run` | Idle, recruited, hostile and disengaged Mages, plus a zombie control |
| `all_machine_menus` | `com.kadamitas.warlockery.block.AllMachineMenus::run` | NeoForge empty hands, opening the nine machine blocks, menu identity, slots, shift-click and idle ticking |

For the separate NeoForge cooking check, compile `tests/EmptyHandProbe.java` against the new JAR and the NeoForge runtime dependencies. Run `com.kadamitas.warlockery.entity.court.EmptyHandProbe` with `availableFor` and then `insertOne`. Each invocation must reject the empty stack before touching the machine or world.

## Fixes retained from 2.0.1

- NeoForge handles each client registry in its own RegisterEvent. Renderer and screen IDs come from deferred holders, so no game object has to be bound early. Each registration has a distinct provider.
- Forge, Fabric and Quilt allocate a new screen constructor for each machine menu. Reusing a constructor reference can register the same object twice.
- Fabric and Quilt target submitPlayerArm and its 26.4.1 InteractionHand parameter for the transformed arm animation.
- The NeoForge machine block sends an empty stack to the vanilla empty-hand path before checking fluid capabilities.
- Quilt uses the Fabric-compatible entry points and a Quilt-specific initializer. Quilt Loader 0.30.2 provides Fabric Loader 0.19.5 compatibility. Stock Fabric API for 26.4.1 requires 0.20.0. The Quilt JAR includes the modules listed in `quilt-modules.json` from Fabric API 0.170.1+26.4.1. Only their metadata changes for Quilt. Each module keeps its Apache 2.0 license, includes a modification notice and retains the original class files. The verification script checks these files against the upstream archive. Install the Quilt JAR by itself.

## Startup regression checks

Launch each production JAR in a clean Minecraft 26.4.1 profile with Java 25. Check for the title screen, Warlockery 2.0.2 in the mod list and no registry or mixin failures.

| Loader | Version to check | Additional mods |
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
