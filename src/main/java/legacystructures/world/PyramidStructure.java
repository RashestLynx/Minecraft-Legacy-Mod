package legacystructures.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.Optional;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import legacystructures.Scheduler;
import legacystructures.monolith.InfdevCarver;
import legacystructures.placement.InfdevPyramidPlacement;
import legacystructures.placement.InfdevPyramidPlacement.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * The brick pyramids of Infdev, in three versions, see {@link Kind}. The sides drop one block for every block away from the
 * centre, from the old build limit down, which leaves 127x127 blocks at sea level and 64 blocks above it. The very first ones
 * started at 255 instead, so at the build limit they are still 257 blocks wide.
 */
public class PyramidStructure extends Structure {
	public static final MapCodec<PyramidStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(settingsCodec(instance),
			Kind.CODEC.optionalFieldOf("kind", Kind.FINISHED).forGetter(structure -> structure.kind)).apply(instance, PyramidStructure::new));
	private static final int TOP = 127, CUT_OFF_PEAK = 255;
	private static final int RADIUS = TOP, PART = InfdevPyramidPlacement.PART * 16;

	private final Kind kind;

	public PyramidStructure(StructureSettings settings, Kind kind) {
		super(settings);
		this.kind = kind;
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.PYRAMID;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		if (!Config.get().isEnabled(kind.structure)) return Optional.empty();
		ChunkPos chunk = context.chunkPos();
		BlockPos original = InfdevPyramidPlacement.centre(chunk.x(), chunk.z());
		ChunkPos middle = ChunkPos.containing(original);
		if (kind == Kind.CUT_OFF) {
			int partX = chunk.x() - middle.x(), partZ = chunk.z() - middle.z();
			boolean natural = chunk.x() >= 0 && chunk.z() >= 0 && partX % InfdevPyramidPlacement.PART == 0 && partZ % InfdevPyramidPlacement.PART == 0
					&& Math.abs(partX) <= InfdevPyramidPlacement.PART && Math.abs(partZ) <= InfdevPyramidPlacement.PART;
			BlockPos centre = natural ? original.atY(TOP) : chunk.getMiddleBlockPosition(TOP);
			return Optional.of(new GenerationStub(chunk.getMiddleBlockPosition(TOP), builder -> {
				for (int x = -1; x <= 1; x++) {
					for (int z = -1; z <= 1; z++) {
						if (!natural || x * InfdevPyramidPlacement.PART == partX && z * InfdevPyramidPlacement.PART == partZ) {
							builder.addPiece(new Piece(centre, kind, part(centre, x, z), context.seed()));
						}
					}
				}
			}));
		}
		BlockPos centre = middle.equals(chunk) ? original.atY(TOP) : chunk.getMiddleBlockPosition(TOP);
		BoundingBox box = new BoundingBox(centre.getX() - RADIUS, TOP - RADIUS, centre.getZ() - RADIUS, centre.getX() + RADIUS, TOP, centre.getZ() + RADIUS);
		return Optional.of(new GenerationStub(centre, builder -> builder.addPiece(new Piece(centre, kind, box, context.seed()))));
	}

	/** One of 3x3 parts. The outer ones reach down to a height of 47, which is below the ground and most of the sea. */
	private static BoundingBox part(BlockPos centre, int x, int z) {
		int half = PART / 2, outer = CUT_OFF_PEAK - 47;
		return new BoundingBox(centre.getX() + (x < 0 ? -outer : x == 0 ? -half : half), 0, centre.getZ() + (z < 0 ? -outer : z == 0 ? -half : half),
				centre.getX() + (x > 0 ? outer : x == 0 ? half - 1 : -half - 1), TOP, centre.getZ() + (z > 0 ? outer : z == 0 ? half - 1 : -half - 1));
	}

	public static class Piece extends StructurePiece {
		private final int centreX, centreZ;
		private final Kind kind;
		private final long seed;

		Piece(BlockPos centre, Kind kind, BoundingBox box, long seed) {
			super(LegacyStructures.PYRAMID_PIECE, 0, box);
			this.kind = kind;
			this.seed = seed;
			centreX = centre.getX();
			centreZ = centre.getZ();
		}

		public Piece(CompoundTag tag) {
			super(LegacyStructures.PYRAMID_PIECE, tag);
			// Worlds from before there were several kinds only have the box.
			centreX = tag.getIntOr("CentreX", boundingBox.minX() + RADIUS);
			centreZ = tag.getIntOr("CentreZ", boundingBox.minZ() + RADIUS);
			kind = Kind.CODEC.byName(tag.getStringOr("Kind", ""), Kind.FINISHED);
			seed = tag.getLongOr("Seed", 0);
		}

		@Override
		protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
			tag.putInt("CentreX", centreX);
			tag.putInt("CentreZ", centreZ);
			tag.putString("Kind", kind.structure);
			tag.putLong("Seed", seed);
		}

		@Override
		public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
				BoundingBox chunk, ChunkPos chunkPos, BlockPos reference) {
			// With /place this is the real world, and all the chunks at once would freeze it for many seconds.
			if (level instanceof ServerLevel) Scheduler.build(() -> build(level, chunk, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
			else build(level, chunk, Block.UPDATE_CLIENTS);
		}

		private void build(WorldGenLevel level, BoundingBox chunk, int flags) {
			BlockState bricks = Blocks.BRICKS.defaultBlockState();
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			byte[] caves = null;
			int cavesX = 0, cavesZ = 0;
			for (int x = Math.max(boundingBox.minX(), chunk.minX()); x <= Math.min(boundingBox.maxX(), chunk.maxX()); x++) {
				for (int z = Math.max(boundingBox.minZ(), chunk.minZ()); z <= Math.min(boundingBox.maxZ(), chunk.maxZ()); z++) {
					if (kind == Kind.CAVES && (caves == null || cavesX != x >> 4 || cavesZ != z >> 4)) {
						caves = new byte[16 * 16 * 128];
						Arrays.fill(caves, InfdevCarver.STONE);
						InfdevCarver.carve(seed, cavesX = x >> 4, cavesZ = z >> 4, caves, true);
					}
					int distance = Math.max(Math.abs(x - centreX), Math.abs(z - centreZ));
					// The first version left out the very middle.
					if (kind == Kind.CUT_OFF && distance == 0) continue;
					int top = Math.min((kind == Kind.CUT_OFF ? CUT_OFF_PEAK : TOP) - distance, TOP);
					// As in the original, only air and water become brick.
					for (int y = top; y >= boundingBox.minY(); y--) {
						if (caves != null && caves[(x & 15) << 11 | (z & 15) << 7 | y] == InfdevCarver.AIR) continue;
						BlockState state = level.getBlockState(pos.set(x, y, z));
						if (state.isAir() || !state.getFluidState().isEmpty() || state.canBeReplaced()) level.setBlock(pos, bricks, flags);
					}
				}
			}
		}
	}
}
