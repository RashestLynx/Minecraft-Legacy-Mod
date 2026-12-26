package legacystructures.dimension;

import legacystructures.LegacyStructures;
import legacystructures.block.FunkyPortalBlock;
import legacystructures.block.LegacyBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;

/** The worlds 20w14infinite made of single structure files, with the positions from its code. */
final class EasterEggs {
	private EasterEggs() {
	}

	static void place(LegacyChunkGenerator.Kind kind, WorldGenLevel level, ChunkPos chunk) {
		int x = chunk.getMinBlockX(), z = chunk.getMinBlockZ();
		boolean origin = chunk.x() == 0 && chunk.z() == 0;
		switch (kind) {
			// A house on every tenth block.
			case PERFECTION -> {
				for (int dx = 0; dx < 16; dx++) {
					for (int dz = 0; dz < 16; dz++) {
						if (Math.floorMod(x + dx, 10) == 0 && Math.floorMod(z + dz, 10) == 0) place(level, "9x9", x + dx, 64, z + dz, Rotation.NONE);
					}
				}
			}
			case BRIDGES -> bridges(level, chunk);
			case TERMINAL -> {
				if (origin) place(level, "command.com", 0, 15, 0, Rotation.NONE);
			}
			case ISOLATION -> {
				if (origin) place(level, "house_of_bob", 0, 60, 0, Rotation.NONE);
			}
			case LLAMA -> {
				place(level, "llama", x + 8, 64, z + 8, Rotation.NONE);
				// Its portal went back to the Overworld.
				var portal = LegacyBlocks.FUNKY_PORTAL.defaultBlockState().setValue(FunkyPortalBlock.AXIS, Direction.Axis.Z)
						.setValue(FunkyPortalBlock.DESTINATION, Destination.OVERWORLD);
				for (BlockPos pos : BlockPos.betweenClosed(x + 14, 65, z + 13, x + 14, 67, z + 14)) level.setBlock(pos, portal, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
			case MISSING -> {
				if (chunk.x() == -1 && chunk.z() == -1) place(level, "desire", -6, 64, -26, Rotation.NONE);
			}
			case CONTENT -> {
				if (Math.floorMod(chunk.x(), 32) == 0 && Math.floorMod(chunk.z(), 32) == 0) place(level, "content", x + 8, 64, z + 8, Rotation.NONE);
			}
			default -> {
			}
		}
	}

	/** A tower in every chunk. Whether there is a bridge between two of them depends on the seed and the side they share. */
	private static void bridges(WorldGenLevel level, ChunkPos chunk) {
		int x = chunk.getMinBlockX(), z = chunk.getMinBlockZ(), cx = chunk.x() * 2, cz = chunk.z() * 2;
		for (int y = 0; y < 128; y += 4) place(level, "b_legs", x + 5, y, z + 5, Rotation.NONE);
		place(level, "b_center", x + 5, 128, z + 5, Rotation.NONE);
		if (bridge(level, cx, cz - 1)) place(level, "b_side", x + 10, 128, z + 4, Rotation.CLOCKWISE_180);
		if (bridge(level, cx, cz + 1)) place(level, "b_side", x + 5, 128, z + 11, Rotation.NONE);
		if (bridge(level, cx - 1, cz)) place(level, "b_side", x + 4, 128, z + 5, Rotation.CLOCKWISE_90);
		if (bridge(level, cx + 1, cz)) place(level, "b_side", x + 11, 128, z + 10, Rotation.COUNTERCLOCKWISE_90);
	}

	private static boolean bridge(WorldGenLevel level, int x, int z) {
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
		random.setLargeFeatureSeed(level.getSeed(), x, z);
		return random.nextBoolean();
	}

	private static void place(WorldGenLevel level, String name, int x, int y, int z, Rotation rotation) {
		BlockPos pos = new BlockPos(x, y, z);
		StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation);
		level.getLevel().getServer().getStructureTemplateManager().getOrEmpty(LegacyStructures.id(name))
				.placeInWorld(level, pos, pos, settings, RandomSource.create(pos.asLong()), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}
}
