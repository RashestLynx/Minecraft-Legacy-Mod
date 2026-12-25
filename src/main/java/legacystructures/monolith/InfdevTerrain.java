package legacystructures.monolith;

import java.util.Random;

/**
 * The density function of the Infdev 20100618 terrain generator, which is what produced the original
 * monoliths. Where the "scale" noise drops far enough the vertical falloff changes sign, and the ground
 * is pushed to the world ceiling. No game classes are used here, so it can be compared with the original.
 */
public final class InfdevTerrain {
	public static final int HEIGHT = 128;
	public static final int SEA_LEVEL = 64;
	private static final int NX = 5, NY = 17, NZ = 5;

	private final Octaves low, high, selector, scale, depth;

	public InfdevTerrain(long seed) {
		Random random = new Random(seed);
		low = new Octaves(random, 16);
		high = new Octaves(random, 16);
		selector = new Octaves(random, 8);
		new Octaves(random, 4); // sand and gravel
		new Octaves(random, 4); // soil depth
		scale = new Octaves(random, 10);
		depth = new Octaves(random, 16);
	}

	/** True when the falloff at this 4x4 cell corner is inverted, which is what makes a monolith. */
	public boolean isInverted(int cellX, int cellZ) {
		return falloff(scale.sample(null, cellX, 0, cellZ, 1, 1, 1, 1, 0, 1)[0],
				depth.sample(null, cellX, 0, cellZ, 1, 1, 1, 100, 0, 100)[0])[0] < 0;
	}

	public double[] scaleGrid(int cellX, int cellZ, int w, int d) {
		return scale.sample(null, cellX, 0, cellZ, w, 1, d, 1, 0, 1);
	}

	/** Returns {vertical divisor, surface centre in noise cells}. */
	private static double[] falloff(double scaleNoise, double depthNoise) {
		double s = Math.min((scaleNoise + 256.0) / 512.0, 1.0);
		double d = Math.abs(depthNoise / 8000.0) * 3.0 - 3.0;
		if (d < 0) {
			d = Math.max(d / 2.0, -1.0) / 1.4 / 2.0;
			s = 0;
		} else {
			d = Math.min(d, 1.0) / 6.0;
		}
		return new double[] {s + 0.5, 8.5 + d * 17.0 / 16.0 * 4.0};
	}

	/** Solid blocks of a chunk, indexed {@code [x << 11 | z << 7 | y]}. */
	public boolean[] chunk(int chunkX, int chunkZ) {
		int x0 = chunkX << 2, z0 = chunkZ << 2;
		double[] s = scale.sample(null, x0, 0, z0, NX, 1, NZ, 1, 0, 1);
		double[] d = depth.sample(null, x0, 0, z0, NX, 1, NZ, 100, 0, 100);
		double[] sel = selector.sample(null, x0, 0, z0, NX, NY, NZ, 8.555150000000001, 4.277575000000001, 8.555150000000001);
		double[] lo = low.sample(null, x0, 0, z0, NX, NY, NZ, 684.412, 684.412, 684.412);
		double[] hi = high.sample(null, x0, 0, z0, NX, NY, NZ, 684.412, 684.412, 684.412);
		double[] density = new double[NX * NY * NZ];
		for (int column = 0, i = 0; column < NX * NZ; column++) {
			double[] f = falloff(s[column], d[column]);
			for (int y = 0; y < NY; y++, i++) {
				double fall = (y - f[1]) * 12.0 / f[0];
				if (fall < 0) fall *= 4.0;
				double a = lo[i] / 512.0, b = hi[i] / 512.0, t = (sel[i] / 10.0 + 1.0) / 2.0;
				density[i] = (t < 0 ? a : t > 1 ? b : a + (b - a) * t) - fall;
			}
		}
		boolean[] solid = new boolean[16 * 16 * HEIGHT];
		for (int cx = 0; cx < 4; cx++) for (int cz = 0; cz < 4; cz++) for (int cy = 0; cy < 16; cy++) {
			int i00 = (cx * NZ + cz) * NY + cy, i01 = i00 + NY, i10 = i00 + NZ * NY, i11 = i10 + NY;
			for (int dy = 0; dy < 8; dy++) {
				double fy = dy / 8.0;
				double v00 = lerp(fy, density[i00], density[i00 + 1]), v01 = lerp(fy, density[i01], density[i01 + 1]);
				double v10 = lerp(fy, density[i10], density[i10 + 1]), v11 = lerp(fy, density[i11], density[i11 + 1]);
				for (int dx = 0; dx < 4; dx++) {
					double near = lerp(dx / 4.0, v00, v10), far = lerp(dx / 4.0, v01, v11);
					for (int dz = 0; dz < 4; dz++) {
						solid[(cx * 4 + dx) << 11 | (cz * 4 + dz) << 7 | (cy * 8 + dy)] = lerp(dz / 4.0, near, far) > 0;
					}
				}
			}
		}
		return solid;
	}

	private static double lerp(double t, double a, double b) {
		return a + t * (b - a);
	}

	private static final class Octaves {
		private final Perlin[] octaves;

		Octaves(Random random, int count) {
			octaves = new Perlin[count];
			for (int i = 0; i < count; i++) octaves[i] = new Perlin(random);
		}

		double[] sample(double[] out, int x, int y, int z, int nx, int ny, int nz, double sx, double sy, double sz) {
			if (out == null) out = new double[nx * ny * nz];
			double amplitude = 1.0;
			for (Perlin octave : octaves) {
				octave.add(out, x, y, z, nx, ny, nz, sx * amplitude, sy * amplitude, sz * amplitude, amplitude);
				amplitude /= 2.0;
			}
			return out;
		}
	}

	private static final class Perlin {
		private final int[] p = new int[512];
		private final double ox, oy, oz;

		Perlin(Random random) {
			ox = random.nextDouble() * 256.0;
			oy = random.nextDouble() * 256.0;
			oz = random.nextDouble() * 256.0;
			for (int i = 0; i < 256; i++) p[i] = i;
			for (int i = 0; i < 256; i++) {
				int j = random.nextInt(256 - i) + i;
				int swap = p[i];
				p[i] = p[j];
				p[j] = swap;
				p[i + 256] = p[i];
			}
		}

		void add(double[] out, int x, int y, int z, int nx, int ny, int nz, double sx, double sy, double sz, double frequency) {
			double weight = 1.0 / frequency;
			int i = 0, lastY = -1;
			double g00 = 0, g01 = 0, g10 = 0, g11 = 0;
			for (int ix = 0; ix < nx; ix++) {
				double px = (x + ix) * sx + ox;
				int fx = floor(px), bx = fx & 255;
				px -= fx;
				double u = fade(px);
				for (int iz = 0; iz < nz; iz++) {
					double pz = (z + iz) * sz + oz;
					int fz = floor(pz), bz = fz & 255;
					pz -= fz;
					double w = fade(pz);
					for (int iy = 0; iy < ny; iy++) {
						double py = (y + iy) * sy + oy;
						int fy = floor(py), by = fy & 255;
						py -= fy;
						double v = fade(py);
						// The original only recomputes gradients when the y cell changes. That changes the
						// result, so it has to be kept.
						if (iy == 0 || by != lastY) {
							lastY = by;
							int a = p[bx] + by, b = p[bx + 1] + by;
							int aa = p[a] + bz, ab = p[a + 1] + bz, ba = p[b] + bz, bb = p[b + 1] + bz;
							g00 = lerp(u, grad(p[aa], px, py, pz), grad(p[ba], px - 1, py, pz));
							g01 = lerp(u, grad(p[ab], px, py - 1, pz), grad(p[bb], px - 1, py - 1, pz));
							g10 = lerp(u, grad(p[aa + 1], px, py, pz - 1), grad(p[ba + 1], px - 1, py, pz - 1));
							g11 = lerp(u, grad(p[ab + 1], px, py - 1, pz - 1), grad(p[bb + 1], px - 1, py - 1, pz - 1));
						}
						out[i++] += lerp(w, lerp(v, g00, g01), lerp(v, g10, g11)) * weight;
					}
				}
			}
		}

		private static int floor(double value) {
			int i = (int) value;
			return value < i ? i - 1 : i;
		}

		private static double fade(double t) {
			return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
		}

		private static double grad(int hash, double x, double y, double z) {
			int h = hash & 15;
			double a = h < 8 ? x : y;
			double b = h < 4 ? y : h != 12 && h != 14 ? z : x;
			return ((h & 1) == 0 ? a : -a) + ((h & 2) == 0 ? b : -b);
		}
	}
}
