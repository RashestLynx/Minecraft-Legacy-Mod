package legacystructures.village;

import java.util.Map;
import java.util.Set;
import legacystructures.LegacyStructures;
import legacystructures.States;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerDataHolder;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** One building or road of a village made by code, as all of them were before 1.14. */
public class OldVillagePiece extends StructurePiece {
	static final String ROAD = "road";
	static final String WELL = "well";

	/** What 12w21a replaced when it added desert villages. */
	private static final Map<String, String> DESERT = Map.of(
			"cobblestone", "sandstone",
			"oak_log", "sandstone",
			"oak_planks", "cut_sandstone",
			"oak_stairs", "sandstone_stairs",
			"cobblestone_stairs", "sandstone_stairs",
			"gravel", "sandstone");
	/** Blocks whose shape depends on their neighbours. */
	private static final Set<String> CONNECTING = Set.of("oak_fence", "glass_pane", "iron_bars", "oak_stairs", "cobblestone_stairs", "sandstone_stairs",
			"acacia_fence", "acacia_stairs", "spruce_fence", "spruce_stairs");
	private static final ResourceKey<LootTable> BLACKSMITH = ResourceKey.create(Registries.LOOT_TABLE, LegacyStructures.id("chests/village_blacksmith"));

	private final String building;
	private final VillageStyle style;
	/** One in 50 of the later villages had been overrun: no doors, no torches, and zombie villagers. */
	private final boolean zombies;
	private int villagersSpawned;

	OldVillagePiece(String building, VillageStyle style, boolean zombies, BoundingBox box, Direction direction) {
		super(LegacyStructures.OLD_VILLAGE_PIECE, 0, box);
		this.building = building;
		this.style = style;
		this.zombies = zombies;
		setOrientation(direction);
	}

	public OldVillagePiece(CompoundTag tag) {
		super(LegacyStructures.OLD_VILLAGE_PIECE, tag);
		building = tag.getStringOr("Building", ROAD);
		style = tag.read("Style", VillageStyle.CODEC).orElse(tag.getBooleanOr("Desert", false) ? VillageStyle.BETA_DESERT : VillageStyle.BETA);
		zombies = tag.getBooleanOr("Zombies", false);
		villagersSpawned = tag.getIntOr("Villagers", 0);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putString("Building", building);
		tag.store("Style", VillageStyle.CODEC, style);
		tag.putBoolean("Zombies", zombies);
		tag.putInt("Villagers", villagersSpawned);
	}

	boolean isRoad() {
		return building.equals(ROAD);
	}

	/** The lowest layer, relative to the first free block above the ground. */
	int groundOffset() {
		return building.equals(WELL) ? -11 : 0;
	}

	private BlockState state(String text) {
		if (style == VillageStyle.BETA_DESERT) {
			int bracket = text.indexOf('[');
			String name = bracket < 0 ? text : text.substring(0, bracket);
			String replacement = DESERT.get(name);
			if (replacement != null) return States.of(replacement.endsWith("_stairs") ? replacement + text.substring(bracket) : replacement);
		}
		return States.of(text);
	}

	@Override
	public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox chunk, ChunkPos chunkPos, BlockPos reference) {
		if (isRoad()) {
			placeRoad(level, chunk);
			return;
		}
		Layout layout = Layout.get(style.folder() + building);
		for (int[] column : layout.footprint) {
			clearAbove(level, column[0], layout.height, column[1], chunk);
			fillColumnDown(level, state(layout.foundation), column[0], -1, column[1], chunk);
		}
		if (building.equals(WELL)) {
			for (int x = 0; x < 6; x++) {
				for (int z = 0; z < 6; z++) if (x == 0 || x == 5 || z == 0 || z == 5) clearAbove(level, x, 12, z, chunk);
			}
		}
		for (Layout.Voxel voxel : layout.voxels) {
			BlockState state;
			if (voxel.block().equals("~wheat")) {
				state = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, random.nextInt(2, 8));
			} else if (voxel.block().startsWith("~crop")) {
				CropBlock crop = crop(voxel.block().charAt(5) - '0');
				int age = random.nextIntBetweenInclusive(crop.getMaxAge() / 3, crop.getMaxAge());
				state = crop.getStateForAge(age);
			} else if (zombies && (voxel.block().contains("torch") || voxel.block().contains("_door["))) {
				continue;
			} else {
				state = state(voxel.block());
			}
			placeBlock(level, state, voxel.x(), voxel.y(), voxel.z(), chunk);
			BlockPos pos = getWorldPos(voxel.x(), voxel.y(), voxel.z());
			if (voxel.block().startsWith("chest") && chunk.isInside(pos)) RandomizableContainer.setBlockEntityLootTable(level, random, pos, BLACKSMITH);
			if (chunk.isInside(pos) && isConnecting(voxel.block())) level.getChunk(pos).markPosForPostProcessing(pos);
		}
		for (int x : layout.steps) {
			if (getBlock(level, x, 0, -1, chunk).isAir() && !getBlock(level, x, -1, -1, chunk).isAir()) {
				placeBlock(level, state(layout.step), x, 0, -1, chunk);
				if (getBlock(level, x, -1, -1, chunk).is(Blocks.DIRT_PATH)) placeBlock(level, Blocks.GRASS_BLOCK.defaultBlockState(), x, -1, -1, chunk);
			}
		}
		if (layout.villagers != null) spawnVillagers(level, chunk, layout.villagers);
	}

	/** Every row of a field picked its crop when the village was planned. */
	private CropBlock crop(int row) {
		RandomSource random = RandomSource.create(boundingBox.minX() * 341873128712L + boundingBox.minZ() * 132897987541L);
		int roll = 0;
		for (int i = 0; i <= row; i++) roll = random.nextInt(10);
		return (CropBlock) (roll < 2 ? Blocks.CARROTS : roll < 4 ? Blocks.POTATOES : roll == 4 ? Blocks.BEETROOTS : Blocks.WHEAT);
	}

	private static boolean isConnecting(String block) {
		int bracket = block.indexOf('[');
		return CONNECTING.contains(bracket < 0 ? block : block.substring(0, bracket));
	}

	private void clearAbove(WorldGenLevel level, int x, int y, int z, BoundingBox chunk) {
		BlockPos.MutableBlockPos pos = getWorldPos(x, y, z).mutable();
		if (!chunk.isInside(pos)) return;
		while (!level.isEmptyBlock(pos) && pos.getY() < level.getMaxY()) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			pos.move(Direction.UP);
		}
	}

	private void placeRoad(WorldGenLevel level, BoundingBox chunk) {
		if (!style.isBeta()) {
			placePath(level, chunk);
			return;
		}
		BlockState gravel = state("gravel");
		for (int x = Math.max(boundingBox.minX(), chunk.minX()); x <= Math.min(boundingBox.maxX(), chunk.maxX()); x++) {
			for (int z = Math.max(boundingBox.minZ(), chunk.minZ()); z <= Math.min(boundingBox.maxZ(), chunk.maxZ()); z++) {
				BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
				level.setBlock(pos, gravel, 2);
			}
		}
	}

	/** Since 1.10: paths on grass, bridges over water, and gravel through sand and stone. */
	private void placePath(WorldGenLevel level, BoundingBox chunk) {
		int sea = level.getSeaLevel();
		for (int x = Math.max(boundingBox.minX(), chunk.minX()); x <= Math.min(boundingBox.maxX(), chunk.maxX()); x++) {
			for (int z = Math.max(boundingBox.minZ(), chunk.minZ()); z <= Math.min(boundingBox.maxZ(), chunk.maxZ()); z++) {
				BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
				if (pos.getY() < sea) pos.setY(sea - 1);
				for (; pos.getY() >= sea - 1; pos.move(Direction.DOWN)) {
					BlockState ground = level.getBlockState(pos);
					if (ground.is(Blocks.GRASS_BLOCK) && level.isEmptyBlock(pos.above())) {
						level.setBlock(pos, Blocks.DIRT_PATH.defaultBlockState(), 2);
						break;
					}
					if (ground.liquid()) {
						level.setBlock(pos, States.of(style.planks()), 2);
						break;
					}
					if (ground.is(Blocks.SAND) || ground.is(Blocks.RED_SAND) || ground.is(Blocks.SANDSTONE) || ground.is(Blocks.CHISELED_SANDSTONE)
							|| ground.is(Blocks.CUT_SANDSTONE) || ground.is(Blocks.RED_SANDSTONE)) {
						level.setBlock(pos, States.of(style.gravel()), 2);
						level.setBlock(pos.below(), States.of(style.stone()), 2);
						break;
					}
				}
			}
		}
	}

	private void spawnVillagers(WorldGenLevel level, BoundingBox chunk, Layout.Villagers villagers) {
		while (villagersSpawned < villagers.count()) {
			BlockPos pos = getWorldPos(villagers.x() + villagersSpawned, 1, villagers.z());
			if (!chunk.isInside(pos)) return;
			villagersSpawned++;
			ResourceKey<VillagerProfession> profession = style.isBeta() ? null : profession(villagersSpawned - 1, level.getRandom());
			Mob villager = (zombies ? EntityTypes.ZOMBIE_VILLAGER : EntityTypes.VILLAGER).create(level.getLevel(), EntitySpawnReason.STRUCTURE);
			if (villager == null) return;
			villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
			villager.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.STRUCTURE, null);
			if (style.isBeta()) {
				villager.setCustomName(Component.literal("TESTIFICATE"));
				villager.setCustomNameVisible(true);
			} else if (villager instanceof VillagerDataHolder holder) {
				holder.setVillagerData(holder.getVillagerData().withProfession(level.registryAccess(), profession));
				// Without experience they would forget their profession, because the old houses have no workstations.
				if (villager instanceof Villager living) living.setVillagerXp(1);
			}
			if (zombies) villager.setPersistenceRequired();
			level.addFreshEntityWithPassengers(villager);
		}
	}

	/** The building decides for some. The professions of back then stood for several of today's. */
	private ResourceKey<VillagerProfession> profession(int number, RandomSource random) {
		int kind = switch (building) {
			case "library" -> 1;
			case "church" -> 2;
			case "blacksmith" -> 3;
			case "butcher" -> number == 0 ? 4 : random.nextInt(6);
			default -> random.nextInt(6);
		};
		return switch (kind) {
			case 0 -> pick(random, VillagerProfession.FARMER, VillagerProfession.FISHERMAN, VillagerProfession.SHEPHERD, VillagerProfession.FLETCHER);
			case 1 -> pick(random, VillagerProfession.LIBRARIAN, VillagerProfession.CARTOGRAPHER);
			case 2 -> VillagerProfession.CLERIC;
			case 3 -> pick(random, VillagerProfession.ARMORER, VillagerProfession.WEAPONSMITH, VillagerProfession.TOOLSMITH);
			case 4 -> pick(random, VillagerProfession.BUTCHER, VillagerProfession.LEATHERWORKER);
			default -> VillagerProfession.NITWIT;
		};
	}

	@SafeVarargs
	private static <T> T pick(RandomSource random, T... options) {
		return options[random.nextInt(options.length)];
	}
}
