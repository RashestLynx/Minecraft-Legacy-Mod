package legacystructures.mixin;

import legacystructures.world.StoneWall;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps ores and structures of the last chunks before the stone wall from reaching into it. */
@Mixin(WorldGenRegion.class)
abstract class WorldGenRegionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Inject(method = "ensureCanWrite", at = @At("HEAD"), cancellable = true)
	private void legacystructures$keepStoneWall(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
		if (StoneWall.isPast(pos.getX() >> 4, pos.getZ() >> 4)
				&& StoneWall.contains(level.dimension(), level.getChunkSource().getGenerator(), pos.getX() >> 4, pos.getZ() >> 4)) info.setReturnValue(false);
	}
}
