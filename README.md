# Legacy Structures

A Fabric mod for Minecraft 26.4 that brings back structures Mojang removed or changed.

## Download

**[Download Legacy Structures 1.1.0 (jar)](https://github.com/RashestLynx/Minecraft-Legacy-Mod/raw/main/downloads/legacy-structures-1.1.0.jar)** for Minecraft 26.4.1

You also need [Fabric Loader](https://fabricmc.net/use/installer/) and [Fabric API](https://modrinth.com/mod/fabric-api).

## Install

**Needs:** Fabric Loader 0.20 or newer, Fabric API, Java 25. Put the jar in `mods` on the client and on the server.

On the first start the mod gets about 460 original files from Mojang's own download server (piston-data.mojang.com) and
converts them. The jar itself does not contain any of them. They end up in `legacystructures_originals` in the game folder.

## Build

`./gradlew build` with Java 25. The jar is written to `build/libs`.

![Screenshots](screenshots/overview.jpg)

## What generates

| Structure | From | Name for `/locate structure` and `/place structure` |
|---|---|---|
| Starting house, with its chests | January/February 2010 | at the spawn of new worlds |
| Obsidian walls along X=0 and Z=0 | Infdev 20100227 | – |
| Brick pyramid | Infdev 20100227 | `legacystructures:brick_pyramid` |
| Monolith | Infdev 20100618 terrain generator | `legacystructures:monolith` |
| First villages, grass and desert | Beta 1.8, 1.2 | `old_village`, `old_desert_village` |
| Stronghold above the ground | Beta 1.8 previews | `surface_stronghold` |
| Mineshaft with plank supports | Beta 1.8 previews | `plank_mineshaft` |
| Glass pillar above strongholds | Beta 1.9-pre3 | every stronghold portal room |
| Nether fortress without wither skeletons | Beta 1.9 | `early_fortress` |
| Desert pyramid with wool | 1.3 | `wool_desert_pyramid` |
| Quartz monster houses | 15w14a | underground |
| End cities with the beacon, pumpkin and hopper ships * | 15w31a, 15w32c, 15w33c | `end_city_beacon`, `end_city_pumpkin`, `end_city_hopper` |
| Igloos with the earlier basement signs * | 15w43a, 15w43c | `igloo_arrows`, `igloo_dashes` |
| Quartz fossils | 1.10 development | desert and swamp, underground |
| Small portal statue * | 22w13a | `small_portal_statue`, deep dark |
| Self-building lunar base * | 23w13a_or_b | the End; step on its pressure plate |
| Potato village, colosseum, ruined portatol * | 24w14potato | `village_potato`, `colosseum`, `ruined_portatol` |
| Mine exit and start platform * | 25w14craftmine | `mine_exit`, `mine_start` |

\* uses Mojang's original files.

**Nether Reactor:** craft the core from six iron ingots and three diamonds. Bottom layer: cobblestone cross with gold blocks in the
corners. Middle: the core with cobblestone in the corners. Top: cobblestone cross. Right-click the core.

**Funky Portal:** throw a book and quill or a written book into a Nether portal. A book with "library", "nothing", "ant" or
"last page" in it leads there. Any other book leads to one of the four.

## Where things generate

These follow the original rules, taken from the old versions' code or data:

| Structure | Rule |
|---|---|
| Brick pyramid | One per 1024x1024 blocks, only where X and Z are both positive. The same places in every world, the first is at 502, 553 |
| Monolith | Where the 2010 terrain generator goes wrong for the seed of the world, about one per 12,000x12,000 blocks |
| Obsidian walls | X=0 and Z=0 |
| First villages | One try per 32x32 chunks, plains and desert |
| Surface stronghold | Three per world, about 640 to 1152 blocks from the middle (rule of Beta 1.8) |
| Plank mineshaft | 1 in 80 chunks, fewer near the middle of the world (rule of Beta 1.8) |
| Early fortress | A third of all 16x16 chunk areas |
| Wool desert pyramid, old end cities | The rule is still the same today, so old and new kinds share the places and one is picked at random |
| Quartz monster houses | 8 tries per chunk between Y 0 and 255 |
| Old igloos | One try per 32x32 chunks in snowy biomes, half have a basement |
| Lunar base | 1 in 1024 chunks |
| Potato village | Shares the places of the normal villages |
| Colosseum | One try per 24x24 chunks at Y 33, only where the ground covers it completely, so below mountains |
| Ruined portatol | One try per 28x28 chunks: on the ground, buried, in mountains or on the ocean floor |

The small portal statue was cut before it could generate, and the mine buildings belonged to a different kind of world. Neither had a rule, so
theirs is made up. The same goes for the quartz fossils, which use the rule of normal fossils.

Because the original rules know nothing about today's structures, some can overlap each other.

## Settings

`config/legacystructures.json`: `startingHouse` (`mossy_cobblestone`, `planks`, `none`), `startingHouseChests`, `obsidianWalls`,
`glassPillars`, `monsterHouses`, `lunarBases`, `downloadOriginals`, and `disabledStructures`, a list that accepts
`brick_pyramid`, `monolith`, `old_village`, `old_desert_village`, `surface_stronghold`, `plank_mineshaft`, `wool_desert_pyramid`,
`legacy_end_city`, `old_igloo`, `colosseum`, `ruined_portatol` and `quartz_fossil`.

## What is not exactly the original

- Nether spire: Mojang never published a file for it. The shape and times are measurements of Pocket Edition by DieGo367
  (github.com/DieGo367/NetherReactor).
- Starting house, obsidian walls and brick pyramids: rebuilt from descriptions, those versions are not available from Mojang.
- Surface stronghold and plank mineshaft: only ever shown in pictures, so they use the current rooms and corridors.
- Quartz fossils: no released version had them. They are the released fossils made of quartz.
- Last Page: the original text was encrypted, this one is new.
- Potato structures: they generate in the Overworld, and mobs that no longer exist are replaced (guardians and slimes). Decoration
  that depended on that version's own features is missing.
- Lunar base: generates in the End because there is no moon.

Structures the current game still has in the same form are not added again.

Not affiliated with Mojang or Microsoft.
