package legacystructures.mixin;

import legacystructures.Config;
import legacystructures.LegacyStructures;
import legacystructures.world.StoneWall;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

/** Lets the settings switch off structures that use the game's own structure types. */
@Mixin(Structure.class)
abstract class StructureMixin {
	@Inject(method = "generate", at = @At("HEAD"), cancellable = true)
	private void legacystructures$skipDisabled(Holder<Structure> structure, ResourceKey<Level> dimension, HolderGetter.Provider registries,
			ChunkGenerator generator, BiomeSource biomes, Climate.Sampler sampler, RandomState randomState, StructureTemplateManager templates,
			long seed, ChunkPos chunk, LevelHeightAccessor height, Predicate<Holder<Biome>> validBiome,
			CallbackInfoReturnable<StructureStart> info) {
		Identifier id = structure.unwrapKey().map(ResourceKey::identifier).orElse(null);
		if (id != null && id.getNamespace().equals(LegacyStructures.ID) && !Config.get().isEnabled(id.getPath())) info.setReturnValue(null);
		// Nothing stands inside of the stone wall, so /locate should not find anything there.
		else if (StoneWall.contains(dimension, generator, chunk.x(), chunk.z())) info.setReturnValue(null);
	}
}
