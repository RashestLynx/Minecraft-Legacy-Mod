import { BlockPermutation, BlockVolume, EntityItemComponent, GameMode, system, world } from "@minecraft/server";
import { LAST_PAGE, LAYOUTS, LIBRARY } from "./data.js";
import { at, fillOnly, groundAt, isLoaded } from "./ground.js";
import { JavaRandom } from "./javaRandom.js";
import { placePiece } from "./pieces.js";

/* The Easter egg dimensions of the 2020 April Fools' snapshot, and the portals that lead there. */

const ID = "legacystructures:", PORTAL = `${ID}neither_portal`, ANT = `${ID}ant`;
const OVERWORLD = "minecraft:overworld";
/**
 * Where the way back stands, and where players arrive.
 * floor: the height of the ground and its block. period: after how many chunks everything repeats. first: the chunk with the first part of the plan.
 * @type {Record<string, {frame: number[], arrival: number[], turned?: number, platform?: boolean, floor?: [number, number, string], period?: number}>}
 */
const PLACES = {
  library: { frame: [10, 32, 14], arrival: [12, 33, 13.5] },
  nothing: { frame: [0, 64, 0], arrival: [2, 65, 2.5], platform: true },
  ant: { frame: [48, 0, -48], arrival: [50, 1, -46] },
  last_page: { frame: [-2, 0, 112], arrival: [0, 1, 110], turned: 180 },
  perfection: { frame: [3, 63, 5], arrival: [5, 64, 7.5], floor: [0, 63, "stone"], period: 5 },
  bridges: { frame: [6, 130, 7], arrival: [8, 131, 9.5] },
  terminal: { frame: [-8, 15, 5], arrival: [-6, 16, 7.5], floor: [0, 15, "black_concrete"] },
  isolation: { frame: [-6, 63, 5], arrival: [-4, 64, 7.5], floor: [0, 63, "dirt"] },
  llama: { frame: [14, 64, 12], arrival: [11.5, 65.1, 13.5], floor: [0, 255, "bedrock"], period: 1 },
  missing: { frame: [-2, 64, 2], arrival: [0.5, 65, 0.5], turned: 180 },
  content: { frame: [8, 68, 15], arrival: [10, 69, 17.5], platform: true, period: 32 },
  hub: { frame: [-20, 33, 8], arrival: [-18, 34, 10.5] },
};
// One version of the add-on comes without the structures from Mojang's own files.
for (const name of ["perfection", "bridges", "terminal", "isolation", "llama", "missing", "content", "hub"]) if (!LAYOUTS[name]) delete PLACES[name];
const NAMES = Object.keys(PLACES);
export const DIMENSIONS = NAMES.map((name) => ID + name);
/** Where the snapshot hid the only thing in Nothing: far away, in the chunk (31415, 92653). */
const NOTHING_SIGN = [31415, 100, 92653];
const BOOKS = new Set(["minecraft:writable_book", "minecraft:written_book"]);
const SIDES = [[0, 1, 0], [0, -1, 0], [1, 0, 0], [-1, 0, 0], [0, 0, 1], [0, 0, -1]];

export function registerDimensions(registry) {
  for (const id of DIMENSIONS) registry.registerCustomDimension(id);
}

export function* placeBookChunk(dimension, chunkX, chunkZ) {
  const x = chunkX * 16, z = chunkZ * 16;
  // The frame of the way back may be there already.
  const floor = (block) => fillOnly(dimension, at(x, 0, z), at(x + 15, 0, z + 15), block, ["minecraft:air"]);
  switch (dimension.id.slice(ID.length)) {
    case "library":
      for (let y = 0; y < 256; y += 16) {
        yield* placePiece(dimension, LIBRARY, x, y, z);
        yield;
      }
      break;
    case "nothing":
      if (chunkX === NOTHING_SIGN[0] && chunkZ === NOTHING_SIGN[2]) {
        dimension.setBlockType(at(x, NOTHING_SIGN[1] - 1, z), "minecraft:stone");
        placeSign(dimension, at(x, NOTHING_SIGN[1], z), "Ha! I lied!\nThis isn't\nnothing!");
      }
      break;
    case "ant":
      floor("minecraft:white_concrete");
      if (chunkX === 0 && chunkZ === 0) {
        placeSign(dimension, at(0, 3, 0), "\nPATIENCE");
        system.runTimeout(() => isLoaded(dimension, 0, 0) && dimension.setBlockType(at(0, 1, 0), ANT), 100);
      }
      break;
    case "last_page":
      floor("minecraft:black_concrete");
      if (chunkZ === 0) placePage(dimension, x);
      break;
    default:
      yield* placePlan(dimension, chunkX, chunkZ);
  }
  // A frame can stand on the border of two chunks.
  const place = PLACES[dimension.id.slice(ID.length)];
  if (Math.abs((place.frame[0] >> 4) - chunkX) <= 1 && place.frame[2] >> 4 === chunkZ) buildReturn(dimension);
}

/** The worlds of the snapshot that were made of single buildings, exactly as its code put them there. */
function* placePlan(dimension, chunkX, chunkZ) {
  const name = dimension.id.slice(ID.length), { floor, period } = PLACES[name];
  if (floor) {
    const [bottom, top, block] = floor;
    for (let y = bottom; y <= top; y += 64) {
      fillOnly(dimension, at(chunkX * 16, y, chunkZ * 16), at(chunkX * 16 + 15, Math.min(y + 63, top), chunkZ * 16 + 15), `minecraft:${block}`, ["minecraft:air"]);
      yield;
    }
  }
  const wrap = (value) => period ? (value % period + period) % period : value;
  const place = function* (plan, x, z) {
    for (const [piece, px, , pz] of LAYOUTS[plan][0].p) if (px >> 4 === x && pz >> 4 === z) yield* placePiece(dimension, piece, chunkX * 16, 0, chunkZ * 16);
  };
  if (name === "bridges") {
    yield* place(name, 0, 0);
    // Whether there is a bridge between two towers depends on the seed and the side they share.
    for (const [side, dx, dz] of /** @type {[string, number, number][]} */ ([["north", 0, -1], ["south", 0, 1], ["west", -1, 0], ["east", 1, 0]])) {
      if (JavaRandom.forChunk(BigInt(world.seed), chunkX * 2 + dx, chunkZ * 2 + dz).next(1) !== 0) yield* place(`bridges_${side}`, 0, 0);
    }
  } else if (name === "hub" && chunkX < -5) {
    // The corridor to the west never ends.
    if (Math.abs(chunkZ) <= 1) yield* place(name, -5, chunkZ);
  } else yield* place(name, wrap(chunkX), wrap(chunkZ));
}

function placeSign(dimension, pos, text) {
  dimension.setBlockPermutation(pos, BlockPermutation.resolve("minecraft:standing_sign", { ground_sign_direction: 0 }));
  dimension.getBlock(pos)?.getComponent("minecraft:sign")?.setText(text);
}

/** Something readable, built from blocks. The snapshot's own last page was encrypted, so this one is not the original. */
function placePage(dimension, x) {
  const width = Math.max(...LAST_PAGE.map((row) => row.length));
  for (let dx = 0; dx < 16; dx++) {
    const column = x + dx + Math.floor(width / 2);
    if (column < 0 || column >= width) continue;
    LAST_PAGE.forEach((text, row) => {
      dimension.setBlockType(at(x + dx, LAST_PAGE.length - row, 0), text[column] === "#" ? "minecraft:black_concrete" : "minecraft:white_concrete");
    });
  }
}

/** Builds the portal back if it is not there. @returns whether it is there now */
function buildReturn(dimension) {
  const name = dimension.id.slice(ID.length), [x, y, z] = PLACES[name].frame;
  if (!isLoaded(dimension, x, z) || !isLoaded(dimension, x + 3, z)) return false;
  if (dimension.getBlock(at(x + 1, y + 1, z))?.typeId === PORTAL) return true;
  // The snapshot's room for the llama has a portal of its own.
  if (name === "llama") return dimension.getBlock(at(x, y + 1, z + 1))?.typeId === PORTAL;
  if (PLACES[name].platform) dimension.fillBlocks(new BlockVolume(at(x, y, z), at(x + 3, y, z + 3)), "minecraft:obsidian");
  dimension.fillBlocks(new BlockVolume(at(x, y, z), at(x + 3, y + 4, z)), "minecraft:obsidian");
  dimension.fillBlocks(new BlockVolume(at(x + 1, y + 1, z), at(x + 2, y + 3, z)), BlockPermutation.resolve(PORTAL, { [`${ID}axis`]: "x", [`${ID}destination`]: "overworld" }));
  return true;
}

/** Books that name a place lead there. As in the snapshot, any other book leads somewhere too. */
export function destinationOf(text) {
  if (text.includes("library")) return "library";
  if (text.includes("nothing")) return "nothing";
  if (text.includes("last page")) return "last_page";
  if (/\bants?\b/.test(text)) return "ant";
  // The names of the snapshot's own worlds, and "hub" for the place between the mines.
  for (const name of NAMES.slice(4)) if (new RegExp(`\\b${name}\\b`).test(text)) return name;
  let hash = 0;
  for (const c of text.trim()) hash = hash * 31 + c.charCodeAt(0) | 0;
  return NAMES[(hash % NAMES.length + NAMES.length) % NAMES.length];
}

/** Changes the Nether portal at a block. @returns whether there was one */
export function changePortal(dimension, start, text) {
  const first = dimension.getBlock(start);
  if (first?.typeId !== "minecraft:portal") return false;
  const found = [first], seen = new Set([`${first.x},${first.y},${first.z}`]);
  for (const block of found) {
    for (const [x, y, z] of SIDES) {
      const next = block.offset({ x, y, z }), key = next && `${next.x},${next.y},${next.z}`;
      if (next?.typeId !== "minecraft:portal" || seen.has(key)) continue;
      seen.add(key);
      found.push(next);
    }
  }
  const axis = new Set(found.map((block) => block.x)).size > 1 ? "x" : "z";
  const permutation = BlockPermutation.resolve(PORTAL, { [`${ID}axis`]: axis, [`${ID}destination`]: destinationOf(text) });
  // Portal blocks disappear when something next to them changes, so remember where they were.
  for (const { x, y, z } of found.map((block) => block.location)) dimension.setBlockPermutation({ x, y, z }, permutation);
  dimension.playSound("block.end_portal_frame.fill", start);
  return true;
}

export function startBooks() {
  world.afterEvents.entitySpawn.subscribe(({ entity }) => {
    if (!entity.isValid || entity.typeId !== "minecraft:item") return;
    const stack = /** @type {EntityItemComponent | undefined} */ (entity.getComponent("minecraft:item"))?.itemStack;
    if (!stack || !BOOKS.has(stack.typeId)) return;
    const book = stack.getComponent("minecraft:book");
    const text = `${book?.title ?? ""} ${(book?.contents ?? []).join(" ")}`.toLowerCase();
    let ticks = 0;
    const watch = system.runInterval(() => {
      if (!entity.isValid || ++ticks > 200) return system.clearRun(watch);
      const { dimension, location } = entity;
      const pos = at(Math.floor(location.x), Math.floor(location.y), Math.floor(location.z));
      if (!isLoaded(dimension, pos.x, pos.z) || !changePortal(dimension, pos, text)) return;
      system.clearRun(watch);
      entity.remove();
    }, 1);
  });

  /** How long players have been standing in a portal. @type {Map<string, number>} */
  const inside = new Map();
  system.runInterval(() => {
    for (const player of world.getAllPlayers()) {
      const { location, dimension } = player;
      if (location.y < dimension.heightRange.min || location.y >= dimension.heightRange.max || !isLoaded(dimension, location.x, location.z)) continue;
      // At some heights the game puts the feet a tiny bit below the floor.
      const block = dimension.getBlock({ ...location, y: location.y + 0.01 });
      if (block?.typeId !== PORTAL) {
        inside.delete(player.id);
        continue;
      }
      const ticks = (inside.get(player.id) ?? 0) + 5;
      inside.set(player.id, ticks);
      if (ticks < 80 && player.getGameMode() !== GameMode.Creative) continue;
      inside.delete(player.id);
      travel(player, String(block.permutation.getState(/** @type {any} */ (`${ID}destination`))));
    }
  }, 5);
}

export function travel(player, destination) {
  player.playSound("portal.travel");
  if (destination === "overworld") {
    const overworld = world.getDimension(OVERWORLD), spawn = player.getSpawnPoint();
    if (spawn) return player.teleport(spawn, { dimension: spawn.dimension });
    const { x, z } = world.getDefaultSpawnLocation();
    return arrive(player, overworld, () => isLoaded(overworld, x, z), at(x + 0.5, 200, z + 0.5), () => at(x + 0.5, groundAt(overworld, x, z), z + 0.5));
  }
  const { arrival: [x, y, z], turned } = PLACES[destination], dimension = world.getDimension(ID + destination);
  // The way back can stand before the floor does, and most of these places have nothing below the floor.
  const isReady = () => buildReturn(dimension) && dimension.getBlock(at(Math.floor(x), y - 1, Math.floor(z)))?.isAir === false;
  return arrive(player, dimension, isReady, at(x, y, z), () => at(x, y, z), turned);
}

/** Holds a player at a place until the ground there exists. */
function arrive(player, dimension, isReady, first, final, turned = 0) {
  player.teleport(first, { dimension, rotation: { x: 0, y: turned } });
  let ticks = 0;
  const wait = system.runInterval(() => {
    if (!player.isValid || ++ticks > 600) return system.clearRun(wait);
    if (player.dimension.id !== dimension.id) return;
    const ready = isReady();
    player.teleport(ready ? final() : first, { dimension, rotation: { x: 0, y: turned } });
    if (ready) system.clearRun(wait);
  }, 2);
}

/** A portal block disappears when its frame is broken. */
export const portalComponent = {
  onNeighborChanged({ block }) {
    const axis = block.permutation.getState(/** @type {any} */ (`${ID}axis`));
    for (const [x, y, z] of SIDES) {
      if (axis === "x" ? z !== 0 : x !== 0) continue;
      const next = block.offset({ x, y, z });
      if (next && next.typeId !== PORTAL && next.typeId !== "minecraft:obsidian" && next.typeId !== "minecraft:portal") return block.setType("minecraft:air");
    }
  },
};

const TURNS = ["north", "east", "south", "west"];
const STEPS = { north: [0, -1], east: [1, 0], south: [0, 1], west: [-1, 0] };

/** Langton's ant. On white it turns right, on black it turns left, and it flips the colour of every block it leaves. */
export const antComponent = {
  onTick({ block, dimension }) {
    const ground = block.below();
    const white = ground?.typeId === "minecraft:white_concrete";
    if (!ground || !white && ground.typeId !== "minecraft:black_concrete") return;
    const facing = String(block.permutation.getState("minecraft:cardinal_direction"));
    const turned = TURNS[(TURNS.indexOf(facing) + (white ? 1 : 3)) % 4], [x, z] = STEPS[turned];
    const { location } = block;
    if (!isLoaded(dimension, location.x + x, location.z + z)) return;
    const next = block.offset({ x, y: 0, z });
    if (!next?.isAir) return;
    ground.setType(white ? "minecraft:black_concrete" : "minecraft:white_concrete");
    next.setPermutation(block.permutation.withState("minecraft:cardinal_direction", turned));
    block.setType("minecraft:air");
  },
};
