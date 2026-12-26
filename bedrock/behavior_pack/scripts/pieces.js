import { BlockVolume, system, world } from "@minecraft/server";
import { BLOCKS, PIECES } from "./data.js";
import { at, clearPlants, fillDown, groundAt, isOpen, resolve } from "./ground.js";

const FALLING = new Set(["minecraft:gravel", "minecraft:sand", "minecraft:red_sand", "minecraft:suspicious_gravel", "minecraft:suspicious_sand"]);
const SOIL = new Set(["minecraft:grass_block", "minecraft:dirt"]);
const isWater = (block) => block?.typeId === "minecraft:water" || block?.typeId === "minecraft:flowing_water";

/*
 * data.js has everything the generators of the Java version place:
 *   PIECES: t: structure files [number, x, y, z, size x, y, z]*   f: boxes of one block [from x, y, z, to x, y, z, block]*
 *           c: blocks that follow the ground [x, z, to x, to z, height, block]*   s: the same, for foundations
 *           b: the same, for the planks where a street crosses water   e: entities [type, x, y, z, more]*
 *   LAYOUTS: a: where the height is measured, b: the first box, p: parts [piece (-1: road), x, y, z, size x, size z, parent or x and z to measure at]*
 */

/** Places a piece with its corner at a position. */
export function* placePiece(dimension, index, x, y, z, foundations = "down") {
  const piece = PIECES[index];
  const { t = [], f = [], c = [], b, s = [], e = [] } = piece;
  const { min, max } = dimension.heightRange;
  // Foundations come first, because rooms are dug into some of them.
  if (foundations === "down") yield* eachColumn(s, (dx, dz, dy, block) => fillDown(dimension, x + dx, y + dy, z + dz, block));
  const floor = () => eachColumn(s, (dx, dz, dy, block) => {
    const pos = at(x + dx, y + dy, z + dz);
    let ground = dimension.getBlock(pos);
    if (isOpen(ground)) return dimension.setBlockPermutation(pos, block);
    // Gravel above a cave would fall as soon as something next to it changes, and take the rails along. The lowest one is replaced.
    while (ground && FALLING.has(ground.typeId)) {
      const below = ground.below();
      if (!below || isOpen(below)) return ground.setPermutation(block);
      ground = below;
    }
  });
  // Rails above a cave fall off if there is nothing below them yet. The piece may dig the floor out again, so it is checked once more later.
  if (foundations === "single") yield* floor();
  for (let i = 0; i < f.length; i += 7) {
    const low = Math.max(y + f[i + 1], min), high = Math.min(y + f[i + 4], max - 1);
    if (low <= high) dimension.fillBlocks(new BlockVolume(at(x + f[i], low, z + f[i + 2]), at(x + f[i + 3], high, z + f[i + 5])), resolve(BLOCKS[f[i + 6]]));
  }
  for (let i = 0; i < t.length; i += 7) {
    const bottom = y + t[i + 2];
    if (bottom >= min && bottom < max) world.structureManager.place(`legacystructures:p/${t[i]}`, dimension, at(x + t[i + 1], bottom, z + t[i + 3]));
    if (i % 28 === 21) yield;
  }
  if (foundations === "single") yield* floor();
  // Streets cross water on planks, and leave it alone next to those.
  const bridges = new Set();
  if (b) yield* eachColumn(b, (dx, dz, dy, block) => {
    const pos = at(x + dx, groundAt(dimension, x + dx, z + dz) + y + dy, z + dz);
    if (!isWater(dimension.getBlock(pos))) return;
    dimension.setBlockPermutation(pos, block);
    bridges.add(`${dx} ${dz}`);
  });
  yield* eachColumn(c, (dx, dz, dy, block) => {
    if (bridges.has(`${dx} ${dz}`)) return;
    const ground = groundAt(dimension, x + dx, z + dz);
    if (b && SOIL.has(block.type.id) && isWater(dimension.getBlock(at(x + dx, ground + y + dy, z + dz)))) return;
    if (y + dy < 0) clearPlants(dimension, x + dx, ground, z + dz);
    dimension.setBlockPermutation(at(x + dx, ground + y + dy, z + dz), block);
  });
  for (const [type, ex, ey, ez, more] of e) spawn(dimension, type, at(x + ex, y + ey, z + ez), more);
}

function* eachColumn(list, run) {
  let count = 0;
  for (let i = 0; i < list.length; i += 6) {
    const block = resolve(BLOCKS[list[i + 5]]);
    for (let x = list[i]; x <= list[i + 2]; x++) {
      for (let z = list[i + 1]; z <= list[i + 3]; z++) {
        run(x, z, list[i + 4], block);
        if (++count % 64 === 0) yield;
      }
    }
  }
}

function spawn(dimension, type, pos, { name, event, loot }) {
  const entity = dimension.spawnEntity(type, pos, { initialPersistence: true, ...event && { spawnEvent: event } });
  if (name) entity.nameTag = name;
  // Minecarts get their inventory a moment later.
  if (loot) system.runTimeout(() => entity.isValid && fillWithLoot(entity.getComponent("minecraft:inventory")?.container, loot), 2);
}

/** Puts loot in random slots. */
export function fillWithLoot(container, table, random = Math.random) {
  if (!container) return;
  const manager = world.getLootTableManager(), loot = manager.getLootTable(table);
  if (!loot) return;
  const free = Array.from({ length: container.size }, (_, i) => i);
  for (const stack of manager.generateLootFromTable(loot) ?? []) {
    if (free.length === 0) return;
    container.setItem(free.splice(Math.floor(random() * free.length), 1)[0], stack);
  }
}
