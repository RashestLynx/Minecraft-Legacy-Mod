const MULTIPLIER = 0x5DEECE66Dn, MASK = (1n << 48n) - 1n;
const LOW_BITS = 2 ** 24;

/** java.util.Random. The 48 bits of its state are kept in two halves, because numbers are much faster than bigints. */
export class JavaRandom {
  /** @param {bigint | number} seed */
  constructor(seed) {
    this.setSeed(seed);
  }

  setSeed(seed) {
    const state = (BigInt(seed) ^ MULTIPLIER) & MASK;
    this.high = Number(state >> 24n);
    this.low = Number(state & 0xFFFFFFn);
  }

  next(bits) {
    // The multiplier is 0x5DE << 24 | 0xECE66D
    const low = this.low * 0xECE66D + 0xB;
    const carry = Math.floor(low / LOW_BITS);
    this.high = (this.high * 0xECE66D + this.low * 0x5DE + carry) % LOW_BITS;
    this.low = low % LOW_BITS;
    return Math.floor((this.high * LOW_BITS + this.low) / 2 ** (48 - bits));
  }

  nextInt(bound) {
    if ((bound & -bound) === bound) return Math.floor(bound * this.next(31) / 2 ** 31);
    for (;;) {
      const bits = this.next(31), value = bits % bound;
      if (bits - value + bound - 1 < 2 ** 31) return value;
    }
  }

  between(min, max) {
    return min + this.nextInt(max - min + 1);
  }

  nextLong() {
    return BigInt.asIntN(64, (BigInt(this.next(32) | 0) << 32n) + BigInt(this.next(32) | 0));
  }

  nextFloat() {
    return this.next(24) / 2 ** 24;
  }

  nextDouble() {
    return (this.next(26) * 2 ** 27 + this.next(27)) / 2 ** 53;
  }

  /** The random numbers that structures in a chunk start with. */
  static forChunk(seed, x, z) {
    const random = new JavaRandom(seed);
    const a = random.nextLong(), b = random.nextLong();
    random.setSeed(BigInt.asIntN(64, BigInt(x) * a ^ BigInt(z) * b ^ seed));
    return random;
  }

  /** The random numbers for the place of a structure in an area. */
  static forArea(seed, x, z, salt) {
    return new JavaRandom(BigInt.asIntN(64, BigInt(x) * 341873128712n + BigInt(z) * 132897987541n + seed + BigInt(salt)));
  }
}
