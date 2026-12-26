package legacystructures.export;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntFunction;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import legacystructures.LegacyStructures;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * Runs the generators of the mod in a virtual world and writes down what they place, for the Bedrock add-on.
 * Structures that are made of files or fixed buildings are saved as their parts and plans, the others as a whole.
 */
public final class Exporter implements ModInitializer {
	private static final int GROUND = 64;
	private static final BoundingBox EVERYWHERE = new BoundingBox(-1000, -64, -1000, 1000, 319, 1000);
	private static final ChunkPos START = new ChunkPos(0, 0);
	private final JsonObject pieces = new JsonObject(), layouts = new JsonObject();
	private MinecraftServer server;
	private ServerLevel level;

	/** A flat world for a structure to stand in. */
	private record World(List<FlatLayerInfo> layers, int ground) {
		static World of(int ground, Object... layers) {
			List<FlatLayerInfo> list = new ArrayList<>();
			for (int i = 0; i < layers.length; i += 2) list.add(new FlatLayerInfo((Integer) layers[i], (Block) layers[i + 1]));
			return new World(list, ground);
		}

		BlockState at(int y) {
			int bottom = -64;
			for (FlatLayerInfo layer : layers) {
				if (y < bottom + layer.getHeight() && y >= bottom) return layer.getBlockState();
				bottom += layer.getHeight();
			}
			return Blocks.AIR.defaultBlockState();
		}
	}

	private static final World SURFACE = World.of(GROUND, 124, Blocks.STONE, 3, Blocks.DIRT, 1, Blocks.GRASS_BLOCK);
	private static final World DESERT = World.of(GROUND, 120, Blocks.STONE, 4, Blocks.SANDSTONE, 4, Blocks.SAND);
	private static final World SEA = World.of(GROUND, 104, Blocks.STONE, 3, Blocks.GRAVEL, 21, Blocks.WATER);
	private static final World DEEP = World.of(200, 264, Blocks.STONE);
	private static final World NETHER = World.of(32, 95, Blocks.NETHERRACK, 1, Blocks.NETHERRACK);
	private static final World END = World.of(GROUND, 128, Blocks.END_STONE);

	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(started -> {
			server = started;
			level = server.overworld();
			try {
				run();
				Path out = Path.of(System.getProperty("legacystructures.export", "export"));
				Files.createDirectories(out);
				Files.writeString(out.resolve("pieces.json"), new Gson().toJson(pieces));
				Files.writeString(out.resolve("layouts.json"), new Gson().toJson(layouts));
				LegacyStructures.LOGGER.info("EXPORTED {} pieces", pieces.size());
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			} catch (RuntimeException | ReflectiveOperationException e) {
				LegacyStructures.LOGGER.error("EXPORT FAILED", e);
			}
			server.halt(false);
		});
	}

	private void run() throws ReflectiveOperationException {
		parts("old_village", SURFACE, 48);
		parts("old_desert_village", DESERT, 48);
		parts("igloo_arrows", SURFACE, 48);
		parts("igloo_dashes", SURFACE, 48);
		parts("end_city_beacon", END, 16);
		parts("end_city_pumpkin", END, 16);
		parts("end_city_hopper", END, 16);
		parts("village_potato", SURFACE, 48);
		parts("colosseum", DEEP, 24);
		parts("mine_exit", SURFACE, 12);
		parts("mine_start", SURFACE, 12);
		parts("small_portal_statue", DEEP, 12);
		whole("wool_desert_pyramid", DESERT, 12);
		whole("early_fortress", NETHER, 8);
		whole("plank_mineshaft", DEEP, 10);
		whole("old_mineshaft", DEEP, 10);
		for (String style : List.of("plains", "desert", "savanna", "taiga")) parts("village_" + style + "_1_13", style.equals("desert") ? DESERT : SURFACE, 24);
		parts("village_plains_18w48a", SURFACE, 24);
		for (String style : List.of("desert", "savanna", "snowy", "taiga")) parts("village_" + style + "_18w50a", style.equals("desert") ? DESERT : SURFACE, 24);
		for (String part : List.of("units", "hoglin_stable", "treasure", "bridge")) parts("bastion_" + part + "_20w16a", NETHER, 6);
		parts("ancient_city_22w13a", DEEP, 10);
		parts("warden_arena", DEEP, 4);
		parts("trail_ruins_23w12a", SURFACE, 16);
		for (String version : List.of("23w45a", "1_20_6", "1_21_1")) parts("trial_chambers_" + version, DEEP, 8);
		for (String name : structures("abandoned_camp_")) parts(name, SURFACE, 6);
		templates("nether_fossil_20w06a", true, "20w06a/nether_fossils/fossil_1", "20w06a/nether_fossils/fossil_11");
		templates("dirty_ice_ball", true, "mines/dirty_ice_ball", "mines/dirty_ice_ball_fox", "mines/dirty_ice_ball_golems");
		templates("space_igloo", true, "mines/space_igloo");
		templates("sulfur_spring", true, structureFiles("26_2_snapshot_1/spring/"));
		// The worlds that repeat are exported as one period, the others from the first to the last chunk that has something.
		dimension("perfection", 0, 0, 4, 4);
		dimension("llama", 0, 0, 0, 0);
		dimension("terminal", -2, -2, 4, 4);
		dimension("isolation", -2, -2, 3, 3);
		dimension("missing", -3, -4, 3, 2);
		dimension("content", 0, 0, 2, 2);
		dimension("hub", -6, -6, 6, 6);
		bridges();
		whole("surface_stronghold", SURFACE, 6);
		whole("portatol_buried", "ruined_portatol", "UNDERGROUND", DEEP, 12);
		whole("portatol_surface", "ruined_portatol", "ON_LAND_SURFACE", SURFACE, 28);
		whole("portatol_half_buried", "ruined_portatol", "PARTLY_BURIED", SURFACE, 14);
		whole("portatol_ocean", "ruined_portatol", "ON_OCEAN_FLOOR", SEA, 14);
		whole("portatol_mountain", "ruined_portatol", "IN_MOUNTAIN", DEEP, 14);
		features("quartz_fossil", 64);
		features("tuff_geode", 48);
		library();
		VirtualLevel pod = virtual(END);
		server.registryAccess().lookupOrThrow(Registries.FEATURE).getOrThrow(ResourceKey.create(Registries.FEATURE, LegacyStructures.id("lunar_base"))).value()
				.place(pod.level, generator(END), RandomSource.create(0), BlockPos.ZERO);
		save("lunar_pod", pod, new BlockPos(0, GROUND, 0));
	}

	private List<String> structures(String start) {
		return server.registryAccess().lookupOrThrow(Registries.STRUCTURE).listElementIds().map(ResourceKey::identifier)
				.filter(id -> id.getNamespace().equals(LegacyStructures.ID) && id.getPath().startsWith(start)).map(Identifier::getPath).sorted().toList();
	}

	private String[] structureFiles(String folder) {
		return level.getStructureTemplateManager().listTemplates().filter(id -> id.getNamespace().equals(LegacyStructures.ID) && id.getPath().startsWith(folder))
				.map(Identifier::getPath).sorted().toArray(String[]::new);
	}

	/** Single files, in all four directions or only as they are. The place of the first corner is 0, 0, 0. */
	private void templates(String name, boolean rotate, String... files) {
		JsonArray variants = new JsonArray();
		for (String file : files) {
			StructureTemplate template = level.getStructureTemplateManager().getOrEmpty(LegacyStructures.id(file));
			for (Rotation rotation : rotate ? Rotation.values() : new Rotation[] {Rotation.NONE}) {
				VirtualLevel target = virtual(World.of(-64));
				StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation);
				BoundingBox box = template.getBoundingBox(settings, BlockPos.ZERO);
				BlockPos corner = new BlockPos(-box.minX(), 0, -box.minZ());
				if (name.contains("fossil")) settings.addProcessor(net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor.STRUCTURE_AND_AIR);
				template.placeInWorld(target.level, corner, corner, settings, RandomSource.create(0), 2);
				String key = "template/" + file + "/" + rotation.getSerializedName();
				save(key, target, BlockPos.ZERO);
				JsonObject layout = new JsonObject();
				JsonArray list = new JsonArray();
				list.add(part(key, BlockPos.ZERO, template.getBoundingBox(settings, corner)));
				layout.add("pieces", list);
				variants.add(layout);
			}
		}
		layouts.add(name, variants);
		LegacyStructures.LOGGER.info("{}: {}", name, variants.size());
	}

	private Holder<Structure> structure(String name) {
		return server.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, LegacyStructures.id(name)));
	}

	private FlatLevelSource generator(World world) {
		Holder<net.minecraft.world.level.biome.Biome> biome = server.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
		FlatLevelGeneratorSettings settings = new FlatLevelGeneratorSettings(Optional.empty(), biome, List.of());
		return new FlatLevelSource(settings.withBiomeAndLayers(world.layers, Optional.empty(), biome));
	}

	private StructureStart generate(String name, World world, long seed) {
		Holder<Structure> structure = structure(name);
		FlatLevelSource generator = generator(world);
		var random = level.getChunkSource().randomState();
		return structure.value().generate(structure, Level.OVERWORLD, server.registryAccess(), generator, generator.getBiomeSource(),
				random.createClimateSampler(SamplerContext.EMPTY_UNCACHED), random, level.getStructureTemplateManager(), seed, START, level, biome -> true);
	}

	private VirtualLevel virtual(World world) {
		IntFunction<BlockState> layers = world::at;
		return new VirtualLevel(level, layers, world.ground);
	}

	private void place(VirtualLevel target, StructurePiece piece, World world, long seed, BlockPos reference) {
		piece.postProcess(target.level, level.structureManager(), generator(world), RandomSource.create(seed), EVERYWHERE, START, reference);
	}

	private static BlockPos reference(StructureStart start) {
		BoundingBox first = start.getPieces().getFirst().getBoundingBox();
		return new BlockPos(first.getCenter().getX(), first.minY(), first.getCenter().getZ());
	}

	private void whole(String name, World world, int count) throws ReflectiveOperationException {
		whole(name, name, null, world, count);
	}

	private void whole(String name, String structure, String placement, World world, int count) throws ReflectiveOperationException {
		JsonArray variants = new JsonArray();
		for (long tries = 0; variants.size() < count && tries < count * 200L; tries++) {
			long seed = tries * 0x9E3779B97F4A7C15L;
			StructureStart start = generate(structure, world, seed);
			if (start == null) continue;
			JsonObject layout = new JsonObject();
			if (placement != null) {
				if (!field(start.getPieces().getFirst(), "verticalPlacement").toString().equals(placement)) continue;
			}
			VirtualLevel target = virtual(world);
			for (StructurePiece piece : start.getPieces()) place(target, piece, world, seed, reference(start));
			start.getStructure().afterPlace(target.level, level.structureManager(), generator(world), RandomSource.create(seed), EVERYWHERE, START,
					new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(start.getPieces()));
			String key = name + "/" + variants.size();
			target.supports.clear();
			VirtualLevel empty = new VirtualLevel(level, y -> Blocks.AIR.defaultBlockState(), world.ground);
			for (StructurePiece piece : start.getPieces()) place(empty, piece, world, seed, reference(start));
			target.supports.putAll(empty.supports);
			save(key, target, BlockPos.ZERO);
			JsonArray list = new JsonArray();
			list.add(part(key, BlockPos.ZERO, start.getBoundingBox()));
			layout.add("pieces", list);
			variants.add(layout);
		}
		layouts.add(name, variants);
		LegacyStructures.LOGGER.info("{}: {}", name, variants.size());
	}

	private static JsonObject part(String key, BlockPos pos, BoundingBox box) {
		JsonObject part = new JsonObject();
		part.addProperty("key", key);
		part.add("pos", ints(pos.getX(), pos.getY(), pos.getZ()));
		part.add("box", ints(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()));
		return part;
	}

	private static JsonArray ints(int... values) {
		JsonArray array = new JsonArray();
		for (int value : values) array.add(value);
		return array;
	}

	private void parts(String name, World world, int count) throws ReflectiveOperationException {
		JsonArray variants = new JsonArray();
		for (long tries = 0; variants.size() < count && tries < count * 200L; tries++) {
			long seed = tries * 0x9E3779B97F4A7C15L;
			StructureStart start;
			if (name.equals("colosseum") || name.equals("small_portal_statue")) start = generate(name, DEEP, seed);
			else start = generate(name, world, seed);
			if (start == null || start.getPieces().isEmpty()) continue;
			// Overrun villages are rare, and would need their own copy of every building.
			if (name.endsWith("_1_13") && (boolean) field(start.getPieces().getFirst(), "zombies")) continue;
			boolean basement = start.getPieces().stream().anyMatch(piece -> piece instanceof TemplateStructurePiece t && template(t).endsWith("bottom"));
			JsonArray list = new JsonArray();
			for (StructurePiece piece : start.getPieces()) {
				BoundingBox box = piece.getBoundingBox();
				BlockPos corner = new BlockPos(box.minX(), box.minY(), box.minZ());
				String key;
				JsonObject extra = new JsonObject();
				if (piece instanceof PoolElementStructurePiece pool) {
					key = pool.getElement().toString().replaceAll(".*\\[(?:Left\\[)?(?:Reference\\{ResourceKey\\[[^/]* / )?([a-z0-9_:/.]+).*", "$1");
					if (pool.getElement().getClass().getSimpleName().startsWith("Feature")) key = "feature/" + key + "/" + (tries & 3);
					key += "/" + pool.getRotation().getSerializedName();
					boolean rigid = pool.getElement().getProjection() == StructureTemplatePool.Projection.RIGID;
					extra.addProperty("rigid", rigid);
					if (!pool.getJunctions().isEmpty() && piece != start.getPieces().getFirst()) {
						JigsawJunction parent = pool.getJunctions().getFirst();
						extra.add("from", ints(parent.getSourceX(), parent.getSourceZ()));
						extra.addProperty("parentRigid", parent.getDestProjection() == StructureTemplatePool.Projection.RIGID);
					}
				} else if (piece instanceof TemplateStructurePiece template) {
					key = template(template) + "/" + template.getRotation().getSerializedName();
					if (key.contains("igloo") && key.contains("/top/") && !basement) key += "_closed";
				} else {
					String building = (String) field(piece, "building");
					Direction direction = piece.getOrientation();
					key = "old_village/" + field(piece, "style").toString().toLowerCase(java.util.Locale.ROOT) + "/" + building + "/" + direction.getSerializedName();
					extra.addProperty("road", building.equals("road"));
				}
				if (!key.contains("/road/") && !pieces.has(key)) {
					VirtualLevel target = virtual(world);
					// The snow in the entrance of a closed igloo depends on the ground below it.
					place(target, piece, world, seed, reference(start));
					target.connect();
					VirtualLevel empty = new VirtualLevel(level, y -> Blocks.AIR.defaultBlockState(), world.ground);
					place(empty, piece, world, seed, reference(start));
					target.supports.clear();
					target.supports.putAll(empty.supports);
					save(key, target, corner);
				}
				JsonObject part = part(key, corner, box);
				extra.entrySet().forEach(entry -> part.add(entry.getKey(), entry.getValue()));
				list.add(part);
			}
			JsonObject layout = new JsonObject();
			layout.add("pieces", list);
			variants.add(layout);
		}
		layouts.add(name, variants);
		LegacyStructures.LOGGER.info("{}: {}", name, variants.size());
	}

	private static String template(TemplateStructurePiece piece) {
		try {
			return (String) field(piece, "templateName");
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Object field(Object object, String name) throws ReflectiveOperationException {
		for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
			for (Field field : type.getDeclaredFields()) {
				if (!field.getName().equals(name)) continue;
				field.setAccessible(true);
				return field.get(object);
			}
		}
		throw new NoSuchFieldException(object.getClass() + "." + name);
	}

	/** Everything that the generator of a dimension puts into these chunks, cut at their borders. */
	private void dimension(String name, int minX, int minZ, int maxX, int maxZ) throws ReflectiveOperationException {
		VirtualLevel target = virtual(World.of(-64));
		for (int x = minX - 2; x <= maxX + 2; x++) for (int z = minZ - 2; z <= maxZ + 2; z++) decorate(name, target, new ChunkPos(x, z));
		BoundingBox box = new BoundingBox(minX * 16, 0, minZ * 16, maxX * 16 + 15, 255, maxZ * 16 + 15);
		target.placed.keySet().removeIf(pos -> !box.isInside(pos));
		target.blockEntities.keySet().removeIf(pos -> !box.isInside(pos));
		target.entities.removeIf(entity -> !box.isInside(entity.blockPosition()));
		only(name, target, box);
	}

	private static void decorate(String name, VirtualLevel target, ChunkPos chunk) throws ReflectiveOperationException {
		boolean hub = name.equals("hub");
		Class<?> type = Class.forName("legacystructures.dimension." + (hub ? "Hub" : "EasterEggs"));
		Class<?> kinds = Class.forName("legacystructures.dimension.LegacyChunkGenerator$Kind");
		var place = hub ? type.getDeclaredMethod("place", net.minecraft.world.level.WorldGenLevel.class, ChunkPos.class)
				: type.getDeclaredMethod("place", kinds, net.minecraft.world.level.WorldGenLevel.class, ChunkPos.class);
		place.setAccessible(true);
		if (hub) {
			place.invoke(null, target.level, chunk);
			return;
		}
		for (Object kind : kinds.getEnumConstants()) if (((Enum<?>) kind).name().equalsIgnoreCase(name)) place.invoke(null, kind, target.level, chunk);
	}

	private void only(String name, VirtualLevel target, BoundingBox box) {
		String key = name + "/0";
		save(key, target, BlockPos.ZERO);
		JsonObject layout = new JsonObject();
		JsonArray list = new JsonArray(), variants = new JsonArray();
		list.add(part(key, BlockPos.ZERO, box));
		layout.add("pieces", list);
		variants.add(layout);
		layouts.add(name, variants);
		LegacyStructures.LOGGER.info("{}: {} blocks", name, target.placed.size());
	}

	/** The tower of every chunk, and the halves of its four bridges. */
	private void bridges() {
		record Part(String name, String file, int x, int y, int z, Rotation rotation) {
		}
		for (Part part : List.of(new Part("bridges_north", "b_side", 10, 128, 4, Rotation.CLOCKWISE_180), new Part("bridges_south", "b_side", 5, 128, 11, Rotation.NONE),
				new Part("bridges_west", "b_side", 4, 128, 5, Rotation.CLOCKWISE_90), new Part("bridges_east", "b_side", 11, 128, 10, Rotation.COUNTERCLOCKWISE_90),
				new Part("bridges", "b_center", 5, 128, 5, Rotation.NONE))) {
			VirtualLevel target = virtual(World.of(-64));
			StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(part.rotation);
			if (part.name.equals("bridges")) for (int y = 0; y < 128; y += 4) file(target, "b_legs", new BlockPos(5, y, 5), settings);
			file(target, part.file, new BlockPos(part.x, part.y, part.z), settings);
			only(part.name, target, new BoundingBox(0, 0, 0, 15, 255, 15));
		}
	}

	private void file(VirtualLevel target, String name, BlockPos pos, StructurePlaceSettings settings) {
		level.getStructureTemplateManager().getOrEmpty(LegacyStructures.id(name)).placeInWorld(target.level, pos, pos, settings, RandomSource.create(0), 2);
	}

	/** Features stand at a height of 100, with ground above and below. */
	private void features(String name, int count) {
		var feature = server.registryAccess().lookupOrThrow(Registries.FEATURE)
				.getOrThrow(ResourceKey.create(Registries.FEATURE, LegacyStructures.id(name))).value();
		JsonArray variants = new JsonArray();
		for (int seed = 0; seed < count; seed++) {
			VirtualLevel target = virtual(DEEP);
			feature.place(target.level, generator(DEEP), RandomSource.create(seed * 7919L), new BlockPos(0, 100, 0));
			if (target.placed.isEmpty()) continue;
			String key = name + "/" + variants.size();
			save(key, target, BlockPos.ZERO);
			JsonObject layout = new JsonObject();
			JsonArray list = new JsonArray();
			list.add(part(key, BlockPos.ZERO, new BoundingBox(0, 100, 0, 0, 100, 0)));
			layout.add("pieces", list);
			variants.add(layout);
		}
		layouts.add(name, variants);
	}

	private void library() {
		StructureTemplate room = level.getStructureTemplateManager().getOrEmpty(LegacyStructures.id("library"));
		VirtualLevel target = virtual(World.of(-64));
		room.placeInWorld(target.level, BlockPos.ZERO, BlockPos.ZERO, new StructurePlaceSettings().setRotation(Rotation.NONE), RandomSource.create(0), 2);
		save("library", target, BlockPos.ZERO);
	}

	private void save(String key, VirtualLevel target, BlockPos origin) {
		JsonObject piece = new JsonObject();
		Map<BlockState, Integer> palette = new LinkedHashMap<>();
		JsonArray blocks = new JsonArray(), entities = new JsonArray(), supports = new JsonArray();
		JsonObject blockEntities = new JsonObject();
		target.placed.forEach((pos, state) -> {
			BlockPos at = pos.subtract(origin);
			blocks.add(at.getX());
			blocks.add(at.getY());
			blocks.add(at.getZ());
			blocks.add(palette.computeIfAbsent(state, k -> palette.size()));
			BlockEntity entity = target.blockEntities.get(pos);
			if (entity != null) blockEntities.add(at.getX() + "," + at.getY() + "," + at.getZ(), json(entity.saveWithFullMetadata(server.registryAccess())));
		});
		target.supports.forEach((pos, state) -> {
			BlockPos at = pos.subtract(origin);
			supports.add(at.getX());
			supports.add(at.getY());
			supports.add(at.getZ());
			supports.add(palette.computeIfAbsent(state, k -> palette.size()));
		});
		for (Entity entity : target.entities) {
			TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
			entity.saveWithoutId(output);
			JsonObject json = new JsonObject();
			Identifier type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
			json.addProperty("type", type.toString());
			JsonArray at = new JsonArray();
			at.add(entity.getX() - origin.getX());
			at.add(entity.getY() - origin.getY());
			at.add(entity.getZ() - origin.getZ());
			json.add("pos", at);
			json.add("nbt", json(output.buildResult()));
			entities.add(json);
		}
		JsonArray names = new JsonArray();
		palette.keySet().forEach(state -> names.add(BlockStateParser.serialize(state)));
		piece.add("palette", names);
		piece.add("blocks", blocks);
		if (!supports.isEmpty()) piece.add("supports", supports);
		if (!blockEntities.isEmpty()) piece.add("blockEntities", blockEntities);
		if (!entities.isEmpty()) piece.add("entities", entities);
		pieces.add(key, piece);
	}

	private static com.google.gson.JsonElement json(CompoundTag tag) {
		return NbtOps.INSTANCE.convertTo(JsonOps.INSTANCE, tag);
	}
}
