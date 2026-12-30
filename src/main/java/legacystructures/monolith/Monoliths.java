package legacystructures.monolith;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacystructures.Config;
import net.minecraft.world.level.ChunkPos;

/** Finds the monoliths that {@link InfdevTerrain} makes for a seed. */
public final class Monoliths {
	/** Chunks along the side of a search area. */
	public static final int AREA = 32;
	private static final int CELLS = AREA * 4, STEP = 16;
	private static final double SCALE_LIMIT = -512.0;
	/** The scale noise changes slowly. Nothing within one step of a point above this can be below the limit. */
	private static final double COARSE_LIMIT = -350.0;
	/** A structure can only reach about 128 blocks from its middle, so larger monoliths are made of several parts. */
	private static final int MAX_PART = 48;
	private static final int MAX_CACHED_AREAS = 20000;
	private static final Map<Long, InfdevTerrain> TERRAIN = new ConcurrentHashMap<>();
	private static final Map<Area, List<Site>> AREAS = new ConcurrentHashMap<>();

	private record Area(long seed, int x, int z) {
	}

	/**
	 * A monolith or a part of one, in noise cells of four blocks.
	 *
	 * @param odd one of the quarter of all monoliths that are over the void, if those are not turned off
	 */
	public record Site(long seed, int minX, int maxX, int minZ, int maxZ, boolean odd) {
		public boolean overVoid() {
			return odd && Config.get().isEnabled("void_monolith");
		}

		int width() {
			return (maxX - minX + 2) * 4;
		}

		int depth() {
			return (maxZ - minZ + 2) * 4;
		}

		int blockX() {
			return (minX - 1) * 4;
		}

		int blockZ() {
			return (minZ - 1) * 4;
		}

		public ChunkPos chunk() {
			return new ChunkPos(blockX() + width() / 2 >> 4, blockZ() + depth() / 2 >> 4);
		}
	}

	private Monoliths() {
	}

	static InfdevTerrain terrain(long seed) {
		return TERRAIN.computeIfAbsent(seed, InfdevTerrain::new);
	}

	/** The monoliths of one kind with their centre in this chunk. Small ones can be right next to each other. */
	public static List<Site> at(long seed, int chunkX, int chunkZ, boolean overVoid) {
		return inArea(seed, chunkX, chunkZ, overVoid).stream().filter(site -> site.chunk().x() == chunkX && site.chunk().z() == chunkZ).toList();
	}

	/** All monoliths of one kind with their centre in the same area as the chunk. */
	public static List<Site> inArea(long seed, int chunkX, int chunkZ, boolean overVoid) {
		return inArea(seed, chunkX, chunkZ).stream().filter(site -> site.overVoid() == overVoid).toList();
	}

	private static List<Site> inArea(long seed, int chunkX, int chunkZ) {
		Area area = new Area(seed, Math.floorDiv(chunkX, AREA), Math.floorDiv(chunkZ, AREA));
		List<Site> sites = AREAS.get(area);
		if (sites == null) {
			sites = search(area);
			if (AREAS.size() >= MAX_CACHED_AREAS) AREAS.clear();
			AREAS.put(area, sites);
		}
		return sites;
	}

	private static List<Site> search(Area area) {
		InfdevTerrain terrain = terrain(area.seed);
		int startX = area.x * CELLS, startZ = area.z * CELLS;
		List<Site> sites = new ArrayList<>();
		Set<Long> seen = new HashSet<>();
		// The centre of a monolith can be outside of it, so also look around the area.
		int points = CELLS / STEP + 4;
		for (int i = 0; i < points; i++) {
			for (int j = 0; j < points; j++) {
				int cellX = startX + (i - 2) * STEP, cellZ = startZ + (j - 2) * STEP;
				if (terrain.scaleGrid(cellX + STEP / 2, cellZ + STEP / 2, 1, 1)[0] > COARSE_LIMIT) continue;
				double[] scale = terrain.scaleGrid(cellX, cellZ, STEP, STEP);
				for (int k = 0; k < scale.length; k++) {
					int x = cellX + k / STEP, z = cellZ + k % STEP;
					if (scale[k] >= SCALE_LIMIT || seen.contains(ChunkPos.pack(x, z)) || !terrain.isInverted(x, z)) continue;
					for (Site site : outline(terrain, area.seed, x, z, seen)) {
						ChunkPos chunk = site.chunk();
						if (Math.floorDiv(chunk.x(), AREA) == area.x && Math.floorDiv(chunk.z(), AREA) == area.z) sites.add(site);
					}
				}
			}
		}
		return List.copyOf(sites);
	}

	private static List<Site> outline(InfdevTerrain terrain, long seed, int startX, int startZ, Set<Long> seen) {
		int minX = startX, maxX = startX, minZ = startZ, maxZ = startZ;
		ArrayDeque<Long> open = new ArrayDeque<>();
		List<Long> cells = new ArrayList<>();
		seen.add(ChunkPos.pack(startX, startZ));
		open.add(ChunkPos.pack(startX, startZ));
		while (!open.isEmpty()) {
			long cell = open.poll();
			cells.add(cell);
			int x = ChunkPos.getX(cell), z = ChunkPos.getZ(cell);
			minX = Math.min(minX, x);
			maxX = Math.max(maxX, x);
			minZ = Math.min(minZ, z);
			maxZ = Math.max(maxZ, z);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					long next = ChunkPos.pack(x + dx, z + dz);
					if (!seen.contains(next) && terrain.isInverted(x + dx, z + dz)) {
						seen.add(next);
						open.add(next);
					}
				}
			}
		}
		// All parts of a monolith are of the same kind.
		boolean odd = new Random(minX * 341873128712L + minZ * 132897987541L + seed + 20100624L).nextInt(4) == 0;
		int width = maxX - minX + 1, depth = maxZ - minZ + 1;
		int partsX = Math.ceilDiv(width, MAX_PART), partsZ = Math.ceilDiv(depth, MAX_PART);
		Set<Site> parts = new LinkedHashSet<>();
		for (long cell : cells) {
			int i = (ChunkPos.getX(cell) - minX) * partsX / width, j = (ChunkPos.getZ(cell) - minZ) * partsZ / depth;
			parts.add(new Site(seed, minX + Math.ceilDiv(i * width, partsX), minX + Math.ceilDiv((i + 1) * width, partsX) - 1,
					minZ + Math.ceilDiv(j * depth, partsZ), minZ + Math.ceilDiv((j + 1) * depth, partsZ) - 1, odd));
		}
		return List.copyOf(parts);
	}
}
