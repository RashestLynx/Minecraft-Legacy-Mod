package legacystructures.village;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** A village building, read from {@code /legacystructures/old_village/<name>.txt}. */
final class Layout {
	private static final Map<String, Layout> CACHE = new ConcurrentHashMap<>();

	record Voxel(int x, int y, int z, String block) {
	}

	record Villagers(int x, int z, int count) {
	}

	int width, height, depth;
	String foundation;
	String step = "cobblestone_stairs[facing=north]";
	Villagers villagers;
	final List<Integer> steps = new ArrayList<>();
	final List<Voxel> voxels = new ArrayList<>();
	/** Columns of the footprint that get a foundation below and air above. */
	final List<int[]> footprint = new ArrayList<>();

	static Layout get(String name) {
		return CACHE.computeIfAbsent(name, Layout::read);
	}

	private static Layout read(String name) {
		String path = "/legacystructures/old_village/" + name + ".txt";
		try (InputStream in = Layout.class.getResourceAsStream(path)) {
			if (in == null) throw new IllegalStateException("Missing " + path);
			return parse(name, new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static Layout parse(String name, BufferedReader reader) throws IOException {
		Layout layout = new Layout();
		Map<Character, String> key = new HashMap<>();
		int ox = 0, oy = 0, oz = 0, y = -1, z = 0;
		for (String line; (line = reader.readLine()) != null; ) {
			if (line.startsWith("|")) {
				for (int i = 1; i < line.length(); i++) {
					if (line.charAt(i) != ' ') layout.voxels.add(new Voxel(ox + i - 1, oy + y, oz + z, key.get(line.charAt(i))));
				}
				z++;
				continue;
			}
			String[] part = line.split(" ", 3);
			switch (part[0]) {
				case "layer" -> {
					y++;
					z = 0;
				}
				case "size" -> {
					int[] size = ints(line);
					layout.width = size[0];
					layout.height = size[1];
					layout.depth = size[2];
				}
				case "origin" -> {
					int[] origin = ints(line);
					ox = origin[0];
					oy = origin[1];
					oz = origin[2];
				}
				case "foundation" -> layout.foundation = part[1];
				case "steps" -> {
					for (int x : ints(line)) layout.steps.add(x);
				}
				case "step" -> layout.step = part[1];
				case "villagers" -> {
					int[] v = ints(line);
					layout.villagers = new Villagers(v[0], v[1], v[2]);
				}
				case "key" -> key.put(part[1].charAt(0), part[2]);
				default -> throw new IllegalStateException("Unknown line in " + name + ": " + line);
			}
		}
		// The original only supports the main part of the butcher's shop, not its garden, and the
		// large house is L-shaped.
		String building = name.substring(name.indexOf('/') + 1);
		int foundationDepth = switch (building) {
			case "butcher" -> 5;
			case "large_house" -> 11;
			default -> layout.depth;
		};
		if (layout.foundation != null) {
			for (int fz = 0; fz < foundationDepth; fz++) {
				for (int fx = 0; fx < layout.width; fx++) {
					if (!building.equals("large_house") || fz < 5 || fx >= 2) layout.footprint.add(new int[] {fx, fz});
				}
			}
		}
		return layout;
	}

	private static int[] ints(String line) {
		String[] part = line.split(" ");
		int[] result = new int[part.length - 1];
		for (int i = 0; i < result.length; i++) result[i] = Integer.parseInt(part[i + 1]);
		return result;
	}
}
