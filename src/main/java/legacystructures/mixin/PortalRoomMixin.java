package legacystructures.mixin;

import legacystructures.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The glass pillar that marked every stronghold in Beta 1.9 Prerelease 3. */
@Mixin(StrongholdPieces.PortalRoom.class)
abstract class PortalRoomMixin extends StructurePiece {
	private PortalRoomMixin(StructurePieceType type, int depth, BoundingBox box) {
		super(type, depth, box);
	}

	@Inject(method = "postProcess", at = @At("TAIL"))
	private void legacystructures$placeGlassPillar(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox chunk, ChunkPos chunkPos, BlockPos reference, CallbackInfo info) {
		if (!Config.get().glassPillars) return;
		// Starts just above the portal.
		BlockPos.MutableBlockPos pos = getWorldPos(5, 4, 10);
		if (pos.getX() < chunk.minX() || pos.getX() > chunk.maxX() || pos.getZ() < chunk.minZ() || pos.getZ() > chunk.maxZ()) return;
		for (; pos.getY() <= level.getMaxY(); pos.move(Direction.UP)) level.setBlock(pos, Blocks.GLASS.defaultBlockState(), 2);
	}
}
