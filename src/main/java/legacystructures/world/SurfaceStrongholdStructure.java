package legacystructures.world;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Optional;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;

/** A stronghold standing on the ground, the way strongholds were shown before Beta 1.8 came out. */
public class SurfaceStrongholdStructure extends Structure {
	public static final MapCodec<SurfaceStrongholdStructure> CODEC = simpleCodec(SurfaceStrongholdStructure::new);

	public SurfaceStrongholdStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.SURFACE_STRONGHOLD;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		if (!Config.get().isEnabled("surface_stronghold")) return Optional.empty();
		BlockPos start = context.chunkPos().getMiddleBlockPosition(0);
		int ground = context.chunkGenerator().getFirstFreeHeight(start.getX(), start.getZ(), Heightmap.Types.WORLD_SURFACE_WG,
				context.heightAccessor(), context.randomState());
		return Optional.of(new GenerationStub(start.atY(ground), builder -> generate(builder, context)));
	}

	private static void generate(StructurePiecesBuilder builder, GenerationContext context) {
		StructurePiecesBuilder rooms = new StructurePiecesBuilder();
		StrongholdPieces.StartPiece start;
		int attempt = 0;
		do {
			rooms.clear();
			context.random().setLargeFeatureSeed(context.seed() + attempt++, context.chunkPos().x(), context.chunkPos().z());
			StrongholdPieces.resetPieces();
			start = new StrongholdPieces.StartPiece(context.random(), context.chunkPos().getBlockX(2), context.chunkPos().getBlockZ(2));
			rooms.addPiece(start);
			start.addChildren(start, rooms, context.random());
			while (!start.pendingChildren.isEmpty()) {
				start.pendingChildren.remove(context.random().nextInt(start.pendingChildren.size())).addChildren(start, rooms, context.random());
			}
		} while (rooms.isEmpty() || start.portalRoomPiece == null);
		// The ground is rarely flat, so go by the typical height below the rooms.
		int[] heights = rooms.build().pieces().stream().map(piece -> piece.getBoundingBox().getCenter())
				.mapToInt(pos -> context.chunkGenerator().getFirstFreeHeight(pos.getX(), pos.getZ(), Heightmap.Types.WORLD_SURFACE_WG,
						context.heightAccessor(), context.randomState())).sorted().toArray();
		int ground = heights[heights.length / 2];
		rooms.offsetPiecesVertically(ground - rooms.getBoundingBox().minY());
		List<BoundingBox> boxes = rooms.build().pieces().stream().map(StructurePiece::getBoundingBox).toList();
		builder.addPiece(new StoneFillPiece(boxes, rooms.getBoundingBox()));
		rooms.build().pieces().forEach(builder::addPiece);
	}
}
