package legacystructures.world;

import com.mojang.serialization.MapCodec;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.storage.loot.LootTable;

/** The "monster houses" of the 2015 April Fools' snapshot: dungeons made of quartz, furnished with a crafting table and a furnace. */
public record MonsterHouseFeature() implements Feature {
	public static final MapCodec<MonsterHouseFeature> CODEC = MapCodec.unit(MonsterHouseFeature::new);
	private static final EntityType<?>[] MOBS = {EntityTypes.SKELETON, EntityTypes.ZOMBIE, EntityTypes.ZOMBIE, EntityTypes.SPIDER};
	private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, LegacyStructures.id("chests/monster_house"));

	@Override
	public MapCodec<MonsterHouseFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int xRadius = random.nextInt(2) + 2, zRadius = random.nextInt(2) + 2;
		int minX = -xRadius - 1, maxX = xRadius + 1, minZ = -zRadius - 1, maxZ = zRadius + 1;
		int openings = 0;
		for (int x = minX; x <= maxX; x++) {
			for (int y = -1; y <= 4; y++) {
				for (int z = minZ; z <= maxZ; z++) {
					BlockPos pos = origin.offset(x, y, z);
					if ((y == -1 || y == 4) && !level.getBlockState(pos).isSolid()) return false;
					boolean wall = x == minX || x == maxX || z == minZ || z == maxZ;
					if (wall && y == 0 && level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above())) openings++;
				}
			}
		}
		if (openings < 1 || openings > 5) return false;

		BlockState air = Blocks.CAVE_AIR.defaultBlockState();
		for (int x = minX; x <= maxX; x++) {
			for (int y = 3; y >= -1; y--) {
				for (int z = minZ; z <= maxZ; z++) {
					BlockPos pos = origin.offset(x, y, z);
					BlockState state = level.getBlockState(pos);
					if (x != minX && x != maxX && z != minZ && z != maxZ && y != -1) {
						if (!state.is(Blocks.CHEST)) level.setBlock(pos, air, 2);
					} else if (pos.getY() >= level.getMinY() && !level.getBlockState(pos.below()).isSolid()) {
						level.setBlock(pos, air, 2);
					} else if (state.isSolid() && !state.is(Blocks.CHEST)) {
						boolean chiseled = y == -1 && random.nextInt(4) != 0;
						level.setBlock(pos, (chiseled ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_BLOCK).defaultBlockState(), 2);
					}
				}
			}
		}
		for (int furniture = 0; furniture < 4; furniture++) {
			for (int attempt = 0; attempt < 3; attempt++) {
				BlockPos pos = origin.offset(random.nextInt(xRadius * 2 + 1) - xRadius, 0, random.nextInt(zRadius * 2 + 1) - zRadius);
				if (!level.isEmptyBlock(pos) || !isAgainstOneWall(level, pos)) continue;
				if (furniture < 2) {
					level.setBlock(pos, StructurePiece.reorient(level, pos, Blocks.CHEST.defaultBlockState()), 2);
					RandomizableContainer.setBlockEntityLootTable(level, random, pos, LOOT);
				} else {
					level.setBlock(pos, (furniture == 2 ? Blocks.CRAFTING_TABLE : Blocks.FURNACE).defaultBlockState(), 2);
				}
				break;
			}
		}
		level.setBlock(origin, Blocks.SPAWNER.defaultBlockState(), 2);
		if (level.getBlockEntity(origin) instanceof SpawnerBlockEntity spawner) {
			spawner.setEntityId(MOBS[random.nextInt(MOBS.length)], random);
		}
		return true;
	}

	private static boolean isAgainstOneWall(WorldGenLevel level, BlockPos pos) {
		int walls = 0;
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			if (level.getBlockState(pos.relative(direction)).isSolid()) walls++;
		}
		return walls == 1;
	}
}
