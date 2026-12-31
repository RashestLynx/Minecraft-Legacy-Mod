import { system, world } from "@minecraft/server";
import { DIMENSIONS, placeBookChunk } from "./books.js";
import { placeFeatures } from "./features.js";
import { isAreaLoaded } from "./ground.js";
import { inStoneWall } from "./stoneWall.js";
import { findParts, findPlacedParts } from "./structures.js";

/** How far around players to look, in chunks. Only chunks that are loaded can be changed. */
const RANGE = 12;
const MAX_WORK = 24;
const RETRY_TICKS = 60;
/** When to try again what failed. @type {Map<string, number>} */
const postponed = new Map();
const NATURAL = new Set(["minecraft:overworld", "minecraft:nether", "minecraft:the_end"]);

/** Remembers which chunks are finished: one bit for each, in a text for every 32x32 chunks. */
class Finished {
  static areas = new Map();

  static area(dimension, x, z) {
    const name = `legacystructures:c_${dimension.id.split(":")[1]}_${x >> 5}_${z >> 5}`;
    let digits = this.areas.get(name);
    if (!digits) {
      digits = [...String(world.getDynamicProperty(name) ?? "")];
      while (digits.length < 256) digits.push("0");
      this.areas.set(name, digits);
    }
    return { name, digits, index: (x & 31) * 32 + (z & 31) };
  }

  static has(dimension, x, z) {
    const { digits, index } = this.area(dimension, x, z);
    return (parseInt(digits[index >> 2], 16) >> (index & 3) & 1) === 1;
  }

  static add(dimension, x, z) {
    const { name, digits, index } = this.area(dimension, x, z);
    digits[index >> 2] = (parseInt(digits[index >> 2], 16) | 1 << (index & 3)).toString(16);
    world.setDynamicProperty(name, digits.join(""));
  }
}

/** Everything unfinished around a chunk, nearest first. */
export function findWork(dimension, chunkX, chunkZ, natural = true) {
  const seed = BigInt(world.seed);
  const work = findPlacedParts(dimension, chunkX, chunkZ, RANGE);
  const book = DIMENSIONS.includes(dimension.id);
  if (natural && NATURAL.has(dimension.id)) {
    const parts = findParts(dimension, seed, chunkX, chunkZ, RANGE);
    work.push(...dimension.id === "minecraft:overworld" ? parts.filter(({ box: [x, z] }) => !inStoneWall(x >> 4, z >> 4)) : parts);
  }
  if (natural && dimension.id !== "minecraft:nether" || book) {
    const range = book ? 6 : RANGE;
    for (let x = chunkX - range; x <= chunkX + range; x++) {
      for (let z = chunkZ - range; z <= chunkZ + range; z++) {
        if (Finished.has(dimension, x, z)) continue;
        const border = book ? 0 : 16;
        if (!isAreaLoaded(dimension, x * 16 - border, z * 16 - border, x * 16 + 15 + border, z * 16 + 15 + border)) continue;
        work.push({
          name: `${dimension.id} ${x} ${z}`,
          distance: (x - chunkX) ** 2 + (z - chunkZ) ** 2,
          run: () => book ? placeBookChunk(dimension, x, z) : placeFeatures(dimension, seed, x, z),
          finish: () => Finished.add(dimension, x, z),
        });
      }
    }
  }
  return work.filter(({ name }) => !(postponed.get(name) > system.currentTick)).sort((a, b) => a.distance - b.distance);
}

const overlap = (a, b) => a[0] <= b[2] && a[2] >= b[0] && a[1] <= b[3] && a[3] >= b[1];

export function* doWork(work) {
  const failed = [];
  for (const item of work) {
    // Later parts of a structure replace blocks of the earlier ones.
    if (item.group && failed.some(({ group, box }) => group === item.group && overlap(box, item.box))) continue;
    try {
      yield* item.run();
      item.finish();
      postponed.delete(item.name);
    } catch (error) {
      if (error?.name === "LocationInUnloadedChunkError" || /unloaded/i.test(String(error))) {
        // Chunks at the edge of the loaded area can not be changed yet. They stay unfinished, and are tried again later.
        failed.push(item);
        postponed.set(item.name, system.currentTick + RETRY_TICKS);
      } else {
        console.warn(`Legacy Structures: ${item.name} ${error} ${error?.stack ?? ""}`);
        item.finish();
      }
    }
    yield;
  }
}

export function startGenerating(isEnabled) {
  let busy = false;
  /** Where players were when there was nothing left to do. @type {Map<string, {place: string, tick: number}>} */
  const idle = new Map();
  system.runInterval(() => {
    if (busy) return;
    for (const player of world.getAllPlayers()) {
      const { dimension, location } = player;
      const chunkX = Math.floor(location.x / 16), chunkZ = Math.floor(location.z / 16);
      const place = `${dimension.id} ${chunkX} ${chunkZ}`, last = idle.get(player.id);
      // More chunks may load around a player who stands still, so look again now and then.
      if (last?.place === place && system.currentTick - last.tick < 40) continue;
      const work = findWork(dimension, chunkX, chunkZ, isEnabled());
      if (work.length === 0) {
        idle.set(player.id, { place, tick: system.currentTick });
        continue;
      }
      busy = true;
      // Look again soon, so that moving players get what is near them first.
      system.runJob(function* () {
        try {
          yield* doWork(work.slice(0, MAX_WORK));
        } finally {
          busy = false;
        }
      }());
      return;
    }
  }, 5);
}
