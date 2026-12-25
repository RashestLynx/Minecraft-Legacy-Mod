package legacystructures.world;

import com.mojang.serialization.MapCodec;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/** The small pod that turned into a base when somebody stepped on it, from the 2023 April Fools' snapshot. */
public record LunarBaseFeature() implements Feature {
	public static final MapCodec<LunarBaseFeature> CODEC = MapCodec.unit(LunarBaseFeature::new);
	private static final String DROPPER_NAME = "block.legacystructures.dropper.lunar";

	@Override
	public MapCodec<LunarBaseFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		BlockPos pos = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE_WG, origin);
		// There is no void on the moon, but there is one in the End.
		if (pos.getY() <= level.getMinY() + 1) return false;
		placePod(level, pos);
		return true;
	}

	static void placePod(WorldGenLevel level, BlockPos pos) {
		set(level, pos, "iron_trapdoor[half=top]");
		set(level, pos.north().east(), "polished_basalt[axis=x]");
		set(level, pos.north(), "iron_chain[axis=x]");
		set(level, pos.north().west(), "polished_basalt[axis=x]");
		set(level, pos.south().east(), "polished_basalt[axis=x]");
		set(level, pos.south(), "iron_chain[axis=x]");
		set(level, pos.south().west(), "polished_basalt[axis=x]");
		BlockPos dropper = pos.above();
		set(level, dropper, "dropper");
		set(level, dropper.above(), "light_weighted_pressure_plate");
		set(level, dropper.north(), "smooth_quartz_slab");
		set(level, dropper.south(), "smooth_quartz_slab");
		set(level, dropper.east(), "iron_bars[west=true]");
		set(level, dropper.west(), "iron_bars[east=true]");
		set(level, dropper.east().above(), "end_rod");
		set(level, dropper.west().above(), "lightning_rod[facing=down]");
		setName(level.getBlockEntity(dropper), DROPPER_NAME);
	}

	private static void set(WorldGenLevel level, BlockPos pos, String state) {
		level.setBlock(pos, legacystructures.States.of(state), 2);
	}

	static void setName(BlockEntity entity, String key) {
		if (entity == null) return;
		entity.applyComponents(DataComponentMap.builder().set(DataComponents.CUSTOM_NAME, Component.translatable(key)).build(),
				net.minecraft.core.component.DataComponentPatch.EMPTY);
		entity.setChanged();
	}

	/** Called when a player steps on a golden pressure plate. */
	public static void steppedOn(Level level, BlockPos plate) {
		BlockPos dropper = plate.below();
		if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(dropper) instanceof net.minecraft.world.level.block.entity.DropperBlockEntity entity)) return;
		if (entity.getCustomName() == null || !(entity.getCustomName().getContents() instanceof TranslatableContents name) || !name.getKey().equals(DROPPER_NAME)) return;
		LegacyStructures.LOGGER.debug("Building a lunar base at {}", dropper);
		level.removeBlock(dropper, false);
		LunarBase.launch(server, dropper.below());
	}
}
