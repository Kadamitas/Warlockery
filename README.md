# Warlockery

<img src="docs/media/warlockery.png" alt="Warlockery" width="192" height="192">

[Releases](https://github.com/Kadamitas/Warlockery/releases) | [Issue tracker](https://github.com/Kadamitas/Warlockery/issues) | [MIT license](LICENSE)

## Warlockery 2.0.1 for Minecraft 26.4.1

[Download the release](https://github.com/Kadamitas/Warlockery/releases/tag/v2.0.1-mc26.4.1) · [Patch sources and build instructions](https://github.com/Kadamitas/Warlockery/tree/main/patches/26.4.1)

Use Java 25 and install one Warlockery JAR for your loader. The Fabric edition requires Fabric API 0.170.1+26.4.1. The Quilt edition includes the required API modules and runs on Quilt Loader 0.30.2 without a separate Fabric API JAR.

## Minecraft 26.3 source tree

Warlockery 1.5.6 is a standalone ritual magic mod by Kadamitas for Minecraft 26.3, Java 25, and Forge 66.0.2 or newer.

It adds interactive chalk-circle rites, custom brewing, ritual machines, dolls and links, vampire and werewolf progression, magical creatures, biome-aware Ents, goblin village enclaves, silver hunting equipment, and Netherite-tier Goblinite gear.

## Installation

1. Install Minecraft 26.3 with Java 25 and Forge 66.0.2 or newer.
2. Download the matching Warlockery release and copy its JAR into the instance or server `mods` folder.
3. Install the same Warlockery version on the client and server.
4. Start Minecraft and confirm that Warlockery appears in the Mods screen.

JEI integration source is retained against the 26.3 common API, but there is no verified matching Forge 26.3 runtime yet. Development runs therefore default to no viewer; the old 26.2 JEI runtime must not be installed in this instance.

Normal 1.5.6 releases target Minecraft 26.3 with Forge 66.0.2, NeoForge 26.3.0.7-beta, Fabric Loader 0.19.5, or Quilt Loader 0.30.1. Fabric and Quilt use Fabric API 0.161.0+26.3. The `1.5.5-LlaGuiT0-26.2.0.45` supporter build remains on Minecraft 26.2, NeoForge-only, and requires NeoForge `[26.2.0.45-beta,26.2.0.46-beta)`.

## Languages

Warlockery includes English, French, Spanish, Brazilian Portuguese, German, Polish, Japanese, Korean, Russian, Turkish, Simplified Chinese, and Traditional Chinese for Taiwan. Minecraft uses the English text as a fallback when a translated entry is unavailable.

## Custom textures

Standard Minecraft resource packs can replace Warlockery textures, item and block models, and sounds without modifying the mod JAR. Keep the original path under `assets/warlockery`, then place the resource pack above Warlockery's built-in resources. The [developer guide](DEV.md#custom-resource-packs) includes a working folder layout and pack metadata example.

## Documentation

- [Features](FEATURES.md) lists rituals, dolls, important items, and progression interactions.
- [Developer guide](DEV.md) explains building, testing, data files, configuration, resource packs, and compatibility contracts.
- [Player manual](docs/WARLOCKERY_MANUAL.md) provides a practical progression reference.
- [Creature and world guide](docs/CREATURES_AND_WORLD.md) describes mobs, variants, villages, and encounters.
- [Cross-mod compatibility](docs/CROSS_MOD_COMPATIBILITY.md) documents tags, capabilities, and extension points.

## Support

Report bugs through the [issue tracker](https://github.com/Kadamitas/Warlockery/issues). Include the Warlockery, Minecraft, Forge, and optional-mod versions, a clear reproduction, and the relevant `latest.log` or crash report. Confirm the problem with the latest Warlockery release before filing an issue.

## Repository structure

- `src/main/java` contains the Forge runtime and client implementation.
- `src/main/resources` contains assets, recipes, tags, loot, world generation, manuals, and other data-driven content.
- `src/test/java` contains unit, integration, and resource-contract tests.
- `docs` contains player and compatibility documentation.
- `tools` contains reproducible content and original-asset generators.
- `gradle` and the wrapper scripts provide the pinned build entry point.

## License and modpacks

Warlockery is available under the [MIT license](LICENSE). It may be included in modpacks and redistributed under that license.
