import { BlockVolume } from "@minecraft/server";
import { at } from "./ground.js";

/**
 * The first Far Lands, of Infdev 20100227 to 20100325: past 33,554,432 blocks the terrain generator broke, and everything was stone up to
 * the build limit. Players can not get that far, so here it starts nearer.
 */
const START = 1048576 >> 4, TOP = 127;

export const inStoneWall = (chunkX, chunkZ) => chunkX >= START || chunkX < -START || chunkZ >= START || chunkZ < -START;

export function* placeStoneWall(dimension, chunkX, chunkZ) {
  const { min, max } = dimension.heightRange, minX = chunkX * 16, minZ = chunkZ * 16;
  const clear = () => {
    for (const entity of dimension.getEntities({ location: at(minX, min, minZ), volume: at(15, max - min, 15), excludeTypes: ["minecraft:player"] })) if (!entity.nameTag) entity.remove();
  };
  // Sand that is falling, animals and what they drop would end up on top.
  clear();
  // One fill can not be larger than 32768 blocks, which is 128 layers.
  const fill = (from, to, block, options) => dimension.fillBlocks(new BlockVolume(at(minX, from, minZ), at(minX + 15, to, minZ + 15)), block, options);
  // From the top down, so that no plant loses the ground below it and drops. Mountains come first.
  for (let y = TOP + 1; y < max; y += 128) fill(y, Math.min(y + 127, max - 1), "minecraft:air");
  fill(min + 133, TOP, "minecraft:stone");
  fill(min + 5, min + 132, "minecraft:stone");
  fill(min, min + 4, "minecraft:stone", { blockFilter: { excludeTypes: ["minecraft:bedrock"] } });
  // The obsidian walls went up its side.
  const strip = (from, to) => dimension.fillBlocks(new BlockVolume(from, to), "minecraft:obsidian", { blockFilter: { excludeTypes: ["minecraft:bedrock"] } });
  if (chunkX === 0) strip(at(0, min, minZ), at(0, TOP, minZ + 15));
  if (chunkZ === 0) strip(at(minX, min, 0), at(minX + 15, TOP, 0));
  yield;
  clear();
}
