package legacystructures;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** Settings in {@code config/legacystructures.json}. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Config instance;

	/** "mossy_cobblestone" (January 2010), "planks" (February 2010) or "none". */
	public String startingHouse = "mossy_cobblestone";
	/** Fill the mossy cobblestone house with its original chests, including 54 stacks of TNT. */
	public boolean startingHouseChests = true;
	public boolean obsidianWalls = true;
	public boolean glassPillars = true;
	public boolean monsterHouses = true;
	public boolean lunarBases = true;
	/** Fetch the removed structure files from Mojang's servers the first time the game starts. */
	public boolean downloadOriginals = true;
	/** Structures that should not generate, for example "brick_pyramid". */
	public List<String> disabledStructures = List.of();

	public static synchronized Config get() {
		if (instance == null) instance = load(FabricLoader.getInstance().getConfigDir().resolve("legacystructures.json"));
		return instance;
	}

	private static Config load(Path file) {
		Config config = new Config();
		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file)) {
				Config read = GSON.fromJson(reader, Config.class);
				if (read != null) config = read;
			} catch (IOException | RuntimeException e) {
				LegacyStructures.LOGGER.error("Could not read {}, using the defaults", file, e);
				return config;
			}
		}
		try {
			Files.createDirectories(file.getParent());
			try (Writer writer = Files.newBufferedWriter(file)) {
				GSON.toJson(config, writer);
			}
		} catch (IOException e) {
			LegacyStructures.LOGGER.warn("Could not write {}", file, e);
		}
		return config;
	}

	public boolean isEnabled(String structure) {
		return disabledStructures == null || !disabledStructures.contains(structure);
	}
}
