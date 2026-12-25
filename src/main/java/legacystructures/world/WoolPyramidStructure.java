package legacystructures.world;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import legacystructures.Config;
import legacystructures.LegacyStructures;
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
import net.minecraft.world.level.levelgen.structure.SinglePieceStructure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;

/** The desert pyramid of 1.3 to 1.5: wool instead of terracotta, and no buried room with suspicious sand. */
public class WoolPyramidStructure extends SinglePieceStructure {
	public static final MapCodec<WoolPyramidStructure> CODEC = simpleCodec(WoolPyramidStructure::new);

	public WoolPyramidStructure(StructureSettings settings) {
		super(Piece::new, 21, 21, settings);
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.WOOL_PYRAMID;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		return Config.get().isEnabled("wool_desert_pyramid") ? super.findGenerationPoint(context) : Optional.empty();
	}

	public static class Piece extends DesertPyramidPiece {
		private boolean finished;

		Piece(RandomSource random, int x, int z) {
			super(random, x, z);
		}

		public Piece(CompoundTag tag) {
			super(tag);
		}

		@Override
		public StructurePieceType getType() {
			return LegacyStructures.WOOL_PYRAMID_PIECE;
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
				BoundingBox chunk, ChunkPos chunkPos, BlockPos reference) {
			finished = false;
			super.postProcess(level, structures, generator, random, chunk, chunkPos, reference);
		}

		@Override
		protected void placeBlock(WorldGenLevel level, BlockState state, int x, int y, int z, BoundingBox chunk) {
			if (finished) return;
			if (state.is(Blocks.DYED_TERRACOTTA.orange())) state = Blocks.WOOL.orange().defaultBlockState();
			else if (state.is(Blocks.DYED_TERRACOTTA.blue())) state = Blocks.WOOL.blue().defaultBlockState();
			super.placeBlock(level, state, x, y, z, chunk);
			// The last block of the treasure room. Everything after it belongs to the room that was added in 1.20.
			if (x == 10 && y == -11 && z == 13) finished = true;
		}
	}
}
