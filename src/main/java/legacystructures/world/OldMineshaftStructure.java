package legacystructures.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.MineshaftStructure;
import net.minecraft.world.level.storage.loot.LootTable;

import java.util.Iterator;
import java.util.Optional;

/**
 * Mineshafts of Beta 1.8 to 1.4.7: loot in chests instead of minecarts, and no pillars below them or chains above them.
 * With planks they are the ones that were first shown, which had oak planks as supports instead of fences.
 */
public class OldMineshaftStructure extends MineshaftStructure {
	public static final MapCodec<OldMineshaftStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			settingsCodec(i), Codec.BOOL.fieldOf("planks").forGetter(s -> s.planks)).apply(i, OldMineshaftStructure::new));
	private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, LegacyStructures.id("chests/old_mineshaft"));

	private final boolean planks;

	public OldMineshaftStructure(StructureSettings settings, boolean planks) {
		super(settings, Type.NORMAL);
		this.planks = planks;
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.OLD_MINESHAFT;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		return Config.get().isEnabled(planks ? "plank_mineshaft" : "old_mineshaft") ? super.findGenerationPoint(context) : Optional.empty();
	}

	@Override
	public void afterPlace(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox chunk, ChunkPos chunkPos, PiecesContainer pieces) {
		BlockState oak = Blocks.OAK_PLANKS.defaultBlockState();
		for (StructurePiece piece : pieces.pieces()) {
			BoundingBox box = piece.getBoundingBox();
			if (!box.intersects(chunk)) continue;
			for (int x = Math.max(box.minX(), chunk.minX()); x <= Math.min(box.maxX(), chunk.maxX()); x++) {
				for (int z = Math.max(box.minZ(), chunk.minZ()); z <= Math.min(box.maxZ(), chunk.maxZ()); z++) {
					for (int y = box.minY(); planks && y <= box.maxY(); y++) {
						BlockPos pos = new BlockPos(x, y, z);
						if (level.getBlockState(pos).is(Blocks.OAK_FENCE)) level.setBlock(pos, oak, 2);
					}
					// Pillars below the floor and chains to the ceiling came later.
					clear(level, new BlockPos(x, box.minY() - 2, z), Direction.DOWN, Blocks.OAK_LOG);
					clear(level, new BlockPos(x, box.minY(), z), Direction.UP, Blocks.IRON_CHAIN);
				}
			}
			if (level.getChunk(chunkPos.x(), chunkPos.z()) instanceof ProtoChunk proto) replaceMinecarts(level, proto, box, random);
		}
	}

	/** The chests of today's corridors stand in the same places, but in minecarts. */
	private static void replaceMinecarts(WorldGenLevel level, ProtoChunk chunk, BoundingBox box, RandomSource random) {
		for (Iterator<CompoundTag> entities = chunk.getEntities().iterator(); entities.hasNext(); ) {
			CompoundTag entity = entities.next();
			ListTag position = entity.getListOrEmpty("Pos");
			if (!entity.getStringOr("id", "").equals("minecraft:chest_minecart") || position.size() != 3) continue;
			BlockPos pos = BlockPos.containing(position.getDoubleOr(0, 0), position.getDoubleOr(1, 0), position.getDoubleOr(2, 0));
			if (!box.isInside(pos)) continue;
			entities.remove();
			level.setBlock(pos, StructurePiece.reorient(level, pos, Blocks.CHEST.defaultBlockState()), 2);
			RandomizableContainer.setBlockEntityLootTable(level, random, pos, LOOT);
		}
	}

	private static void clear(WorldGenLevel level, BlockPos start, Direction direction, Block block) {
		BlockPos.MutableBlockPos pos = start.mutable();
		// Chains start somewhere above the floor of the corridor.
		if (direction == Direction.UP) for (int i = 0; i < 5 && !level.getBlockState(pos).is(block); i++) pos.move(direction);
		while (level.getBlockState(pos).is(block)) {
			level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
			pos.move(direction);
		}
	}
}
