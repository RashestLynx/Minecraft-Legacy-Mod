package legacystructures.originals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.DSL;
import com.mojang.serialization.Dynamic;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.References;

/** Makes the files of old versions readable for the current one, and moves their names to this mod's namespace. */
final class Converter {
	private static final String NAMESPACE = "legacystructures:";
	/** The data version of worlds from before versions were stored. */
	private static final int UNVERSIONED = 99;
	/** 1.13.2. Blocks have names since 1.13, and from there on the game can update whole structure files. */
	private static final int FLATTENED = 1631;
	private static final Map<String, String> REPLACEMENTS = Map.of(
			// Mobs and loot of the poisonous potato update that do not exist any more.
			"minecraft:plaguewhale", "minecraft:elder_guardian",
			"minecraft:mega_spud", "minecraft:slime",
			"minecraft:toxifin", "minecraft:guardian",
			"minecraft:chests/ruined_portatol", "minecraft:chests/ruined_portal",
			"minecraft:chests/village/village_potato_house", "minecraft:chests/village/village_plains_house",
			// The block that took players out of a mine. The dimension it led to is gone.
			"minecraft:mine_travelling_block", "minecraft:air");
	/** Air one could carry around on the moon. */
	private static final Set<String> MISSING_ITEMS = Set.of("minecraft:air_block", "minecraft:packed_air");
	private static final Set<String> POTATO_MOBS = Set.of("minecraft:plaguewhale", "minecraft:mega_spud", "minecraft:toxifin");

	/** Names, without namespace, that belong to this mod: blocks, models, textures, structures and pools. */
	private final Set<String> ownNames = new HashSet<>();

	Converter(Iterable<String> targets) {
		for (String target : targets) {
			String[] part = target.split("/", 4);
			String path = part[3].substring(0, part[3].indexOf('.'));
			switch (part[2]) {
				case "blockstates", "models", "textures", "structure" -> ownNames.add(path);
				case "worldgen" -> ownNames.add(path.substring("template_pool/".length()));
				case "loot_table" -> {
				}
				default -> throw new IllegalArgumentException(target);
			}
		}
	}

	byte[] convert(String target, byte[] data) throws IOException {
		if (target.endsWith(".nbt")) return convertStructure(data);
		if (target.endsWith(".json")) return convertJson(target, data);
		return data;
	}

	private String rename(String name) {
		String replacement = REPLACEMENTS.get(name);
		if (replacement != null) return replacement;
		int end = name.indexOf('[');
		String plain = end < 0 ? name : name.substring(0, end);
		if (plain.startsWith("minecraft:")) plain = plain.substring("minecraft:".length());
		else if (!plain.contains("/")) return name;
		return ownNames.contains(plain) ? NAMESPACE + plain + (end < 0 ? "" : name.substring(end)) : name;
	}

	private byte[] convertJson(String target, byte[] data) {
		JsonElement json = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
		if (target.contains("/template_pool/")) convertPool(json.getAsJsonObject());
		if (target.contains("/loot_table/")) convertLoot(json);
		return renameAll(json).toString().getBytes(StandardCharsets.UTF_8);
	}

	private JsonElement renameAll(JsonElement json) {
		if (json instanceof JsonObject object) {
			for (String key : List.copyOf(object.keySet())) object.add(key, renameAll(object.get(key)));
		} else if (json instanceof JsonArray array) {
			for (int i = 0; i < array.size(); i++) array.set(i, renameAll(array.get(i)));
		} else if (json instanceof JsonPrimitive primitive && primitive.isString()) {
			return new JsonPrimitive(rename(primitive.getAsString()));
		}
		return json;
	}

	/** The potato update's processors and features only exist in that version. */
	private static void convertPool(JsonObject pool) {
		for (JsonElement entry : pool.getAsJsonArray("elements")) {
			JsonObject element = entry.getAsJsonObject().getAsJsonObject("element");
			if (element.has("processors")) element.addProperty("processors", "minecraft:empty");
			if (element.has("feature")) {
				for (String key : List.copyOf(element.keySet())) element.remove(key);
				element.addProperty("element_type", "minecraft:empty_pool_element");
			}
		}
	}

	/** Loot functions are called modifiers now. */
	private static void convertLoot(JsonElement json) {
		if (json instanceof JsonArray array) {
			array.asList().removeIf(entry -> entry instanceof JsonObject object && object.has("name") && MISSING_ITEMS.contains(object.get("name").getAsString()));
			array.forEach(Converter::convertLoot);
		} else if (json instanceof JsonObject object) {
			if (object.has("functions")) object.add("modifier", object.remove("functions"));
			if (object.has("function")) object.add("type", object.remove("function"));
			object.asMap().values().forEach(Converter::convertLoot);
		}
	}

	private byte[] convertStructure(byte[] data) throws IOException {
		CompoundTag structure = NbtIo.readCompressed(new ByteArrayInputStream(data), NbtAccounter.unlimitedHeap());
		if (!structure.contains("palette") && !structure.contains("palettes")) flatten(structure);
		for (CompoundTag entity : structure.getListOrEmpty("entities").compoundStream().toList()) {
			CompoundTag nbt = entity.getCompoundOrEmpty("nbt");
			String id = nbt.getStringOr("id", "");
			if (POTATO_MOBS.contains(id)) {
				CompoundTag replacement = new CompoundTag();
				replacement.putString("id", id);
				if (id.equals("minecraft:mega_spud")) replacement.putInt("Size", 7);
				entity.put("nbt", replacement);
			}
			// There is no potato biome for potato villagers to come from.
			nbt.getCompound("VillagerData").ifPresent(villager -> villager.putString("type", "minecraft:plains"));
		}
		renameAll(structure);
		// The game would also do this when it first needs a file. That is in the middle of generating a world, where waiting for
		// the update can run another structure on the same thread, which fails because the first one is still being loaded.
		structure = NbtUtils.addCurrentDataVersion(DataFixTypes.STRUCTURE.updateToCurrentVersion(DataFixers.getDataFixer(), structure,
				NbtUtils.getDataVersion(structure, UNVERSIONED)));
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		NbtIo.writeCompressed(structure, out);
		return out.toByteArray();
	}

	private Tag renameAll(Tag tag) {
		if (tag instanceof CompoundTag compound) {
			for (String key : List.copyOf(compound.keySet())) compound.put(key, renameAll(compound.get(key)));
		} else if (tag instanceof ListTag list) {
			for (int i = 0; i < list.size(); i++) list.set(i, renameAll(list.get(i)));
		} else if (tag instanceof StringTag(String value)) {
			return StringTag.valueOf(rename(value));
		}
		return tag;
	}

	/** The first structure files stored {@code id | metadata << 12} for each block and had no palette. */
	private static void flatten(CompoundTag structure) {
		ListTag palette = new ListTag();
		List<Tag> states = new ArrayList<>();
		for (CompoundTag block : structure.getListOrEmpty("blocks").compoundStream().toList()) {
			int old = block.getIntOr("state", 0), id = old & 0xFFF, meta = old >> 12;
			CompoundTag nbt = block.getCompoundOrEmpty("nbt");
			Tag state = state(id, meta, nbt);
			int index = states.indexOf(state);
			if (index < 0) {
				index = states.size();
				states.add(state);
				palette.add(state);
			}
			block.putInt("state", index);
			// Flower pots have no block entity any more.
			if (id == 140) block.remove("nbt");
			if (block.contains("nbt")) block.put("nbt", update(References.BLOCK_ENTITY, nbt));
		}
		structure.put("palette", palette);
		for (CompoundTag entity : structure.getListOrEmpty("entities").compoundStream().toList()) {
			entity.put("nbt", update(References.ENTITY, entity.getCompoundOrEmpty("nbt")));
		}
		structure.putInt("DataVersion", FLATTENED);
	}

	private static Tag update(DSL.TypeReference type, CompoundTag nbt) {
		return DataFixers.getDataFixer().update(type, new Dynamic<>(NbtOps.INSTANCE, nbt), UNVERSIONED, FLATTENED).getValue();
	}

	private static Tag state(int id, int meta, CompoundTag nbt) {
		// What these blocks looked like was stored in their block entity instead of the metadata.
		if (id == 144 && nbt.getIntOr("SkullType", 0) == 5) {
			String[] facing = {"", "", "north", "south", "west", "east"};
			return meta == 1 ? named("dragon_head", "rotation", String.valueOf(nbt.getIntOr("Rot", 0)))
					: named("dragon_wall_head", "facing", facing[meta]);
		}
		if (id == 140 && nbt.getStringOr("Item", "").equals("minecraft:cactus")) return named("potted_cactus", null, null);
		return BlockStateData.getTag(id << 4 | meta).convert(NbtOps.INSTANCE).getValue();
	}

	private static CompoundTag named(String name, String property, String value) {
		CompoundTag state = new CompoundTag();
		state.putString("Name", "minecraft:" + name);
		if (property != null) {
			CompoundTag properties = new CompoundTag();
			properties.putString(property, value);
			state.put("Properties", properties);
		}
		return state;
	}
}
