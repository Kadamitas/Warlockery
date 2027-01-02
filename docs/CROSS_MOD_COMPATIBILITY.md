# Cross-mod compatibility

Warlockery 2.0.4 targets Minecraft 26.3 and Java 25 on Forge 66.0.2, NeoForge 26.3.0.7-beta and Fabric Loader 0.19.5. Fabric also requires Fabric API 0.161.0+26.3. Codecs serialize data. They do not replace the shared item dictionary. Cross-mod substitution uses canonical `c:` tags, vanilla behavior tags, data-driven recipes, and NeoForge capabilities.

Starting with 2.0.5, regular releases include a separate Quilt JAR alongside Forge, NeoForge and Fabric. For Minecraft 26.3, use Java 25, Quilt Loader 0.30.2 or newer and Fabric API 0.161.0+26.3 or newer for that Minecraft version. Install only the Quilt JAR on Quilt. It shares the Fabric implementation and data contracts. Check each optional recipe viewer separately for Quilt support.

The `1.5.0-LlaGuiT0-26.2.0.45` supporter build is NeoForge-only for LlaGuiT0's modpack. Its NeoForge dependency is intentionally exact: `[26.2.0.45-beta,26.2.0.46-beta)`. It does not imply Forge or Fabric artifacts.

## Tag strategy

Warlockery publishes shared materials through established `c:` tags and vanilla behavior tags. Mod-specific magical roles use `warlockery:` tags so data packs can extend them without assigning a misleading global meaning.

The compatibility catalog is stored in `src/main/resources/data/warlockery/compatibility/catalog.json`. It describes the tag and recipe contracts used by the mod.

## Published common contracts

| Family | Published contracts |
| --- | --- |
| Silver | `c:ores/silver`, raw material, ingot, dust, and storage block families |
| Goblinite | Preferred `c:*/*/goblinite` tags with save-compatible `delvealloy` aliases for ore, raw material, ingot, nugget, dust, and storage forms |
| Armor and tools | Vanilla armor slot and tool-family tags, `c:armors/humanoid`, `c:tools`, and the relevant enchantable tags |
| Crops and seeds | `minecraft:crops`, `c:crops`, `c:seeds`, and `minecraft:villager_plantable_seeds` |
| Alder, hawthorn, and rowan | Vanilla logs, burning logs, planks, leaves, saplings, shaped wood tags, and `c:natural_logs/overworld` |
| Hexwood | Vanilla and common log membership, burning-log membership, and vanilla plank membership |
| Food | `c:foods` subtypes and `minecraft:meat`; the Sleeping Apple also publishes `c:foods/fruit` |
| Drinkable ingredient brews | `c:drinks/magic` and `c:drink_containing/bottle` through `warlockery:drinkable_brews` |
| Fixed throwable brews | `c:potions/bottle` through `warlockery:throwable_brews` |
| Magical fluid buckets | `c:buckets`; Spirit, Hollow Tears, Colored Brew Water, and Erosion Brew remain in their honest private fluid tags |
| Navigation and storage tools | `minecraft:compasses` for both compasses and `warlockery:brew_bags` for Brew Bags. The separate tag keeps vanilla bundle recipes from taking a filled bag. |
| Guide books | `warlockery:guide_books` for the fifteen complete manuals and `minecraft:bookshelf_books` for chiseled bookshelf storage |
| Bolts and crossbows | `warlockery:crossbow_bolts` (crossbow-only ammunition) and Minecraft's vanilla crossbow |
| Building forms | Common fence, wooden fence, fence gate, glass block, and furnace-workstation tags where the live block behavior matches |
| Oven upgrades | `warlockery:machine_upgrades/fume_funnels`, its filtered tier, and `warlockery:alchemical_fumes` for compatible blocks and fume outputs |
| Brazier conjurations | Reloadable machine recipes, `warlockery:brazier/*` ingredient tags, `warlockery:brazier_igniters`, sided item capability automation, redstone ignition, and comparator output |
| Ritual tools and creatures | `warlockery:arthanas`, `warlockery:altar_range_foci`, specialist-drop entity tags, `warlockery:nightmares`, and creature-role tags |

The eight Warlockery crop seeds are real `CropBlock` planting items. The villager seed tag also flows into vanilla's `villager_picks_up` tag, so farmer AI can collect and plant compatible magical crops.

## Recipe substitution

Material-substitutable recipes consume established tags. This includes bones, wooden chests, candles, feathers, fertilizers, flint, gunpowder, lava buckets, colorless glass, milk buckets, redstone dust, ender pearls, and empty buckets. Exact vanilla ingredients such as clay balls, glass bottles, paper, quartz blocks, and sugar use their `minecraft:` item identifiers. Species-specific or effect-specific inputs also remain direct item IDs when accepting a broader family would change the recipe's meaning.

The `ritual` and `warlockery_machine` reload listeners accept valid definitions from every namespace. Other mods and data packs can therefore add namespaced rites and machine recipes without writing files into the `warlockery` namespace or replacing built-in definitions.

## Manual collection compatibility

Every complete manual remains a normal registered item whose use action opens the shared searchable library. Book-collection mods that store an item and later invoke that real item, including Akashic Tome and Eccentric Tome style systems, therefore retain the Warlockery screen without a hard dependency or special API adapter.

Collect Paper or a Book to unlock the four field guide recipes. You can also find these guides in village bookshop chests.

| Field guide | Item ID |
| --- | --- |
| Beyond the Overworld | `warlockery:ingredient_book_worlds` |
| Hobs and Goblins | `warlockery:ingredient_book_villages` |
| Creatures and Companions | `warlockery:ingredient_book_creatures` |
| The Warlock’s Satchel | `warlockery:ingredient_book_satchel` |

Complete manuals are published in `warlockery:guide_books` and `minecraft:bookshelf_books`. The torn page stays in the broader `warlockery:manuals` tag but is intentionally excluded from the complete guide list. NeoForge 26.2 has no canonical `c:books` contract, so Warlockery does not invent one.

Magical damage and brew gas participation use the private extension tags `warlockery:magical_damage` and `warlockery:brew_gases`. Other mods can add their damage types or gas blocks through a data pack without relying on invented global `c:` conventions.

## Projectiles and fuel

Silver, holy, stake, splitting, and anti-magic bolts are `ArrowItem` instances in `warlockery:crossbow_bolts`; they are deliberately absent from `minecraft:arrows` so bows never draw them, and the vanilla crossbow finds them through the mod's projectile-selection hook. Throwing Rocks extend vanilla `SnowballItem`. Fixed brews extend `SplashPotionItem`.

The fixed Brew of Combustion supplies 2,400 burn ticks through `Item.getBurnTime(ItemStack, RecipeType, FuelValues)`, NeoForge 26.2's item fuel hook. The inactive `brew.fuel` registry placeholder is not advertised as fuel.

## Machine capabilities

All nine machine block variants expose sided `Capabilities.Item.BLOCK` handlers through `WorldlyContainerWrapper`. Top, bottom, and horizontal access use the machine slot layout. Kettles and cauldrons also expose transactional `Capabilities.Fluid.BLOCK` handlers because their recipes store transferable fluids. Machines without a fluid recipe, including the Distillery and Silver Vat, do not publish a fake fluid handler.

The Silver Vat recognizes adjacent furnace recipes whose inputs use `c:ores/gold` and whose outputs use `c:ingots/gold`. Each completed smelt passively adds a Silver Deposit to the vat's ordinary output inventory, so a hopper or compatible item pipe can extract it from below. Its separate manual mode accepts iron and Oil of Vitriol as items and requires a heat source underneath; it does not accept either as a transferred fluid.

NeoForge 26.2 has no universal mana capability. Its built-in capability set provides energy, fluid, and item handlers. Warlockery altar power is not NeoForge Energy and is not labeled as another mod's mana. Optional mana support requires a soft adapter for each external mana API.

## Advanced mutation extension points

The Mutating Sprig is published through `c:tools` and `minecraft:enchantable/durability`. Minedrake Bulbs remain normal `c:seeds` and villager-plantable seeds.

Structure roles use private tags so other mods can opt in without claiming that a magical reagent is a common material. Shared structure tags are `warlockery:mutation/cobwebs`, `warlockery:mutation/grasspers`, and the fluid tag `warlockery:mutation/water`. Toad mutations add `warlockery:mutation/toad/slime_snares` and `warlockery:mutation/toad/hosts`. Minedrake mutations add `warlockery:mutation/minedrake/mandrake_crops`, `warlockery:mutation/minedrake/creeper_hosts`, and `warlockery:mutation/minedrake/living_mandrakes`.

Stored ingredients use `warlockery:mutation/mutandis_extremis`, `warlockery:mutation/focused_will`, and `warlockery:mutation/charged_attuned_stones`. A tagged external Grassper block should expose `Capabilities.Item.BLOCK` on at least one face. A tagged external slime-snare block represents an already filled snare and is consumed on success. Warlockery Critter Snares instead keep their block and return to the empty payload state.

## Ritual tools and creature roles

Any item in `warlockery:arthanas` receives the specialist-harvest behavior. External mobs can join the exact harvest families through `warlockery:arthana_bat_sources`, `arthana_dog_sources`, `arthana_owl_sources`, `arthana_frog_sources`, `arthana_heart_sources`, and `arthana_spectral_sources`. Looting scales these additional drops through the same server-authoritative runtime.

An item in `warlockery:altar_range_foci` can be installed on an Altar to double its power-distribution range. `warlockery:brazier_igniters` accepts compatible ignition tools without treating every tool or fuel as an igniter. `warlockery:nightmares` lets third-party supernatural mounts participate in Icy Needle banishment and dream-resource behavior.

Ritual entity requirements accept either registry IDs or entity-type tags. Rite of Binding: Death uses `warlockery:death_binding/banshees`, `warlockery:death_binding/poltergeists`, and `warlockery:death_binding/spectres`, so compatible spectral creatures can participate without a code dependency. Creature calling rites retain their direct result entity because substituting a different output would change the rite, while their material inputs use common or private role tags where appropriate.

Collared Goblins at a quarry use the existing `warlockery:hobgoblin_mining_tools`, `warlockery:enhanced_hobgoblin_mining_tools` and `warlockery:hobgoblin_mineables` tags. Free Goblins accept a Goblinite Pickaxe only when changing professions to Miner. The `warlockery:creature_interactions/hobgoblin_collectibles` group nests `c:gems`, `c:ingots`, `c:ores` and `c:raw_materials`.

For a custom smelter, display a Furnace in an Item Frame on the machine before fitting the Goblin’s collar. Put the machine within 5 blocks of the statue. It must accept input from above and send output below. The machine controls its own recipes and yields.

Passive Spirit spawning reads `warlockery:spirit_habitats` for compatible biomes.

The magical tree oven routes use `warlockery:alder_saplings`, `warlockery:hawthorn_saplings`, and `warlockery:rowan_saplings`. These private family tags let other mods opt their related saplings into the matching essence while avoiding a false claim that all vanilla saplings have the same magical output.

## Intentional exclusions

- Unique magical reagents stay in private Warlockery tags unless a canonical material, food, container, tool, or equipment meaning applies.
- Spirit is not water, milk, experience, or another canonical common fluid, so it remains in `warlockery:spirit`.
- Colored Brew Water and Erosion Brew use `warlockery:colored_brew_water` and `warlockery:erosion_brews`. Their source and flowing forms work with NeoForge fluid handlers, while `bucketbrew` and `bucketerosionbrew` are functional `BucketItem` containers published through `c:buckets`.
- Shadedglass is a glass building block but does not implement vanilla tinted-glass light behavior, so it is not in `c:glass_blocks/tinted`.
- Hexwood's current `hex_leaves` and `hex_sapling` registrations are static legacy blocks, not live leaf and sapling implementations. They are not placed in vanilla leaf or sapling tags.
- Inactive registry placeholders such as `brew.fuel` and `brew.water` are not assigned container, potion, fuel, or fluid contracts. All four functional magical fluid buckets participate in `c:buckets`.
- Warlockery does not invent a global pipe, furnace, mana, or magic-reagent tag when NeoForge or the cross-loader `c:` namespace has no matching semantic contract.
