import { LAYOUTS } from "./data.js";
import { groundAt, isLoaded, isSolid } from "./ground.js";
import { JavaRandom } from "./javaRandom.js";

/*
 * Where structures are, in the way the Java version decides it. Every rule has
 *   starts(seed, from x, from z, to x, to z): the chunks in an area that may have the structure
 *   options: the structures that share these places. An entry without a layout stands for one of the game's own.
 * and every option has
 *   biomes, and height(dimension, layout, x, z, random): the height for the layout, "wait" if a chunk is missing or undefined if it does not fit
 */

const SEA_LEVEL = 63;
const OVERWORLD = "minecraft:overworld", NETHER = "minecraft:nether", END = "minecraft:the_end";
const biomes = (names) => new Set(names.split(" ").map((name) => `minecraft:${name}`));
const PLAINS = biomes("plains sunflower_plains");
const DESERT = biomes("desert desert_hills desert_mutated");
const SNOW = biomes("cold_taiga cold_taiga_hills cold_taiga_mutated ice_plains ice_mountains snowy_slopes");
const SAVANNA = biomes("savanna"), TAIGA = biomes("taiga taiga_hills"), SNOWY_PLAINS = biomes("ice_plains");
const DEEP_DARK = biomes("deep_dark"), BASTIONS = biomes("hell crimson_forest warped_forest soulsand_valley");
const TRAILS = biomes("taiga taiga_hills cold_taiga cold_taiga_hills mega_taiga mega_taiga_hills redwood_taiga_mutated birch_forest_mutated jungle jungle_hills");
/** Where the first abandoned camps stood, by the names of the Java version. */
const CAMPS = { bamboo_jungle: "bamboo_jungle bamboo_jungle_hills", birch_forest: "birch_forest birch_forest_hills", cherry_grove: "cherry_grove", dappled_forest: "dappled_forest",
  flower_forest: "flower_forest", forest: "forest forest_hills", meadow: "meadow", old_growth_birch_forest: "birch_forest_mutated", old_growth_pine_taiga: "mega_taiga mega_taiga_hills",
  old_growth_spruce_taiga: "redwood_taiga_mutated", pale_garden: "pale_garden", savanna: "savanna", snowy_taiga: "cold_taiga cold_taiga_hills", sparse_jungle: "jungle_edge",
  swamp: "swampland", taiga: "taiga taiga_hills", windswept_forest: "extreme_hills_plus_trees", wooded_badlands: "mesa_plateau_stone" };
const MINE = biomes("plains sunflower_plains meadow savanna ice_plains taiga forest desert");

/** One place in every area of spacing x spacing chunks. */
function spread(spacing, separation, salt, triangular = false) {
  const range = spacing - separation;
  return function* (seed, minX, minZ, maxX, maxZ) {
    for (let areaX = Math.floor(minX / spacing); areaX <= Math.floor(maxX / spacing); areaX++) {
      for (let areaZ = Math.floor(minZ / spacing); areaZ <= Math.floor(maxZ / spacing); areaZ++) {
        const random = JavaRandom.forArea(seed, areaX, areaZ, salt);
        const next = () => triangular ? Math.floor((random.nextInt(range) + random.nextInt(range)) / 2) : random.nextInt(range);
        const x = areaX * spacing + next(), z = areaZ * spacing + next();
        if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) yield [x, z];
      }
    }
  };
}

const mineshafts = new Map();

/** Beta 1.8: 1 in 80 chunks, less often within 80 chunks of the middle of the world. */
function* betaMineshafts(seed, minX, minZ, maxX, maxZ) {
  for (let x = minX; x <= maxX; x++) {
    for (let z = minZ; z <= maxZ; z++) {
      const key = x * 2 ** 24 + z;
      let result = mineshafts.get(key);
      if (result === undefined) {
        const random = JavaRandom.forChunk(seed, x, z);
        random.next(32);
        result = random.nextInt(80) === 0 && random.nextInt(80) < Math.max(Math.abs(x), Math.abs(z));
        if (mineshafts.size > 50000) mineshafts.clear();
        mineshafts.set(key, result);
      }
      if (result) yield [x, z];
    }
  }
}

/** Beta 1.8: three in the whole world, 640 to 1152 blocks from its middle. */
function* betaStrongholds(seed, minX, minZ, maxX, maxZ) {
  const random = new JavaRandom(seed);
  let angle = random.nextDouble() * Math.PI * 2;
  for (let i = 0; i < 3; i++) {
    const distance = (1.25 + random.nextDouble()) * 32;
    const x = Math.round(Math.cos(angle) * distance), z = Math.round(Math.sin(angle) * distance);
    if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) yield [x, z];
    angle += Math.PI * 2 / 3;
  }
}

/** Beta 1.9 and 1.0: a third of all areas of 16x16 chunks. */
function* oldFortresses(seed, minX, minZ, maxX, maxZ) {
  for (let areaX = minX >> 4; areaX <= maxX >> 4; areaX++) {
    for (let areaZ = minZ >> 4; areaZ <= maxZ >> 4; areaZ++) {
      const random = new JavaRandom(BigInt.asIntN(64, BigInt(areaX ^ areaZ << 4) ^ seed));
      random.next(32);
      if (random.nextInt(3) !== 0) continue;
      const x = areaX * 16 + 4 + random.nextInt(8), z = areaZ * 16 + 4 + random.nextInt(8);
      if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) yield [x, z];
    }
  }
}

const inWorld = () => 0;
const onGround = (dimension, layout, x, z) => {
  const [ax, az] = [x + layout.a[0], z + layout.a[1]];
  return isLoaded(dimension, ax, az) ? groundAt(dimension, ax, az) - 64 : "wait";
};
const onLand = (dimension, layout, x, z) => {
  const y = onGround(dimension, layout, x, z);
  return y === "wait" || y + 64 >= SEA_LEVEL ? y : undefined;
};

/** The heights of the ground at several places, sorted, or undefined if a chunk is missing. */
function grounds(dimension, x, z, offsets) {
  if (!offsets.every(([dx, dz]) => isLoaded(dimension, x + dx, z + dz))) return undefined;
  return offsets.map(([dx, dz]) => groundAt(dimension, x + dx, z + dz)).sort((a, b) => a - b);
}

const grid = (from, to, step) => {
  const result = [];
  for (let x = from; x <= to; x += step) for (let z = from; z <= to; z += step) result.push([x, z]);
  return result;
};
const lowest = (dimension, layout, x, z) => {
  const heights = grounds(dimension, x, z, grid(0, 20, 5));
  return heights ? heights[0] - 64 : "wait";
};
const typical = (dimension, layout, x, z) => {
  const heights = grounds(dimension, x, z, grid(-24, 40, 16));
  return heights ? heights[heights.length >> 1] - 64 : "wait";
};
const inEnd = (dimension, layout, x, z) => {
  if (Math.hypot(x, z) < 1000) return undefined;
  const heights = grounds(dimension, x, z, grid(2, 12, 5));
  if (!heights) return "wait";
  return heights[0] < 60 ? undefined : heights[0] - 64;
};

/** Below an opening in the Nether, on something solid. */
const inNether = (dimension, layout, x, z, random) => {
  const [ax, az] = [x + layout.a[0], z + layout.a[1]];
  if (!isLoaded(dimension, ax, az)) return "wait";
  for (let y = 32 + random.nextInt(94); y > 32; y--) {
    if (dimension.getBlock({ x: ax, y, z: az })?.isAir && isSolid(dimension.getBlock({ x: ax, y: y - 1, z: az }))) return y - 1;
  }
  return undefined;
};

/** The colosseum has to be covered by the ground completely. */
const covered = (dimension, layout, x, z) => {
  const [ax, az] = [x + layout.a[0], z + layout.a[1]];
  for (const [dx, y, dz] of [[-18, 79, -18], [-18, 79, 18], [18, 79, -18], [18, 79, 18], [0, 33, 0]]) {
    if (!isLoaded(dimension, ax + dx, az + dz)) return "wait";
    // The original looks at the ground before caves are cut out.
    if (y > SEA_LEVEL ? groundAt(dimension, ax + dx, az + dz, true) <= y : !dimension.getBlock({ x: ax + dx, y, z: az + dz })) return undefined;
  }
  return 0;
};

/** The highest place at or below the wanted height where three of the four corners stand on something. */
const portatol = (placement) => (dimension, layout, x, z, random) => {
  const [minX, minY, minZ, maxX, maxY, maxZ] = layout.b;
  const corners = [[minX, minZ], [maxX, minZ], [minX, maxZ], [maxX, maxZ]].map(([dx, dz]) => [x + dx, z + dz]);
  if (![[layout.a[0] + x, layout.a[1] + z], ...corners].every(([cx, cz]) => isLoaded(dimension, cx, cz))) return "wait";
  const lowestY = dimension.heightRange.min + 15;
  const surface = groundAt(dimension, x + layout.a[0], z + layout.a[1], placement === "ocean") - 1;
  const top = surface - (maxY - minY + 1);
  let y = surface;
  if (placement === "buried") y = lowestY < top ? random.between(lowestY, top) : top;
  else if (placement === "mountain") y = 70 < top ? random.between(70, top) : top;
  else if (placement === "half_buried") y = top + random.between(2, 8);
  for (; y > lowestY; y--) {
    const standing = corners.filter(([cx, cz]) => {
      const block = dimension.getBlock({ x: cx, y, z: cz });
      return placement === "ocean" ? isSolid(block) : block && !block.isAir;
    });
    if (standing.length >= 3) break;
  }
  return y - minY;
};

/** @typedef {{layouts?: string, biomes?: Set<string>, height?: Function, weight?: number, mode?: string}} Option */
/** @type {Record<string, {dimension: string, starts: Function, options: Option[], y?: number}>} */
export const RULES = {
  old_village: { dimension: OVERWORLD, starts: spread(32, 8, 10387312), options: [
    { layouts: "old_village", biomes: PLAINS, height: onLand, mode: "old_village" },
    { layouts: "old_desert_village", biomes: DESERT, height: onLand, mode: "old_village" }] },
  village: { dimension: OVERWORLD, starts: spread(34, 8, 10387312), options: [
    { biomes: PLAINS }, { biomes: DESERT }, { biomes: SAVANNA }, { biomes: SNOWY_PLAINS }, { biomes: TAIGA },
    { layouts: "village_potato", biomes: new Set([...PLAINS, ...SAVANNA, ...TAIGA]), height: onGround, mode: "village" }] },
  surface_stronghold: { dimension: OVERWORLD, starts: betaStrongholds, options: [{ layouts: "surface_stronghold", height: typical }] },
  plank_mineshaft: { dimension: OVERWORLD, starts: betaMineshafts, options: [
    { layouts: "plank_mineshaft", height: inWorld, mode: "mineshaft" }, { layouts: "old_mineshaft", height: inWorld, mode: "mineshaft" }] },
  village_1_13: { dimension: OVERWORLD, starts: spread(34, 8, 10387113), options: [
    { layouts: "village_plains_1_13", biomes: PLAINS, height: onLand, mode: "old_village" }, { layouts: "village_desert_1_13", biomes: DESERT, height: onLand, mode: "old_village" },
    { layouts: "village_savanna_1_13", biomes: SAVANNA, height: onLand, mode: "old_village" }, { layouts: "village_taiga_1_13", biomes: TAIGA, height: onLand, mode: "old_village" }] },
  first_village: { dimension: OVERWORLD, starts: spread(34, 8, 48185001), options: [
    { layouts: "village_plains_18w48a", biomes: PLAINS, height: onGround, mode: "village" }, { layouts: "village_desert_18w50a", biomes: DESERT, height: onGround, mode: "village" },
    { layouts: "village_savanna_18w50a", biomes: SAVANNA, height: onGround, mode: "village" }, { layouts: "village_snowy_18w50a", biomes: SNOWY_PLAINS, height: onGround, mode: "village" },
    { layouts: "village_taiga_18w50a", biomes: TAIGA, height: onGround, mode: "village" }] },
  first_camp: { dimension: OVERWORLD, starts: spread(34, 8, 26300001), options: Object.entries(CAMPS).map(([name, where]) => (
    { layouts: `abandoned_camp_${name}_26_3_snapshot_2`, biomes: biomes(where), height: onLand, mode: "village" })) },
  first_ancient_city: { dimension: OVERWORLD, starts: spread(24, 8, 22130013), y: -45, options: [{ layouts: "ancient_city_22w13a", biomes: DEEP_DARK, height: inWorld, mode: "cave" }] },
  warden_arena: { dimension: OVERWORLD, starts: spread(32, 8, 25140014), y: -45, options: [{ layouts: "warden_arena", biomes: DEEP_DARK, height: inWorld, mode: "cave" }] },
  old_trail_ruins: { dimension: OVERWORLD, starts: spread(34, 8, 23120012), options: [{ layouts: "trail_ruins_23w12a", biomes: TRAILS, height: onGround }] },
  old_trial_chambers: { dimension: OVERWORLD, starts: spread(34, 12, 23450045), options: [
    { layouts: "trial_chambers_23w45a", height: inWorld }, { layouts: "trial_chambers_1_20_6", height: inWorld }, { layouts: "trial_chambers_1_21_1", height: inWorld }] },
  first_bastion: { dimension: NETHER, starts: spread(30, 4, 20160016), y: 64, options: [
    { layouts: "bastion_units_20w16a", biomes: BASTIONS, height: inWorld }, { layouts: "bastion_hoglin_stable_20w16a", biomes: BASTIONS, height: inWorld },
    { layouts: "bastion_treasure_20w16a", biomes: BASTIONS, height: inWorld }, { layouts: "bastion_bridge_20w16a", biomes: BASTIONS, height: inWorld }] },
  old_nether_fossil: { dimension: NETHER, starts: spread(6, 3, 20060006), y: 64, options: [{ layouts: "nether_fossil_20w06a", biomes: biomes("soulsand_valley"), height: inNether }] },
  desert_pyramid: { dimension: OVERWORLD, starts: spread(32, 8, 14357617), options: [
    { biomes: DESERT }, { layouts: "wool_desert_pyramid", biomes: DESERT, height: lowest }] },
  igloo: { dimension: OVERWORLD, starts: spread(32, 8, 14357617), options: [
    { layouts: "igloo_arrows", biomes: SNOW, height: onGround }, { layouts: "igloo_dashes", biomes: SNOW, height: onGround }] },
  small_portal_statue: { dimension: OVERWORLD, starts: spread(12, 4, 20220330), y: -32, options: [
    { layouts: "small_portal_statue", biomes: biomes("deep_dark"), height: inWorld }] },
  colosseum: { dimension: OVERWORLD, starts: spread(24, 5, 123456789), options: [{ layouts: "colosseum", height: covered }] },
  ruined_portatol: { dimension: OVERWORLD, starts: spread(28, 8, 31415926), options: [
    { layouts: "portatol_buried", weight: 1, height: portatol("buried") }, { layouts: "portatol_surface", weight: 3, height: portatol("surface") },
    { layouts: "portatol_half_buried", weight: 1, height: portatol("half_buried") }, { layouts: "portatol_ocean", weight: 1, height: portatol("ocean") },
    { layouts: "portatol_mountain", weight: 2, height: portatol("mountain") }] },
  mine: { dimension: OVERWORLD, starts: spread(56, 20, 20250401), options: [
    { layouts: "mine_exit", biomes: MINE, height: onGround }, { layouts: "mine_start", biomes: MINE, height: onGround }] },
  early_fortress: { dimension: NETHER, starts: oldFortresses, options: [{ layouts: "early_fortress", height: inWorld }] },
  end_city: { dimension: END, starts: spread(20, 11, 10387313, true), options: [
    { height: inEnd }, { layouts: "end_city_beacon", height: inEnd }, { layouts: "end_city_pumpkin", height: inEnd }, { layouts: "end_city_hopper", height: inEnd }] },
};

// One version of the add-on comes without the structures from Mojang's own files.
for (const [name, rule] of Object.entries(RULES)) {
  rule.options = rule.options.filter(({ layouts }) => !layouts || LAYOUTS[layouts]);
  if (!rule.options.some(({ layouts }) => layouts)) delete RULES[name];
}

/**
 * Decides what stands at a start.
 * @returns {{layouts: string, index: number, y: number} | "wait" | undefined}
 */
export function choose(rule, dimension, seed, chunkX, chunkZ) {
  const x = chunkX * 16, z = chunkZ * 16;
  const [only, ...others] = RULES[rule].options;
  // The ground and the biome make no difference for these.
  if (others.length === 0 && !only.biomes && only.height === inWorld) return place(only, dimension, x, z, JavaRandom.forChunk(seed, chunkX, chunkZ));
  if (!isLoaded(dimension, x, z)) return "wait";
  const { options, y: biomeY } = RULES[rule];
  const random = JavaRandom.forChunk(seed, chunkX, chunkZ);
  const biomeAt = biomeY ?? Math.min(Math.max(groundAt(dimension, x + 8, z + 8), 0), 300);
  const biome = dimension.getBiome({ x: x + 8, y: biomeAt, z: z + 8 }).id;
  const left = [...options];
  while (left.length > 0) {
    let roll = left.length === 1 ? 0 : random.nextInt(left.reduce((sum, option) => sum + (option.weight ?? 1), 0));
    const at = left.findIndex((option) => (roll -= option.weight ?? 1) < 0);
    const [option] = left.splice(at, 1);
    if (option.biomes && !option.biomes.has(biome)) continue;
    if (!option.layouts) return undefined;
    const plan = place(option, dimension, x, z, JavaRandom.forChunk(seed, chunkX, chunkZ));
    if (plan) return plan;
  }
  return undefined;
}

export function place(option, dimension, x, z, random) {
  const index = random.nextInt(LAYOUTS[option.layouts].length);
  const y = option.height(dimension, LAYOUTS[option.layouts][index], x, z, random);
  if (y === "wait") return y;
  return y === undefined ? undefined : { layouts: option.layouts, index, y };
}

export function optionFor(layouts) {
  for (const [rule, { options }] of Object.entries(RULES)) {
    const option = options.find((o) => o.layouts === layouts);
    if (option) return { rule, option };
  }
  return undefined;
}
