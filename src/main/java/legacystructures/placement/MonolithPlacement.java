package legacystructures.placement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.List;
import legacystructures.monolith.Monoliths;
import net.minecraft.world.level.ChunkPos;

/** Infdev 20100618: monoliths are where that version's terrain generator goes wrong for the seed of this world. */
public final class MonolithPlacement extends OriginalPlacement {
	public static final MapCodec<MonolithPlacement> CODEC = Codec.BOOL.optionalFieldOf("void", false).xmap(MonolithPlacement::new, placement -> placement.overVoid);

	private final boolean overVoid;

	public MonolithPlacement(boolean overVoid) {
		super(Monoliths.AREA, () -> CODEC);
		this.overVoid = overVoid;
	}

	@Override
	public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
		List<Monoliths.Site> sites = Monoliths.inArea(seed, x, z, overVoid);
		// The game asks about every chunk, and an area can have more than one monolith.
		for (Monoliths.Site site : sites) {
			if (site.chunk().x() == x && site.chunk().z() == z) return site.chunk();
		}
		return sites.isEmpty() ? new ChunkPos(x, z) : sites.getFirst().chunk();
	}

	@Override
	public boolean applyAdditionalChunkRestrictions(int x, int z, long seed) {
		return !Monoliths.at(seed, x, z, overVoid).isEmpty();
	}
}
