package legacystructures.monolith;

import java.util.Random;

/**
 * The caves and ores of Infdev 20100618, taken over from its code, so they are where that version put them for the seed.
 * Blocks of a chunk are indexed {@code [x << 11 | z << 7 | y]}. No game classes are used here.
 */
public final class InfdevCarver {
	public static final byte AIR = 0, STONE = 1, GRASS = 2, DIRT = 3, WATER = 9, LAVA = 10, GRAVEL = 13, GOLD = 14, IRON = 15, COAL = 16, DIAMOND = 56;
	private static final int HEIGHT = InfdevTerrain.HEIGHT, REACH = 8;
	private static final float PI = 3.1415927F;
	private static final float[] SIN = new float[65536];

	static {
		for (int i = 0; i < SIN.length; i++) SIN[i] = (float) Math.sin(i * Math.PI * 2.0 / 65536.0);
	}

	private final byte[] blocks;
	private final int chunkX, chunkZ;
	/** Infdev of March 2010 carved through everything, later versions only through natural ground and never next to water. */
	private final boolean anything;
	/** Every tunnel takes its own seed from the generator that is shared by all of them. */
	private final Random shared = new Random();

	private InfdevCarver(byte[] blocks, int chunkX, int chunkZ, boolean anything) {
		this.blocks = blocks;
		this.chunkX = chunkX;
		this.chunkZ = chunkZ;
		this.anything = anything;
	}

	private static float sin(float value) {
		return SIN[(int) (value * 10430.378F) & 65535];
	}

	private static float cos(float value) {
		return SIN[(int) (value * 10430.378F + 16384.0F) & 65535];
	}

	private static int floor(double value) {
		int i = (int) value;
		return value < i ? i - 1 : i;
	}

	/** Cuts the caves of a chunk out of its blocks. */
	public static void carve(long seed, int chunkX, int chunkZ, byte[] blocks, boolean anything) {
		InfdevCarver carver = new InfdevCarver(blocks, chunkX, chunkZ, anything);
		Random random = carver.shared;
		random.setSeed(seed);
		long factorX = random.nextLong() / 2L * 2L + 1L, factorZ = random.nextLong() / 2L * 2L + 1L;
		for (int x = chunkX - REACH; x <= chunkX + REACH; x++) {
			for (int z = chunkZ - REACH; z <= chunkZ + REACH; z++) {
				random.setSeed(x * factorX + z * factorZ ^ seed);
				int count = random.nextInt(random.nextInt(random.nextInt(40) + 1) + 1);
				if (random.nextInt(10) != 0) count = 0;
				for (int i = 0; i < count; i++) {
					double startX = (x << 4) + random.nextInt(16), startY = random.nextInt(random.nextInt(120) + 8), startZ = (z << 4) + random.nextInt(16);
					int tunnels = 1;
					if (random.nextInt(4) == 0) {
						float width = 1.0F + random.nextFloat() * 6.0F;
						carver.tunnel(random.nextLong(), startX, startY, startZ, width, 0.0F, 0.0F, -1, -1, 0.5);
						tunnels += random.nextInt(4);
					}
					for (int j = 0; j < tunnels; j++) {
						float yaw = random.nextFloat() * PI * 2.0F, pitch = (random.nextFloat() - 0.5F) * 2.0F / 8.0F;
						float width = random.nextFloat() * 2.0F + random.nextFloat();
						carver.tunnel(random.nextLong(), startX, startY, startZ, width, yaw, pitch, 0, 0, 1.0);
					}
				}
			}
		}
	}

	private void tunnel(long seed, double x, double y, double z, float width, float yaw, float pitch, int step, int length, double flatness) {
		double middleX = (chunkX << 4) + 8, middleZ = (chunkZ << 4) + 8;
		float yawChange = 0.0F, pitchChange = 0.0F;
		Random random = new Random(seed);
		if (length <= 0) length = 112 - random.nextInt(28);
		boolean room = false;
		if (step == -1) {
			step = length / 2;
			room = true;
		}
		int fork = random.nextInt(length / 2) + length / 4;
		boolean steep = random.nextInt(6) == 0;
		for (; step < length; step++) {
			double radius = 1.5 + sin(step * PI / length) * width, radiusY = radius * flatness;
			float across = cos(pitch);
			x += cos(yaw) * across;
			y += sin(pitch);
			z += sin(yaw) * across;
			pitch *= steep ? 0.92F : 0.7F;
			pitch += pitchChange * 0.1F;
			yaw += yawChange * 0.1F;
			pitchChange *= 0.9F;
			yawChange *= 0.75F;
			pitchChange += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 2.0F;
			yawChange += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 4.0F;
			if (!room && step == fork && width > 1.0F) {
				branch(random, x, y, z, yaw - 1.5707964F, pitch / 3.0F, step, length);
				branch(random, x, y, z, yaw + 1.5707964F, pitch / 3.0F, step, length);
				return;
			}
			if (!room && random.nextInt(4) == 0) continue;
			double dx = x - middleX, dz = z - middleZ, left = length - step, reach = width + 2.0F + 16.0F;
			if (dx * dx + dz * dz - left * left > reach * reach) return;
			double margin = 16.0 + radius * 2.0;
			if (x < middleX - margin || z < middleZ - margin || x > middleX + margin || z > middleZ + margin) continue;
			cut(x, y, z, radius, radiusY);
			if (room) return;
		}
	}

	private void branch(Random random, double x, double y, double z, float yaw, float pitch, int step, int length) {
		float width = random.nextFloat() * 0.5F + 0.5F;
		tunnel(shared.nextLong(), x, y, z, width, yaw, pitch, step, length, 1.0);
	}

	private void cut(double x, double y, double z, double radius, double radiusY) {
		int minX = Math.max(floor(x - radius) - (chunkX << 4) - 1, 0), maxX = Math.min(floor(x + radius) - (chunkX << 4) + 1, 16);
		int minY = Math.max(floor(y - radiusY) - 1, 1), maxY = Math.min(floor(y + radiusY) + 1, 120);
		int minZ = Math.max(floor(z - radius) - (chunkZ << 4) - 1, 0), maxZ = Math.min(floor(z + radius) - (chunkZ << 4) + 1, 16);
		if (!anything && touchesWater(minX, maxX, minY, maxY, minZ, maxZ)) return;
		for (int bx = minX; bx < maxX; bx++) {
			double dx = (bx + (chunkX << 4) + 0.5 - x) / radius;
			for (int bz = minZ; bz < maxZ; bz++) {
				double dz = (bz + (chunkZ << 4) + 0.5 - z) / radius;
				int index = bx << 11 | bz << 7 | maxY;
				boolean grass = false;
				for (int by = maxY - 1; by >= minY; by--, index--) {
					double dy = (by + 0.5 - y) / radiusY;
					if (dy <= -0.7 || dx * dx + dy * dy + dz * dz >= 1.0) continue;
					byte block = blocks[index];
					if (block == GRASS) grass = true;
					if (!anything && block != STONE && block != DIRT && block != GRASS) continue;
					blocks[index] = by < 10 && !anything ? LAVA : AIR;
					if (grass && by >= 10 && blocks[index - 1] == DIRT) blocks[index - 1] = GRASS;
				}
			}
		}
	}

	private boolean touchesWater(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
		for (int x = minX; x < maxX; x++) {
			for (int z = minZ; z < maxZ; z++) {
				for (int y = maxY + 1; y >= minY - 1; y--) {
					if (y < HEIGHT && blocks[x << 11 | z << 7 | y] == WATER) return true;
					// Only the shell has to be looked at.
					if (y != minY - 1 && x != minX && x != maxX - 1 && z != minZ && z != maxZ - 1) y = minY;
				}
			}
		}
		return false;
	}

	/** Puts dirt, gravel and ores into the stone of a chunk, the veins that start in the chunks before it included. */
	public static void addOres(int chunkX, int chunkZ, byte[] blocks) {
		InfdevCarver carver = new InfdevCarver(blocks, chunkX, chunkZ, false);
		for (int x = chunkX - 1; x <= chunkX; x++) {
			for (int z = chunkZ - 1; z <= chunkZ; z++) {
				Random random = new Random(x * 318279123L + z * 919871212L);
				carver.veins(random, x, z, 20, HEIGHT, DIRT, 32);
				carver.veins(random, x, z, 10, HEIGHT, GRAVEL, 32);
				carver.veins(random, x, z, 20, HEIGHT, COAL, 16);
				carver.veins(random, x, z, 20, 64, IRON, 8);
				if (random.nextInt(1) == 0) carver.veins(random, x, z, 1, 32, GOLD, 8);
				if (random.nextInt(4) == 0) carver.veins(random, x, z, 1, 16, DIAMOND, 8);
			}
		}
	}

	private void veins(Random random, int fromX, int fromZ, int count, int height, byte ore, int size) {
		for (int i = 0; i < count; i++) {
			int x = (fromX << 4) + random.nextInt(16), y = random.nextInt(height), z = (fromZ << 4) + random.nextInt(16);
			vein(random, x, y, z, ore, size);
		}
	}

	private void vein(Random random, int x, int y, int z, byte ore, int size) {
		float angle = random.nextFloat() * PI;
		double fromX = x + 8 + sin(angle) * size / 8.0F, toX = x + 8 - sin(angle) * size / 8.0F;
		double fromZ = z + 8 + cos(angle) * size / 8.0F, toZ = z + 8 - cos(angle) * size / 8.0F;
		double fromY = y + random.nextInt(3) + 2, toY = y + random.nextInt(3) + 2;
		for (int i = 0; i <= size; i++) {
			double cx = fromX + (toX - fromX) * i / size, cy = fromY + (toY - fromY) * i / size, cz = fromZ + (toZ - fromZ) * i / size;
			double thickness = (sin(i * PI / size) + 1.0F) * (random.nextDouble() * size / 16.0) + 1.0, radius = thickness / 2.0;
			for (int bx = Math.max((int) (cx - radius), chunkX << 4); bx <= Math.min((int) (cx + radius), (chunkX << 4) + 15); bx++) {
				for (int by = Math.max((int) (cy - radius), 0); by <= Math.min((int) (cy + radius), HEIGHT - 1); by++) {
					for (int bz = Math.max((int) (cz - radius), chunkZ << 4); bz <= Math.min((int) (cz + radius), (chunkZ << 4) + 15); bz++) {
						double dx = (bx + 0.5 - cx) / radius, dy = (by + 0.5 - cy) / radius, dz = (bz + 0.5 - cz) / radius;
						int index = (bx & 15) << 11 | (bz & 15) << 7 | by;
						if (dx * dx + dy * dy + dz * dz < 1.0 && blocks[index] == STONE) blocks[index] = ore;
					}
				}
			}
		}
	}
}
