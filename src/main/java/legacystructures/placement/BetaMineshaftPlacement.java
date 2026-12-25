package legacystructures.placement;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;

/** Beta 1.8: 1 in 80 chunks, less often within 80 chunks of the middle of the world. */
public final class BetaMineshaftPlacement extends OriginalPlacement {
	public static final MapCodec<BetaMineshaftPlacement> CODEC = MapCodec.unit(BetaMineshaftPlacement::new);

	public BetaMineshaftPlacement() {
		super(1, () -> CODEC);
	}

	@Override
	public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
		return new ChunkPos(x, z);
	}

	@Override
	public boolean applyAdditionalChunkRestrictions(int x, int z, long seed) {
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
		random.setLargeFeatureSeed(seed, x, z);
		random.nextInt();
		return random.nextInt(80) == 0 && random.nextInt(80) < Math.max(Math.abs(x), Math.abs(z));
	}
}
