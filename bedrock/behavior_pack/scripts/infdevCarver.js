import { JavaRandom } from "./javaRandom.js";

/*
 * The caves and ores of Infdev 20100618, so they are where that version put them for the seed. Blocks of a chunk are indexed
 * [x << 11 | z << 7 | y]. The original counts with floats in many places, which is what all the rounding is for.
 */
export const AIR = 0, STONE = 1, GRASS = 2, DIRT = 3, WATER = 9, LAVA = 10, GRAVEL = 13, GOLD = 14, IRON = 15, COAL = 16, DIAMOND = 56;
const HEIGHT = 128, REACH = 8;
const float = Math.fround, PI = float(3.1415927), HALF_PI = float(1.5707964), TO_INDEX = float(10430.378);
const F01 = float(0.1), F07 = float(0.7), F092 = float(0.92), F09 = float(0.9);
const SIN = Float32Array.from({ length: 65536 }, (_, i) => Math.sin(i * Math.PI * 2 / 65536));

const sin = (value) => SIN[Math.trunc(float(value * TO_INDEX)) & 65535];
const cos = (value) => SIN[Math.trunc(float(float(value * TO_INDEX) + 16384)) & 65535];

class Carver {
  /** Infdev of March 2010 carved through everything, later versions only through natural ground and never next to water. */
  constructor(blocks, chunkX, chunkZ, anything) {
    this.blocks = blocks;
    this.minX = chunkX * 16;
    this.minZ = chunkZ * 16;
    this.anything = anything;
    this.shared = new JavaRandom(0);
  }

  tunnel(seed, x, y, z, width, yaw, pitch, step, length, flatness) {
    const middleX = this.minX + 8, middleZ = this.minZ + 8, random = new JavaRandom(seed);
    let yawChange = 0, pitchChange = 0, room = false;
    if (length <= 0) length = 112 - random.nextInt(28);
    if (step === -1) {
      step = length >> 1;
      room = true;
    }
    const fork = random.nextInt(length >> 1) + (length >> 2), steep = random.nextInt(6) === 0;
    const drift = (scale) => {
      const difference = float(random.nextFloat() - random.nextFloat());
      return float(float(difference * random.nextFloat()) * scale);
    };
    for (; step < length; step++) {
      const radius = 1.5 + float(sin(float(float(step * PI) / length)) * width), radiusY = radius * flatness;
      const across = cos(pitch);
      x += float(cos(yaw) * across);
      y += sin(pitch);
      z += float(sin(yaw) * across);
      pitch = float(pitch * (steep ? F092 : F07));
      pitch = float(pitch + float(pitchChange * F01));
      yaw = float(yaw + float(yawChange * F01));
      pitchChange = float(pitchChange * F09);
      yawChange = float(yawChange * 0.75);
      pitchChange = float(pitchChange + drift(2));
      yawChange = float(yawChange + drift(4));
      if (!room && step === fork && width > 1) {
        for (const turn of [-HALF_PI, HALF_PI]) {
          const branch = float(float(random.nextFloat() * 0.5) + 0.5);
          this.tunnel(this.shared.nextLong(), x, y, z, branch, float(yaw + turn), float(pitch / 3), step, length, 1);
        }
        return;
      }
      if (!room && random.nextInt(4) === 0) continue;
      const dx = x - middleX, dz = z - middleZ, left = length - step, reach = float(float(width + 2) + 16);
      if (dx * dx + dz * dz - left * left > reach * reach) return;
      const margin = 16 + radius * 2;
      if (x < middleX - margin || z < middleZ - margin || x > middleX + margin || z > middleZ + margin) continue;
      this.cut(x, y, z, radius, radiusY);
      if (room) return;
    }
  }

  cut(x, y, z, radius, radiusY) {
    const { blocks, anything, minX: chunkX, minZ: chunkZ } = this;
    const minX = Math.max(Math.floor(x - radius) - chunkX - 1, 0), maxX = Math.min(Math.floor(x + radius) - chunkX + 1, 16);
    const minY = Math.max(Math.floor(y - radiusY) - 1, 1), maxY = Math.min(Math.floor(y + radiusY) + 1, 120);
    const minZ = Math.max(Math.floor(z - radius) - chunkZ - 1, 0), maxZ = Math.min(Math.floor(z + radius) - chunkZ + 1, 16);
    if (!anything && this.touchesWater(minX, maxX, minY, maxY, minZ, maxZ)) return;
    for (let bx = minX; bx < maxX; bx++) {
      const dx = (bx + chunkX + 0.5 - x) / radius;
      for (let bz = minZ; bz < maxZ; bz++) {
        const dz = (bz + chunkZ + 0.5 - z) / radius;
        // The original is off by one here: it takes the block above the one it measured.
        let index = bx << 11 | bz << 7 | maxY, grass = false;
        for (let by = maxY - 1; by >= minY; by--, index--) {
          const dy = (by + 0.5 - y) / radiusY;
          if (dy <= -0.7 || dx * dx + dy * dy + dz * dz >= 1) continue;
          const block = blocks[index];
          if (block === GRASS) grass = true;
          if (!anything && block !== STONE && block !== DIRT && block !== GRASS) continue;
          blocks[index] = by < 10 && !anything ? LAVA : AIR;
          if (grass && by >= 10 && blocks[index - 1] === DIRT) blocks[index - 1] = GRASS;
        }
      }
    }
  }

  touchesWater(minX, maxX, minY, maxY, minZ, maxZ) {
    for (let x = minX; x < maxX; x++) {
      for (let z = minZ; z < maxZ; z++) {
        for (let y = maxY + 1; y >= minY - 1; y--) {
          if (y < HEIGHT && this.blocks[x << 11 | z << 7 | y] === WATER) return true;
          // Only the shell has to be looked at.
          if (y !== minY - 1 && x !== minX && x !== maxX - 1 && z !== minZ && z !== maxZ - 1) y = minY;
        }
      }
    }
    return false;
  }

  veins(random, fromX, fromZ, count, height, ore, size) {
    for (let i = 0; i < count; i++) {
      const x = fromX * 16 + random.nextInt(16), y = random.nextInt(height), z = fromZ * 16 + random.nextInt(16);
      this.vein(random, x, y, z, ore, size);
    }
  }

  vein(random, x, y, z, ore, size) {
    const { blocks, minX, minZ } = this;
    const angle = float(random.nextFloat() * PI), dx = float(float(sin(angle) * size) / 8), dz = float(float(cos(angle) * size) / 8);
    const fromX = float(x + 8 + dx), toX = float(x + 8 - dx), fromZ = float(z + 8 + dz), toZ = float(z + 8 - dz);
    const fromY = y + random.nextInt(3) + 2, toY = y + random.nextInt(3) + 2;
    for (let i = 0; i <= size; i++) {
      const cx = fromX + (toX - fromX) * i / size, cy = fromY + (toY - fromY) * i / size, cz = fromZ + (toZ - fromZ) * i / size;
      const radius = (float(sin(float(float(i * PI) / size)) + 1) * (random.nextDouble() * size / 16) + 1) / 2;
      for (let bx = Math.max(Math.trunc(cx - radius), minX); bx <= Math.min(Math.trunc(cx + radius), minX + 15); bx++) {
        for (let by = Math.max(Math.trunc(cy - radius), 0); by <= Math.min(Math.trunc(cy + radius), HEIGHT - 1); by++) {
          for (let bz = Math.max(Math.trunc(cz - radius), minZ); bz <= Math.min(Math.trunc(cz + radius), minZ + 15); bz++) {
            const ox = (bx + 0.5 - cx) / radius, oy = (by + 0.5 - cy) / radius, oz = (bz + 0.5 - cz) / radius;
            const index = (bx & 15) << 11 | (bz & 15) << 7 | by;
            if (ox * ox + oy * oy + oz * oz < 1 && blocks[index] === STONE) blocks[index] = ore;
          }
        }
      }
    }
  }
}

/** Cuts the caves of a chunk out of its blocks. */
export function* carve(seed, chunkX, chunkZ, blocks, anything) {
  const carver = new Carver(blocks, chunkX, chunkZ, anything), random = carver.shared;
  random.setSeed(seed);
  const factorX = random.nextLong() / 2n * 2n + 1n, factorZ = random.nextLong() / 2n * 2n + 1n;
  for (let x = chunkX - REACH; x <= chunkX + REACH; x++) {
    for (let z = chunkZ - REACH; z <= chunkZ + REACH; z++) {
      random.setSeed(BigInt.asIntN(64, BigInt(x) * factorX + BigInt(z) * factorZ) ^ BigInt(seed));
      let count = random.nextInt(random.nextInt(random.nextInt(40) + 1) + 1);
      if (random.nextInt(10) !== 0) count = 0;
      for (let i = 0; i < count; i++) {
        const startX = x * 16 + random.nextInt(16), startY = random.nextInt(random.nextInt(120) + 8), startZ = z * 16 + random.nextInt(16);
        let tunnels = 1;
        if (random.nextInt(4) === 0) {
          const width = float(1 + float(random.nextFloat() * 6));
          carver.tunnel(random.nextLong(), startX, startY, startZ, width, 0, 0, -1, -1, 0.5);
          tunnels += random.nextInt(4);
        }
        for (let j = 0; j < tunnels; j++) {
          const yaw = float(float(random.nextFloat() * PI) * 2), pitch = float(float(float(random.nextFloat() - 0.5) * 2) / 8);
          const width = float(float(random.nextFloat() * 2) + random.nextFloat());
          carver.tunnel(random.nextLong(), startX, startY, startZ, width, yaw, pitch, 0, 0, 1);
        }
      }
    }
    yield;
  }
}

/** Puts dirt, gravel and ores into the stone of a chunk, the veins that start in the chunks before it included. */
export function* addOres(chunkX, chunkZ, blocks) {
  const carver = new Carver(blocks, chunkX, chunkZ, false);
  for (let x = chunkX - 1; x <= chunkX; x++) {
    for (let z = chunkZ - 1; z <= chunkZ; z++) {
      const random = new JavaRandom(BigInt(x) * 318279123n + BigInt(z) * 919871212n);
      carver.veins(random, x, z, 20, HEIGHT, DIRT, 32);
      carver.veins(random, x, z, 10, HEIGHT, GRAVEL, 32);
      carver.veins(random, x, z, 20, HEIGHT, COAL, 16);
      carver.veins(random, x, z, 20, 64, IRON, 8);
      random.nextInt(1);
      carver.veins(random, x, z, 1, 32, GOLD, 8);
      if (random.nextInt(4) === 0) carver.veins(random, x, z, 1, 16, DIAMOND, 8);
      yield;
    }
  }
}
