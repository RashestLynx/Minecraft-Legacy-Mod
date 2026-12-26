package legacystructures.dimension;

import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The place between the mines of 25w14craftmine. Its rooms came from keys players used on its doors, so there was no fixed plan. Here
 * every room is there once, connected the way the keys did it: see {@code /legacystructures/hub.txt}.
 */
final class Hub {
	private static final int FLOOR = 32;

	private record Room(String name, Rotation rotation, BlockPos pos) {
	}

	private static final List<Room> ROOMS = new ArrayList<>();
	private static final List<BlockPos> OPEN_DOORS = new ArrayList<>();

	static {
		try (InputStream in = Hub.class.getResourceAsStream("/legacystructures/hub.txt");
				BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = reader.readLine()) != null; ) {
				String[] part = line.split(" ");
				switch (part[0]) {
					case "room" -> ROOMS.add(new Room(part[1], switch (part[2]) {
						case "clockwise_90" -> Rotation.CLOCKWISE_90;
						case "180" -> Rotation.CLOCKWISE_180;
						case "counterclockwise_90" -> Rotation.COUNTERCLOCKWISE_90;
						default -> Rotation.NONE;
					}, pos(part, 3)));
					case "open" -> OPEN_DOORS.add(pos(part, 1));
					default -> {
					}
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private Hub() {
	}

	private static BlockPos pos(String[] part, int first) {
		return new BlockPos(Integer.parseInt(part[first]), Integer.parseInt(part[first + 1]), Integer.parseInt(part[first + 2]));
	}

	static void place(WorldGenLevel level, ChunkPos chunk) {
		BoundingBox box = new BoundingBox(chunk.getMinBlockX(), 0, chunk.getMinBlockZ(), chunk.getMaxBlockX(), 255, chunk.getMaxBlockZ());
		// The hall, and a corridor to the west that never ends.
		if (Math.abs(chunk.z()) <= 1 && chunk.x() <= 1) {
			boolean center = chunk.x() >= -1;
			for (int y = FLOOR; y < 256; y += 16) {
				String part = (center ? "center_" : "corridor_") + (y == FLOOR ? "base" : "hat");
				place(level, part, Rotation.NONE, new BlockPos(center ? -16 : chunk.getMinBlockX(), y, -16), box);
			}
		}
		for (Room room : ROOMS) place(level, "room/" + room.name(), room.rotation(), room.pos(), box);
		for (BlockPos door : OPEN_DOORS) {
			for (BlockPos half : List.of(door, door.above())) {
				if (!box.isInside(half)) continue;
				BlockState state = level.getBlockState(half);
				if (state.hasProperty(BlockStateProperties.OPEN)) level.setBlock(half, state.setValue(BlockStateProperties.OPEN, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	private static void place(WorldGenLevel level, String name, Rotation rotation, BlockPos pos, BoundingBox box) {
		StructureTemplate template = level.getLevel().getServer().getStructureTemplateManager().getOrEmpty(LegacyStructures.id("hub/" + name));
		StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setBoundingBox(box);
		if (!template.getBoundingBox(settings, pos).intersects(box)) return;
		template.placeInWorld(level, pos, pos, settings, RandomSource.create(pos.asLong()), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}
}
