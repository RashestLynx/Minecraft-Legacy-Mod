package legacystructures.mixin;

import legacystructures.Config;
import legacystructures.world.GlassPillar;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The other glass pillar of Beta 1.9 Prerelease 3, at the stairs every stronghold starts with. */
@Mixin(StrongholdPieces.StairsDown.class)
abstract class StrongholdStairsMixin extends StructurePiece {
	@Shadow
	@Final
	private boolean isSource;

	private StrongholdStairsMixin(StructurePieceType type, int depth, BoundingBox box) {
		super(type, depth, box);
	}

	@Inject(method = "postProcess", at = @At("TAIL"))
	private void legacystructures$placeGlassPillar(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox chunk, ChunkPos chunkPos, BlockPos reference, CallbackInfo info) {
		// Starts at the bricks of the ceiling.
		if (isSource && Config.get().glassPillars) GlassPillar.place(level, getWorldPos(2, 10, 2), chunk);
	}
}
