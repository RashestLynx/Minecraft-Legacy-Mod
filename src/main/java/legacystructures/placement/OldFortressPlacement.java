package legacystructures.placement;

import com.mojang.serialization.MapCodec;
import java.util.Random;
import net.minecraft.world.level.ChunkPos;

/** Beta 1.9 and 1.0: a third of all areas of 16x16 chunks have a Nether fortress. */
public final class OldFortressPlacement extends OriginalPlacement {
	public static final MapCodec<OldFortressPlacement> CODEC = MapCodec.unit(OldFortressPlacement::new);

	public OldFortressPlacement() {
		super(16, () -> CODEC);
	}

	@Override
	public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
		Random random = area(seed, x, z);
		random.nextInt(3);
		int chunkX = (x >> 4 << 4) + 4 + random.nextInt(8);
		return new ChunkPos(chunkX, (z >> 4 << 4) + 4 + random.nextInt(8));
	}

	@Override
	public boolean applyAdditionalChunkRestrictions(int x, int z, long seed) {
		return area(seed, x, z).nextInt(3) == 0;
	}

	private static Random area(long seed, int x, int z) {
		Random random = new Random((x >> 4) ^ (z >> 4) << 4 ^ seed);
		random.nextInt();
		return random;
	}
}
