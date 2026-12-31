package legacystructures;

import legacystructures.block.LegacyBlocks;
import legacystructures.dimension.LegacyChunkGenerator;
import legacystructures.monolith.MonolithStructure;
import legacystructures.originals.Originals;
import legacystructures.placement.BetaMineshaftPlacement;
import legacystructures.placement.BetaStrongholdPlacement;
import legacystructures.placement.InfdevPyramidPlacement;
import legacystructures.placement.MonolithPlacement;
import legacystructures.placement.OldFortressPlacement;
import legacystructures.village.OldVillagePiece;
import legacystructures.village.OldVillageStructure;
import legacystructures.world.ColosseumStructure;
import legacystructures.world.LegacyEndCityStructure;
import legacystructures.world.LunarBaseFeature;
import legacystructures.world.MonsterHouseFeature;
import legacystructures.world.ObsidianWallFeature;
import legacystructures.world.OldEndSpikeFeature;
import legacystructures.world.OldIglooStructure;
import legacystructures.world.OldMineshaftStructure;
import legacystructures.world.OldNetherFossilStructure;
import legacystructures.world.OriginalPiece;
import legacystructures.world.PyramidStructure;
import legacystructures.world.RuinedPortatolStructure;
import legacystructures.world.StartingHouse;
import legacystructures.world.StoneFillPiece;
import legacystructures.world.SurfaceStrongholdStructure;
import legacystructures.world.WoolPyramidStructure;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LegacyStructures implements ModInitializer {
	public static final String ID = "legacystructures";
	public static final Logger LOGGER = LoggerFactory.getLogger("Legacy Structures");

	public static final StructureType<OldVillageStructure> OLD_VILLAGE = type("old_village", () -> OldVillageStructure.CODEC);
	public static final StructureType<PyramidStructure> PYRAMID = type("brick_pyramid", () -> PyramidStructure.CODEC);
	public static final StructureType<MonolithStructure> MONOLITH = type("monolith", () -> MonolithStructure.CODEC);
	public static final StructureType<SurfaceStrongholdStructure> SURFACE_STRONGHOLD = type("surface_stronghold", () -> SurfaceStrongholdStructure.CODEC);
	public static final StructureType<OldMineshaftStructure> OLD_MINESHAFT = type("old_mineshaft", () -> OldMineshaftStructure.CODEC);
	public static final StructureType<WoolPyramidStructure> WOOL_PYRAMID = type("wool_desert_pyramid", () -> WoolPyramidStructure.CODEC);
	public static final StructureType<LegacyEndCityStructure> LEGACY_END_CITY = type("legacy_end_city", () -> LegacyEndCityStructure.CODEC);
	public static final StructureType<OldIglooStructure> OLD_IGLOO = type("old_igloo", () -> OldIglooStructure.CODEC);
	public static final StructureType<ColosseumStructure> COLOSSEUM = type("colosseum", () -> ColosseumStructure.CODEC);
	public static final StructureType<RuinedPortatolStructure> RUINED_PORTATOL = type("ruined_portatol", () -> RuinedPortatolStructure.CODEC);
	public static final StructureType<OldNetherFossilStructure> OLD_NETHER_FOSSIL = type("old_nether_fossil", () -> OldNetherFossilStructure.CODEC);

	public static final StructurePieceType OLD_VILLAGE_PIECE = piece("old_village", (context, tag) -> new OldVillagePiece(tag));
	public static final StructurePieceType PYRAMID_PIECE = piece("brick_pyramid", (context, tag) -> new PyramidStructure.Piece(tag));
	public static final StructurePieceType MONOLITH_PIECE = piece("monolith", (context, tag) -> new MonolithStructure.Piece(tag));
	public static final StructurePieceType STONE_FILL_PIECE = piece("stone_fill", (context, tag) -> new StoneFillPiece(tag));
	public static final StructurePieceType WOOL_PYRAMID_PIECE = piece("wool_desert_pyramid", (context, tag) -> new WoolPyramidStructure.Piece(tag));
	public static final StructurePieceType ORIGINAL_PIECE = piece("original",
			(context, tag) -> new OriginalPiece(context.structureTemplateManager(), tag));

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(ID, path);
	}

	private static <S extends net.minecraft.world.level.levelgen.structure.Structure> StructureType<S> type(String name, StructureType<S> type) {
		return Registry.register(BuiltInRegistries.STRUCTURE_TYPE, id(name), type);
	}

	private static StructurePieceType piece(String name, StructurePieceType type) {
		return Registry.register(BuiltInRegistries.STRUCTURE_PIECE, id(name), type);
	}

	@Override
	public void onInitialize() {
		LegacyBlocks.register();
		Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, id("infdev_pyramids"), InfdevPyramidPlacement.CODEC);
		Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, id("infdev_monoliths"), MonolithPlacement.CODEC);
		Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, id("beta_mineshafts"), BetaMineshaftPlacement.CODEC);
		Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, id("beta_strongholds"), BetaStrongholdPlacement.CODEC);
		Registry.register(BuiltInRegistries.STRUCTURE_PLACEMENT, id("old_fortresses"), OldFortressPlacement.CODEC);
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, id("legacy"), LegacyChunkGenerator.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, id("obsidian_walls"), ObsidianWallFeature.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, id("monster_house"), MonsterHouseFeature.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, id("lunar_base"), LunarBaseFeature.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, id("old_end_spike"), OldEndSpikeFeature.CODEC);
		Originals.prepare();

		Config config = Config.get();
		if (config.obsidianWalls) {
			BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.LOCAL_MODIFICATIONS, feature("obsidian_walls"));
		}
		if (config.monsterHouses) {
			BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_STRUCTURES, feature("monster_house"));
		}
		if (config.lunarBases) {
			BiomeModifications.addFeature(BiomeSelectors.foundInTheEnd(), GenerationStep.Decoration.SURFACE_STRUCTURES, feature("lunar_base"));
		}
		if (config.isEnabled("quartz_fossil")) {
			BiomeModifications.addFeature(BiomeSelectors.tag(net.minecraft.tags.TagKey.create(Registries.BIOME, id("has_quartz_fossil"))),
					GenerationStep.Decoration.UNDERGROUND_STRUCTURES, feature("quartz_fossil"));
		}
		if (config.isEnabled("tuff_geode")) {
			BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.LOCAL_MODIFICATIONS, feature("tuff_geode"));
		}
		if (!config.oldEndSpikes.equals("none")) {
			BiomeModifications.addFeature(BiomeSelectors.includeByKey(Biomes.END_HIGHLANDS, Biomes.END_MIDLANDS),
					GenerationStep.Decoration.SURFACE_STRUCTURES, feature("old_end_spike"));
		}
		if (config.oldEndSpikes.equals("everywhere")) {
			BiomeModifications.addFeature(BiomeSelectors.includeByKey(Biomes.THE_END),
					GenerationStep.Decoration.SURFACE_STRUCTURES, feature("old_end_spike_main_island"));
		}
		// These come with the original files.
		if (Originals.exist()) {
			if (config.isEnabled("first_rooted_sulfur_spring")) {
				BiomeModifications.addFeature(BiomeSelectors.includeByKey(Biomes.SULFUR_CAVES), GenerationStep.Decoration.LAKES,
						feature("first_rooted_sulfur_spring"));
			}
			for (String name : new String[] {"dirty_ice_ball", "space_igloo"}) {
				if (config.isEnabled(name)) {
					BiomeModifications.addFeature(BiomeSelectors.foundInTheEnd(), GenerationStep.Decoration.RAW_GENERATION, feature(name));
				}
			}
		}
		ServerLifecycleEvents.SERVER_STARTED.register(StartingHouse::placeInNewWorld);
		ServerLifecycleEvents.SERVER_STOPPING.register(Scheduler::finishBuilds);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> Scheduler.clear());
		ServerTickEvents.END_SERVER_TICK.register(Scheduler::tick);
	}

	private static ResourceKey<PlacedFeature> feature(String name) {
		return ResourceKey.create(Registries.PLACED_FEATURE, id(name));
	}
}
