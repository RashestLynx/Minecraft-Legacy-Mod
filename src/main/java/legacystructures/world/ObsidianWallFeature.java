package legacystructures.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/** The walls of Infdev 20100227: along X=0 and Z=0 the ground is obsidian, up to two blocks above the surface. */
public record ObsidianWallFeature() implements Feature {
	public static final MapCodec<ObsidianWallFeature> CODEC = MapCodec.unit(ObsidianWallFeature::new);

	@Override
	public MapCodec<ObsidianWallFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		ChunkPos chunk = ChunkPos.containing(origin);
		if (chunk.x() != 0 && chunk.z() != 0) return false;
		for (int i = 0; i < 16; i++) {
			if (chunk.x() == 0) placeColumn(level, 0, chunk.getMinBlockZ() + i);
			if (chunk.z() == 0) placeColumn(level, chunk.getMinBlockX() + i, 0);
		}
		return true;
	}

	private static void placeColumn(WorldGenLevel level, int x, int z) {
		BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
		int surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, surface + 1, z);
		for (; pos.getY() >= level.getMinY(); pos.move(0, -1, 0)) {
			BlockState state = level.getBlockState(pos);
			boolean solid = !state.isAir() && state.getFluidState().isEmpty() && !state.is(Blocks.BEDROCK);
			if (pos.getY() >= surface || solid) level.setBlock(pos, obsidian, 2);
		}
	}
}
