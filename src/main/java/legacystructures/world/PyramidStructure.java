package legacystructures.world;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import legacystructures.placement.InfdevPyramidPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * The brick pyramids of Infdev 20100227. The sides drop one block for every block away from the centre,
 * from the old build limit down, which leaves 127x127 blocks at sea level and 64 blocks above it.
 */
public class PyramidStructure extends Structure {
	public static final MapCodec<PyramidStructure> CODEC = simpleCodec(PyramidStructure::new);
	private static final int TOP = 127;
	private static final int RADIUS = TOP;

	public PyramidStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.PYRAMID;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		if (!Config.get().isEnabled("brick_pyramid")) return Optional.empty();
		ChunkPos chunk = context.chunkPos();
		BlockPos original = InfdevPyramidPlacement.centre(chunk.x(), chunk.z());
		BlockPos centre = ChunkPos.containing(original).equals(chunk) ? original.atY(TOP) : chunk.getMiddleBlockPosition(TOP);
		return Optional.of(new GenerationStub(centre, builder -> builder.addPiece(new Piece(centre))));
	}

	public static class Piece extends StructurePiece {
		private final int centreX, centreZ;

		Piece(BlockPos centre) {
			super(LegacyStructures.PYRAMID_PIECE, 0, new BoundingBox(centre.getX() - RADIUS, TOP - RADIUS, centre.getZ() - RADIUS,
					centre.getX() + RADIUS, TOP, centre.getZ() + RADIUS));
			centreX = centre.getX();
			centreZ = centre.getZ();
		}

		public Piece(CompoundTag tag) {
			super(LegacyStructures.PYRAMID_PIECE, tag);
			centreX = boundingBox.minX() + RADIUS;
			centreZ = boundingBox.minZ() + RADIUS;
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
				BoundingBox chunk, ChunkPos chunkPos, BlockPos reference) {
			BlockState bricks = Blocks.BRICKS.defaultBlockState();
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			for (int x = Math.max(boundingBox.minX(), chunk.minX()); x <= Math.min(boundingBox.maxX(), chunk.maxX()); x++) {
				for (int z = Math.max(boundingBox.minZ(), chunk.minZ()); z <= Math.min(boundingBox.maxZ(), chunk.maxZ()); z++) {
					int distance = Math.max(Math.abs(x - centreX), Math.abs(z - centreZ));
					// As in the original, only air and water become brick.
					for (int y = TOP - distance; y >= boundingBox.minY(); y--) {
						BlockState state = level.getBlockState(pos.set(x, y, z));
						if (state.isAir() || !state.getFluidState().isEmpty() || state.canBeReplaced()) level.setBlock(pos, bricks, 2);
					}
				}
			}
		}
	}
}
