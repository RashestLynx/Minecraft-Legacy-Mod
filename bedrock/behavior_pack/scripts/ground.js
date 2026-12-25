import { BlockPermutation, BlockVolume } from "@minecraft/server";

/** Plants, trees and other things on top of the ground that do not count as ground. */
const PLANTS = /air$|leaves|_log$|_wood$|_stem$|sapling|propagule|roots$|grass$|fern$|bush$|vine|vines|snow_layer|mushroom|flower|dandelion|poppy|orchid|allium|bluet|tulip|daisy|cornflower|lily|lilac|peony|petals|litter|bamboo|cactus|reeds|kelp|pumpkin|melon|bee_nest|cocoa|moss_carpet|hanging|coral(_fan.*)?$|sea_pickle|egg$|torch|carpet$|shrub|sprouts|light_block|fire$|chorus|lichen|cobweb|^minecraft:web$/;
const WATERY = /water$|lava$|kelp|seagrass|coral|sea_pickle/;
const SMALL = /grass$|fern$|bush$|sapling|flower|dandelion|poppy|orchid|allium|bluet|tulip|daisy|lily|lilac|peony|petals|litter|mushroom$|snow_layer/;
const OPEN = /air$|water$|lava$|grass$|fern$|snow_layer|bush$|kelp|vine|leaves|light_block|flower|dandelion|poppy|litter|petals|fire$|roots$|lichen/;

export const at = (x, y, z) => ({ x, y, z });
/** The bottom of a chunk's corner, for asking whether the chunk is there. */
export const isLoaded = (dimension, x, z) => dimension.isChunkLoaded({ x, y: 0, z });

/** Whether all chunks of a rectangle of blocks are loaded. */
export function isAreaLoaded(dimension, minX, minZ, maxX, maxZ) {
  for (let x = minX >> 4; x <= maxX >> 4; x++) for (let z = minZ >> 4; z <= maxZ >> 4; z++) if (!isLoaded(dimension, x * 16, z * 16)) return false;
  return true;
}

export const isOpen = (block) => !!block && OPEN.test(block.typeId);
export const isSolid = (block) => !!block && !block.isAir && !block.isLiquid && !OPEN.test(block.typeId);

/** The lowest free height above the ground and the water, or the bottom of the world where there is nothing. */
export function groundAt(dimension, x, z, throughWater = false) {
  // This already looks through water.
  let block = dimension.getTopmostBlock({ x, z });
  while (block && PLANTS.test(block.typeId)) block = block.below();
  let above = block?.above();
  if (!throughWater) while (above && WATERY.test(above.typeId)) above = above.above();
  return above ? above.y : dimension.heightRange.min;
}

/**
 * Fills a box, but only where one of these blocks is. The game skips 16x16x16 sections that never had a block when it
 * looks for air, so those need one for a moment first.
 */
export function fillOnly(dimension, from, to, block, includeTypes) {
  for (let x = from.x >> 4; x <= to.x >> 4; x++) {
    for (let y = from.y >> 4; y <= to.y >> 4; y++) {
      for (let z = from.z >> 4; z <= to.z >> 4; z++) {
        const pos = { x: Math.max(from.x, x * 16), y: Math.max(from.y, y * 16), z: Math.max(from.z, z * 16) };
        if (!dimension.getBlock(pos)?.isAir) continue;
        dimension.setBlockType(pos, "minecraft:stone");
        dimension.setBlockType(pos, "minecraft:air");
      }
    }
  }
  dimension.fillBlocks(new BlockVolume(from, to), block, { blockFilter: { includeTypes } });
}

/** Takes away flowers and grass without dropping them, before the ground below them is replaced. */
export function clearPlants(dimension, x, y, z) {
  for (const height of [y + 1, y]) {
    const block = dimension.getBlock({ x, y: height, z });
    if (block && !block.isAir && !block.isLiquid && !block.isWaterlogged && SMALL.test(block.typeId)) block.setType("minecraft:air");
  }
}

/** Fills a column from this height down to the ground. */
export function fillDown(dimension, x, y, z, permutation, limit = 64) {
  const bottom = Math.max(y - limit + 1, dimension.heightRange.min);
  let low = y;
  while (low >= bottom && isOpen(dimension.getBlock({ x, y: low, z }))) low--;
  if (low < y) dimension.fillBlocks(new BlockVolume({ x, y: low + 1, z }, { x, y, z }), permutation);
}

const permutations = new Map();

/** @param {[string, Record<string, any>]} block */
export function resolve([name, states]) {
  const key = name + JSON.stringify(states);
  if (!permutations.has(key)) permutations.set(key, BlockPermutation.resolve(name, states));
  return permutations.get(key);
}
