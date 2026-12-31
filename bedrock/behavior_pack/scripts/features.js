import { BlockPermutation, BlockVolume, world } from "@minecraft/server";
import { LAYOUTS, LUNAR_POD } from "./data.js";
import { at, fillOnly, groundAt, isOpen, isSolid } from "./ground.js";
import { AIR, carve, STONE } from "./infdevCarver.js";
import { JavaRandom } from "./javaRandom.js";
import { InfdevTerrain } from "./monoliths.js";
import { fillWithLoot, placePiece } from "./pieces.js";
import { inStoneWall, placeStoneWall } from "./stoneWall.js";

/* What every single chunk gets: walls, pyramids, monoliths, monster houses, fossils, glass pillars and lunar pods. */

const TOP = 127;
/**
 * What pyramids looked like in different versions: how high they would go without the build limit, and whether caves run through them.
 * The very first ones, which lasted 19 minutes, were made for a world of 256 blocks, but cut off at 128, with a hole in the middle.
 * In March 2010 the new caves went through everything, pyramids too.
 * @type {Record<string, {peak: number, caves?: boolean, hole?: boolean}>}
 */
const PYRAMIDS = { brick_pyramid: { peak: 127 }, cut_off_pyramid: { peak: 255, hole: true }, cave_pyramid: { peak: 127, caves: true } };
const PYRAMID_REPLACES = ["minecraft:air", "minecraft:water", "minecraft:flowing_water", "minecraft:lava", "minecraft:flowing_lava", "minecraft:short_grass",
  "minecraft:tall_grass", "minecraft:fern", "minecraft:large_fern", "minecraft:snow_layer", "minecraft:vine", "minecraft:deadbush", "minecraft:seagrass",
  "minecraft:kelp", "minecraft:short_dry_grass", "minecraft:tall_dry_grass", "minecraft:bush", "minecraft:leaf_litter", "minecraft:glow_lichen"];
const NOT_WALL = ["minecraft:air", "minecraft:water", "minecraft:flowing_water", "minecraft:lava", "minecraft:flowing_lava", "minecraft:bedrock"];
const FOSSIL_BIOMES = new Set(["desert", "desert_hills", "desert_mutated", "swampland", "swampland_mutated", "mangrove_swamp"].map((name) => `minecraft:${name}`));
const HOUSE_MOBS = ["skeleton", "zombie", "zombie", "spider"];
const FRAME = "minecraft:end_portal_frame";
/** @type {Map<number, {x: number, z: number}>} */
const centres = new Map();
/** @type {InfdevTerrain | undefined} */
let terrain;

export const terrainOf = (seed) => terrain ??= new InfdevTerrain(seed);

/**
 * Infdev 20100227 had one pyramid in every 1024x1024 blocks. The world seed plays no part, and because of the way the
 * original rounds only areas with positive coordinates have one.
 */
export function pyramidCentre(areaX, areaZ) {
  const key = areaX * 65536 + areaZ;
  let centre = centres.get(key);
  if (!centre) {
    const random = new JavaRandom(areaX + areaZ * 13871);
    const x = areaX * 1024 + 128 + random.nextInt(512);
    centre = { x, z: areaZ * 1024 + 128 + random.nextInt(512) };
    centres.set(key, centre);
  }
  return centre;
}

/** Which pyramid stands in an area. The original had only one kind at a time, so this rule is made up. The first is always a finished one. */
export function pyramidKind(areaX, areaZ) {
  if (areaX === 0 && areaZ === 0) return "brick_pyramid";
  const roll = JavaRandom.forArea(0n, areaX, areaZ, 20100227).nextInt(4), { x, z } = pyramidCentre(areaX, areaZ);
  // Not where it would reach into the next area.
  if (roll === 0 && (x & 1023) >= 256 && (z & 1023) >= 256) return "cut_off_pyramid";
  return roll === 1 ? "cave_pyramid" : "brick_pyramid";
}

/** Everything for a chunk whose neighbours are loaded too. */
export function* placeFeatures(dimension, seed, chunkX, chunkZ) {
  const random = JavaRandom.forChunk(seed + 20100227n, chunkX, chunkZ);
  if (dimension.id === "minecraft:the_end") {
    if (random.nextInt(1024) === 0) {
      const x = chunkX * 16 + random.nextInt(16), z = chunkZ * 16 + random.nextInt(16), y = groundAt(dimension, x, z);
      // There is no void on the moon, but there is one in the End.
      if (y > 1) yield* placePiece(dimension, LUNAR_POD, x, y, z);
    }
    if (random.nextInt(Math.abs(chunkX) <= 5 && Math.abs(chunkZ) <= 5 ? 5 : 40) === 0) placeEndSpike(dimension, random, chunkX * 16 + random.nextInt(16), chunkZ * 16 + random.nextInt(16));
    yield;
    yield* placeInAir(dimension, random, "space_igloo", 900, chunkX, chunkZ);
    return;
  }
  if (dimension.id !== "minecraft:overworld") return;
  if (inStoneWall(chunkX, chunkZ)) {
    yield* placeStoneWall(dimension, chunkX, chunkZ);
    return;
  }
  if (chunkZ === 0) yield* placeWall(dimension, chunkX, chunkZ, true);
  if (chunkX === 0) yield* placeWall(dimension, chunkX, chunkZ, false);
  if (chunkX >= 0 && chunkZ >= 0) {
    // Pyramids stay inside of their area. The large ones end at a height of 47, below the ground and most of the sea.
    const centre = pyramidCentre(chunkX >> 6, chunkZ >> 6), kind = PYRAMIDS[pyramidKind(chunkX >> 6, chunkZ >> 6)];
    if (Math.max(Math.abs(chunkX * 16 + 7.5 - centre.x), Math.abs(chunkZ * 16 + 7.5 - centre.z)) < kind.peak - (kind.hole ? 47 : 0) + 9) {
      if (kind.caves) yield* placeCavePyramid(dimension, seed, chunkX, chunkZ, centre);
      else yield* placePyramid(dimension, chunkX, chunkZ, centre, kind);
    }
  }
  yield* terrainOf(seed).place(dimension, chunkX, chunkZ);
  yield;
  for (let i = 0; i < 8; i++) {
    placeMonsterHouse(dimension, random, at(chunkX * 16 + random.nextInt(16), random.nextInt(256), chunkZ * 16 + random.nextInt(16)));
    yield;
  }
  if (random.nextInt(64) === 0 && LAYOUTS.quartz_fossil) yield* placeFossil(dimension, random, chunkX * 16 + random.nextInt(16), random.nextInt(320), chunkZ * 16 + random.nextInt(16));
  placeGlassPillar(dimension, chunkX, chunkZ);
  yield;
  if (random.nextInt(53) === 0) yield* placeGeode(dimension, random, chunkX * 16 + random.nextInt(16), chunkZ * 16 + random.nextInt(16));
  yield* placeInAir(dimension, random, "dirty_ice_ball", 400, chunkX, chunkZ);
  yield* placeSulfurSpring(dimension, random, chunkX * 16 + random.nextInt(16), chunkZ * 16 + random.nextInt(16));
}

/** The obsidian pillars of 1.0 to 1.8: anywhere in the End, 6 to 37 blocks high. */
export function placeEndSpike(dimension, random, x, z) {
  const height = random.nextInt(32) + 6, radius = random.nextInt(4) + 1, y = groundAt(dimension, x, z);
  if (y <= 1) return false;
  /** @type {[number, number][]} */
  const cells = [];
  for (let dx = -radius; dx <= radius; dx++) for (let dz = -radius; dz <= radius; dz++) if (dx * dx + dz * dz <= radius * radius + 1) cells.push([dx, dz]);
  if (!cells.every(([dx, dz]) => dimension.getBlock(at(x + dx, y - 1, z + dz))?.typeId === "minecraft:end_stone")) return false;
  const top = Math.min(y + height, dimension.heightRange.max - 2);
  for (const [dx, dz] of cells) dimension.fillBlocks(new BlockVolume(at(x + dx, y, z + dz), at(x + dx, top - 1, z + dz)), "minecraft:obsidian");
  dimension.setBlockType(at(x, top, z), "minecraft:bedrock");
  dimension.spawnEntity("minecraft:ender_crystal", { x: x + 0.5, y: top + 1, z: z + 0.5 });
  return true;
}

/** Things from the mines of 25w14craftmine that hang in the air. */
function* placeInAir(dimension, random, name, chance, chunkX, chunkZ) {
  const y = 80 + random.nextInt(81), start = random.nextInt(chance), layouts = LAYOUTS[name];
  if (start !== 0 || !layouts) return;
  const [part] = layouts[random.nextInt(layouts.length)].p;
  const x = chunkX * 16 + random.nextInt(16), z = chunkZ * 16 + random.nextInt(16);
  if (groundAt(dimension, x, z) < y) yield* placePiece(dimension, part[0], x, y, z);
}

/** The first geodes, from 20w45a to 21w07a, had a shell of tuff. */
function* placeGeode(dimension, random, x, z) {
  const layouts = LAYOUTS.tuff_geode, bottom = dimension.heightRange.min + 6, y = bottom + random.nextInt(31 - bottom);
  // They were exported at a height of 100. An opening to the outside is part of them.
  if (![-6, 0, 6].every((dx) => [-6, 0, 6].every((dz) => isSolid(dimension.getBlock(at(x + dx, y, z + dz)))))) return;
  for (const part of layouts[random.nextInt(layouts.length)].p) yield* placePiece(dimension, part[0], x + part[1], y - 100, z + part[3]);
}

/** The first sulfur springs of 26.2 Snapshot 1, on the surface above a sulfur cave. */
function* placeSulfurSpring(dimension, random, x, z) {
  const layouts = LAYOUTS.sulfur_spring, roll = random.nextInt(24);
  if (roll !== 0 || !layouts) return;
  const ground = groundAt(dimension, x, z);
  if (ground < 63 || ![40, 20, 0].some((y) => dimension.getBiome(at(x, y, z)).id === "minecraft:sulfur_caves")) return;
  const [part] = layouts[random.nextInt(layouts.length)].p;
  yield* placePiece(dimension, part[0], x - (part[4] >> 1), ground - 2, z - (part[5] >> 1));
}

/**
 * Bricks next to loose sand and gravel make it fall. If more bricks were placed around it on its way down, it would end up as an item
 * on top of the pyramid. Its place is filled with bricks anyway. Has to be called again after every pause.
 */
function removeFalling(dimension, minX, minZ) {
  for (const entity of dimension.getEntities({ type: "minecraft:falling_block", location: at(minX, 0, minZ), volume: at(15, TOP, 15) })) entity.remove();
}

function* placePyramid(dimension, chunkX, chunkZ, centre, kind) {
  const { peak, hole = false } = kind;
  const minX = chunkX * 16, minZ = chunkZ * 16, maxX = minX + 15, maxZ = minZ + 15;
  const hasMiddle = hole && centre.x >> 4 === chunkX && centre.z >> 4 === chunkZ;
  const own = hasMiddle ? Array.from({ length: TOP + 1 }, (_, y) => dimension.getBlock(at(centre.x, y, centre.z))?.permutation) : [];
  const farthest = Math.max(Math.abs(minX - centre.x), Math.abs(maxX - centre.x), Math.abs(minZ - centre.z), Math.abs(maxZ - centre.z));
  const whole = Math.min(peak - farthest, TOP);
  // One fill can not be larger than 32768 blocks, which is a whole chunk with this height.
  removeFalling(dimension, minX, minZ);
  if (whole >= 0) fillOnly(dimension, at(minX, 0, minZ), at(maxX, whole, maxZ), "minecraft:brick_block", PYRAMID_REPLACES);
  for (let y = Math.max(whole + 1, 0); y <= TOP; y++) {
    const radius = peak - y;
    const from = at(Math.max(minX, centre.x - radius), y, Math.max(minZ, centre.z - radius));
    const to = at(Math.min(maxX, centre.x + radius), y, Math.min(maxZ, centre.z + radius));
    if (from.x > to.x || from.z > to.z) break;
    fillOnly(dimension, from, to, "minecraft:brick_block", PYRAMID_REPLACES);
    if (y % 8 === 0) {
      yield;
      removeFalling(dimension, minX, minZ);
    }
  }
  // The very middle stays what it was.
  own.forEach((permutation, y) => permutation && dimension.setBlockPermutation(at(centre.x, y, centre.z), permutation));
}

/** Where there would have been a cave everything stays what it was. */
function* placeCavePyramid(dimension, seed, chunkX, chunkZ, centre) {
  const caves = new Uint8Array(16 * 16 * 128).fill(STONE);
  yield* carve(seed, chunkX, chunkZ, caves, true);
  for (let dx = 0; dx < 16; dx++) {
    removeFalling(dimension, chunkX * 16, chunkZ * 16);
    for (let dz = 0; dz < 16; dz++) {
      const x = chunkX * 16 + dx, z = chunkZ * 16 + dz, column = dx << 11 | dz << 7;
      let from = 0;
      for (let y = 0, top = TOP - Math.max(Math.abs(x - centre.x), Math.abs(z - centre.z)); y <= top + 1; y++) {
        if (y <= top && caves[column | y] !== AIR) continue;
        if (from < y) fillOnly(dimension, at(x, from, z), at(x, y - 1, z), "minecraft:brick_block", PYRAMID_REPLACES);
        from = y + 1;
      }
    }
    yield;
  }
}

/** The walls of Infdev 20100227: along X=0 and Z=0 the ground is obsidian, up to two blocks above the surface. */
function* placeWall(dimension, chunkX, chunkZ, alongX) {
  const bottom = dimension.heightRange.min;
  for (let i = 0; i < 16; i++) {
    const x = alongX ? chunkX * 16 + i : 0, z = alongX ? 0 : chunkZ * 16 + i;
    const top = groundAt(dimension, x, z, true);
    if (top <= bottom) continue;
    dimension.fillBlocks(new BlockVolume(at(x, bottom, z), at(x, top - 1, z)), "minecraft:obsidian", { blockFilter: { excludeTypes: NOT_WALL } });
    dimension.fillBlocks(new BlockVolume(at(x, top, z), at(x, top + 1, z)), "minecraft:obsidian");
    if (i % 4 === 3) yield;
  }
}

/** The "monster houses" of the 2015 April Fools' snapshot: dungeons made of quartz, with a crafting table and a furnace. */
export function placeMonsterHouse(dimension, random, origin) {
  const radiusX = random.nextInt(2) + 2, radiusZ = random.nextInt(2) + 2;
  const maxX = radiusX + 1, maxZ = radiusZ + 1;
  const get = (x, y, z) => dimension.getBlock(at(origin.x + x, origin.y + y, origin.z + z));
  // Almost all tries end here: there has to be an opening, but not in the floor or ceiling.
  if (!isSolid(get(0, -1, 0)) || !isSolid(get(0, 4, 0))) return false;
  const volume = (y, toY) => new BlockVolume(at(origin.x - maxX, origin.y + y, origin.z - maxZ), at(origin.x + maxX, origin.y + toY, origin.z + maxZ));
  if (!dimension.containsBlock(volume(0, 0), { includeTypes: ["minecraft:air"] })) return false;
  let openings = 0;
  for (let x = -maxX; x <= maxX; x++) {
    for (let z = -maxZ; z <= maxZ; z++) {
      if (!isSolid(get(x, -1, z)) || !isSolid(get(x, 4, z))) return false;
      if ((Math.abs(x) === maxX || Math.abs(z) === maxZ) && get(x, 0, z)?.isAir && get(x, 1, z)?.isAir) openings++;
    }
  }
  if (openings < 1 || openings > 5) return false;
  for (let x = -maxX; x <= maxX; x++) {
    for (let y = 3; y >= -1; y--) {
      for (let z = -maxZ; z <= maxZ; z++) {
        const block = get(x, y, z);
        if (!block || block.typeId === "minecraft:chest") continue;
        if (Math.abs(x) !== maxX && Math.abs(z) !== maxZ && y !== -1) block.setType("minecraft:air");
        else if (!isSolid(block.below())) block.setType("minecraft:air");
        else if (isSolid(block)) block.setType(y === -1 && random.nextInt(4) !== 0 ? "minecraft:chiseled_quartz_block" : "minecraft:quartz_block");
      }
    }
  }
  const sides = [["north", 0, -1], ["south", 0, 1], ["west", -1, 0], ["east", 1, 0]];
  const opposite = { north: "south", south: "north", west: "east", east: "west" };
  for (let furniture = 0; furniture < 4; furniture++) {
    for (let attempt = 0; attempt < 3; attempt++) {
      const x = random.nextInt(radiusX * 2 + 1) - radiusX, z = random.nextInt(radiusZ * 2 + 1) - radiusZ;
      const walls = sides.filter(([, dx, dz]) => isSolid(get(x + dx, 0, z + dz)));
      const block = get(x, 0, z);
      if (!block?.isAir || walls.length !== 1) continue;
      const facing = opposite[walls[0][0]];
      if (furniture < 2) {
        block.setPermutation(BlockPermutation.resolve("minecraft:chest", { "minecraft:cardinal_direction": facing }));
        fillWithLoot(block.getComponent("minecraft:inventory")?.container, "chests/legacystructures/monster_house", () => random.nextFloat());
      } else if (furniture === 2) block.setType("minecraft:crafting_table");
      else block.setPermutation(BlockPermutation.resolve("minecraft:furnace", { "minecraft:cardinal_direction": "north" }));
      break;
    }
  }
  world.structureManager.place(`legacystructures:spawner_${HOUSE_MOBS[random.nextInt(4)]}`, dimension, origin);
  return true;
}

function* placeFossil(dimension, random, x, y, z) {
  const ground = groundAt(dimension, x, z, true);
  if (!FOSSIL_BIOMES.has(dimension.getBiome(at(x, Math.min(ground, 319), z)).id)) return;
  const layouts = LAYOUTS.quartz_fossil;
  const base = Math.min(y, ground);
  // They were exported at a height of 100, with 15 to 24 blocks of ground above.
  for (const part of layouts[random.nextInt(layouts.length)].p) yield* placePiece(dimension, part[0], x + part[1], Math.max(base - 100, dimension.heightRange.min - 66), z + part[3]);
}

/** The glass pillar that marked every stronghold in Beta 1.9 Prerelease 3. It starts just above the portal. */
export function placeGlassPillar(dimension, chunkX, chunkZ) {
  const minX = chunkX * 16, minZ = chunkZ * 16;
  const search = (from, to) => {
    const volume = new BlockVolume(at(minX - from, dimension.heightRange.min, minZ - from), at(minX + to, 80, minZ + to));
    return [...dimension.getBlocks(volume, { includeTypes: [FRAME] }).getBlockLocationIterator()];
  };
  const own = new BlockVolume(at(minX, dimension.heightRange.min, minZ), at(minX + 15, 80, minZ + 15));
  if (!dimension.containsBlock(own, { includeTypes: [FRAME] })) return false;
  const frames = search(4, 19);
  if (frames.length !== 12) return false;
  const middle = (axis) => (Math.min(...frames.map((f) => f[axis])) + Math.max(...frames.map((f) => f[axis]))) / 2;
  const x = middle("x"), z = middle("z"), y = frames[0].y + 1;
  dimension.fillBlocks(new BlockVolume(at(x, y, z), at(x, dimension.heightRange.max - 1, z)), "minecraft:glass");
  return true;
}
