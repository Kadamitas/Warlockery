<p align="center">
  <img src="docs/media/warlockery.png" width="128" height="128" alt="Warlockery, a toad in a purple witch hat">
</p>

<h1 align="center">Warlockery</h1>

**Warlockery is a witchcraft mod for Minecraft Java Edition.** Grow herbs for potions, draw chalk circles to cast spells, and turn your pet cat into a magical companion. An altar draws power from nearby plants, so even the mix of trees and flowers in your garden affects which spells you can cast.

<p align="center">
  <img src="docs/media/mandrake.webp" width="32%" alt="A living mandrake pops out of a garden bed">
  <img src="docs/media/broom.webp" width="32%" alt="A witch flies a broom over a village river">
  <img src="docs/media/mirror.webp" width="32%" alt="A magic mirror surrounded by candles, books and amethyst">
</p>

<p align="center">
  <a href="#installation">Install Warlockery</a> ·
  <a href="https://modrinth.com/mod/warlockery/gallery">Gameplay gallery</a> ·
  <a href="https://github.com/Kadamitas/Warlockery/wiki">Player wiki</a>
</p>

## What can you do with magic?

- **Enchant a broom.** At first it sweeps chalk marks off the ground. Perform a ritual at night and you can fly it over the treetops.
- **Change the weather.** Draw a circle and bring down lightning, or try a different spell and make it rain poisonous toads.
- **Hunt monsters or become one.** Forge silver weapons to defend a village on a full moon, or follow your own path as a vampire or werewolf.

## Your first day in Survival

Make **Getting Started**, your in-game guide. Put **1 paper and 2 small flowers** in separate slots in your inventory's crafting grid. A poppy and a dandelion work, and the order doesn't matter.

Open the book and try growing **Belladonna**. Break tall or short grass by hand until you find the seeds, then plant them on farmland like wheat. Save the first flower for *Collecting Fumes*, a guide to turning smoke from burning saplings into potion ingredients.

Click a blue book title in *Getting Started* to read it. If you don't own that book yet, you'll see its crafting recipe.

## What’s new in 2.1.0

- **Follow a spell one step at a time.** The 16 books have revised introductions and clearer first lessons. Pause and enlarge animated demonstrations to see where the chalk goes or when to add a brew ingredient.
- **Meet the two tribes in *Hobs and Goblins*.** Follow a village raid and a caravan, then learn how to set up a Goblin quarry or a Hobgoblin tree farm.
- **Explore a shipwreck with a Nymph’s help.** Ask her for Water Breathing, swim faster with Undertow or see in the dark underwater with Deep Sight.
- **Sleep until dusk.** Dye your coffin lining and move the lid from either end. Vampires can rest together through the day.
- **Look up a special recipe.** Hover over a related item in your inventory, press **H** and choose **Special recipes**. Try a Blood Link Doll to see which vial protects you.

[Full release notes](https://github.com/Kadamitas/Warlockery/releases/tag/v2.1.0) · [Changelog](changelog.txt)

## Installation

Use **Java 25**. Install one Warlockery file for your Minecraft version and loader. In multiplayer, use the same build and dependencies on the server and every client.

### With the Modrinth App

1. Create a profile in the [Modrinth App](https://modrinth.com/app) for **Minecraft 26.3** or **26.4.1**. Choose **Fabric** as the mod loader.
2. Open the profile’s mod browser and select **Warlockery 2.1.0** from [Warlockery’s versions](https://modrinth.com/mod/warlockery/versions). Check that the matching [Fabric API](https://modrinth.com/mod/fabric-api) is installed too.
3. Launch the profile and start a Survival world.

<details>
<summary><strong>Manual downloads for Forge, NeoForge, Fabric and Quilt</strong></summary>

Click your loader in the row for your Minecraft version. Put the downloaded `.jar` in your profile’s `mods` folder and remove any older Warlockery JAR.

| Minecraft | Forge | NeoForge | Fabric | Quilt |
| --- | --- | --- | --- | --- |
| **26.3** | [Forge 66.0.2](https://github.com/Kadamitas/Warlockery/releases/download/v2.1.0/warlockery-2.1.0-mc26.3.jar) | [NeoForge 26.3.0.7-beta](https://github.com/Kadamitas/Warlockery/releases/download/v2.1.0/warlockery-neoforge-2.1.0-mc26.3.jar) | [Fabric 0.19.5](https://github.com/Kadamitas/Warlockery/releases/download/v2.1.0/warlockery-fabric-2.1.0-mc26.3.jar) | [Quilt 0.30.2](https://github.com/Kadamitas/Warlockery/releases/download/v2.1.0/warlockery-quilt-2.1.0-mc26.3.jar) |
| **26.4.1** | [Forge 68.0.1](https://github.com/Kadamitas/Warlockery/releases/download/v2.1.0/warlockery-2.1.0-mc26.4.1.jar) | [NeoForge 26.4.1.5-beta](https://github.com/Kadamitas/Warlockery/releases/download/v2.1.0/warlockery-neoforge-2.1.0-mc26.4.1.jar) | [Fabric 0.20.1](https://github.com/Kadamitas/Warlockery/releases/download/v2.1.0/warlockery-fabric-2.1.0-mc26.4.1.jar) | [Quilt 0.30.2](https://github.com/Kadamitas/Warlockery/releases/download/v2.1.0/warlockery-quilt-2.1.0-mc26.4.1.jar) |

- **Fabric on 26.3** and **Quilt on 26.3** need [Fabric API 0.161.0+26.3](https://modrinth.com/mod/fabric-api/versions?g=26.3).
- **Fabric on 26.4.1** needs [Fabric API 0.170.1+26.4.1](https://modrinth.com/mod/fabric-api/version/PBs6hru1).
- **Quilt on 26.4.1** includes the required API modules. Leave the full Fabric API package out.

The in-game guide works on all four loaders. Optional JEI displays the special recipes on Fabric and NeoForge for both versions and on Quilt for 26.3.

</details>

[CurseForge](https://www.curseforge.com/minecraft/mc-mods/warlockery) · [Modrinth](https://modrinth.com/mod/warlockery) · [Release notes](https://github.com/Kadamitas/Warlockery/releases/tag/v2.1.0) · [Report a bug](https://github.com/Kadamitas/Warlockery/issues)

<details>
<summary><strong>Source code, documentation and license</strong></summary>

## Repository structure

Warlockery 2.1.0 builds from six projects. Each Fabric project also builds the Quilt edition.

| Minecraft | Forge | NeoForge | Fabric and Quilt |
| --- | --- | --- | --- |
| 26.3 | [Repository root](./) | [NeoForge](minecraft/26.3/neo/) | [Fabric and Quilt](minecraft/26.3/fabric/) |
| 26.4.1 | [Forge](minecraft/26.4.1/forge/) | [NeoForge](minecraft/26.4.1/neo/) | [Fabric and Quilt](minecraft/26.4.1/fabric/) |

- [Previous source and build instructions](patches/26.4.1/) apply only to Warlockery 2.0.3 on Minecraft 26.4.1.
- [Player manual](docs/WARLOCKERY_MANUAL.md), [creature guide](docs/CREATURES_AND_WORLD.md) and [feature reference](FEATURES.md) cover gameplay in more detail.
- [Developer guide](DEV.md) covers testing, configuration and [resource packs](DEV.md#custom-resource-packs). See also [mod compatibility](docs/CROSS_MOD_COMPATIBILITY.md).

You can include Warlockery in modpacks under the [MIT license](LICENSE).

</details>

<details>
<summary><strong>Previous releases</strong></summary>

- Minecraft 26.3 · [Warlockery 2.0.4](https://github.com/Kadamitas/Warlockery/releases/tag/v2.0.4)
- Minecraft 26.4.1 · [Warlockery 2.0.3](https://github.com/Kadamitas/Warlockery/releases/tag/v2.0.3-mc26.4.1) · [Fabric on Modrinth](https://modrinth.com/mod/warlockery/version/EtkDDgxB)

</details>
