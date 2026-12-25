import { BlockPermutation, BlockVolume, ItemStack, system, world } from "@minecraft/server";
import { AIR, NETHERRACK, WALLS } from "./spire.js";

const CORE = "legacystructures:nether_reactor_core", PHASE = "legacystructures:phase", STORE = "legacystructures:reactors";
const READY = 0, ACTIVE = 1, FINISHED = 2;
const GLOWING = "minecraft:glowingobsidian", OBSIDIAN = "minecraft:obsidian", MOB = "minecraft:zombie_pigman";
/** When things appear, and at most how many items and zombified piglins. The first three waves always give all their items. */
const WAVES = [
  [200, 15, 2], [260, 15, 2], [400, 15, 2], [440, 35, 1], [500, 40, 1],
  [600, 32, 0], [680, 20, 0], [720, 24, 0], [760, 36, 0], [800, 20, 0],
];
const CERTAIN_WAVES = 3, MAX_MOBS = 3, END = 920;
const ITEMS = [
  ["red_mushroom", 1], ["brown_mushroom", 1], ["cactus", 1], ["quartz", 4], ["sugar_cane", 1], ["glowstone_dust", 3], ["pumpkin_seeds", 1], ["melon_seeds", 1],
];
/** Tick -> layer, block, whether the cross changes, whether the corners change. */
const LAYERS = new Map([
  [40, [-1, GLOWING, true, false]], [60, [0, GLOWING, false, true]], [80, [1, GLOWING, true, false]], [140, [-1, GLOWING, false, true]],
  [860, [1, OBSIDIAN, true, true]], [880, [0, OBSIDIAN, true, true]], [900, [-1, OBSIDIAN, true, true]],
]);

/** Running reactors, kept in the world so that they go on after it was closed. @type {{x: number, y: number, z: number, d: string, t: number}[] | undefined} */
let reactors;

const offset = (pos, x, y, z) => ({ x: pos.x + x, y: pos.y + y, z: pos.z + z });
const save = () => world.setDynamicProperty(STORE, reactors?.length ? JSON.stringify(reactors) : undefined);

export function registerReactor(registry) {
  registry.registerCustomComponent("legacystructures:nether_reactor", {
    onPlayerInteract({ block, player }) {
      if (block.permutation.getState(PHASE) !== READY) return;
      const message = tryStart(block.dimension, block.location);
      player?.onScreenDisplay.setActionBar({ translate: `tile.netherreactor.${message}` });
    },
  });
  world.afterEvents.worldLoad.subscribe(() => {
    reactors = JSON.parse(String(world.getDynamicProperty(STORE) ?? "[]"));
    system.runInterval(tickAll, 1);
  });
}

/** Bottom: a cross of cobblestone with gold in the corners. Middle: cobblestone pillars. Top: a cross of cobblestone. */
function isReactor(dimension, core) {
  for (let x = -1; x <= 1; x++) {
    for (let z = -1; z <= 1; z++) {
      const corner = x !== 0 && z !== 0, centre = x === 0 && z === 0;
      const is = (y, type) => dimension.getBlock(offset(core, x, y, z))?.typeId === `minecraft:${type}`;
      if (!is(-1, corner ? "gold_block" : "cobblestone")) return false;
      if (!centre && !is(0, corner ? "cobblestone" : "air")) return false;
      if (!is(1, corner ? "air" : "cobblestone")) return false;
    }
  }
  return true;
}

/** @returns the end of the name of the message to show */
export function tryStart(dimension, core) {
  if (!isReactor(dimension, core)) return "wrongPattern";
  if (core.y - 3 < dimension.heightRange.min) return "builtTooLow";
  if (core.y + 30 >= dimension.heightRange.max) return "builtTooHigh";
  dimension.setBlockPermutation(core, BlockPermutation.resolve(CORE, { [PHASE]: ACTIVE }));
  for (const [boxes, type] of [[NETHERRACK, "minecraft:netherrack"], [AIR, "minecraft:air"]]) {
    for (const [x, y, z, toX, toY, toZ] of boxes) {
      dimension.fillBlocks(new BlockVolume(offset(core, x, y, z), offset(core, toX, toY, toZ)), type);
    }
  }
  world.setTimeOfDay(13000);
  reactors?.push({ x: core.x, y: core.y, z: core.z, d: dimension.id, t: 0 });
  save();
  return "active";
}

function tickAll() {
  if (!reactors?.length) return;
  for (const reactor of [...reactors]) {
    const dimension = world.getDimension(reactor.d);
    // Wait while a part of the spire is not loaded.
    if ([-8, 8].some((x) => [-8, 8].some((z) => !dimension.isChunkLoaded(offset(reactor, x, 0, z))))) continue;
    if (dimension.getBlock(reactor)?.typeId !== CORE || tick(dimension, reactor)) {
      reactors.splice(reactors.indexOf(reactor), 1);
      save();
    }
  }
}

/** @returns whether the reaction is over */
function tick(dimension, reactor) {
  const time = ++reactor.t;
  const layer = LAYERS.get(time);
  if (layer) replaceLayer(dimension, reactor, ...layer);
  WAVES.forEach(([start, items, count], i) => {
    if (start !== time) return;
    const amount = i < CERTAIN_WAVES ? items : Math.floor(Math.random() * (items + 1));
    for (let n = 0; n < amount; n++) spawnItem(dimension, reactor);
    for (let n = 0; n < count && mobs(dimension, reactor).length < MAX_MOBS; n++) dimension.spawnEntity(MOB, randomSpot(reactor));
  });
  if (time % 10 === 0) {
    for (const mob of mobs(dimension, reactor)) {
      const near = dimension.getPlayers({ location: mob.location, maxDistance: 4, excludeGameModes: /** @type {any} */ (["Creative", "Spectator"]) });
      if (!mob.target && near.length > 0) mob.triggerEvent("minecraft:become_angry");
    }
  }
  if (time < END) {
    if (time % 20 === 0) save();
    return false;
  }
  for (let y = -1; y <= 1; y++) replaceLayer(dimension, reactor, y, OBSIDIAN, true, true);
  system.runJob(decay(dimension, { ...reactor }));
  dimension.setBlockPermutation(reactor, BlockPermutation.resolve(CORE, { [PHASE]: FINISHED }));
  return true;
}

function replaceLayer(dimension, core, y, type, cross, corners) {
  for (let x = -1; x <= 1; x++) {
    for (let z = -1; z <= 1; z++) {
      if (x === 0 && y === 0 && z === 0) continue;
      if (x !== 0 && z !== 0 ? corners : cross) dimension.setBlockType(offset(core, x, y, z), type);
    }
  }
}

/** After the reaction a quarter of the walls falls away. Floors and the ground stay. */
function* decay(dimension, core) {
  let count = 0;
  for (const [fromX, fromY, fromZ, toX, toY, toZ] of WALLS) {
    for (let x = fromX; x <= toX; x++) {
      for (let y = fromY; y <= toY; y++) {
        for (let z = fromZ; z <= toZ; z++) {
          if (Math.random() >= 0.25) continue;
          const block = dimension.isChunkLoaded(offset(core, x, y, z)) ? dimension.getBlock(offset(core, x, y, z)) : undefined;
          if (block) block.setType("minecraft:air");
          if (++count % 50 === 0) yield;
        }
      }
    }
  }
}

function mobs(dimension, core) {
  return dimension.getEntities({ type: MOB, location: offset(core, -7, -1, -7), volume: { x: 14, y: 3, z: 14 } });
}

/** Somewhere on the floor, three to seven blocks away. */
function randomSpot(core) {
  const distance = 3 + Math.random() * 4, angle = Math.random() * Math.PI * 2;
  return { x: core.x + 0.5 + Math.cos(angle) * distance, y: core.y - 1, z: core.z + 0.5 + Math.sin(angle) * distance };
}

function spawnItem(dimension, core) {
  const [type, amount] = ITEMS[Math.floor(Math.random() * ITEMS.length)];
  dimension.spawnItem(new ItemStack(`minecraft:${type}`, amount), randomSpot(core));
}
