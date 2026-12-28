# Warlockery

<img src="docs/media/warlockery.png" alt="Warlockery" width="192" height="192">

[Releases](https://github.com/Kadamitas/Warlockery/releases) | [Issue tracker](https://github.com/Kadamitas/Warlockery/issues) | [MIT license](LICENSE)

## Warlockery 2.0.2 for Minecraft 26.4.1

Village Guards now spare peaceful Circle Mages. NeoForge also handles missing cooking ingredients safely when Nami approaches a modded furnace.

Draw chalk circles, brew potions, lead a coven, or hunt as a vampire or werewolf. Warlockery adds ritual machines, magical creatures, goblin village enclaves, silver hunting equipment, and Goblinite gear.

## Installation

Use Minecraft **26.4.1** and **Java 25**. For a published download, see [Releases](https://github.com/Kadamitas/Warlockery/releases). To try the development build, sign in to GitHub, open a successful [2.0.2 build on main](https://github.com/Kadamitas/Warlockery/actions/workflows/build.yml?query=branch%3Amain), and download the artifact. Extract the ZIP and choose one JAR from the table below.

| Loader | Warlockery file | Dependencies |
| --- | --- | --- |
| Forge | `warlockery-2.0.2-mc26.4.1.jar` | Forge 68.0.1 or newer |
| NeoForge | `warlockery-neoforge-2.0.2-mc26.4.1.jar` | NeoForge 26.4.1.5-beta or newer |
| Fabric | `warlockery-fabric-2.0.2-mc26.4.1.jar` | Fabric Loader 0.20.1 or newer and Fabric API 0.170.1+26.4.1 |
| Quilt | `warlockery-quilt-2.0.2-mc26.4.1.jar` | Quilt Loader 0.30.2. The required API modules are bundled. Leave out the separate Fabric API JAR. |

Move the previous Warlockery JAR and any local crash or guard workaround out of the `mods` folder. Put the new JAR there and use matching versions on the client and server.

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

Report bugs through the [issue tracker](https://github.com/Kadamitas/Warlockery/issues). Include the Warlockery, Minecraft, Java, mod loader, and optional mod versions, steps to reproduce the problem, and the relevant `latest.log` or crash report.

## Repository structure

The [default workflow](.github/workflows/build.yml) builds and verifies all four loaders. To reproduce the build locally, follow the [Minecraft 26.4.1 instructions](patches/26.4.1/README.md).

- `patches/26.4.1` contains the changed Java sources, build script, and verification checks. The build uses the published 2.0.0 packages for unchanged classes and resources.
- The root Gradle project and `src` contain the Forge sources for Warlockery 1.5.6 on Minecraft 26.3. Their tests run separately.
- `docs` contains player and compatibility documentation.
- `tools` contains reproducible content and original-asset generators.
- `gradle` and the wrapper scripts provide the pinned build entry point.

## License and modpacks

Warlockery is available under the [MIT license](LICENSE). It may be included in modpacks and redistributed under that license.
