package legacystructures.mixin;

import legacystructures.world.StoneWall;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The stone wall takes the place of all decoration, so nothing can be built into it. */
@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
	@Inject(method = "applyBiomeDecoration", at = @At("HEAD"), cancellable = true)
	private void legacystructures$stoneWall(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo info) {
		if (!StoneWall.contains(level.getLevel().dimension(), (ChunkGenerator) (Object) this, chunk.getPos().x(), chunk.getPos().z())) return;
		StoneWall.fill(chunk);
		info.cancel();
	}
}
