package legacystructures.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Igloos of the 1.9 snapshots, with the earlier signs in the basement. */
public class OldIglooStructure extends Structure {
	public static final MapCodec<OldIglooStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			settingsCodec(i), Codec.STRING.fieldOf("sign").forGetter(s -> s.sign)).apply(i, OldIglooStructure::new));
	private static final BlockPos TOP_PIVOT = new BlockPos(3, 5, 5);

	private final String sign;

	public OldIglooStructure(StructureSettings settings, String sign) {
		super(settings);
		this.sign = sign;
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.OLD_IGLOO;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		if (!Config.get().isEnabled("old_igloo")) return Optional.empty();
		return onTopOfChunkCenter(context, Heightmap.Types.WORLD_SURFACE_WG, builder -> generate(builder, context));
	}

	private void generate(StructurePiecesBuilder builder, GenerationContext context) {
		Rotation rotation = Rotation.getRandom(context.random());
		BlockPos corner = context.chunkPos().getWorldPosition();
		// The igloo stands at the height of the ground in front of its entrance.
		BlockPos entrance = corner.offset(StructureTemplate.calculateRelativePosition(
				new StructurePlaceSettings().setRotation(rotation).setRotationPivot(TOP_PIVOT), new BlockPos(3, 0, 0)));
		int ground = context.chunkGenerator().getFirstFreeHeight(entrance.getX(), entrance.getZ(), Heightmap.Types.WORLD_SURFACE_WG,
				context.heightAccessor(), context.randomState());
		BlockPos position = corner.atY(ground - 1);
		// Half of the igloos have a basement.
		if (context.random().nextDouble() < 0.5) {
			int depth = context.random().nextInt(8) + 4;
			add(builder, context, "bottom", position.offset(0, -3 - depth * 3, -2), rotation, new BlockPos(3, 6, 7));
			for (int i = 0; i < depth - 1; i++) {
				add(builder, context, "middle", position.offset(2, -3 - i * 3, 4), rotation, new BlockPos(1, 3, 1));
			}
		}
		add(builder, context, "top", position, rotation, TOP_PIVOT);
	}

	private void add(StructurePiecesBuilder builder, GenerationContext context, String part, BlockPos position, Rotation rotation, BlockPos pivot) {
		builder.addPiece(new OriginalPiece(context.structureTemplateManager(), LegacyStructures.id("igloo/" + sign + "/" + part), position, rotation, pivot));
	}
}
