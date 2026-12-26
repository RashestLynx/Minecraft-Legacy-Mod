import { BlockPermutation, BlockVolume, world } from "@minecraft/server";

/** The house of 28 January 2010, the version with the most in its chests. `pos` is where the player stands, on top of the floor. */
export function placeHouse(dimension, pos) {
  const at = (x, y, z) => ({ x: pos.x + x, y: pos.y + y, z: pos.z + z });
  dimension.fillBlocks(new BlockVolume(at(-3, -1, -3), at(3, 3, 3)), "minecraft:mossy_cobblestone");
  dimension.fillBlocks(new BlockVolume(at(-2, 0, -2), at(2, 2, 2)), "minecraft:air");
  dimension.fillBlocks(new BlockVolume(at(0, 0, -3), at(0, 1, -3)), "minecraft:air");
  dimension.setBlockPermutation(at(-2, 1, 0), BlockPermutation.resolve("minecraft:torch", { torch_facing_direction: "west" }));
  dimension.setBlockPermutation(at(2, 1, 0), BlockPermutation.resolve("minecraft:torch", { torch_facing_direction: "east" }));
  // The chests come from structure files, because scripts can not make stacks of 99.
  world.structureManager.place("legacystructures:block_chest", dimension, at(2, 0, -2));
  world.structureManager.place("legacystructures:tool_chest", dimension, at(-2, 0, -2));
  world.structureManager.place("legacystructures:tnt_chest", dimension, at(-1, 0, 2));
  world.structureManager.place("legacystructures:cloth_chest", dimension, at(2, 0, 1));
}
