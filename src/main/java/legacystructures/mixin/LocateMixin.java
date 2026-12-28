package legacystructures.mixin;

import java.util.List;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Structures that are switched off are nowhere, and looking for them everywhere would stop the game for minutes. */
@Mixin(ChunkGenerator.class)
abstract class LocateMixin {
	@ModifyVariable(method = "findNearestMapStructure", at = @At("HEAD"), argsOnly = true)
	private HolderSet<Structure> legacystructures$skipDisabled(HolderSet<Structure> wanted) {
		List<Holder<Structure>> enabled = wanted.stream().filter(LocateMixin::legacystructures$isEnabled).toList();
		return enabled.size() == wanted.size() ? wanted : HolderSet.direct(enabled);
	}

	private static boolean legacystructures$isEnabled(Holder<Structure> structure) {
		return structure.unwrapKey().map(key -> !key.identifier().getNamespace().equals(LegacyStructures.ID)
				|| Config.get().isEnabled(key.identifier().getPath())).orElse(true);
	}
}
