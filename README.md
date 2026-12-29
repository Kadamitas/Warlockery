<p align="center">
  <img src="docs/media/warlockery.png" width="168" height="168" alt="Warlockery, a toad in a purple witch hat">
</p>

<h1 align="center">Warlockery</h1>

<p align="center">
  <strong>Minecraft 26.4.1 · Java 25 · Warlockery 2.0.3</strong><br>
  <a href="https://github.com/Kadamitas/Warlockery/releases/tag/v2.0.3-mc26.4.1">Downloads</a> ·
  <a href="https://github.com/Kadamitas/Warlockery/wiki">Wiki</a> ·
  <a href="https://www.curseforge.com/minecraft/mc-mods/warlockery">CurseForge</a> ·
  <a href="https://modrinth.com/mod/unTfNpID">Modrinth</a> ·
  <a href="https://github.com/Kadamitas/Warlockery/issues">Report a bug</a>
</p>

Draw a chalk circle, brew a potion, or bind a cat, owl or toad as your familiar. Gather a coven to perform rites, hunt supernatural creatures with silver weapons, or become a vampire or werewolf yourself.

## Installation

Choose **one** file for your loader. Remove your previous Warlockery JAR, then put the new file in `mods`. Use the same Warlockery version on the client and server.

| Loader | Download | Requirements |
| --- | --- | --- |
| Forge | [Warlockery for Forge](https://github.com/Kadamitas/Warlockery/releases/download/v2.0.3-mc26.4.1/warlockery-2.0.3-mc26.4.1.jar) | Forge 68.0.1 or newer |
| NeoForge | [Warlockery for NeoForge](https://github.com/Kadamitas/Warlockery/releases/download/v2.0.3-mc26.4.1/warlockery-neoforge-2.0.3-mc26.4.1.jar) | NeoForge 26.4.1.5-beta or newer |
| Fabric | [Warlockery for Fabric](https://github.com/Kadamitas/Warlockery/releases/download/v2.0.3-mc26.4.1/warlockery-fabric-2.0.3-mc26.4.1.jar) | Fabric Loader 0.20.1 or newer and [Fabric API](https://modrinth.com/mod/fabric-api) 0.170.1+26.4.1 |
| Quilt | [Warlockery for Quilt](https://github.com/Kadamitas/Warlockery/releases/download/v2.0.3-mc26.4.1/warlockery-quilt-2.0.3-mc26.4.1.jar) | Quilt Loader 0.30.2. The required API modules are bundled. Leave out the separate Fabric API JAR. |

## Your first oven

Pick up an iron ingot to reveal the Alchemical Oven recipe. Crafting the oven teaches you how to make Clay Jars, a Fume Funnel and the *Collecting Fumes* book. Open **Recipes** on the oven and search for **Saplings for Foul Fumes** to see the seven saplings you can use. You can revisit machine tips under **Advancements → Warlockery**.

## What's new

- **Familiar headgear.** Crouch and use a hat or helmet on your familiar to equip or swap it. Crouch and use an empty main hand to take it back.
- **River crossings.** In newly fortified villages, follow the road through the gatehouses to a wharf and riverside workshops. You can sail under the bridge.
- **Machine guides.** Search by ingredient or result, and hover over cycling inputs to see the translated group name. All seven machines include a guide even without a recipe viewer.

See the [release notes](https://github.com/Kadamitas/Warlockery/releases/tag/v2.0.3-mc26.4.1) for the machine, fluid and performance fixes.

## Languages

Warlockery includes English, French, Spanish, Brazilian Portuguese, German, Polish, Japanese, Korean, Russian, Turkish, Simplified Chinese, and Traditional Chinese for Taiwan. Minecraft uses the English text as a fallback when a translated entry is unavailable.

## Custom textures

Standard Minecraft resource packs can replace Warlockery textures, item and block models, and sounds without modifying the mod JAR. Keep the original path under `assets/warlockery`, then place the resource pack above Warlockery's built-in resources. The [developer guide](DEV.md#custom-resource-packs) includes a working folder layout and pack metadata example.

## Repository structure

- The [Minecraft 26.4.1 source directory](patches/26.4.1/) contains the changes and build scripts for all four loaders.
- [Features](FEATURES.md) lists rituals, dolls, important items, and progression interactions.
- [Developer guide](DEV.md) explains building, testing, data files, configuration, resource packs, and compatibility contracts.
- [Player manual](docs/WARLOCKERY_MANUAL.md) provides a practical progression reference.
- [Creature and world guide](docs/CREATURES_AND_WORLD.md) describes mobs, variants, villages, and encounters.
- [Cross-mod compatibility](docs/CROSS_MOD_COMPATIBILITY.md) documents tags, capabilities, and extension points.

## Support

Report bugs through the [issue tracker](https://github.com/Kadamitas/Warlockery/issues). Include the Warlockery, Minecraft, Java, mod loader, and optional mod versions, steps to reproduce the problem, and the relevant `latest.log` or crash report.

## Building from source

The [build instructions](patches/26.4.1/README.md) explain how to build and verify all four loaders. The [GitHub workflow](.github/workflows/build-2641.yml) runs the same checks.

## License and modpacks

Warlockery is available under the [MIT license](LICENSE). It may be included in modpacks and redistributed under that license.
