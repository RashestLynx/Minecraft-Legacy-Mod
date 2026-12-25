package legacystructures.mixin;

import legacystructures.world.LunarBaseFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BasePressurePlateBlock.class)
abstract class PressurePlateMixin {
	@Inject(method = "entityInside", at = @At("TAIL"))
	private void legacystructures$buildLunarBase(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects,
			boolean precise, CallbackInfo info) {
		if (!level.isClientSide() && entity instanceof Player && state.is(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE)) LunarBaseFeature.steppedOn(level, pos);
	}
}
