import { BlockVolume, world } from "@minecraft/server";
import { LAYOUTS } from "./data.js";
import { at, clearPlants, fillDown, groundAt, isAreaLoaded, resolve } from "./ground.js";
import { placePiece } from "./pieces.js";
import { choose, optionFor, place, RULES } from "./rules.js";

/** The farthest a structure reaches from its start, in chunks. */
const REACH = 9;
const SEA_LEVEL = 63;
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
    } else y = 0;
    site.h[i] = y;
  }
  yield* placePiece(dimension, piece, x, y, z, mode === "mineshaft" ? "single" : "down");
  if (stands) {
    for (let dx = 0; dx < sizeX; dx++) for (let dz = 0; dz < sizeZ; dz++) fillDown(dimension, x + dx, y - 1, z + dz, resolve(DIRT), 24);
  }
}

/** Takes away trees and hills where a building will stand. */
function clear(dimension, x, y, z, sizeX, sizeZ) {
  const top = Math.min(y + 40, dimension.heightRange.max - 1);
  dimension.fillBlocks(new BlockVolume(at(x, y, z), at(x + sizeX - 1, top, z + sizeZ - 1)), "minecraft:air");
}
