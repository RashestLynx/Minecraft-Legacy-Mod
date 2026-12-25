package legacystructures.mixin;

import java.util.LinkedHashSet;
import java.util.Set;
import legacystructures.originals.Originals;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PackRepository.class)
abstract class PackRepositoryMixin {
	@Shadow
	@Final
	@Mutable
	private Set<RepositorySource> sources;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void legacystructures$addOriginals(RepositorySource[] original, CallbackInfo info) {
		PackType type = null;
		for (RepositorySource source : original) {
			if (source instanceof ServerPacksSource) type = PackType.SERVER_DATA;
			else if (source.getClass().getName().equals("net.minecraft.client.resources.ClientPackSource")) type = PackType.CLIENT_RESOURCES;
		}
		if (type == null) return;
		sources = new LinkedHashSet<>(sources);
		sources.add(Originals.source(type));
	}
}
