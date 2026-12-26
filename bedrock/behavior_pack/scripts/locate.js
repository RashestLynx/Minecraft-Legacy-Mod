import { system, world } from "@minecraft/server";
import { isLoaded } from "./ground.js";
import { pyramidCentre, terrainOf } from "./features.js";
import { optionFor, RULES } from "./rules.js";
import { JavaRandom } from "./javaRandom.js";

/** Chunks to search in every direction. */
const RANGE = 400, STEP = 16;

/** Finds the nearest place where a structure is, going by the seed and the biomes. The ground there may still not fit. */
export function* locate(dimension, name, { x, z }, tell) {
  const seed = BigInt(world.seed);
  const chunkX = Math.floor(x / 16), chunkZ = Math.floor(z / 16);
  const found = (px, pz) => tell(`${name}: ${px} ~ ${pz} (${Math.round(Math.hypot(px - x, pz - z))} blocks away)`);
  if (name === "brick_pyramid") {
    const centres = [];
    for (let ax = Math.max((chunkX >> 6) - 1, 0); ax <= Math.max(chunkX >> 6, 0) + 1; ax++) {
      for (let az = Math.max((chunkZ >> 6) - 1, 0); az <= Math.max(chunkZ >> 6, 0) + 1; az++) centres.push(pyramidCentre(ax, az));
    }
    centres.sort((a, b) => Math.hypot(a.x - x, a.z - z) - Math.hypot(b.x - x, b.z - z));
    return found(centres[0].x, centres[0].z);
  }
  if (name === "monolith") {
    const terrain = terrainOf(seed), areaX = chunkX >> 5, areaZ = chunkZ >> 5;
    for (let ring = 0; ring <= 24; ring++) {
      for (const [dx, dz] of border(ring)) {
        for (const cell of yield* terrain.cellsIn(areaX + dx, areaZ + dz)) {
          const [cx, cz] = cell.split(",").map(Number);
          return found(cx * 4, cz * 4);
        }
      }
    }
    return tell("There is no monolith within 12000 blocks.");
  }
  const { rule, option } = optionFor(name), { starts, options, dimension: id, y = 64 } = RULES[rule];
  if (dimension.id !== id) return tell(`${name} is in another dimension.`);
  for (let ring = 0; ring * STEP <= RANGE; ring++) {
    const places = [];
    for (const [dx, dz] of border(ring)) {
      const [minX, minZ] = [chunkX + dx * STEP, chunkZ + dz * STEP];
      for (const [sx, sz] of starts(seed, minX, minZ, minX + STEP - 1, minZ + STEP - 1)) {
        if (isChosen(dimension, seed, options, option, sx, sz, y)) places.push([sx * 16 + 8, sz * 16 + 8]);
      }
      yield;
    }
    places.sort((a, b) => Math.hypot(a[0] - x, a[1] - z) - Math.hypot(b[0] - x, b[1] - z));
    for (const [px, pz] of places) if (y >= 0 || !option.biomes || (yield* isReally(dimension, { x: px, y, z: pz }, option.biomes))) return found(px, pz);
  }
  return tell(`There is no ${name} within ${RANGE * 16} blocks.`);
}

function isChosen(dimension, seed, options, wanted, chunkX, chunkZ, y) {
  const random = JavaRandom.forChunk(seed, chunkX, chunkZ), left = [...options];
  const fits = (option) => !option.biomes || [...option.biomes].some((biome) => isBiome(dimension, { x: chunkX * 16 + 8, y, z: chunkZ * 16 + 8 }, biome));
  if (wanted.biomes && !fits(wanted)) return false;
  if (dimension.id === "minecraft:the_end" && Math.hypot(chunkX, chunkZ) < 63) return false;
  while (left.length > 0) {
    let roll = left.length === 1 ? 0 : random.nextInt(left.reduce((sum, option) => sum + (option.weight ?? 1), 0));
    const [option] = left.splice(left.findIndex((o) => (roll -= o.weight ?? 1) < 0), 1);
    if (option === wanted) return true;
    if (fits(option)) return false;
  }
  return false;
}

/** 128 blocks is the smallest area the game searches. It finds the nearest place, so a biome that is here has no distance. */
function isBiome(dimension, pos, biome) {
  try {
    const at = dimension.calculateClosestBiomeFromSeed(pos, biome, { boundingSize: { x: 128, y: 128, z: 128 } });
    return !!at && Math.abs(at.x - pos.x) <= 8 && Math.abs(at.z - pos.z) <= 8;
  } catch {
    return false;
  }
}

/** Deep below the ground the game's guess ignores the height, so this loads the chunk for a moment to look at the biome there. */
function* isReally(dimension, pos, biomes) {
  const id = "legacystructures:locate", areas = world.tickingAreaManager, until = system.currentTick + 200;
  let own = false;
  try {
    if (!isLoaded(dimension, pos.x, pos.z)) {
      if (areas.hasTickingArea(id)) areas.removeTickingArea(id);
      own = true;
      areas.createTickingArea(id, { dimension, from: pos, to: pos }).catch(() => {});
      while (!isLoaded(dimension, pos.x, pos.z) && system.currentTick < until) yield;
    }
    return !isLoaded(dimension, pos.x, pos.z) || biomes.has(dimension.getBiome(pos).id);
  } catch {
    return true;
  } finally {
    if (own && areas.hasTickingArea(id)) areas.removeTickingArea(id);
  }
}

/** The squares at a distance around the middle. */
function* border(ring) {
  for (let x = -ring; x <= ring; x++) for (let z = -ring; z <= ring; z++) if (Math.max(Math.abs(x), Math.abs(z)) === ring) yield [x, z];
}
