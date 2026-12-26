package legacystructures.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Beta 1.9 Prerelease 3 marked strongholds with glass up to the sky, one pillar at the entrance and one at the portal. */
public final class GlassPillar {
	private GlassPillar() {
	}

	public static void place(WorldGenLevel level, BlockPos start, BoundingBox chunk) {
		if (start.getX() < chunk.minX() || start.getX() > chunk.maxX() || start.getZ() < chunk.minZ() || start.getZ() > chunk.maxZ()) return;
		for (int y = start.getY(); y <= level.getMaxY(); y++) level.setBlock(start.atY(y), Blocks.GLASS.defaultBlockState(), 2);
	}
}
