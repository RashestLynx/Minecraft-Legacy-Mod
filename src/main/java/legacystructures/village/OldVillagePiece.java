package legacystructures.village;

import java.util.Map;
import java.util.Set;
import legacystructures.LegacyStructures;
import legacystructures.States;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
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

/** One building or road of a Beta 1.8 village. */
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
	private static final Set<String> CONNECTING = Set.of("oak_fence", "glass_pane", "iron_bars", "oak_stairs", "cobblestone_stairs", "sandstone_stairs");

	private final String building;
	private final boolean desert;
	private int villagersSpawned;

	OldVillagePiece(String building, boolean desert, BoundingBox box, Direction direction) {
		super(LegacyStructures.OLD_VILLAGE_PIECE, 0, box);
		this.building = building;
		this.desert = desert;
		setOrientation(direction);
	}

	public OldVillagePiece(CompoundTag tag) {
		super(LegacyStructures.OLD_VILLAGE_PIECE, tag);
		building = tag.getStringOr("Building", ROAD);
		desert = tag.getBooleanOr("Desert", false);
		villagersSpawned = tag.getIntOr("Villagers", 0);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putString("Building", building);
		tag.putBoolean("Desert", desert);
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
		if (desert) {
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
		Layout layout = Layout.get(building);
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
			} else {
				state = state(voxel.block());
			}
			placeBlock(level, state, voxel.x(), voxel.y(), voxel.z(), chunk);
			BlockPos pos = getWorldPos(voxel.x(), voxel.y(), voxel.z());
			if (chunk.isInside(pos) && isConnecting(voxel.block())) level.getChunk(pos).markPosForPostProcessing(pos);
		}
		for (int x : layout.steps) {
			if (getBlock(level, x, 0, -1, chunk).isAir() && !getBlock(level, x, -1, -1, chunk).isAir()) {
				placeBlock(level, state("cobblestone_stairs[facing=north]"), x, 0, -1, chunk);
			}
		}
		if (layout.villagers != null) spawnVillagers(level, chunk, layout.villagers);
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
		BlockState gravel = state("gravel");
		for (int x = Math.max(boundingBox.minX(), chunk.minX()); x <= Math.min(boundingBox.maxX(), chunk.maxX()); x++) {
			for (int z = Math.max(boundingBox.minZ(), chunk.minZ()); z <= Math.min(boundingBox.maxZ(), chunk.maxZ()); z++) {
				BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1, z);
				level.setBlock(pos, gravel, 2);
			}
		}
	}

	private void spawnVillagers(WorldGenLevel level, BoundingBox chunk, Layout.Villagers villagers) {
		while (villagersSpawned < villagers.count()) {
			BlockPos pos = getWorldPos(villagers.x() + villagersSpawned, 1, villagers.z());
			if (!chunk.isInside(pos)) return;
			villagersSpawned++;
			Villager villager = EntityTypes.VILLAGER.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
			if (villager == null) return;
			villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
			villager.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.STRUCTURE, null);
			villager.setCustomName(Component.literal("TESTIFICATE"));
			villager.setCustomNameVisible(true);
			level.addFreshEntityWithPassengers(villager);
		}
	}
}
