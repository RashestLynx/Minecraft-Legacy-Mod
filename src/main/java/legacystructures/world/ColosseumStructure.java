package legacystructures.world;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;

/** The colosseum of 24w14potato. It only generates where the ground covers all of it. */
public class ColosseumStructure extends Structure {
	public static final MapCodec<ColosseumStructure> CODEC = JigsawStructure.CODEC.xmap(ColosseumStructure::new, s -> s.jigsaw);
	/** The "density_checks" of the original: these places have to be solid. */
	private static final int[][] SOLID = {{0, 0, 0}, {-18, 46, -18}, {-18, 46, 18}, {18, 46, -18}, {18, 46, 18}};

	private final JigsawStructure jigsaw;

	private ColosseumStructure(JigsawStructure jigsaw) {
		super(new StructureSettings(jigsaw.biomes(), jigsaw.spawnOverrides(), jigsaw.step(), jigsaw.terrainAdaptation()));
		this.jigsaw = jigsaw;
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.COLOSSEUM;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		if (!Config.get().isEnabled("colosseum")) return Optional.empty();
		return jigsaw.findGenerationPoint(context).filter(stub -> isCovered(context, stub.position()));
	}

	private static boolean isCovered(GenerationContext context, BlockPos start) {
		for (int[] offset : SOLID) {
			BlockPos pos = start.offset(offset[0], offset[1], offset[2]);
			if (!context.chunkGenerator().getBaseColumn(pos.getX(), pos.getZ(), context.heightAccessor(), context.randomState()).isSolid(pos.getY())) return false;
		}
		return true;
	}
}
