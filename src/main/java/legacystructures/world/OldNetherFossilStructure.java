package legacystructures.world;

import com.mojang.serialization.MapCodec;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/** The two fossils of 20w06a that later snapshots replaced. They are placed like all the others. */
public class OldNetherFossilStructure extends Structure {
	public static final MapCodec<OldNetherFossilStructure> CODEC = simpleCodec(OldNetherFossilStructure::new);
	private static final String[] FOSSILS = {"fossil_1", "fossil_11"};

	public OldNetherFossilStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.OLD_NETHER_FOSSIL;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		WorldgenRandom random = context.random();
		int x = context.chunkPos().getMinBlockX() + random.nextInt(16), z = context.chunkPos().getMinBlockZ() + random.nextInt(16);
		int sea = context.chunkGenerator().getSeaLevel();
		int y = 32 + random.nextInt(94);
		NoiseColumn column = context.chunkGenerator().getBaseColumn(x, z, context.heightAccessor(), context.randomState());
		while (y > sea) {
			y--;
			if (column.isEmpty(y + 1) && column.isSolid(y)) break;
		}
		if (y <= sea) return Optional.empty();
		BlockPos start = new BlockPos(x, y, z);
		return Optional.of(new GenerationStub(start, builder -> {
			Rotation rotation = Rotation.getRandom(random);
			String fossil = FOSSILS[random.nextInt(FOSSILS.length)];
			builder.addPiece(new OriginalPiece(context.structureTemplateManager(), LegacyStructures.id("20w06a/nether_fossils/" + fossil), start, rotation, BlockPos.ZERO));
		}));
	}
}
