package legacystructures.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/** The obsidian pillars of 1.0 to 1.8, which stood anywhere in the End with any height from 6 to 37 blocks. */
public record OldEndSpikeFeature() implements Feature {
	public static final MapCodec<OldEndSpikeFeature> CODEC = MapCodec.unit(OldEndSpikeFeature::new);

	@Override
	public MapCodec<OldEndSpikeFeature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		if (!level.isEmptyBlock(origin) || !level.getBlockState(origin.below()).is(Blocks.END_STONE)) return false;
		int height = random.nextInt(32) + 6, radius = random.nextInt(4) + 1;
		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				if (x * x + z * z <= radius * radius + 1 && !level.getBlockState(origin.offset(x, -1, z)).is(Blocks.END_STONE)) return false;
			}
		}
		for (int y = 0; y < height && origin.getY() + y <= level.getMaxY(); y++) {
			for (int x = -radius; x <= radius; x++) {
				for (int z = -radius; z <= radius; z++) {
					if (x * x + z * z <= radius * radius + 1) level.setBlock(origin.offset(x, y, z), Blocks.OBSIDIAN.defaultBlockState(), 2);
				}
			}
		}
		BlockPos top = origin.above(height);
		EndCrystal crystal = EntityTypes.END_CRYSTAL.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
		if (crystal != null) {
			crystal.snapTo(top.getX() + 0.5, top.getY() + 1, top.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
			level.addFreshEntity(crystal);
		}
		level.setBlock(top, Blocks.BEDROCK.defaultBlockState(), 2);
		return true;
	}
}
