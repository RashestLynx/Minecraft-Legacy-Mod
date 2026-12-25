package legacystructures;

import java.util.List;
import java.util.Set;
import legacystructures.block.FunkyPortalBlock;
import legacystructures.block.LegacyBlocks;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class LegacyStructuresClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		BlockColorRegistry.register(List.of(new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return state.getValue(FunkyPortalBlock.DESTINATION).color;
			}

			@Override
			public Set<Property<?>> relevantProperties() {
				return Set.of(FunkyPortalBlock.DESTINATION);
			}
		}), LegacyBlocks.FUNKY_PORTAL);
		// Their texture is gray, like that of oak leaves.
		BlockColorRegistry.register(List.of(BlockTintSources.foliage()), BuiltInRegistries.BLOCK.getValue(LegacyStructures.id("potato_leaves")));
	}
}
