package legacystructures.world;

import java.util.ArrayList;
import java.util.List;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** Stronghold rooms replace stone and leave out walls where there is air, so above the ground they need some stone first. */
public class StoneFillPiece extends StructurePiece {
	private final List<BoundingBox> boxes;

	StoneFillPiece(List<BoundingBox> boxes, BoundingBox all) {
		super(LegacyStructures.STONE_FILL_PIECE, 0, all);
		this.boxes = boxes;
	}

	public StoneFillPiece(CompoundTag tag) {
		super(LegacyStructures.STONE_FILL_PIECE, tag);
		boxes = new ArrayList<>(tag.read("Boxes", BoundingBox.CODEC.listOf()).orElse(List.of()));
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.store("Boxes", BoundingBox.CODEC.listOf(), boxes);
	}

	@Override
	public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox chunk, ChunkPos chunkPos, BlockPos reference) {
		for (BoundingBox box : boxes) {
			if (!box.intersects(chunk)) continue;
			for (BlockPos pos : BlockPos.betweenClosed(
					Math.max(box.minX(), chunk.minX()), box.minY(), Math.max(box.minZ(), chunk.minZ()),
					Math.min(box.maxX(), chunk.maxX()), box.maxY(), Math.min(box.maxZ(), chunk.maxZ()))) {
				level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
			}
		}
	}
}
