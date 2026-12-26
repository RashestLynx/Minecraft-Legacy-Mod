package legacystructures.originals;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;

/**
 * Structures that only exist as files in old versions of the game. Those files are Mojang's, so the mod does not
 * contain them. It gets them from Mojang's own servers once and keeps the converted result in a pack in the game folder.
 */
public final class Originals {
	private static final String ID = "legacystructures_originals";

	/**
	 * @param files where each file goes
	 * @param folders the same for everything in a folder
	 * @param renames beginnings of names that change, so that several versions of a structure can exist next to each other
	 */
	private record Version(String name, String sha1, int size, Map<String, String> files, Map<String, String> folders, Map<String, String> renames) {
	}

	private Originals() {
	}

	private static Path directory() {
		return FabricLoader.getInstance().getGameDir().resolve(ID);
	}

	/** Whether the pack is there. */
	public static boolean exist() {
		return Files.exists(directory().resolve("version.txt"));
	}

	/** Creates the pack if this is the first start with this version of the mod and the game. */
	public static void prepare() {
		Path directory = directory(), temporary = directory.resolveSibling(ID + ".tmp"), marker = directory.resolve("version.txt");
		String version = FabricLoader.getInstance().getModContainer(LegacyStructures.ID).orElseThrow().getMetadata().getVersion().getFriendlyString()
				+ " for " + SharedConstants.getCurrentVersion().id();
		try {
			if (Files.exists(marker) && Files.readString(marker).equals(version)) return;
			if (!Config.get().downloadOriginals) {
				LegacyStructures.LOGGER.warn("downloadOriginals is off, so the structures that need Mojang's original files will not generate");
				return;
			}
			LegacyStructures.LOGGER.info("Getting the original structure files from Mojang, this only happens once");
			long start = System.nanoTime();
			delete(temporary);
			create(temporary);
			Files.writeString(temporary.resolve("version.txt"), version);
			delete(directory);
			Files.move(temporary, directory);
			LegacyStructures.LOGGER.info("Got the original structure files in {} ms", (System.nanoTime() - start) / 1_000_000);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (IOException | ExecutionException | RuntimeException e) {
			LegacyStructures.LOGGER.error("Could not get the original structure files. The structures that need them will not generate. "
					+ "The next start tries again", e);
		}
	}

	private static void create(Path root) throws IOException, InterruptedException, ExecutionException {
		List<Version> versions = readList();
		List<String> targets = versions.stream().flatMap(version -> version.files().values().stream()).toList();
		Converter converter = new Converter(targets);
		HttpClient.Builder builder = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15));
		if (ProxySelector.getDefault() != null) builder.proxy(ProxySelector.getDefault());
		try (HttpClient http = builder.build(); ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			List<Future<Void>> tasks = new ArrayList<>();
			for (Version version : versions) {
				tasks.add(executor.submit((Callable<Void>) () -> {
					ClientJar jar = new ClientJar(http, version.sha1(), version.size());
					Map<String, String> targetsBySource = new LinkedHashMap<>(version.files());
					for (Map.Entry<String, String> folder : version.folders().entrySet()) {
						for (String name : jar.names()) {
							if (!name.startsWith(folder.getKey()) || name.endsWith("/")) continue;
							targetsBySource.put(name, folder.getValue() + name.substring(folder.getKey().length()));
						}
					}
					Map<String, byte[]> files = jar.read(targetsBySource.keySet());
					for (Map.Entry<String, String> file : targetsBySource.entrySet()) {
						write(root.resolve(file.getValue()), converter.convert(file.getValue(), files.get(file.getKey()), version.renames()));
					}
					LegacyStructures.LOGGER.info("Got {} files of {}", files.size(), version.name());
					return null;
				}));
			}
			for (Future<Void> task : tasks) task.get();
		}
		copyOwnFiles(root);
		writeMetadata(root);
	}

	private static List<Version> readList() throws IOException {
		List<Version> versions = new ArrayList<>();
		try (InputStream in = Originals.class.getResourceAsStream("/legacystructures/originals.txt");
				BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = reader.readLine()) != null; ) {
				if (line.isBlank() || line.startsWith("#")) continue;
				String[] part = line.split(" ");
				switch (part[0]) {
					case "version" -> versions.add(new Version(part[1], part[2], Integer.parseInt(part[3]),
							new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>()));
					case "all" -> versions.getLast().folders().put(part[1], part[2]);
					case "rename" -> versions.getLast().renames().put(part[1], part[2]);
					default -> versions.getLast().files().put(part[0], part[1]);
				}
			}
		}
		return versions;
	}

	/** Structures, structure sets and so on that only make sense together with the original files. */
	private static void copyOwnFiles(Path root) throws IOException {
		Path source = FabricLoader.getInstance().getModContainer(LegacyStructures.ID).orElseThrow().findPath("legacystructures/pack").orElseThrow();
		try (Stream<Path> files = Files.walk(source)) {
			for (Path file : files.filter(Files::isRegularFile).toList()) {
				write(root.resolve(source.relativize(file).toString()), Files.readAllBytes(file));
			}
		}
	}

	private static void writeMetadata(Path root) throws IOException {
		int resources = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES).major();
		int data = SharedConstants.getCurrentVersion().packVersion(PackType.SERVER_DATA).major();
		JsonArray min = new JsonArray(), max = new JsonArray();
		min.add(Math.min(resources, data));
		min.add(0);
		max.add(Math.max(resources, data));
		max.add(999);
		JsonObject pack = new JsonObject(), json = new JsonObject();
		pack.addProperty("description", "Mojang's original files for Legacy Structures");
		pack.add("min_format", min);
		pack.add("max_format", max);
		json.add("pack", pack);
		write(root.resolve("pack.mcmeta"), json.toString().getBytes(StandardCharsets.UTF_8));
	}

	private static void write(Path file, byte[] data) throws IOException {
		Files.createDirectories(file.getParent());
		Files.write(file, data);
	}

	private static void delete(Path directory) throws IOException {
		if (!Files.exists(directory)) return;
		try (Stream<Path> files = Files.walk(directory)) {
			for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
		}
	}

	/** Offers the pack to the game, always switched on. */
	public static RepositorySource source(PackType type) {
		return consumer -> {
			Path directory = directory();
			if (!Files.exists(directory.resolve("version.txt"))) return;
			PackLocationInfo location = new PackLocationInfo(ID, Component.literal("Legacy Structures originals"), PackSource.BUILT_IN, Optional.empty());
			Pack pack = Pack.readMetaAndCreate(location, new PathPackResources.PathResourcesSupplier(directory), type,
					new PackSelectionConfig(true, Pack.Position.TOP, false));
			if (pack != null) consumer.accept(pack);
		};
	}
}
