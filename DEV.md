# Developing Warlockery

Warlockery 2.1.0 has six independent Gradle projects for Minecraft 26.3 and 26.4.1. Each Fabric project builds two distributions. The Quilt distribution has its own loader requirements and runs on Quilt Loader.

## Requirements

Install JDK 25, Git and Python 3.11 or newer. Each project includes its own Gradle wrapper. Set `JAVA_HOME` and the IDE's Gradle JVM to JDK 25. Allow at least 4 GB of free memory for a development run and a working graphics session for client checks.

## Setting up the project

Pick the Minecraft version and loader, then open the directory below as a Gradle project. Run each command from that directory unless the command specifies the repository root.

| Minecraft | Forge | NeoForge | Fabric and Quilt |
| --- | --- | --- | --- |
| 26.3 | [Repository root](./) | [minecraft/26.3/neo](minecraft/26.3/neo/) | [minecraft/26.3/fabric](minecraft/26.3/fabric/) |
| 26.4.1 | [minecraft/26.4.1/forge](minecraft/26.4.1/forge/) | [minecraft/26.4.1/neo](minecraft/26.4.1/neo/) | [minecraft/26.4.1/fabric](minecraft/26.4.1/fabric/) |

The [older patch project](patches/26.4.1/) reproduces Warlockery 2.0.3. The 2.1.0 projects compile directly from source.

Examples use PowerShell on Windows. On Linux and macOS, substitute `./gradlew` for `.\gradlew.bat` and `python3` for `python`.

```powershell
.\gradlew.bat --daemon --parallel --max-workers=24 classes testClasses
```

## Build from source

For **Forge and NeoForge**, run the following in each project.

```powershell
.\gradlew.bat --daemon --parallel --max-workers=24 clean test --rerun build releaseBundle runGameTestServer --rerun
```

For **Fabric and Quilt**, run both commands in the Fabric project. The second command launches the packaged Quilt mod and checks its server results against the registered GameTests.

```powershell
.\gradlew.bat --daemon --parallel --max-workers=24 clean test --rerun build releaseBundle quiltReleaseBundle serverGameTestJar runGametest --rerun prepareQuiltRuntime -x runClientGameTest
python tools/quilt/verify.py server
```

The Fabric build skips the graphical suite so it works on a headless machine. Run the client checks below separately. Let the Gradle tasks finish before starting another build in the same directory.

Each project puts its main binary and sources in `build/libs`. Quilt outputs go to `build/quilt/libs`. The bundle tasks copy both JARs, their SHA-256 files, the license and the changelog into these directories relative to the project.

| Distribution | Bundle |
| --- | --- |
| Forge or Fabric | `release/2.1.0/` |
| NeoForge | `release/neoforge/2.1.0/` |
| Quilt | `release/quilt/2.1.0/` |

## Running Minecraft

Use these development tasks in the Forge project. Start each development server or client separately and close it before the next run.

```powershell
.\gradlew.bat --daemon --parallel --max-workers=24 runClient
.\gradlew.bat --daemon --parallel --max-workers=24 runServer
.\gradlew.bat --daemon --parallel --max-workers=24 runData
```

Forge runs in `run/` and generates data in `src/generated/resources`. Use a fresh test world when checking new world generation. Keep test worlds, logs, generated launch files and local settings out of commits.

### Fabric and Quilt client checks

Run these in each Fabric project with a working graphics session. The first command exercises the Fabric recipe integration. The final command starts Quilt Loader with the packaged Quilt JAR.

```powershell
.\gradlew.bat --daemon --parallel --max-workers=24 runClientGameTest -PwarlockeryClientSuite=jei
.\gradlew.bat --daemon --parallel --max-workers=24 prepareQuiltClient
python tools/quilt/verify.py client
```

See `build/quilt/last-server.json` and `build/quilt/last-client.json` for Quilt results and artifact hashes.

## Project structure

The table describes the Forge root. The other projects follow the same gameplay and resource layout, with loader-specific entry points, registration and launch tasks.

| Path | Contents |
| --- | --- |
| `src/main/java/com/kadamitas/warlockery` | Mod initialization, gameplay code, registries, networking, and client code |
| `src/main/resources/assets/warlockery` | Textures, models, sounds, translations, and item definitions |
| `src/main/resources/data/warlockery/recipe` | Crafting, smelting, and cooking recipes |
| `src/main/resources/data/warlockery/ritual` | Circle ritual definitions |
| `src/main/resources/data/warlockery/warlockery_machine` | Machine and fixed-brew recipes |
| `src/main/resources/data/warlockery/tags` | Mod-specific extension tags |
| `src/main/resources/data/c/tags` | Common cross-mod material tags |
| `src/main/resources/data/minecraft/tags` | Vanilla behavior integration |
| `src/test/java/com/kadamitas/warlockery` | JUnit rules, codecs and resource checks, grouped by feature |
| `src/serverGameTest` | Server scenarios, registrations in `registry/ModGameTests.java`, and data under `resources/data/warlockery` |
| `src/assetTools/java` | Optional creature texture tooling, built separately with `assetToolsClasses` and run with `bakeCreatureTextures` |
| `gradle/server-gametests.gradle` | Server test source set and generated arena structures under `build/generated/gameTestResources` |
| `gradle/release.gradle` | Release bundles and checksums |
| `gradle/verification.gradle` | JUnit configuration and production JAR checks |
| `tools` | Asset and content generation utilities |

The entry point is `Warlockery.java`. Registry classes live under `registry`, while larger gameplay systems are divided into packages such as `ritual`, `brew`, `crafting`, `entity`, `item`, and `transformation`. Client-only screens and renderers belong under `client` and must not be referenced from dedicated-server code.

### Finding gameplay code

- Look in `item/manual` for book navigation and saved reading progress, `item/replication` for replication tools and `item/divination` for seer interactions.
- Blocks keep their state and rules together under `block/glyph`, `block/dreamweaver`, `block/fetish` and `block/trap`.
- Look under `entity` for base mob types, combat and shared entity queries. `entity/behavior` covers hazards, tactics, ambient activities and block read limits.
- Goblins and hobgoblins share `entity/goblin`. Quillshot and Anvilbeak both use `GoblinPatronEntity`. The cat, owl and toad use `entity/familiar/AnimalFamiliarMob`. Spectral mounts and familiars live in `entity/spectral` and spirits in `entity/spirit`.
- `registry/WarlockeryTags` defines creature, ambient and contact hazard tags. `entity/behavior/RouteRequest` handles navigation retries and reuses active paths to the same block.
- Start at `BrewRuntime` for impact dispatch, `VillageAssaultRuntime` for raids and `SupernaturalProgressionRuntime` for player progression. Their package helpers handle individual effects and actions.
- `util/DataParsing` reads saved UUIDs, enum names and positions. Use `positionIfPresent` when every packed position is valid and `storedPosition` when the save format reserves `Long.MIN_VALUE` for an absent position.
- `crafting/MachineProfile` defines which slots accept items and which faces expose inputs, fuel and outputs. `crafting/MachineProfiles` maps registered blocks to those profiles.

## Adding game content

Register new content through the appropriate class in `registry`. A normal block or item also needs a translation, model or item definition, texture, recipe or loot path, and any applicable tags.

Use vanilla item identifiers for exact vanilla ingredients such as paper, glass bottles, sugar, clay balls, and quartz blocks. Use `c:` tags when an established common material family exists, such as silver ingots, wooden chests, feathers, or bones. Use `warlockery:` tags for magical roles that other data packs may extend.

Ritual definitions belong in `data/warlockery/ritual`. Machine recipes belong in `data/warlockery/warlockery_machine`. All four loaders accept namespaced data supplied by other mods and data packs.

When a data format changes, update its Codec, validation, reload listener, and tests together. Invalid data should produce a useful log message that identifies the affected resource.

## Localization

English in `assets/warlockery/lang/en_us.json` is the source language. French, Spanish, Brazilian Portuguese, German, Polish, Japanese, Korean, Russian, Turkish, Simplified Chinese, and Traditional Chinese for Taiwan use `fr_fr`, `es_es`, `pt_br`, `de_de`, `pl_pl`, `ja_jp`, `ko_kr`, `ru_ru`, `tr_tr`, `zh_cn`, and `zh_tw` files in the same directory.

Use `Component.translatable` for player-facing Java text. Data-driven rituals store `title_key` and `description_key` values for localization. Keep every locale's key set identical to `en_us.json`, save files as UTF-8, preserve formatting placeholders such as `%s`, and choose vocabulary by gameplay meaning. Run the localization integrity test after changing a locale.

```powershell
.\gradlew.bat test --tests com.kadamitas.warlockery.localization.LocalizationIntegrityTest --daemon --parallel --max-workers=24
```

## Networking and client code

Server code owns gameplay state. Menus, overlays, and floating diagnostics should display server-provided state instead of duplicating requirement checks on the client.

Register payloads in `ModNetwork`. Keep payload records immutable and validate positions, identifiers, counts, and permissions again on the server before changing the world.

On Forge, keep client event subscribers, renderers, screens and HUD layers in the client package and use `Dist.CLIENT` registration. On other loaders use the corresponding client entry point. Start `runServer` after client work to catch accidental client class loading on a dedicated server.

## Compatibility

The Forge project uses Forge item and fluid capabilities for machine automation. Shared materials use established `c:` or vanilla tags. Magical concepts use Warlockery tags so integrations can opt in without claiming a global standard that Forge does not provide.

Altar power has its own storage and spending rules. Integrating another mod's energy or mana system requires an optional adapter for that specific API.

The built-in inventory guide works without an external recipe viewer. To check an item, hover over it and press **H**. Optional JEI integration uses 31.3.0.17 on Fabric, NeoForge and Quilt for Minecraft 26.3, and 32.5.0.18 on Fabric and NeoForge for 26.4.1. Use the built-in guide on Forge and on Quilt 26.4.1. The Forge project compiles against the common API and defaults to `-PwarlockeryRecipeViewer=none`.

The available material, equipment, creature, machine, and guide-book extension points are documented in [Cross-mod compatibility](docs/CROSS_MOD_COMPATIBILITY.md).

## Server configuration

Warlockery creates `warlockery-server.toml` in a world's `serverconfig` directory. Server owners can enable or disable Hobgoblin caravan encounters, village fortifications, village assaults, silver hunts, and automatic silver equipment for pillagers. The same file controls event chances, check intervals, and the multiplier used for time between village assaults. New worlds use the gameplay defaults defined in `WarlockeryConfig`.

Existing worlds keep their buildings. The keys `enableHobgoblinEnclaves`, `hobgoblinEnclaveAttemptIntervalTicks` and `hobgoblinEnclaveChance` now control visits by travelling caravans. Their temporary shelters use the normal camp rules.

Keep server configuration with the world or modpack configuration. Do not place it in a resource pack or data pack.

## Custom resource packs

Warlockery assets use normal namespaced Minecraft resource locations. A resource pack can replace textures, sounds, translations, item models, block models, and other client resources without changing the mod JAR.

Use a layout like this one.

```text
My Warlockery Pack/
  pack.mcmeta
  assets/
    warlockery/
      sounds.json
      textures/
        block/
        entity/
        item/
        gui/
      items/
      models/
        block/
        item/
      lang/
      sounds/
```

This `pack.mcmeta` shows the resource format for Minecraft 26.3.

```json
{
  "pack": {
    "description": "Custom Warlockery resources",
    "max_format": [97, 1],
    "min_format": [97, 1]
  }
}
```

For Minecraft 26.4.1, see [the matching project metadata](minecraft/26.4.1/forge/src/main/resources/pack.mcmeta) for the supported format range.

Copy only the assets being replaced and keep their paths and file names identical to the originals in `src/main/resources/assets/warlockery`. Put the custom pack above other packs that replace the same asset. Preserve a texture's companion `.png.mcmeta` file when replacing an animated texture. A pack that introduces custom OGG files must also supply matching entries in `assets/warlockery/sounds.json`. Resource packs can replace creature textures, but creature geometry implemented in Java requires a code-level renderer or model integration.

Tinted brews share the bottle model at `assets/warlockery/models/item/brew_splash.json`. To replace just one bottle, copy that brew's item definition into your pack and keep its tint settings. For example, in `assets/warlockery/items/brew_heal.json` set `model.model` to `warlockery:item/brew_heal` and supply `assets/warlockery/models/item/brew_heal.json`. Packs that already supply a per-brew model need the corresponding item definition to select it.

## Tests

Start with the affected class or package. These examples run the scan rules and the ritual suite separately.

```powershell
.\gradlew.bat test --tests '*ScanEnvelopeCoverageTest' --daemon --parallel --max-workers=24
.\gradlew.bat test --tests 'com.kadamitas.warlockery.ritual.*' --daemon --parallel --max-workers=24
```

Run the smallest relevant test while iterating. Use JUnit for decisions, serialization and data contracts. Prefer a representative boundary case or a concrete regression over a test for each catalog entry. Check behavior directly. Avoid matching snippets of Java source to verify gameplay. `PackagedRitualDataTest` uses `JsonFixtureLoader` to decode and validate the shipped ritual definitions.

Use server GameTests for behavior that needs a live registry, level, entity, inventory or tick loop. Each registration needs a matching `test_instance/<id>.json` with a unique isolation ID. Scenarios with no environment setup can share the `warlockery:empty` delegate. Keep structures free of entities so batch cleanup cannot discard actors from the next scenario.

On Forge and NeoForge, the first command runs JUnit, compiles the server scenarios and checks both release JARs for development files. The second launches the server suite. For Fabric and Quilt, use the commands under [Build from source](#build-from-source).

```powershell
.\gradlew.bat check --daemon --parallel --max-workers=24
.\gradlew.bat runGameTestServer --daemon --parallel --max-workers=24
```

JUnit writes HTML to `build/reports/tests/test` and XML to `build/test-results/test`. Forge and NeoForge write server logs to `run/logs/latest.log`. Fabric reports server results in `build/gametest-results.xml`.

## Troubleshooting

If a resource fails to load, check `run/logs/latest.log` for the first recipe, tag, model, or Codec error. Later messages are often consequences of that first failure.

If Gradle uses the wrong Java version, compare `java -version` with `.\gradlew.bat --version` and set `JAVA_HOME` to a JDK 25 installation.

If a client feature crashes a dedicated server, inspect common classes for imports from `net.minecraft.client` and move the client registration behind a client-only event subscriber.

## Preparing a release

| Minecraft | Forge | NeoForge | Fabric Loader and API | Quilt Loader and API |
|---|---|---|---|---|
| 26.3 | 66.0.2 | 26.3.0.7-beta | 0.19.5 with 0.161.0+26.3 | 0.30.2 with external Fabric API 0.161.0+26.3 |
| 26.4.1 | 68.0.1 | 26.4.1.5-beta | 0.20.1 with 0.170.1+26.4.1 | 0.30.2 with the required modules included in the Quilt JAR |

### Automated checks

The [build workflow](.github/workflows/build.yml) runs on branch pushes, pull requests and manual dispatches. It builds the three Minecraft 26.3 projects first, then the three Minecraft 26.4.1 projects. Each Fabric job also tests Quilt. The final job checks the eight distributions together. It has read-only access to the repository and only stages temporary workflow artifacts. Publishing uses separate workflows.

### Client checks

Test each player JAR in a clean client and dedicated server with matching Minecraft, loader and dependency versions. Check the logs for missing translations, models, textures, recipes, tags and optional integrations.

- Open *Hobs and Goblins* and follow the links between the tree farm and replanting lessons.
- Use **H** on an item, open **Special recipes** and check all 11 recipe families and 95 examples. Inspect the corresponding displays on the JEI setups listed under [Compatibility](#compatibility).
- Place a coffin across a chunk boundary, change its color and test both halves. Check the sleeping pose, wake-up position and day or night transition with a second player.

### Release files

1. Keep the version in the Forge and NeoForge `build.gradle` files, both Fabric `gradle.properties` files and the workflow's `MOD_VERSION` in sync. Check the changelog, manifests, dependency ranges and update feed for both game versions.
2. Collect the binary and sources JARs for all eight distributions. The 26.3 projects produce unsuffixed files locally. Add `-mc26.3` after the mod version in both names when staging them. For example, the Fabric pair becomes `warlockery-fabric-2.1.0-mc26.3.jar` and `warlockery-fabric-2.1.0-mc26.3-sources.jar`. The 26.4.1 projects already add `-mc26.4.1`.
3. Verify each original checksum before copying. Write a matching `.sha256` file for each staged filename. The workflow does this in the six `bundles-*` artifacts. Extract them together into one directory for a local check.
4. Run the following from the repository root with all 16 JARs and their 16 checksum files in `dist/`. This command checks package contents, version constraints, dependencies and hashes offline.

```powershell
python tools/dual_release.py dry-run v2.1.0 dist
```

Install exactly one matching player binary per `mods` folder. Keep sources and checksums alongside the release downloads for developers. Exclude GameTest companions, client probes, test worlds, development caches and access tokens from all releases.
