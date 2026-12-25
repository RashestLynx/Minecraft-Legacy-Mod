package legacystructures.mixin;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import legacystructures.placement.BetaStrongholdPlacement;
import net.minecraft.core.Holder;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Uses the Beta 1.8 distances for the strongholds of {@link BetaStrongholdPlacement}. */
@Mixin(ChunkGeneratorStructureState.class)
abstract class StructureStateMixin {
	@Shadow @Final private RandomState randomState;
	@Shadow @Final private BiomeSource biomeSource;
	@Shadow @Final private long levelSeed;

	@Inject(method = "generateRingPositions", at = @At("HEAD"), cancellable = true)
	private void legacystructures$betaStrongholds(Holder<StructureSet> set, ConcentricRingsStructurePlacement placement,
			CallbackInfoReturnable<CompletableFuture<List<ChunkPos>>> info) {
		if (placement instanceof BetaStrongholdPlacement beta) {
			info.setReturnValue(CompletableFuture.supplyAsync(() -> beta.positions(levelSeed, biomeSource, randomState), Util.backgroundExecutor()));
		}
	}
}
