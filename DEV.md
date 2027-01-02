# Developing Warlockery

Warlockery is a NeoForge mod for Minecraft 26.3. This guide covers local setup, the project layout, common development tasks, testing, and release builds.

## Requirements

Recipe-viewer development profiles use `-PwarlockeryRecipeViewer=jei` (default), `rrv`, or `none`.
REI and the previously used unofficial EMI port have no verified Minecraft 26.3 runtime yet; their integration source remains, but those launch profiles fail clearly instead of loading incompatible 26.2 JARs.

- JDK 25
- Git
- An IDE with Gradle support
- At least 4 GB of free memory for development runs

The repository includes the Gradle wrapper, so a separate Gradle installation is not needed.

## Setting up the project

Clone the repository and import its `build.gradle` as a Gradle project. Configure the IDE to use JDK 25 for both Gradle and Java compilation.

Run a compile before opening a development client:

```powershell
.\gradlew.bat classes testClasses --parallel --max-workers=24
```

On Linux or macOS, use `./gradlew` in place of `.\gradlew.bat`.

## Build from source

Create a clean development build with:

```powershell
.\gradlew.bat clean build --parallel --max-workers=24
```

The distributable JAR is written to `build/libs`. The `build` directory is generated and should not be committed.

Create a versioned publishing bundle with:

```powershell
.\gradlew.bat releaseBundle --parallel --max-workers=24
```

The task writes the binary JAR, source JAR, license, changelog, and SHA-256 checksum files to `release/neoforge/<version>`. Upload the `warlockery-neoforge-<version>.jar` file without the `-sources` suffix to a mod hosting site.

## Running Minecraft

ModDevGradle provides the NeoForge development launch tasks:

```powershell
.\gradlew.bat runClient --parallel --max-workers=24
.\gradlew.bat runServer --parallel --max-workers=24
.\gradlew.bat runGameTestServer --parallel --max-workers=24
.\gradlew.bat runData --parallel --max-workers=24
```

Client and server instances use the `run` directory. Data generation writes to `src/generated/resources` and reads the handwritten resources in `src/main/resources`.

Delete a development world before retesting world generation changes. Keep test worlds, logs, and generated launch files out of commits.

## Project structure

| Path | Contents |
| --- | --- |
| `src/main/java/com/kadamitas/warlockery` | Mod initialization, gameplay code, registries, networking, and client code |
| `src/main/resources/assets/warlockery` | Textures, models, sounds, translations, and item definitions |
| `src/main/resources/data/warlockery/recipe` | Crafting, smelting, and cooking recipes |
| `src/main/resources/data/warlockery/ritual` | Circle ritual definitions |
| `src/main/resources/data/warlockery/warlockery_machine` | Machine and fixed-brew recipes |
| `src/main/resources/data/warlockery/neoforge/biome_modifier` | NeoForge biome feature and creature injection |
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

Ritual definitions belong in `data/warlockery/ritual`. Machine recipes belong in `data/warlockery/warlockery_machine`. Both loaders accept namespaced data supplied by other mods and data packs.

When a data format changes, update its Codec, validation, reload listener, and tests together. Invalid data should produce a useful log message instead of failing later during gameplay.

## Localization

English in `assets/warlockery/lang/en_us.json` is the source language. French, Spanish, Brazilian Portuguese, German, Polish, Russian, Turkish, Japanese, Korean, Simplified Chinese, and Traditional Chinese for Taiwan use `fr_fr`, `es_es`, `pt_br`, `de_de`, `pl_pl`, `ru_ru`, `tr_tr`, `ja_jp`, `ko_kr`, `zh_cn`, and `zh_tw` files in the same directory.

Use `Component.translatable` for player-facing Java text. Data-driven rituals store `title_key` and `description_key` values rather than embedded English sentences. Keep every locale's key set identical to `en_us.json`, save files as UTF-8, preserve formatting placeholders such as `%s`, and choose vocabulary by gameplay meaning. Run the localization integrity test after changing any locale:

```powershell
.\gradlew.bat test --tests com.kadamitas.warlockery.localization.LocalizationIntegrityTest --parallel --max-workers=24
```

## Networking and client code

Server code owns gameplay state. Menus, overlays, and floating diagnostics should display server-provided state instead of duplicating requirement checks on the client.

Register payloads in `ModNetwork`. Keep payload records immutable and validate positions, identifiers, counts, and permissions again on the server before changing the world.

Client event subscribers, renderers, screens, and HUD layers belong in the client package and use `Dist.CLIENT` registration. Start `runServer` after client work to catch accidental client class loading on a dedicated server.

## Compatibility

Warlockery uses NeoForge item and fluid capabilities for machine automation. Shared materials use established `c:` or vanilla tags. Magical concepts use Warlockery tags so integrations can opt in without claiming a global standard that NeoForge does not provide.

Altar power is its own gameplay resource, not NeoForge Energy. Integrating another mod's energy or mana system requires an optional adapter for that specific API.

The optional JEI integration compiles against JEI 31.3.0.17's common and NeoForge APIs. Development runs include the full NeoForge JEI runtime through Gradle's local-only runtime configuration. The published Warlockery JAR does not bundle JEI and remains usable without it.

The available material, equipment, creature, machine, and guide-book extension points are documented in [Cross-mod compatibility](docs/CROSS_MOD_COMPATIBILITY.md).

## Server configuration

Warlockery creates `warlockery-server.toml` in a world's `serverconfig` directory. Server owners can enable or disable Hobgoblin caravan encounters, village fortifications, village assaults, silver hunts, and automatic silver equipment for pillagers. The same file controls event chances, check intervals, and the multiplier used for time between village assaults. New worlds use the gameplay defaults defined in `WarlockeryConfig`.

Existing worlds keep their buildings. The keys `enableHobgoblinEnclaves`, `hobgoblinEnclaveAttemptIntervalTicks` and `hobgoblinEnclaveChance` now control visits by travelling caravans. Their temporary shelters use the normal camp rules.

Keep server configuration with the world or modpack configuration. Do not place it in a resource pack or data pack.

## Custom resource packs

Warlockery assets use normal namespaced Minecraft resource locations. A resource pack can replace textures, sounds, translations, item models, block models, and other client resources without changing the mod JAR.

Start with this layout:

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

For Minecraft 26.3, a minimal `pack.mcmeta` is:

```json
{
  "pack": {
    "description": "Custom Warlockery resources",
    "max_format": [97, 1],
    "min_format": [97, 1]
  }
}
```

Copy only the assets being replaced and keep their paths and file names identical to the originals in `src/main/resources/assets/warlockery`. Put the custom pack above other packs that replace the same asset. Preserve a texture's companion `.png.mcmeta` file when replacing an animated texture. A pack that introduces custom OGG files must also supply matching entries in `assets/warlockery/sounds.json`. Resource packs can replace creature textures, but creature geometry implemented in Java requires a code-level renderer or model integration.

Tinted brews share the bottle model at `assets/warlockery/models/item/brew_splash.json`. To replace just one bottle, copy that brew's item definition into your pack and keep its tint settings. For example, in `assets/warlockery/items/brew_heal.json` set `model.model` to `warlockery:item/brew_heal` and supply `assets/warlockery/models/item/brew_heal.json`. Packs that already supply a per-brew model need the corresponding item definition to select it.

## Tests

Start with the affected class or package. These examples run the scan rules and the ritual suite separately.

```powershell
.\gradlew.bat test --tests '*ScanEnvelopeCoverageTest' --parallel --max-workers=24
.\gradlew.bat test --tests 'com.kadamitas.warlockery.ritual.*' --parallel --max-workers=24
```

Run the smallest relevant test while iterating. Use JUnit for decisions, serialization and data contracts. Prefer a representative boundary case or a concrete regression over a test for each catalog entry. Check behavior directly. Avoid matching snippets of Java source to verify gameplay. `PackagedRitualDataTest` uses `JsonFixtureLoader` to decode and validate the shipped ritual definitions.

Use server GameTests for behavior that needs a live registry, level, entity, inventory or tick loop. Each registration needs a matching `test_instance/<id>.json` with a unique isolation ID. Scenarios with no environment setup can share the `warlockery:empty` delegate. Keep structures free of entities so batch cleanup cannot discard actors from the next scenario.

The first command runs JUnit, compiles the server scenarios, and checks both release JARs for development files. The second launches the server suite.

```powershell
.\gradlew.bat check --parallel --max-workers=24
.\gradlew.bat runGameTestServer --parallel --max-workers=24
```

JUnit writes HTML to `build/reports/tests/test` and XML to `build/test-results/test`. Check `run/logs/latest.log` for the server completion count and any failed scenarios.

## Troubleshooting

If a resource fails to load, check `run/logs/latest.log` for the first recipe, tag, model, or Codec error. Later messages are often consequences of that first failure.

If Gradle uses the wrong Java version, compare `java -version` with `.\gradlew.bat --version` and set `JAVA_HOME` to a JDK 25 installation.

If a client feature crashes a dedicated server, inspect common classes for imports from `net.minecraft.client` and move the client registration behind a client-only event subscriber.

## Preparing a release

For Warlockery 2.1.0, prepare separate Forge, NeoForge, Fabric and Quilt binaries for each supported Minecraft version. The Fabric project for each version also builds its Quilt JAR. Use Java 25 for both lines.

| Minecraft | Forge | NeoForge | Fabric Loader and API | Quilt Loader and API |
|---|---|---|---|---|
| 26.3 | 66.0.2 | 26.3.0.7-beta | 0.19.5 with 0.161.0+26.3 | 0.30.2 with external Fabric API 0.161.0+26.3 |
| 26.4.1 | 68.0.1 | 26.4.1.5-beta | 0.20.1 with 0.170.1+26.4.1 | 0.30.2 with the required modules included in the Quilt JAR |

This checkout builds 26.3. Use the separate 26.4.1 projects for that target. Check each loader's manifest, launch the packaged Quilt JAR independently, and verify the built-in recipe guide on both sides of a multiplayer session. Check all 11 special recipe types and 95 examples. Test JEI 31.3.0.17 on Fabric, NeoForge and Quilt for 26.3. Test JEI 32.5.0.18 on Fabric and NeoForge for 26.4.1. Use the built-in guide on Forge and on Quilt for 26.4.1.

For 2.1.0, verify all eight player JARs. Confirm the version and in-game description in each loader manifest, and check the packaged changelog against the Minecraft version. Open *Hobs and Goblins* and follow the links between the tree farm and replanting lessons. Select assets by game version as well as loader. The publishing checks need to recognize the exact 26.4.1 dependency constraints and the bundled modules on Quilt 26.4.1. Keep the external Fabric API requirement on Quilt 26.3.

1. Update the version in `build.gradle`, `update.json`, and `changelog.txt`.
2. Run `clean build` and inspect the JUnit report.
3. Run `runGameTestServer` for gameplay changes.
4. Run `releaseBundle` to collect the binary JAR, source JAR, license, changelog, and SHA-256 checksums in `release/neoforge/<version>`.
5. Test the binary JAR in clean client and dedicated-server NeoForge instances.
6. Check both logs for missing translations, models, textures, tags, recipes, and optional-integration errors.
7. Create a matching Git tag and attach the binary JAR from `release` to the release page.
8. Upload the same binary JAR and changelog to the supported mod hosting sites with matching game and loader metadata.

Do not publish development caches, local run directories, IDE settings, test worlds, or access tokens.
