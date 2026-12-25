import { BlockPermutation, system, world } from "@minecraft/server";
import { at, groundAt } from "./ground.js";
import { JavaRandom } from "./javaRandom.js";

/* Grows copper corridors out of a pod, step by step, the same way the 2023 April Fools' snapshot does it. */

const BLOCKS = ["waxed_copper", "waxed_exposed_copper", "waxed_weathered_copper", "waxed_oxidized_copper"];
const CUT_BLOCKS = ["waxed_cut_copper", "waxed_exposed_cut_copper", "waxed_weathered_cut_copper", "waxed_oxidized_cut_copper"];
/** Numbers are the values of facing_direction. */
const DIRECTIONS = { down: [0, -1, 0, 0], up: [0, 1, 0, 1], north: [0, 0, -1, 2], south: [0, 0, 1, 3], west: [-1, 0, 0, 4], east: [1, 0, 0, 5] };
const ALL = Object.keys(DIRECTIONS), SIDES = ["north", "south", "east", "west"];
const OPPOSITE = { down: "up", up: "down", north: "south", south: "north", west: "east", east: "west" };
const STAIRS = { east: 0, west: 1, south: 2, north: 3 };
const AXIS = { down: "y", up: "y", north: "z", south: "z", west: "x", east: "x" };
const SPLEAVES = "legacystructures:copper_spleaves";
const STEP_TICKS = 20, MAX_DEPTH = 20;

const move = (pos, direction, steps = 1) => {
  const [x, y, z] = DIRECTIONS[direction];
  return at(pos.x + x * steps, pos.y + y * steps, pos.z + z * steps);
};
const keyOf = ({ x, y, z }) => `${x},${y},${z}`;
const block = (name, states) => BlockPermutation.resolve(`minecraft:${name}`, states);

export function startLunarBases() {
  world.afterEvents.pressurePlatePush.subscribe(({ block: plate, source, dimension }) => {
    if (source?.typeId !== "minecraft:player" || plate.typeId !== "minecraft:light_weighted_pressure_plate") return;
    const dropper = plate.below();
    if (dropper?.typeId === "minecraft:dropper" && isPod(dropper)) launch(dimension, dropper.location);
  });
}

/** Whether the parts of a pod are around a dropper, so that other droppers are safe. */
export function isPod(dropper) {
  const is = (x, y, z, type) => dropper.offset({ x, y, z })?.typeId === `minecraft:${type}`;
  return is(1, 0, 0, "iron_bars") && is(-1, 0, 0, "iron_bars") && is(1, 1, 0, "end_rod") && is(-1, 1, 0, "lightning_rod");
}

export function launch(dimension, dropper) {
  const pos = move(dropper, "down");
  const set = (where, permutation) => tryTo(() => dimension.setBlockPermutation(where, permutation));
  dimension.setBlockType(dropper, "minecraft:air");
  dimension.playSound("random.explode", at(pos.x, pos.y + 50, pos.z), { volume: 4 });
  // The blocks fall down from above.
  system.runTimeout(() => {
    set(pos, block("raw_copper_block"));
    set(move(pos, "up"), block("raw_copper_block"));
    set(move(pos, "up", 2), block("waxed_copper"));
    for (const side of SIDES) {
      set(move(pos, side), block("raw_copper_block"));
      set(move(move(pos, "up"), side), block("waxed_cut_copper_stairs", { weirdo_direction: STAIRS[OPPOSITE[side]], upside_down_bit: false }));
    }
    dimension.playSound("random.anvil_land", pos, { pitch: 1.4 });
    const leg = block("polished_basalt", { pillar_axis: "y" }), chain = block("iron_chain", { pillar_axis: "y" });
    for (const [x, z] of [[1, -1], [-1, -1], [1, 1], [-1, 1]]) set(at(pos.x + x, pos.y, pos.z + z), leg);
    set(at(pos.x + 1, pos.y + 1, pos.z - 1), chain);
    set(at(pos.x - 1, pos.y + 1, pos.z + 1), chain);
  }, 100);
  system.runTimeout(() => {
    for (const side of SIDES) set(move(move(pos, "up", 2), side), block("lightning_rod", { facing_direction: DIRECTIONS[side][3] }));
    new LunarBase(dimension, move(pos, "up", 2), JavaRandom.forChunk(BigInt(world.seed), pos.x >> 4, pos.z >> 4)).begin();
  }, 200);
}

/** Parts of a base may reach into chunks that are not loaded. */
function tryTo(run) {
  try {
    return run();
  } catch {
    return undefined;
  }
}

class LunarBase {
  constructor(dimension, start, random) {
    this.dimension = dimension;
    this.start = start;
    this.random = random;
    /** @type {Map<string, any>} */
    this.corridors = new Map();
    this.tips = [];
  }

  begin() {
    this.growing = this.grow(this.start, 0, 0);
    system.runTimeout(() => this.continueGrowing(), STEP_TICKS);
  }

  continueGrowing() {
    if (this.growing.length === 0) return this.decorateAll();
    const next = [];
    for (const corridor of this.growing) {
      const branches = this.grow(corridor.to, corridor.depth, corridor.distance);
      next.push(...branches);
      if (branches.length === 0) this.tips.push(corridor.to);
      this.corridors.set(keyOf(corridor.to), corridor);
    }
    this.growing = next;
    system.runTimeout(() => this.continueGrowing(), STEP_TICKS);
  }

  grow(from, depth, distance) {
    if (depth > MAX_DEPTH || distance > 100) return [];
    const { random } = this, lengths = {}, directions = [];
    for (const direction of this.chooseDirections(depth)) {
      lengths[direction] = random.nextInt(direction === "up" ? 3 : 4) + 3;
      if (this.hasSpace(from, direction, lengths[direction])) directions.push(direction);
    }
    const shuffle = new JavaRandom(random.nextLong());
    for (let i = directions.length; i > 1; i--) {
      const j = shuffle.nextInt(i);
      [directions[i - 1], directions[j]] = [directions[j], directions[i - 1]];
    }
    const result = [];
    for (const direction of directions) {
      const length = lengths[direction];
      const blocks = [];
      for (let i = 1; i <= length; i++) blocks.push([move(from, direction, i), this.copper(distance + i, i === length || (random.next(32) | 0) === 1)]);
      system.runTimeout(() => {
        for (const [pos, permutation] of blocks) tryTo(() => this.dimension.setBlockPermutation(pos, permutation));
      }, STEP_TICKS - 1);
      result.push({ from, to: move(from, direction, length), length, depth: depth + 1, distance: distance + length, direction });
    }
    if (result.length > 0) this.dimension.playSound("beacon.activate", from, { volume: 0.3, pitch: 0.3 + 0.3 * random.nextFloat() });
    return result;
  }

  chooseDirections(depth) {
    const { random } = this, directions = [];
    if (random.nextFloat() < (depth < 4 ? 1 : 2 / (depth + 1))) directions.push("up");
    for (const side of SIDES) if (random.nextFloat() < Math.sin(depth * Math.PI / 20)) directions.push(side);
    if (random.nextFloat() < (depth - 10) / 5) directions.push("down");
    return directions;
  }

  isEmpty(pos) {
    return tryTo(() => this.dimension.getBlock(pos))?.isAir === true;
  }

  hasSpace(from, direction, length) {
    for (let i = 2; i <= length; i++) {
      const centre = move(from, direction, i);
      for (let x = -1; x <= 1; x++) for (let y = -1; y <= 1; y++) for (let z = -1; z <= 1; z++) if (!this.isEmpty(at(centre.x + x, centre.y + y, centre.z + z))) return false;
    }
    for (let i = 3; i <= length; i++) for (const side of ALL) if (!this.isEmpty(move(move(from, direction, i), side, 2))) return false;
    return true;
  }

  copper(distance, plain) {
    const age = distance + this.random.nextInt(20) - this.random.nextInt(20);
    return block((plain ? BLOCKS : CUT_BLOCKS)[age < 40 ? 0 : age < 60 ? 1 : age < 80 ? 2 : 3]);
  }

  decorateAll() {
    /** @type {Map<string, number>} */
    const levels = new Map();
    for (const tip of this.tips) {
      let corridor = this.corridors.get(keyOf(tip)), value = 4;
      levels.set(keyOf(corridor.to), 4);
      while (this.corridors.has(keyOf(corridor.from))) {
        corridor = this.corridors.get(keyOf(corridor.from));
        value--;
        const key = keyOf(corridor.to);
        levels.set(key, Math.min(levels.get(key) ?? value, value));
      }
    }
    for (const [key, value] of levels) {
      system.runTimeout(() => this.decorate(this.corridors.get(key), value), STEP_TICKS * (4 - value) + this.random.nextInt(STEP_TICKS) + 1);
    }
  }

  decorate(corridor, value) {
    const { random, dimension } = this;
    if (value < 0) {
      this.placeButtons(corridor);
      tryTo(() => dimension.playSound("dig.stone", corridor.to, { volume: 0.6, pitch: 0.6 + 0.2 * random.nextFloat() }));
      return;
    }
    tryTo(() => dimension.playSound("dig.copper", corridor.to, { volume: 0.6, pitch: 0.5 + 0.2 * random.nextFloat() }));
    for (let i = 0; i < value; i++) {
      const along = random.nextInt(corridor.length), side = this.perpendicular(corridor.direction);
      const others = ALL.filter((d) => AXIS[d] !== AXIS[corridor.direction] && AXIS[d] !== AXIS[side]);
      let pos = move(move(corridor.from, corridor.direction, along), side);
      for (let j = 0; j < value && this.isEmpty(pos); j++) {
        this.setIfEmpty(pos, BlockPermutation.resolve(SPLEAVES));
        const roll = random.nextInt(6);
        pos = move(pos, roll < 3 ? corridor.direction : roll === 3 ? side : others[roll - 4]);
      }
    }
    if (value === 4) this.placeTip(corridor);
  }

  placeTip(corridor) {
    const { random, dimension } = this;
    const pos = move(corridor.to, corridor.direction);
    if (!this.isEmpty(pos)) return;
    if (corridor.direction === "up") {
      const surface = groundAt(dimension, pos.x, pos.z) <= pos.y;
      world.structureManager.place(surface ? "legacystructures:moon_chest" : "legacystructures:moon_lab", dimension, pos);
    } else if (corridor.direction === "down") {
      const roll = random.nextInt(10);
      this.setIfEmpty(pos, roll === 0 ? block("end_rod", { facing_direction: 0 }) : roll < 3 ? block("soul_lantern", { hanging: true }) : block("iron_chain", { pillar_axis: "y" }));
    } else this.setIfEmpty(pos, BlockPermutation.resolve(SPLEAVES));
  }

  placeButtons(corridor) {
    const { random } = this;
    for (let i = 0; i < corridor.length; i++) {
      for (let n = random.nextInt(3); n < 2; n++) {
        const side = this.perpendicular(corridor.direction);
        this.setIfEmpty(move(move(corridor.from, corridor.direction, i), side), block("polished_blackstone_button", { facing_direction: DIRECTIONS[side][3], button_pressed_bit: false }));
      }
    }
  }

  perpendicular(direction) {
    const directions = ALL.filter((d) => AXIS[d] !== AXIS[direction]);
    return directions[this.random.nextInt(directions.length)];
  }

  setIfEmpty(pos, permutation) {
    if (this.isEmpty(pos)) tryTo(() => this.dimension.setBlockPermutation(pos, permutation));
  }
}
