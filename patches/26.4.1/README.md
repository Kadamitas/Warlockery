# Warlockery 2.0.3 for Minecraft 26.4.1

This directory contains the Java sources changed since 2.0.0 and a build script for all four loaders. The Gradle project at the repository root still builds the older 26.3 line.

The build starts from the published [Forge](https://www.curseforge.com/minecraft/mc-mods/warlockery/files/10535891), [NeoForge](https://www.curseforge.com/minecraft/mc-mods/warlockery/files/10535893) and [Fabric](https://www.curseforge.com/minecraft/mc-mods/warlockery/files/10535894) 2.0.0 JARs. Their SHA-256 digests match the original GitHub release assets. The 2.0.1 fixes used sources recovered with Vineflower 1.12.0 and cross-checked against the shipped bytecode. The 2.0.2 changes use the original 26.4.1 development sources. Unchanged classes, data and other assets come from the corresponding 2.0.0 JAR. The icon comes from this repository.

## Build and verify

Use Python 3.11 or newer, JDK 25, Git and curl. Run these commands from the repository root.

```sh
python3 patches/26.4.1/build_patch.py
python3 patches/26.4.1/tests/verify_release.py patches/26.4.1/build/verified
python3 tools/test_release_compatibility.py
```

The script downloads the inputs listed in `dependencies.json`, checks their SHA-256 digests and runs the official NeoForge installer in a dedicated build directory. It compiles the changed Java sources and writes JARs and checksums to `patches/26.4.1/build/verified/`. The build cache and test companion stay out of the JARs.

Fabric and NeoForge also compile `fixes/jei` with the JEI 32.5.0.18 common API. JEI remains optional. When multiple tags contain the same items, a cycling ingredient keeps the translated Warlockery group name even if JEI identifies a different tag. The callback leaves the displayed items and their order unchanged.

On NeoForge, an optional client mixin adapts Reliable Recipe Viewer 9.0.4's old fluid tint call to the 26.4.1 API. This keeps fluid recipes such as Kettle brews visible with their original amounts and colors. The mixin targets only the old call in the viewer's fluid renderer and has no effect when the viewer is absent.

The original 2.0.3 sources also serve as a comparison point for other Minecraft versions. During a normal build, the script copies these sources to a temporary directory, adds the furnace completion hook from `fixes/common` and applies `fixes/machines.patch` there. It adjusts the two metal blasting recipes and the cauldron tag during packaging. Use `--reference` to reproduce the earlier 2.0.3 build separately in `build/reference/`. Pass the directory you want to check to `tests/verify_release.py`. With no argument it checks the existing `build/release/` directory.

## Changes in 2.0.3

Pick up an iron ingot to reveal the Alchemical Oven recipe. Getting the oven also teaches the soft and fired Clay Jar recipes, the Fume Funnel and the Collecting Fumes book. Burn a log with fuel for charcoal or try an oak sapling for Wood Ash. An empty fired Clay Jar gives you a chance to catch fumes. Acacia and dark oak saplings only make ash.

Picking up any listed ingredient reveals its crafting or furnace recipe. The 26 updated recipe advancements keep their existing criteria and add missing alternatives. A stick now reveals the Kettle, for example.

Raw Meaty Stew now has a survival recipe. At a crafting table, combine a bowl, garlic, a carrot, a potato and a brown mushroom with raw beef, pork, chicken, mutton, rabbit, cod, salmon or an Odd Porkchop. Cook it in the Alchemical Oven or a furnace. The ingredient choices follow the [archived Raw Meaty Stew guide](https://github.com/sadjakl/WitcheryWikiProject/blob/master/wiki/raw-meaty-stew.html).

Select **Recipes** in a machine. With no external recipe viewer, the built-in guide searches the server's recipes by ingredient and result. Searching puts recipes that make an item ahead of recipes that use it. An empty search shows recipes matching the machine's contents first. **Back** returns to your open machine.

Hover over a cycling input to see which group it belongs to. Try **Saplings for Foul Fumes** in the oven search. Jungle, pale oak, cherry and hexwood saplings, mangrove propagules and both azaleas all work. The build checks the translated names against the packaged item tags in all 12 languages.

Follow a path from a village gate to a stone bridge with a lookout on each bank. Climb the ladders inside the towers or take a boat under the arch. Where the shore is wide enough, timber workshops open onto lantern-lit docks.

The village checks the loaded riverbanks when it first builds its walls. It needs a crossing 11 to 38 blocks wide, two dry landings and a clear route to a gate. Each bank can have a workshop, a dock on its own or an untouched shoreline. Turning off settlement fortifications also disables new bridges. Revisiting a walled village leaves the river alone, even if someone dismantled the bridge.

The first pickup of a machine, Anointing Paste or a special crafting item teaches its use privately. Revisit these instructions in **Advancements → Warlockery**. Use the paste on an empty vanilla cauldron to create a Runed Cauldron. A filled cauldron keeps its contents and you keep the paste.

Blast raw silver or raw goblinite in 100 ticks with coal, the same time as vanilla ore. A regular furnace takes 200 ticks.

- Crouch and use a hat or helmet on your bound cat, owl or toad. Use another while crouching to swap it, or use your empty main hand while crouching to take it back. The headgear fits each animal and moves with it. Regular owl deliveries still use the usual controls.
- Fabric and Quilt preserve exact fluid droplets in kettles and cauldrons. Endless Water fills the available space, and gypsum removes the entire batch. Drawing the last full measure leaves any fraction of a millibucket as water and unlocks the pipe. The display and recipe checks still use whole millibuckets.
- All four loaders check that a machine still owns its current position before exposing tank contents or transferring fluid. Retained Fabric storage views check the same condition.
- A dimension can check up to 4,096 garden positions per tick. Cores share the work in rotation, skip unloaded chunks and retain the last complete tally until a new scan finishes. A new altar waits for its first reading before charging.
- Silver Vats read existing furnace instances in loaded chunks. Each working gold furnace has a saved identity and a separate completion count for each watched recipe. Every adjacent vat tracks its own payments. Filling the last output slot, extracting an ingot by hopper or collecting the ingot and XP immediately still earns silver.
- Hidden slots stay in the nine-slot inventory for saved items and synchronization. The client builds its clickable area from active slots. This keeps the recipe buttons clear on the Distillery, Spinning Wheel and Brazier.

## Changes in 2.0.2

- Village Guards skip peaceful Circle Mages, including recruited Mages fighting hostile mobs. A Mage actively targeting a villager, Hobgoblin, Village Guard or Iron Golem can still trigger a defense. Warlockery's settlement golem logic checks the same rule before keeping or choosing a target. Thanks to [Lawkh for reporting this](https://github.com/Kadamitas/Warlockery/issues/3).
- On NeoForge, Nami can lose the food in her hand while walking to a furnace. Both the availability check and insertion now reject an empty input before querying a modded furnace.

The shared guard class lives in `common/`. Forge, NeoForge and Fabric each compile it against their own dependencies. Quilt uses the Fabric implementation with its own initializer.

### Repeating the gameplay checks

The optional fixtures in `tests/` use the 26.4.1 development project's server test harness. Keep them in the server test source set. Its isolated environments and mock-player cleanup are required. Copy the applicable JSON files into the test resource directory `data/warlockery/test_instance/`. Register the following functions once using the IDs from those files.

| Test ID | Function | Coverage |
| --- | --- | --- |
| `river_village_crossing` | `com.kadamitas.warlockery.world.RiverVillageTests::crossing` | Three clear lanes, tower ladders, two workshops, dock access and repeat placement |
| `river_village_hillside` | `com.kadamitas.warlockery.world.RiverVillageTests::hillside` | A 38-block eastward crossing with different bank heights |
| `river_village_inlet` | `com.kadamitas.warlockery.world.RiverVillageTests::inlet` | Missing gate and narrow inlet |
| `river_village_obstruction` | `com.kadamitas.warlockery.world.RiverVillageTests::obstruction` | Container and road protection before any masonry goes down |
| `river_village_foundations` | `com.kadamitas.warlockery.world.RiverVillageTests::foundations` | Thin roofs and reserved paths |
| `river_village_towpath` | `com.kadamitas.warlockery.world.RiverVillageTests::towpath` | Blocked approaches and boat clearance between opposing docks |
| `familiar_headgear_owner_and_reload` | `com.kadamitas.warlockery.entity.familiar.FamiliarHeadgearTests::ownerAndReload` | Owner checks and saved equipment |
| `familiar_headgear_owl_parcel` | `com.kadamitas.warlockery.entity.familiar.FamiliarHeadgearTests::owlParcel` | Owl parcel and hat independence |
| `familiar_headgear_swaps` | `com.kadamitas.warlockery.entity.familiar.FamiliarHeadgearTests::swaps` | Helmet swaps, stacked items, full inventories and Creative mode |
| `familiar_headgear_recall` | `com.kadamitas.warlockery.entity.FamiliarHeadgearRecall::run` | Dismissal, recall and replacing the bond |
| `altar_scan_profile` | `com.kadamitas.warlockery.block.entity.AltarScanProfile::run` | Sixteen live cores, core removal, measured traversal batches and reference tallies for one and sixteen gardens |
| `silver_vat_furnace_replacement` | `com.kadamitas.warlockery.block.entity.SilverVatEdges::replacement` | Immediate replacement, copied identity, removed furnace and manually emptied input |
| `silver_vat_pending_furnace` | `com.kadamitas.warlockery.block.entity.SilverVatEdges::pending` | Deferred block entity, reloaded progress and a distant unloaded chunk |
| `silver_vat_real_smelt` | `com.kadamitas.warlockery.block.entity.SilverVatEdges::finalSmelt` | Ordinary and blast furnace gold recipes, batches, immediate output extraction, preserved custom data and one deposit across a save |
| `recipe_discovery` | `com.kadamitas.warlockery.crafting.RecipeDiscovery::run` | Survival inventory changes, 212 recipe-book entries, the stew crafting and cooking chain, seven machine guides and three special crafting tips. Include the generated recipe, tag, advancements, functions and localizations. |
| `oven_fuel_remainder` | `com.kadamitas.warlockery.block.OvenFuel::run` | Lava bucket consumed and exactly one bucket returned |
| `fluid_pipes_partial_droplets` | `com.kadamitas.warlockery.block.FluidPipeEdges::droplets` | Fabric and Quilt only. Transfer 1, 80, 81 and 82 droplets and reload the saved tanks |
| `fluid_pipes_stale_views` | `com.kadamitas.warlockery.block.FluidPipeEdges::replacement` | Fabric and Quilt. For Forge use `ForgeFluidPipeEdges::replacement` and for NeoForge use `NeoFluidPipeEdges::replacement` in the same package |
| `settlement_guards_spare_peaceful_circle_mages` | `com.kadamitas.warlockery.world.GuardTargets::run` | Idle, recruited, hostile and disengaged Mages, plus a zombie control |
| `all_machine_menus` | `com.kadamitas.warlockery.block.AllMachineMenus::run` | Empty hands, all nine blocks, stable menu and slot identities, hidden-slot access, shift-click and idle ticking |

The separate `tests/MachineRecipeButton.java` fixture uses the Fabric client GameTest companion and JEI 32.5.0.18. Register `com.kadamitas.warlockery.client.MachineRecipeButton` as the `fabric-client-gametest` entry point and `com.kadamitas.warlockery.client.MachineRecipeButton$Viewer` as the `jei_mod_plugin` entry point. The test opens each of seven menus on an integrated server, moves the live cursor over the first slot and tests the label and both edges and center of the icon. It checks all 70 selected categories at GUI scales 2 and 3.

In a run with no external viewer, register `com.kadamitas.warlockery.client.MachineRecipeGuide` as the client test instead. The test requests the oven recipe in a Survival workbench, takes the result and checks the four companion recipes and translated tip. It also checks 197 recipe pages at each scale, including example stacks, optional jars, search, paging and safe return to the same inventory.

For the separate NeoForge cooking check, compile `tests/EmptyHandProbe.java` against the new JAR and the NeoForge runtime dependencies. Run `com.kadamitas.warlockery.entity.court.EmptyHandProbe` with `availableFor` and then `insertOne`. Each invocation must reject the empty stack before touching the machine or world.

## Fixes retained from 2.0.1

- NeoForge handles each client registry in its own RegisterEvent. Renderer and screen IDs come from deferred holders, so no game object has to be bound early. Each registration has a distinct provider.
- Forge, Fabric and Quilt allocate a new screen constructor for each machine menu. Reusing a constructor reference can register the same object twice.
- Fabric and Quilt target submitPlayerArm and its 26.4.1 InteractionHand parameter for the transformed arm animation.
- The NeoForge machine block sends an empty stack to the vanilla empty-hand path before checking fluid capabilities.
- Quilt uses the Fabric-compatible entry points and a Quilt-specific initializer. Quilt Loader 0.30.2 provides Fabric Loader 0.19.5 compatibility. Stock Fabric API for 26.4.1 requires 0.20.0. The Quilt JAR includes the modules listed in `quilt-modules.json` from Fabric API 0.170.1+26.4.1. Only their metadata changes for Quilt. Each module keeps its Apache 2.0 license, includes a modification notice and retains the original class files. The verification script checks these files against the upstream archive. Install the Quilt JAR by itself.

## Startup regression checks

Launch each production JAR in a clean Minecraft 26.4.1 profile with Java 25. Check for the title screen, Warlockery 2.0.3 in the mod list and no registry or mixin failures.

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
