import { BlockVolume, world } from "@minecraft/server";
import { LAYOUTS, PIECES } from "./data.js";
import { at, clearPlants, fillDown, groundAt, isAreaLoaded, resolve } from "./ground.js";
import { placePiece } from "./pieces.js";
import { choose, optionFor, place, RULES } from "./rules.js";

/** The farthest a structure reaches from its start, in chunks. */
const REACH = 9;
const SEA_LEVEL = 63;
/** How much room there is above the floor of what stands in a cave. */
const CAVE_HEIGHT = 24;
const DIRT = ["minecraft:dirt", {}];

/**
 * A structure that is being built: which layout, its height, the heights of the parts that have their own, and what is done.
 * @typedef {{l: string, i: number, y: number, h: Record<number, number>, d: number[], n?: boolean}} Site
 */

/** @type {Map<string, Site | null>} */
const sites = new Map();
const PLACED = "legacystructures:placed";
/** Structures from the command, which no rule knows about. @type {{name: string, x: number, z: number, dimension: string}[]} */
let placed = [];
const key = (rule, x, z) => `legacystructures:s_${rule}_${x}_${z}`;

function load(name) {
  if (sites.has(name)) return sites.get(name);
  const saved = world.getDynamicProperty(name);
  if (typeof saved !== "string") return undefined;
  const site = saved === "done" ? null : JSON.parse(saved);
  sites.set(name, site);
  return site;
}

function save(name, site) {
  world.setDynamicProperty(name, site ? JSON.stringify(site) : "done");
}

export function loadPlaced() {
  placed = JSON.parse(String(world.getDynamicProperty(PLACED) ?? "[]"));
}

/** Work on structures from the command. */
export function findPlacedParts(dimension, chunkX, chunkZ, range) {
  return placed.filter((site) => site.dimension === dimension.id && Math.max(Math.abs(site.x - chunkX), Math.abs(site.z - chunkZ)) <= range + REACH).flatMap((site) => {
    const data = load(site.name);
    return data ? partsOf(dimension, site.name, data, site.x * 16, site.z * 16, chunkX, chunkZ, range) : [];
  });
}

/** Work on the structures around a chunk: decides about new starts, and places the parts whose chunks are loaded. */
export function findParts(dimension, seed, chunkX, chunkZ, range) {
  const work = [];
  const reach = range + REACH;
  for (const [rule, { dimension: id, starts }] of Object.entries(RULES)) {
    if (id !== dimension.id) continue;
    for (const [x, z] of starts(seed, chunkX - reach, chunkZ - reach, chunkX + reach, chunkZ + reach)) {
      const name = key(rule, x, z);
      let site = load(name);
      if (site === undefined) {
        const plan = choose(rule, dimension, seed, x, z);
        if (plan === "wait") continue;
        site = plan ? { l: plan.layouts, i: plan.index, y: plan.y, h: {}, d: [] } : null;
        sites.set(name, site);
        if (site) save(name, site);
      }
      if (site) work.push(...partsOf(dimension, name, site, x * 16, z * 16, chunkX, chunkZ, range));
    }
  }
  return work;
}

function partsOf(dimension, name, site, x, z, chunkX, chunkZ, range) {
  const { p: parts } = LAYOUTS[site.l][site.i];
  const done = new Set(site.d), work = [], waiting = [];
  const missing = new Set();
  parts.forEach((part, i) => {
    if (done.has(i)) return;
    const [px, pz] = [x + part[1], z + part[3]];
    const box = bounds(part, px, pz);
    // Later parts replace blocks of earlier ones, so they have to wait for them.
    const blocked = waiting.some((other) => box[0] <= other[2] && box[2] >= other[0] && box[1] <= other[3] && box[3] >= other[1]);
    const near = Math.abs((px >> 4) - chunkX) <= range && Math.abs((pz >> 4) - chunkZ) <= range;
    if (!near || blocked || missing.has(part[6]) && part.length === 7 || !isAreaLoaded(dimension, ...box)) {
      waiting.push(box);
      missing.add(i);
      return;
    }
    work.push({
      distance: ((px >> 4) - chunkX) ** 2 + ((pz >> 4) - chunkZ) ** 2,
      name: `${name} ${i}`,
      group: name,
      box,
      run: () => placePart(dimension, site, part, i, px, pz),
      finish: () => {
        site.d.push(i);
        if (site.d.length < parts.length) return save(name, site);
        sites.set(name, null);
        save(name, null);
      },
    });
  });
  // The parts of one structure stay in order.
  const nearest = Math.min(...work.map((item) => item.distance));
  for (const item of work) item.distance = nearest;
  return work;
}

/** The area that a part may change. */
function bounds([, , , , sizeX, sizeZ], x, z) {
  return [x, z, x + sizeX - 1, z + sizeZ - 1];
}

/** Builds a structure at a place, whatever the rules say. What is not loaded follows later. */
export function build(dimension, layouts, chunkX, chunkZ, random) {
  const plan = place(optionFor(layouts).option, dimension, chunkX * 16, chunkZ * 16, random);
  if (!plan || plan === "wait") return false;
  const name = key("placed", chunkX, chunkZ);
  const site = { l: plan.layouts, i: plan.index, y: plan.y, h: {}, d: [] };
  sites.set(name, site);
  save(name, site);
  placed.push({ name, x: chunkX, z: chunkZ, dimension: dimension.id });
  world.setDynamicProperty(PLACED, JSON.stringify(placed));
  return true;
}

function* placePart(dimension, site, part, i, x, z) {
  const { mode } = optionFor(site.l).option;
  const [piece, , partY, , sizeX, sizeZ] = part;
  if (piece < 0) {
    if (site.l.endsWith("_1_13")) return placePath(dimension, PATHS[site.l.split("_")[1]], x, z, sizeX, sizeZ);
    const gravel = resolve(site.l === "old_desert_village" ? ["minecraft:sandstone", {}] : ["minecraft:gravel", {}]);
    for (let dx = 0; dx < sizeX; dx++) for (let dz = 0; dz < sizeZ; dz++) {
      const ground = groundAt(dimension, x + dx, z + dz);
      clearPlants(dimension, x + dx, ground, z + dz);
      dimension.setBlockPermutation(at(x + dx, ground - 1, z + dz), gravel);
    }
    return;
  }
  let y = site.y + partY;
  let stands = false;
  if (mode === "old_village") {
    // The average height of the ground below the building. The well goes down eleven blocks.
    let total = 0, count = 0;
    for (let dx = 0; dx < sizeX; dx += 3) {
      for (let dz = 0; dz < sizeZ; dz += 3) {
        total += Math.max(groundAt(dimension, x + dx, z + dz), SEA_LEVEL);
        count++;
      }
    }
    y = Math.floor(total / count) + partY - 64;
    clear(dimension, x, y + (partY < 64 ? 12 : 1), z, sizeX, sizeZ);
  } else if (mode === "village") {
    if (part.length === 7) y = (site.h[part[6]] ?? site.y + 64) + partY;
    else if (part.length === 8) {
      const [originX, originZ] = [x - part[1], z - part[3]];
      const [mx, mz] = [originX + part[6], originZ + part[7]];
      y = (isAreaLoaded(dimension, mx, mz, mx, mz) ? groundAt(dimension, mx, mz) : site.y + 64) + partY;
      stands = sizeX > 2 && sizeZ > 2;
      if (stands) clear(dimension, x, y + 1, z, sizeX, sizeZ);
    } else y = partY; // Streets and farms follow the ground, so this is only how deep they go into it.
    site.h[i] = y;
  } else if (mode === "cave") {
    // The original digs a cave for these. What stands inside of an earlier part must not remove it.
    const { p: parts } = LAYOUTS[site.l][site.i];
    const inside = parts.slice(0, i).some((other) => part[1] < other[1] + other[4] && part[1] + sizeX > other[1] && part[3] < other[3] + other[5] && part[3] + sizeZ > other[3]);
    if (!inside) dimension.fillBlocks(new BlockVolume(at(x, y + 1, z), at(x + sizeX - 1, y + CAVE_HEIGHT, z + sizeZ - 1)), "minecraft:air");
    yield;
  }
  // Like the original, nothing is dug next to water or lava. It would run in and wash the rails away.
  if (mode === "mineshaft" && touchesLiquid(dimension, piece, x, y, z)) return;
  yield* placePiece(dimension, piece, x, y, z, mode === "mineshaft" ? "single" : "down");
  if (stands) {
    for (let dx = 0; dx < sizeX; dx++) for (let dz = 0; dz < sizeZ; dz++) fillDown(dimension, x + dx, y - 1, z + dz, resolve(DIRT), 24);
  }
}

const LIQUIDS = ["minecraft:water", "minecraft:flowing_water", "minecraft:lava", "minecraft:flowing_lava"];

/** Whether there is any liquid where a piece will be, or right next to it. */
function touchesLiquid(dimension, piece, x, y, z) {
  const { t = [], f = [] } = PIECES[piece], boxes = [];
  for (let i = 0; i < t.length; i += 7) boxes.push([t[i + 1], t[i + 2], t[i + 3], t[i + 1] + t[i + 4] - 1, t[i + 2] + t[i + 5] - 1, t[i + 3] + t[i + 6] - 1]);
  for (let i = 0; i < f.length; i += 7) boxes.push(f.slice(i, i + 6));
  if (boxes.length === 0) return false;
  const low = (axis) => Math.min(...boxes.map((box) => box[axis])) - 1, high = (axis) => Math.max(...boxes.map((box) => box[axis + 3])) + 1;
  const { min, max } = dimension.heightRange;
  const from = at(x + low(0), Math.max(y + low(1), min), z + low(2)), to = at(x + high(0), Math.min(y + high(1), max - 1), z + high(2));
  if (from.y > to.y) return false;
  return !dimension.getBlocks(new BlockVolume(from, to), { includeTypes: LIQUIDS }, true).getBlockLocationIterator().next().done;
}

/** What the roads of 1.10 to 1.13 were made of: bridges, on sand, and below that. */
const PATHS = {
  plains: ["oak_planks", "gravel", "cobblestone"],
  desert: ["cut_sandstone", "sandstone", "sandstone"],
  savanna: ["acacia_planks", "gravel", "acacia_log"],
  taiga: ["spruce_planks", "gravel", "cobblestone"],
};
const SANDS = new Set(["sand", "red_sand", "sandstone", "chiseled_sandstone", "cut_sandstone", "red_sandstone"].map((name) => `minecraft:${name}`));

/** Paths on grass, bridges over water, and gravel through sand. */
function placePath(dimension, [bridge, gravel, stone], x, z, sizeX, sizeZ) {
  for (let dx = 0; dx < sizeX; dx++) for (let dz = 0; dz < sizeZ; dz++) {
    const ground = Math.max(groundAt(dimension, x + dx, z + dz), SEA_LEVEL);
    const block = dimension.getBlock(at(x + dx, ground - 1, z + dz));
    if (!block) continue;
    if (block.isLiquid) block.setType(`minecraft:${bridge}`);
    else if (block.typeId === "minecraft:grass_block") {
      clearPlants(dimension, x + dx, ground, z + dz);
      if (block.above()?.isAir) block.setType("minecraft:grass_path");
    } else if (SANDS.has(block.typeId)) {
      block.setType(`minecraft:${gravel}`);
      block.below()?.setType(`minecraft:${stone}`);
    }
  }
}

/** Takes away trees and hills where a building will stand. */
function clear(dimension, x, y, z, sizeX, sizeZ) {
  const top = Math.min(y + 40, dimension.heightRange.max - 1);
  dimension.fillBlocks(new BlockVolume(at(x, y, z), at(x + sizeX - 1, top, z + sizeZ - 1)), "minecraft:air");
}
