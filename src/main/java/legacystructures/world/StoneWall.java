package legacystructures.world;

import java.util.EnumSet;
import legacystructures.Config;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

/**
 * The first Far Lands, of Infdev 20100227 to 20100325: past 33,554,432 blocks the terrain generator broke, and everything was stone up to
 * the build limit. The world of today ends before that, so here it starts nearer.
 */
public final class StoneWall {
	private static final int TOP = 127;
	/** In chunks. */
	private static final int START = Config.get().stoneWallDistance >> 4;

	private StoneWall() {
	}

	/** Whether a chunk is part of it. It starts at the edge of a chunk. */
	public static boolean contains(ResourceKey<Level> dimension, ChunkGenerator generator, int chunkX, int chunkZ) {
		return isPast(chunkX, chunkZ) && dimension == Level.OVERWORLD && generator instanceof NoiseBasedChunkGenerator;
	}

	/** Whether a chunk is far enough away, whatever the world. Asked for every block that generates. */
	public static boolean isPast(int chunkX, int chunkZ) {
		return START > 0 && (chunkX >= START || chunkX < -START || chunkZ >= START || chunkZ < -START);
	}

	/** In place of trees, ores and everything else. The obsidian walls went up its side. */
	public static void fill(ChunkAccess chunk) {
		BlockState stone = Blocks.STONE.defaultBlockState(), obsidian = Blocks.OBSIDIAN.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
		boolean walls = Config.get().obsidianWalls;
		int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
		LevelChunkSection[] sections = chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			int bottom = chunk.getMinY() + i * 16;
			if (bottom > TOP && sections[i].hasOnlyAir()) continue;
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						if (i == 0 && sections[i].getBlockState(x, y, z).is(Blocks.BEDROCK)) continue;
						BlockState state = bottom + y > TOP ? air : walls && (minX + x == 0 || minZ + z == 0) ? obsidian : stone;
						sections[i].setBlockState(x, y, z, state, false);
					}
				}
			}
		}
		Heightmap.primeHeightmaps(chunk, EnumSet.allOf(Heightmap.Types.class));
	}
}
