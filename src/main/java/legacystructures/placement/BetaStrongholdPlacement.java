package legacystructures.placement;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;

/** Beta 1.8: three strongholds in the whole world, 640 to 1152 blocks from its middle. */
public final class BetaStrongholdPlacement extends ConcentricRingsStructurePlacement {
	private static final int COUNT = 3;
	public static final MapCodec<BetaStrongholdPlacement> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			RegistryCodecs.holderSet(Registries.BIOME).fieldOf("preferred_biomes").forGetter(ConcentricRingsStructurePlacement::preferredBiomes))
			.apply(i, BetaStrongholdPlacement::new));

	public BetaStrongholdPlacement(HolderSet<Biome> preferredBiomes) {
		super(32, COUNT, COUNT, preferredBiomes);
	}

	public List<ChunkPos> positions(long seed, BiomeSource biomes, RandomState state) {
		RandomSource random = RandomSource.create(seed);
		List<ChunkPos> positions = new ArrayList<>();
		double angle = random.nextDouble() * Math.PI * 2.0;
		for (int i = 0; i < COUNT; i++) {
			double distance = (1.25 + random.nextDouble()) * 32.0;
			int x = (int) Math.round(Math.cos(angle) * distance), z = (int) Math.round(Math.sin(angle) * distance);
			Pair<BlockPos, Holder<Biome>> biome = biomes.findBiomeHorizontal((x << 4) + 8, 0, (z << 4) + 8, 112, preferredBiomes()::contains, random, state);
			positions.add(biome == null ? new ChunkPos(x, z) : ChunkPos.containing(biome.getFirst()));
			angle += Math.PI * 2.0 / COUNT;
		}
		return positions;
	}

	@Override
	@SuppressWarnings({"unchecked", "rawtypes"})
	public MapCodec<ConcentricRingsStructurePlacement> codec() {
		return (MapCodec) CODEC;
	}
}
