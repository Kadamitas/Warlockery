# Installing Warlockery

**Warlockery 2.1.0** · [Wiki home](Home.md) · [Your first day](First-Day.md) · [Special recipes](Special-Recipes.md)

Use **Java 25** for either version of Minecraft. Pick the row for your Minecraft version, then the column for your mod loader. Use exactly one Warlockery file, even if your launcher suggests more than one.

## Choose your setup

These are the loader versions used to check the builds.

| Minecraft | Forge | NeoForge | Fabric | Quilt |
| --- | --- | --- | --- | --- |
| **26.3** | 66.0.2 | 26.3.0.7-beta | Loader 0.19.5 and Fabric API 0.161.0+26.3 | Loader 0.30.2 and Fabric API 0.161.0+26.3 |
| **26.4.1** | 68.0.1 | 26.4.1.5-beta | Loader 0.20.1 and Fabric API 0.170.1+26.4.1 | Loader 0.30.2 with the required API modules included |

**Quilt on 26.4.1** comes with the modules Warlockery needs. Leave the full Fabric API package out of this setup. **Quilt on 26.3** needs [Fabric API](https://modrinth.com/mod/fabric-api) installed separately. Fabric needs the matching API on both versions.

## Install the mod

1. Create or select a launcher profile for your Minecraft version and loader. Back up an existing world before changing its mods.
2. Choose the matching Warlockery file on [Modrinth](https://modrinth.com/mod/warlockery/versions), [CurseForge](https://www.curseforge.com/minecraft/mc-mods/warlockery/files) or [GitHub](https://github.com/Kadamitas/Warlockery/releases). Check both the game version and loader on the file itself. A source archive cannot run the mod.
3. Install the file in that profile's `mods` folder. Add Fabric API only where the table calls for it. For a server, install the same Warlockery build and required dependencies on the server and every player's client.
4. Start the game. Craft one Paper and two small flowers together in separate slots. You should get [Getting Started](https://github.com/Kadamitas/Warlockery/wiki/Getting-Started).

## Seeing special recipes

Hover over a Warlockery item in your inventory and press **H**. Choose **Special recipes** when the item has one. This works on all four loaders, including servers without a recipe viewer.

| Minecraft | Optional JEI setup | Where to use the built-in guide |
| --- | --- | --- |
| 26.3 | JEI 31.3.0.17 on Fabric, NeoForge or Quilt | Forge |
| 26.4.1 | JEI 32.5.0.18 on Fabric or NeoForge | Forge and Quilt |

The 26.4.1 Fabric version of JEI requires a newer Fabric Loader interface than Quilt 0.30.2 provides. Leave that JEI file out of a 26.4.1 Quilt profile. The [11 special recipes](Special-Recipes.md) have the same ingredients either way.

## If the game won't start

- Check for an old Warlockery JAR beside the new one. Keep a single copy in this profile.
- On Quilt, check the Fabric API rule for your exact Minecraft version.
- On a server, compare the loader and file version on both sides. A 26.3 file and a 26.4.1 file can both say 2.1.0.
- To [report a problem](https://github.com/Kadamitas/Warlockery/issues), include the game version, loader, Warlockery filename and steps that triggered the problem. Review logs for personal details before sharing.
