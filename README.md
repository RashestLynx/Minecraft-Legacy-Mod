# Legacy Structures

Brings back structures Mojang removed or changed. For Minecraft Java Edition (Fabric) and Bedrock Edition.

[![Watch the Legacy Structures showcase video](https://i.ytimg.com/vi/-NGUos3eMVE/maxresdefault.jpg)](https://www.youtube.com/watch?v=-NGUos3eMVE)

**[Watch the showcase video on YouTube](https://www.youtube.com/watch?v=-NGUos3eMVE)** (1:22, filmed in the Java version)

## Download

| Edition | Download | For |
|---|---|---|
| **Java** | **[legacy-structures-1.4.0.jar](https://github.com/RashestLynx/Minecraft-Legacy-Mod/raw/main/downloads/legacy-structures-1.4.0.jar)** | Minecraft 26.4.1 with [Fabric Loader](https://fabricmc.net/use/installer/) and [Fabric API](https://modrinth.com/mod/fabric-api) |
| **Bedrock** | **[legacy-structures-bedrock-full-1.3.0.mcaddon](https://github.com/RashestLynx/Minecraft-Legacy-Mod/raw/main/downloads/legacy-structures-bedrock-full-1.3.0.mcaddon)** | Minecraft 1.26.70 or newer |

The Bedrock download has every structure of the Java version. There is also a
[smaller one without Mojang's own files](https://github.com/RashestLynx/Minecraft-Legacy-Mod/raw/main/downloads/legacy-structures-bedrock-1.3.0.mcaddon). Install only one of the two.

## What's new

**Java 1.4.0 and Bedrock 1.3.0:** the stone wall of 2010, the first Far Lands. Go to X or Z 1,048,576 (or -1,048,576), and from there on
everything is solid stone up to the old build limit. Where the obsidian walls reach it, they go up its side.

- **Java 1.3.1:** `/place` no longer freezes the game when you place a brick pyramid. The cut-off pyramid froze it for 14 to 23 seconds. Now it is built bit by bit while you keep playing.
- **Bedrock 1.2.1:** the pack shows its version in its name, so you can tell it apart from an older one. Brick pyramids no longer leave loose sand and gravel lying on their roof.

**Java 1.3.0 and Bedrock 1.2.0:** three more structures from 2010 that Minecraft removed, in new worlds.

- **Cut-off pyramid:** the very first brick pyramid, flat at the build limit with a hole in the middle.
- **Cave pyramid:** a brick pyramid with caves running through it.
- **Void monolith:** a monolith with only the void under it. You can fall out of the world there.
- Monoliths now have the caves, ores, dirt and gravel of June 2010.

If something is wrong, the versions before are still in
[downloads](https://github.com/RashestLynx/Minecraft-Legacy-Mod/tree/main/downloads).

Before that:

- **Java 1.2.1:** `/locate` no longer freezes the game when you look for a structure that is turned off in the settings. It now says right away that it could not find one.
- **Bedrock 1.1.1:** the portal home now works in the Easter egg dimensions `ant` and `last page`. Before, you could get stuck there.

**[Watch both fixes in a 23-second Short](https://www.youtube.com/shorts/B9Orw1kVdDY)**

Already have the mod? Download the new version above.

## Bedrock Edition

Open the `.mcaddon` file with Minecraft, then turn on "Legacy Structures" under Behavior Packs when you create a world. No experiments are needed.

- **New worlds only.** In a world that already exists nothing is built until you run `/legacystructures:generate true`, because
  structures could end up on top of your buildings.
- `/legacystructures:locate <name>` finds the nearest one, `/legacystructures:place <name>` builds one where you stand. Both need cheats.
  The pyramids and monoliths can only be located.
- Structures appear in chunks near a player a moment after the chunks load, so sometimes you can see them being built.
  Large ones, such as ancient cities, are only finished once you have walked around in them, or with a higher simulation distance.
- `/legacystructures:locate` can take up to about 20 seconds for what is deep below the ground, because it looks at the real place first.
- Where mineshaft corridors cross above each other a few rails lie on the ground as items. Bedrock Edition has no floating rails.
- The positions follow the same rules and the same maths as in the Java version. Bedrock Edition's own structures keep their places, so
  an old village can stand near a new one.
- Structures are picked from ready-made layouts (4 to 48 of most kinds).
- The structures marked with * [below](#what-generates), except the lunar base, and the quartz fossils are converted from Mojang's original
  files, and so are most textures of the added blocks. The Java version downloads those files from Mojang when it first starts. An add-on
  can not do that, so the full download contains them. They belong to Mojang. The smaller download leaves these structures out and uses simple textures.
- Villages of 1.10 to 1.13 are never the overrun kind with zombie villagers.
- The starting house is always the fullest one, of 28 January 2010. Strongholds have one glass pillar, at the portal.
- The paintings of `llama` and `isolation` are missing, because add-ons can not place paintings.
- There is no settings file.

`bedrock/README.md` explains how the add-on is made.

## Java Edition

**Needs:** Fabric Loader 0.20 or newer, Fabric API, Java 25. Put the jar in `mods` on the client and on the server.

On the first start the mod gets about 2100 original files from Mojang's own download server (piston-data.mojang.com) and
converts them. The jar itself does not contain any of them. They end up in `legacystructures_originals` in the game folder.

### Build

`./gradlew build` with Java 25. The jar is written to `build/libs`.

![Screenshots](screenshots/overview.jpg)

## What generates

| Structure | From | Name for `/locate structure` and `/place structure` (Java) |
|---|---|---|
| Starting house, with its chests | January/February 2010 | at the spawn of new worlds |
| Obsidian walls along X=0 and Z=0 | Infdev 20100227 | – |
| Stone wall, the first Far Lands | Infdev 20100227 to 20100325 | past X or Z ±1,048,576 |
| Brick pyramid | Infdev 20100227 | `legacystructures:brick_pyramid` |
| Brick pyramid, cut off flat at the build limit, with a 1x1 hole in the middle | the first Infdev 20100227, for 19 minutes | `legacystructures:cut_off_pyramid` |
| Brick pyramid with caves through it | Infdev 20100325, for two days | `legacystructures:cave_pyramid` |
| Monolith, with the caves and ores of that version | Infdev 20100618 terrain generator | `legacystructures:monolith` |
| Monolith over the void | Infdev 20100624, for six days | `legacystructures:void_monolith` |
| First villages, grass and desert | Beta 1.8, 1.2 | `old_village`, `old_desert_village` |
| Villages of 1.10 to 1.13, including the overrun ones | 1.10 – 1.13.2 | `village_plains_1_13`, `village_desert_1_13`, `village_savanna_1_13`, `village_taiga_1_13` |
| First drafts of today's villages * | 18w48a, 18w50a | `village_plains_18w48a`, `village_desert_18w50a`, `village_savanna_18w50a`, `village_snowy_18w50a`, `village_taiga_18w50a` |
| Stronghold above the ground | Beta 1.8 previews | `surface_stronghold` |
| Mineshaft with plank supports | Beta 1.8 previews | `plank_mineshaft` |
| Mineshaft with chests in place of chest minecarts | Beta 1.8 – 1.4.7 | `old_mineshaft` |
| Two glass pillars above strongholds | Beta 1.9-pre3 | every stronghold, at its entrance and its portal |
| Nether fortress without wither skeletons | Beta 1.9 | `early_fortress` |
| Obsidian pillars anywhere in the End | 1.0 – 1.8 | `/place feature legacystructures:old_end_spike` |
| Desert pyramid with wool | 1.3 | `wool_desert_pyramid` |
| Quartz monster houses | 15w14a | underground |
| End cities with the beacon, pumpkin and hopper ships * | 15w31a, 15w32c, 15w33c | `end_city_beacon`, `end_city_pumpkin`, `end_city_hopper` |
| Igloos with the earlier basement signs * | 15w43a, 15w43c | `igloo_arrows`, `igloo_dashes` |
| Quartz fossils | 1.10 development | desert and swamp, underground |
| Two replaced Nether fossils * | 20w06a | `nether_fossil_20w06a` |
| First bastions, all four kinds * | 20w16a | `bastion_units_20w16a`, `bastion_hoglin_stable_20w16a`, `bastion_treasure_20w16a`, `bastion_bridge_20w16a` |
| Geodes with a shell of tuff | 20w45a – 21w07a | `/place feature legacystructures:tuff_geode` |
| First ancient city * | 22w13a | `ancient_city_22w13a` |
| Small portal statue * | 22w13a | `small_portal_statue`, deep dark |
| Trail ruins with suspicious sand * | 23w12a | `trail_ruins_23w12a` |
| Self-building lunar base * | 23w13a_or_b | the End; step on its pressure plate |
| Trial chambers as they were before three changes * | 23w45a, 1.20.6, 1.21.1 | `trial_chambers_23w45a`, `trial_chambers_1_20_6`, `trial_chambers_1_21_1` |
| Potato village, colosseum, ruined portatol * | 24w14potato | `village_potato`, `colosseum`, `ruined_portatol` |
| Mine exit and start platform, warden arena, dirty ice balls, space igloo * | 25w14craftmine | `mine_exit`, `mine_start`, `warden_arena`; the other two float in the sky |
| First sulfur springs * | 26.2 Snapshot 1 | above sulfur caves |
| First abandoned camps, 18 kinds * | 26.3 Snapshot 2 | `abandoned_camp_<biome>_26_3_snapshot_2` |

\* uses Mojang's original files.

A few files were part of old versions, but the game never built them anywhere. They are here for `/place template` (Java):
`legacystructures:mansion/room_template` (16w43a) and the three `legacystructures:26w14a/…` herding files.

**Nether Reactor:** craft the core from six iron ingots and three diamonds. Bottom layer: cobblestone cross with gold blocks in the
corners. Middle: the core with cobblestone in the corners. Top: cobblestone cross. Right-click the core.

**Funky Portal:** throw a book and quill or a written book into a Nether portal. These words in it lead to the
places that 20w14infinite built block by block: `library`, `nothing`, `ant`, `last page`, `perfection`, `bridges`, `terminal`, `isolation`, `llama`,
`missing` and `content`. `hub` leads to the hub of 25w14craftmine with all of its 23 rooms. Any other book leads to one of the twelve.

## Where things generate

These follow the original rules, taken from the old versions' code or data:

| Structure | Rule |
|---|---|
| Brick pyramid | One per 1024x1024 blocks, only where X and Z are both positive. The same places in every world, the first is at 502, 553 |
| Which kind of pyramid | About 1 in 4 has caves and 1 in 7 is cut off, always the same ones, never the first. The original only had one kind at a time, so this is made up |
| Monolith | Where the 2010 terrain generator goes wrong for the seed of the world, about one per 12,000x12,000 blocks. 1 in 4 is over the void, which is made up too |
| Obsidian walls | X=0 and Z=0 |
| Stone wall | Everything past X or Z ±1,048,576. The original started at 33,554,432, but today's worlds end at 30 million, so this distance is made up |
| First villages | One try per 32x32 chunks, plains and desert |
| Surface stronghold | Three per world, about 640 to 1152 blocks from the middle (rule of Beta 1.8) |
| Villages of 1.10 to 1.13 | One try per 34x34 chunks, not next to one of today's villages. 1 in 50 is overrun |
| Plank mineshaft, old mineshaft | 1 in 80 chunks, fewer near the middle of the world (rule of Beta 1.8), one of the two at random |
| Obsidian pillars in the End | 1 in 40 chunks on the outer islands, 1 in 5 on the main island if you turn that on |
| Early fortress | A third of all 16x16 chunk areas |
| Wool desert pyramid, old end cities | The rule is still the same today, so old and new kinds share the places and one is picked at random |
| Quartz monster houses | 8 tries per chunk between Y 0 and 255 |
| Old igloos | One try per 32x32 chunks in snowy biomes, half have a basement |
| Lunar base | 1 in 1024 chunks |
| Structures from snapshots with a version in their name | The spacing of today's kind with places of their own, not next to one of today's |
| Geodes with a shell of tuff | 1 in 53 chunks (rule of 20w45a) |
| Potato village | Shares the places of the normal villages |
| Colosseum | One try per 24x24 chunks at Y 33, only where the ground covers it completely, so below mountains |
| Ruined portatol | One try per 28x28 chunks: on the ground, buried, in mountains or on the ocean floor |

The small portal statue was cut before it could generate, and the mine buildings, warden arena, ice balls and space igloo belonged to a different kind of world. None of them had a rule, so
theirs is made up. The same goes for the quartz fossils, which use the rule of normal fossils.

Because the original rules know nothing about today's structures, some can overlap each other.

## Settings (Java)

`config/legacystructures.json`:

| Setting | |
|---|---|
| `startingHouse` | `mossy_cobblestone`, `planks` or `none`. Or a version, for the house with the chests of that day: `20100124-2119`, `20100124-2310`, `20100125`, `20100128` (the fullest, same as `mossy_cobblestone`), `20100129` (empty chests), `20100130` (no chests) |
| `startingHouseChests` | `false` for a house without chests |
| `obsidianWalls`, `glassPillars`, `monsterHouses`, `lunarBases` | `true` or `false` |
| `stoneWallDistance` | How far away the stone wall starts, in blocks, `1048576` if you don't change it. `0` for none |
| `oldEndSpikes` | `outer_islands`, `everywhere` (also around the dragon) or `none` |
| `downloadOriginals` | `false` to do without the structures marked with * |
| `disabledStructures` | A list of names from the table above, for example `["old_village", "trial_chambers_23w45a"]`. Without `cut_off_pyramid`, `cave_pyramid` or `void_monolith` the normal kind stands there. Also `legacy_end_city`, `old_igloo`, `quartz_fossil`, `tuff_geode`, `dirty_ice_ball`, `space_igloo` |

## What is not exactly the original

- Nether spire: Mojang never published a file for it. The shape and times are measurements of Pocket Edition by DieGo367
  (github.com/DieGo367/NetherReactor).
- Starting house, obsidian walls and brick pyramids: rebuilt from blueprints and descriptions on the Minecraft Wiki, those versions are not
  available from Mojang. The house's stacks were 99 or 100 items, here they are 99. Cloth is the closest wool.
- Stone wall: 32 times closer than the original. In some old worlds its side had ridges like a radiator, here it is always smooth.
  Nothing else generates in it, and there are no mountains above it.
  In Bedrock it only builds within a few chunks of you, so come close to see it.
- Cut-off brick pyramids: their size is worked out, not measured. They were made for a world of 256 blocks and cut at 128, so the roof is
  257 blocks wide.
- Brick pyramids with caves: the caves come from the code of Infdev 20100618, the oldest version Mojang still offers. The ones of March may have been different.
- Monoliths over the void: built from their description on the Minecraft Wiki (no water, bedrock raised to the ground, the void below).
  **You can fall out of the world there.**
- Nether Reactor: Pocket Edition 0.5.0 had a spire made of obsidian for one version. Nobody recorded its blocks, so only the later one is here.
- Hub: its rooms came from keys, so every hub looked different. The rooms are the original files, how they are joined is new.
- Blocks and items that no longer exist are replaced by the closest ones, for example in the hub.
- The skies of the Easter egg places are not the ones of the snapshots. The other worlds of 20w14infinite are not here, because they
  were terrain settings and not buildings.
- Surface stronghold and plank mineshaft: only ever shown in pictures, so they use the current rooms and corridors.
- Quartz fossils: no released version had them. They are the released fossils made of quartz.
- Last Page: the original text was encrypted, this one is new.
- Potato structures: they generate in the Overworld, and mobs that no longer exist are replaced (guardians and slimes). Decoration
  that depended on that version's own features is missing.
- Lunar base: generates in the End because there is no moon.

Structures the current game still has in the same form are not added again.

Not affiliated with Mojang or Microsoft.
