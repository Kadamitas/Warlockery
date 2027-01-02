# Warlockery

[Player wiki](https://github.com/Kadamitas/Warlockery/wiki) | [Releases](https://github.com/Kadamitas/Warlockery/releases) | [Issue tracker](https://github.com/Kadamitas/Warlockery/issues) | [MIT license](LICENSE)

**Warlockery 2.1.0** supports Minecraft **26.3** and **26.4.1** on Forge, NeoForge, Fabric and Quilt. This source tree builds **Fabric and Quilt for 26.3**.

Warlockery is a ritual magic mod for Minecraft Java Edition by Kadamitas. Grow a garden to power your Altar, collect magical fumes from saplings and draw your first circle in chalk. A few ingredients can cook dinner. With a larger circle and a coven, you can change the weather, move between waystones and call spirits.

Start with **one Paper and two small flowers** in separate crafting slots. Hold *Getting Started* and press **Use**. Hover over an item in your inventory and press **H** to open its guide.

[First day](https://github.com/Kadamitas/Warlockery/wiki/First-Day) · [First rite](https://github.com/Kadamitas/Warlockery/wiki/First-Rite) · [All 16 books](https://github.com/Kadamitas/Warlockery/wiki/Library) · [A to Z](https://github.com/Kadamitas/Warlockery/wiki/Index)

## What's new in 2.1.0

- **[Coffins](https://github.com/Kadamitas/Warlockery/wiki/Coffins)** have moving lids and dyeable linings. Sleep in a coffin while a friend uses a bed. Vampires can sleep through daylight together and wake at dusk. The server's sleep percentage applies.
- **[Special recipes](https://github.com/Kadamitas/Warlockery/wiki/Special-Recipes)** show 95 examples across 11 recipe types. Hover over a related item in your inventory, press **H** and choose **Special recipes**. Check the two vials on a Blood Link Doll, the doses in a Biting Belt or the doors on a Rowan Keyring.
- **[Hobs and Goblins](https://github.com/Kadamitas/Warlockery/wiki/Hobs-and-Goblins)** keeps both tribes in a single volume. Follow a [mining crew](https://github.com/Kadamitas/Warlockery/wiki/Starting-a-Quarry) down its first staircase or set up a [Hobgoblin tree farm](https://github.com/Kadamitas/Warlockery/wiki/Hobs-and-Goblins#a-7-by-7-tree-farm) that replants itself.

## Installation

Use **Java 25**. Pick one Warlockery 2.1.0 file for your Minecraft version and loader. On a server, use the same file and required dependencies on both sides.

| Minecraft | Forge | NeoForge | Fabric | Quilt |
| --- | --- | --- | --- | --- |
| **26.3** | 66.0.2 | 26.3.0.7-beta | 0.19.5 with Fabric API 0.161.0+26.3 | 0.30.2 with Fabric API 0.161.0+26.3 |
| **26.4.1** | 68.0.1 | 26.4.1.5-beta | 0.20.1 with Fabric API 0.170.1+26.4.1 | 0.30.2 with the required API modules included |

**Quilt players** should install [Fabric API](https://modrinth.com/mod/fabric-api) separately on **26.3**. On **26.4.1**, leave the full Fabric API package out. Fabric players need the matching API on both versions.

Copy the matching JAR to your profile's `mods` folder. The four loaders have separate files. Choose the correct game version even when both filenames say 2.1.0.

The in-game guide works on all four loaders. Optional **JEI** shows the special recipes on Fabric and NeoForge for both versions and on Quilt for 26.3. Use the built-in guide on Forge and on Quilt for 26.4.1. The [installation guide](https://github.com/Kadamitas/Warlockery/wiki/Installation) lists the tested JEI versions.

For developers, this checkout uses Fabric Loader 0.19.5 and Quilt Loader 0.30.2. Both 26.3 packages use external Fabric API 0.161.0+26.3. The optional integration targets JEI 31.3.0.17.

The `1.5.5-LlaGuiT0-26.2.0.45` supporter build remains on Minecraft 26.2, NeoForge-only, and requires NeoForge `[26.2.0.45-beta,26.2.0.46-beta)`.

## Books and equipment from 2.0.4

* Open any of the 16 books for direct links to common tasks. Search across unlocked chapters and use Esc to return to your previous page.
* Hobs and Goblins keeps both tribes together and adds an illustrated quarry plan. Collecting Fumes links saplings to oven recipes.
* Find plants, rites, signs, creatures, biomes and brew effects from the new indexes. Recipe pages put materials and costs first.
* Includes the item and equipment updates, fixed overhead Crystal Ball view and the `/warlockery camerafix` recovery command.

Travel through fortified villages and the World of Mirrors, find the eye of the Abyssal Regent's maelstrom, or gather your coven to cast the Rite of Guarding. Warlockery also includes new creature and machine models, expanded world generation, Tidal Infusion and 105 Mystic Branch gestures. See the [full changelog](changelog.txt) for details and upgrade notes.

## Languages

Warlockery includes English, French, Spanish, Brazilian Portuguese, German, Polish, Japanese, Korean, Russian, Turkish, Simplified Chinese, and Traditional Chinese for Taiwan. Minecraft uses the English text as a fallback when a translated entry is unavailable.

## Custom textures

Standard Minecraft resource packs can replace Warlockery textures, item and block models, and sounds without modifying the mod JAR. Keep the original path under `assets/warlockery`, then place the resource pack above Warlockery's built-in resources. The [developer guide](DEV.md#custom-resource-packs) includes a working folder layout and pack metadata example.

## Documentation

- [Player wiki](https://github.com/Kadamitas/Warlockery/wiki) has walkthroughs, item lookups, recipes and chalk diagrams.
- [Features](FEATURES.md) lists rituals, dolls, important items, and progression interactions.
- [Developer guide](DEV.md) explains building, testing, data files, configuration, resource packs, and compatibility contracts.
- [Player manual](docs/WARLOCKERY_MANUAL.md) provides a practical progression reference.
- [Creature and world guide](docs/CREATURES_AND_WORLD.md) describes mobs, variants, villages, and encounters.
- [Cross-mod compatibility](docs/CROSS_MOD_COMPATIBILITY.md) documents tags, capabilities, and extension points.

## Support

Report bugs through the [issue tracker](https://github.com/Kadamitas/Warlockery/issues). Include the Warlockery, Minecraft, Fabric or Quilt Loader, Fabric API, and optional-mod versions, a clear reproduction, and the relevant `latest.log` or crash report. Confirm the problem with the latest Warlockery release before filing an issue.

## Repository structure

- `src/main/java` contains the shared Fabric and Quilt runtime and client implementation.
- `src/main/resources` contains assets, recipes, tags, loot, world generation, manuals, and other data-driven content.
- `src/test/java` contains JUnit rules, codec and resource checks.
- `src/serverGameTest` contains scenarios that run on a dedicated Minecraft server.
- `src/assetTools` contains the creature texture generator and preview tools.
- `docs` contains player and compatibility documentation.
- `tools` contains reproducible content and original-asset generators.
- `gradle` and the wrapper scripts provide the pinned build entry point.

## License and modpacks

Warlockery is available under the [MIT license](LICENSE). It may be included in modpacks and redistributed under that license.
