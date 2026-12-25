package legacystructures.mixin;

import legacystructures.block.FunkyPortalBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Throwing a book into a Nether portal changed where it leads in the 2020 April Fools' snapshot. */
@Mixin(NetherPortalBlock.class)
abstract class NetherPortalBlockMixin {
	@Inject(method = "entityInside", at = @At("HEAD"), cancellable = true)
	private void legacystructures$readBook(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects,
			boolean precise, CallbackInfo info) {
		if (!level.isClientSide() && entity instanceof ItemEntity item && FunkyPortalBlock.readBook(level, pos, state, item)) info.cancel();
	}
}
