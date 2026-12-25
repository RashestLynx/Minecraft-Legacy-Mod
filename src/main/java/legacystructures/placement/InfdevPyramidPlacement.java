package legacystructures.placement;

import com.mojang.serialization.MapCodec;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/**
 * Infdev 20100227: one pyramid in every 1024x1024 blocks. The world seed plays no part. Because of the way the original
 * rounds, only areas with positive coordinates have one.
 */
public final class InfdevPyramidPlacement extends OriginalPlacement {
	public static final MapCodec<InfdevPyramidPlacement> CODEC = MapCodec.unit(InfdevPyramidPlacement::new);

	public InfdevPyramidPlacement() {
		super(64, () -> CODEC);
	}

	/** The centre of the pyramid in the 1024x1024 area of the given chunk. */
	public static BlockPos centre(int chunkX, int chunkZ) {
		int areaX = chunkX >> 6, areaZ = chunkZ >> 6;
		Random random = new Random(areaX + areaZ * 13871);
		int x = (areaX << 10) + 128 + random.nextInt(512);
		int z = (areaZ << 10) + 128 + random.nextInt(512);
		return new BlockPos(x, 0, z);
	}

	@Override
	public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
		return ChunkPos.containing(centre(x, z));
	}

	@Override
	public boolean applyAdditionalChunkRestrictions(int x, int z, long seed) {
		return x >= 0 && z >= 0;
	}
}
