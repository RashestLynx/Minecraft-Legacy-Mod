import { BlockVolume } from "@minecraft/server";
import { JavaRandom } from "./javaRandom.js";

/*
 * The terrain generator of Infdev 20100618. Where its "scale" noise drops far enough the ground is pushed up to the top of
 * the world, which made the monoliths. This gives the same ones as that version, for the seed of this world.
 */
const HEIGHT = 128, SEA_LEVEL = 64;
const NX = 5, NY = 17, NZ = 5;
/** Chunks along the side of a search area. */
const AREA = 32, CELLS = AREA * 4, STEP = 16;
const SCALE_LIMIT = -512;
/** The scale noise changes slowly. Nothing within one step of a point above this can be below the limit. */
const COARSE_LIMIT = -350;

const lerp = (t, a, b) => a + t * (b - a);
const fade = (t) => t * t * t * (t * (t * 6 - 15) + 10);

function grad(hash, x, y, z) {
  const h = hash & 15;
  const a = h < 8 ? x : y, b = h < 4 ? y : h !== 12 && h !== 14 ? z : x;
  return ((h & 1) === 0 ? a : -a) + ((h & 2) === 0 ? b : -b);
}

class Perlin {
  constructor(random) {
    this.x = random.nextDouble() * 256;
    this.y = random.nextDouble() * 256;
    this.z = random.nextDouble() * 256;
    const p = this.p = new Int32Array(512);
    for (let i = 0; i < 256; i++) p[i] = i;
    for (let i = 0; i < 256; i++) {
      const j = random.nextInt(256 - i) + i;
      [p[i], p[j]] = [p[j], p[i]];
      p[i + 256] = p[i];
    }
  }

  add(out, x, y, z, nx, ny, nz, sx, sy, sz, frequency) {
    const { p } = this, weight = 1 / frequency;
    let i = 0, lastY = -1, g00 = 0, g01 = 0, g10 = 0, g11 = 0;
    for (let ix = 0; ix < nx; ix++) {
      let px = (x + ix) * sx + this.x;
      const fx = Math.floor(px), bx = fx & 255;
      px -= fx;
      const u = fade(px);
      for (let iz = 0; iz < nz; iz++) {
        let pz = (z + iz) * sz + this.z;
        const fz = Math.floor(pz), bz = fz & 255;
        pz -= fz;
        const w = fade(pz);
        for (let iy = 0; iy < ny; iy++) {
          let py = (y + iy) * sy + this.y;
          const fy = Math.floor(py), by = fy & 255;
          py -= fy;
          // The original only looks up new gradients when the cell changes. That changes the result, so it has to be kept.
          if (iy === 0 || by !== lastY) {
            lastY = by;
            const a = p[bx] + by, b = p[bx + 1] + by;
            const aa = p[a] + bz, ab = p[a + 1] + bz, ba = p[b] + bz, bb = p[b + 1] + bz;
            g00 = lerp(u, grad(p[aa], px, py, pz), grad(p[ba], px - 1, py, pz));
            g01 = lerp(u, grad(p[ab], px, py - 1, pz), grad(p[bb], px - 1, py - 1, pz));
            g10 = lerp(u, grad(p[aa + 1], px, py, pz - 1), grad(p[ba + 1], px - 1, py, pz - 1));
            g11 = lerp(u, grad(p[ab + 1], px, py - 1, pz - 1), grad(p[bb + 1], px - 1, py - 1, pz - 1));
          }
          const v = fade(py);
          out[i++] += lerp(w, lerp(v, g00, g01), lerp(v, g10, g11)) * weight;
        }
      }
    }
  }
}

const octaves = (random, count) => Array.from({ length: count }, () => new Perlin(random));

function* sample(noise, x, y, z, nx, ny, nz, sx, sy, sz) {
  const out = new Float64Array(nx * ny * nz);
  let amplitude = 1;
  for (const octave of noise) {
    octave.add(out, x, y, z, nx, ny, nz, sx * amplitude, sy * amplitude, sz * amplitude, amplitude);
    amplitude /= 2;
    if (out.length > 400) yield;
  }
  return out;
}

const now = (generator) => {
  for (;;) {
    const { value, done } = generator.next();
    if (done) return value;
  }
};

/** @returns [vertical divisor, middle of the surface in noise cells] */
function falloff(scaleNoise, depthNoise) {
  let s = Math.min((scaleNoise + 256) / 512, 1);
  let d = Math.abs(depthNoise / 8000) * 3 - 3;
  if (d < 0) {
    d = Math.max(d / 2, -1) / 1.4 / 2;
    s = 0;
  } else d = Math.min(d, 1) / 6;
  return [s + 0.5, 8.5 + d * 17 / 16 * 4];
}

export class InfdevTerrain {
  constructor(seed) {
    const random = new JavaRandom(seed);
    this.low = octaves(random, 16);
    this.high = octaves(random, 16);
    this.selector = octaves(random, 8);
    octaves(random, 8); // sand, gravel and the depth of the soil
    this.scale = octaves(random, 10);
    this.depth = octaves(random, 16);
    this.areas = new Map();
    this.inverted = new Map();
  }

  scaleGrid(x, z, size) {
    return now(sample(this.scale, x, 0, z, size, 1, size, 1, 0, 1));
  }

  isInverted(x, z) {
    const key = `${x},${z}`;
    let result = this.inverted.get(key);
    if (result === undefined) {
      result = falloff(this.scaleGrid(x, z, 1)[0], now(sample(this.depth, x, 0, z, 1, 1, 1, 100, 0, 100))[0])[0] < 0;
      if (this.inverted.size > 20000) this.inverted.clear();
      this.inverted.set(key, result);
    }
    return result;
  }

  /** The density of a chunk at the corners of its cells. */
  * density(chunkX, chunkZ) {
    const x = chunkX * 4, z = chunkZ * 4;
    const s = yield* sample(this.scale, x, 0, z, NX, 1, NZ, 1, 0, 1);
    const d = yield* sample(this.depth, x, 0, z, NX, 1, NZ, 100, 0, 100);
    const selector = yield* sample(this.selector, x, 0, z, NX, NY, NZ, 8.555150000000001, 4.277575000000001, 8.555150000000001);
    const low = yield* sample(this.low, x, 0, z, NX, NY, NZ, 684.412, 684.412, 684.412);
    const high = yield* sample(this.high, x, 0, z, NX, NY, NZ, 684.412, 684.412, 684.412);
    const density = new Float64Array(NX * NY * NZ);
    for (let column = 0, i = 0; column < NX * NZ; column++) {
      const [divisor, middle] = falloff(s[column], d[column]);
      for (let y = 0; y < NY; y++, i++) {
        let fall = (y - middle) * 12 / divisor;
        if (fall < 0) fall *= 4;
        const a = low[i] / 512, b = high[i] / 512, t = (selector[i] / 10 + 1) / 2;
        density[i] = (t < 0 ? a : t > 1 ? b : a + (b - a) * t) - fall;
      }
    }
    return density;
  }

  /** The cells of every monolith in an area, as a set of "x,z". Areas are searched once. */
  * cellsIn(areaX, areaZ) {
    const key = `${areaX},${areaZ}`;
    let cells = this.areas.get(key);
    if (cells) return cells;
    cells = new Set();
    for (let i = 0; i <= CELLS / STEP; i++) {
      for (let j = 0; j <= CELLS / STEP; j++) {
        const x = areaX * CELLS + i * STEP, z = areaZ * CELLS + j * STEP;
        if (this.scaleGrid(x + STEP / 2, z + STEP / 2, 1)[0] > COARSE_LIMIT) continue;
        const scale = this.scaleGrid(x, z, STEP);
        for (let k = 0; k < scale.length; k++) {
          const cx = x + Math.floor(k / STEP), cz = z + k % STEP;
          if (scale[k] < SCALE_LIMIT && this.isInverted(cx, cz)) cells.add(`${cx},${cz}`);
        }
        yield;
      }
      yield;
    }
    this.areas.set(key, cells);
    return cells;
  }

  /** Copies the monoliths of a chunk into the world. The terrain between the corners of a cell belongs to all four. */
  * place(dimension, chunkX, chunkZ, toX = chunkX, toZ = chunkZ) {
    const cells = yield* this.cellsIn(Math.floor(chunkX / AREA), Math.floor(chunkZ / AREA));
    if (cells.size === 0) return false;
    const touched = [];
    for (let cx = 0; cx < 4; cx++) {
      for (let cz = 0; cz < 4; cz++) {
        const x = chunkX * 4 + cx, z = chunkZ * 4 + cz;
        if (this.isInverted(x, z) || this.isInverted(x + 1, z) || this.isInverted(x, z + 1) || this.isInverted(x + 1, z + 1)) touched.push([cx, cz]);
      }
    }
    if (touched.length === 0) return false;
    const density = yield* this.density(chunkX, chunkZ);
    for (const [cx, cz] of touched) {
      for (let dx = 0; dx < 4; dx++) {
        for (let dz = 0; dz < 4; dz++) placeColumn(dimension, toX * 16 + cx * 4 + dx, toZ * 16 + cz * 4 + dz, solidColumn(density, cx, cz, dx / 4, dz / 4));
      }
      yield;
    }
    return true;
  }
}

/** Which blocks of a column are solid. */
export function solidColumn(density, cx, cz, tx, tz) {
  const solid = new Array(HEIGHT);
  const i00 = (cx * NZ + cz) * NY, i01 = i00 + NY, i10 = i00 + NZ * NY, i11 = i10 + NY;
  for (let y = 0; y < HEIGHT; y++) {
    const cy = y >> 3, ty = (y & 7) / 8;
    const at = (i) => lerp(ty, density[i + cy], density[i + cy + 1]);
    solid[y] = lerp(tz, lerp(tx, at(i00), at(i10)), lerp(tx, at(i01), at(i11))) > 0;
  }
  return solid;
}

function placeColumn(dimension, x, z, solid) {
  let soil = 0, covered = false, last = "", top = HEIGHT - 1;
  const flush = (bottom) => {
    if (last) dimension.fillBlocks(new BlockVolume({ x, y: bottom, z }, { x, y: top, z }), last);
  };
  for (let y = HEIGHT - 1; y >= 0; y--) {
    let block;
    if (!solid[y]) {
      block = y < SEA_LEVEL ? "minecraft:water" : "minecraft:air";
      covered = false;
    } else {
      if (!covered) soil = 4;
      covered = true;
      if (soil === 4) block = y >= SEA_LEVEL - 1 ? "minecraft:grass_block" : "minecraft:dirt";
      else block = soil > 0 ? "minecraft:dirt" : "minecraft:stone";
      soil--;
    }
    if (block === last) continue;
    flush(y + 1);
    last = block;
    top = y;
  }
  flush(0);
}
