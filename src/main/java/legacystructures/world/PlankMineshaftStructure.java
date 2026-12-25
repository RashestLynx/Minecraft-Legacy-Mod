package legacystructures.world;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.MineshaftStructure;

/** Mineshafts as they were first shown: with oak planks as supports instead of fences. */
public class PlankMineshaftStructure extends MineshaftStructure {
	public static final MapCodec<PlankMineshaftStructure> CODEC = simpleCodec(PlankMineshaftStructure::new);

	public PlankMineshaftStructure(StructureSettings settings) {
		super(settings, Type.NORMAL);
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.PLANK_MINESHAFT;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		return Config.get().isEnabled("plank_mineshaft") ? super.findGenerationPoint(context) : Optional.empty();
	}

	@Override
	public void afterPlace(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox chunk, ChunkPos chunkPos, PiecesContainer pieces) {
		BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
		for (StructurePiece piece : pieces.pieces()) {
			BoundingBox box = piece.getBoundingBox();
			if (!box.intersects(chunk)) continue;
			for (int x = Math.max(box.minX(), chunk.minX()); x <= Math.min(box.maxX(), chunk.maxX()); x++) {
				for (int z = Math.max(box.minZ(), chunk.minZ()); z <= Math.min(box.maxZ(), chunk.maxZ()); z++) {
					for (int y = box.minY(); y <= box.maxY(); y++) {
						BlockPos pos = new BlockPos(x, y, z);
						if (level.getBlockState(pos).is(Blocks.OAK_FENCE)) level.setBlock(pos, planks, 2);
					}
					// Pillars below the floor and chains to the ceiling came later.
					clear(level, new BlockPos(x, box.minY() - 2, z), Direction.DOWN, Blocks.OAK_LOG);
					clear(level, new BlockPos(x, box.minY(), z), Direction.UP, Blocks.IRON_CHAIN);
				}
			}
		}
	}

	private static void clear(WorldGenLevel level, BlockPos start, Direction direction, Block block) {
		BlockPos.MutableBlockPos pos = start.mutable();
		// Chains start somewhere above the floor of the corridor.
		if (direction == Direction.UP) for (int i = 0; i < 5 && !level.getBlockState(pos).is(block); i++) pos.move(direction);
		while (level.getBlockState(pos).is(block)) {
			level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
			pos.move(direction);
		}
	}
}
