# Creatures and modern world integration

Warlockery registers 49 living creature types. Find each one by name in **Creatures and Companions**. To recruit a Village Guard, open **Getting Started** and turn to **In Town**. Every type has a spawn egg, translation, loot table, renderer, and custom texture. Specialized creatures use dedicated entity classes, while simpler creatures share ground, flying, villager, illager, golem, or spirit behavior where appropriate.

## Natural ecology

- Ents appear very rarely across forests, jungles, taigas, savannas, swamps, cherry groves, and pale gardens. Their persisted Oak, Birch, Spruce, Jungle, Dark Oak, Acacia, Mangrove, Cherry, or Pale Oak variant has a visible foliage tint and a bounded biome-themed health, damage, speed, and armor profile.
- Goblins occur in small forest, swamp, and plains groups. They raid ordinary villagers when they encounter them.
- Hobgoblins are friendly travelling traders. Look for small caravans on open ground away from villages.
- Spirits and mandrakes have intentionally low Overworld spawn weights.
- Seawolves hunt underwater in ocean biomes. Give one Weakness and feed it three golden apples. If sturdy walls enclose it on three sides, one apple is enough. The player who feeds it the last apple tames it, even underwater.
- Use an empty hand on your Seawolf to tell it to stay or follow. Feed it raw cod, raw salmon or tropical fish to heal it. It guards you and hunts underwater monsters. When it bites one while you swim, you briefly gain Regeneration.
- Bosses, Reef Demons, Nymphs, and dangerous one-off entities are mainly ritual or spawn-egg content so ordinary nights are not flooded by the roster.

## Herb gardens

All eight farmland herbs grow like wheat and accept bone meal. In favorable conditions, a missed natural growth roll has a 50% chance of one retry. A single random tick can advance the crop by at most one stage.

- Water Artichoke favors fully hydrated farmland. Garlic and Wormwood favor daytime under open sky without rain. Snowbell favors rain or temperatures cold enough for snow.
- Mandrake and Dreamroot favor night. Belladonna and Wolfsbane gain the same benefit from age 4 until maturity at age 7.
- Somnian Cotton turns from pale mint to pink and violet after dark. Harvest then for Disturbed Cotton. Darkness, a Waking Nightmare or a nearby nightmare creature can also qualify a daytime harvest without changing the bolls.

Harvesting a ripe Mandrake can wake it, with a 75% chance by day and 25% after dark. Gold flecks draw inward for one second before the scream. Take cover before the rings spread. The wail checks up to four nearby targets within eight blocks for line of sight and inflicts six seconds of Nausea. A Mandrake that takes a hit can chase and strike its attacker. It needs 30 seconds before it can wail again.

## Goblin and Hobgoblin traders

**Hobs and Goblins** covers both peoples, from your first trade to running a Goblin quarry or a Hobgoblin tree farm.

Stand upright and use an empty hand on a calm adult to trade. To [change a free adult’s profession](WARLOCKERY_MANUAL.md#changing-a-profession), close the shop and give the merchant the matching item while standing.

| Profession | Gift | What to look for | Example trade |
| --- | --- | --- | --- |
| Goblin Miner | Goblinite Pickaxe | Headlamp and pick harness | 12 coal for an emerald |
| Hobgoblin Woodcutter | Goblinite Axe | Headlamp and axe | 12 oak logs for an emerald, or an emerald for 4 oak saplings or 8 bone meal |
| Smith | Goblinite Ingot | Goggles, apron and hammer | 32 emeralds for a Goblinite Pickaxe |
| Shaman | Mystic Branch | Cowl, mantle and staff | 8 redstone for a Whiff of Magic |
| Prospector | Compass | Sun hat, charts and spyglass | 5 Raw Silver for an emerald |

Keep trading with one Woodcutter to unlock [all five levels of plant offers](WARLOCKERY_MANUAL.md#woodcutter-trades). For Goblinite Dust, visit a Goblin Miner or a Prospector of either tribe.

Free Goblins refuse ordinary pickaxes and never mine. A free adult changing professions to Miner keeps the Goblinite Pickaxe. An existing free Miner refuses another pickaxe. To start mining, bind Servitude Collars to your statue. Stand to fit one for prayer. Crouch to assign a worker of any profession.

- **Goblins** mine with a pickaxe and haul with empty hands. Fit the collar within 2 blocks of a furnace to assign a smelter. Put the furnace within 5 blocks of the statue.
- **Hobgoblins** take an axe once assigned. They cut and replant trees and can use their own wood to build up to two chests per statue. See [Choosing a crew](WARLOCKERY_MANUAL.md#choosing-a-crew) for planting and storage.

Previously collared Hobgoblin smelters keep tending their furnaces until released.

### Homes, camps and families

Look for a natural group of at least two adults on dry, level ground away from human villages. A new group can start with one shelter's worth of supplies, 18 dirt and 3 oak logs. Nearby adults can pass missing materials to a builder.

- Goblins work at night, raising earthen walls and a timber roof before fitting a bed. Give two settled adults three loaves of bread each. They can raise a child if a hut bed is free and their group has room.
- A wilderness encounter brings two to four Hobgoblins. When mob griefing is enabled, they share enough supplies for one portable shelter. At dusk or night, they look for a clear 5 × 5 campsite, pack the walls with coarse dirt and lay a wooden roof. At dawn they take it down and carry the recovered materials away.
- Offer food to an adult Hobgoblin to help a pair raise a child at camp. Children of both species follow their parents or a nearby adult from their group between bouts of play.

Stand clear while the builders work. They check for liquids, containers and obstructions. Caravans leave other block types in place if you replace part of their camp. With mob griefing disabled, caravans can still rest together and the builders leave the terrain alone.

## Defended settlements and assaults

Human villages can raise adaptive stone walls around their work sites. The defenses have four two-block-wide entrances, an elevated patrol walk, interior stairs, and persistent guards. Construction avoids beds, doors, workstations, inventories, and other block entities. If the terrain or protected buildings make a safe wall impossible, the settlement is left unchanged.

Settlement guards patrol the wall, descend to threats, fire Silver Bolts, and treat their melee attacks as silver damage. They protect residents from monsters and goblin raiders. A survival player who attacks a resident or guard also becomes a guard target. Creative and spectator players do not trigger retaliation.

Goblin, vampire, and werewolf assaults use three escalating waves. Only players who damage a marked raider count as defenders for the settlement reward.

- If a Goblin raider kills the last villager during an active raid, the surviving raiders in the village move into the existing homes. Their families can use free beds. If there are no usable beds, the survivors gather where the last villager fell. A raid that expires grants no homes.
- Vampires arrive at night in bat form, reveal themselves inside the defenses, and seek fresh blood. Feeding can never kill a villager. A drained resident becomes weak and cannot trade for 72,000 ticks, equal to three Minecraft days. The vampires retreat once they have fed from four different residents.
- Werewolves attack on full-moon nights. They approach in wolf form and leave after three different residents are killed or brought into the pack. NPC werewolves can infect ordinary villagers but never players. An infected villager changes into a werewolf on later full-moon nights and returns to the same villager identity, profession, experience, trades, inventory, gossip, and blood-drained state after daylight if it survives.

When attackers complete their objective and escape, defenders receive no victory reward. Clearing every wave grants contributing players village favor, temporary absorption, and a reward boon themed to the defeated attackers. Surviving guards are healed when the defense succeeds.

## Werewolf hunts and crossbows

Werewolf Hunters extend Pillager crossbow combat. On rare full-moon nights, a Werewolf Hunter and an ordinary Pillager can engage a spawned Werewolf near a player. Pillagers that encounter an existing Werewolf can receive a vanilla Crossbow and Silver Bolts before targeting it.

The vanilla Crossbow supplies charging, Quick Charge, Multishot, durability, animation, and projectile selection. Silver Bolts bypass Werewolf and Vampire mitigation and deal bonus damage. Stakes punish vampiric creatures, Holy Bolts punish spirits and vampires, and Anti-Magic Bolts strip active effects.

## Material interoperability

Silver publishes canonical `c:ingots/silver`, `c:raw_materials/silver`, `c:ores/silver`, `c:dusts/silver`, and private supernatural-weapon tags. Goblinite publishes matching canonical tags for ingots, raw materials, ores, nuggets, dusts, and storage blocks, with deprecated `delvealloy` aliases retained for saved data packs. Both metals generate as stone and deepslate ores, drop raw forms with modern Silk Touch and Fortune rules, smelt or blast into ingots, and have raw and refined storage blocks.

Goblinite equipment matches Netherite tier and includes all five tool types plus four armor pieces. Hunter crossbows and supernatural combat query private entity and weakness tags, so other mods can opt creatures and silver items into the same rules without class-name checks.
