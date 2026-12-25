package legacystructures.placement;

import com.mojang.serialization.MapCodec;
import java.util.function.Supplier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

/**
 * A rule copied from an old version. The game's own type only serves as the base so that {@code /locate} searches the areas.
 */
abstract class OriginalPlacement extends RandomSpreadStructurePlacement {
	private final Supplier<? extends MapCodec<? extends RandomSpreadStructurePlacement>> codec;

	OriginalPlacement(int areaInChunks, Supplier<? extends MapCodec<? extends RandomSpreadStructurePlacement>> codec) {
		super(areaInChunks, 0, RandomSpreadType.LINEAR, 0);
		this.codec = codec;
	}

	/** The only chunk in the area of the given chunk that may have the structure. */
	@Override
	public abstract ChunkPos getPotentialStructureChunk(long seed, int x, int z);

	/** Whether that chunk really has it. */
	@Override
	public abstract boolean applyAdditionalChunkRestrictions(int x, int z, long seed);

	@Override
	@SuppressWarnings("unchecked")
	public MapCodec<RandomSpreadStructurePlacement> codec() {
		return (MapCodec<RandomSpreadStructurePlacement>) codec.get();
	}
}
