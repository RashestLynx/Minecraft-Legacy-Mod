package legacystructures.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** An end city whose ship is one of the ships from the 1.9 snapshots. */
public class LegacyEndCityStructure extends Structure {
	public static final MapCodec<LegacyEndCityStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			settingsCodec(i), Codec.STRING.fieldOf("ship").forGetter(s -> s.ship)).apply(i, LegacyEndCityStructure::new));
	private static final int ATTEMPTS = 40;

	private final String ship;

	public LegacyEndCityStructure(StructureSettings settings, String ship) {
		super(settings);
		this.ship = ship;
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.LEGACY_END_CITY;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		if (!Config.get().isEnabled("legacy_end_city")) return Optional.empty();
		Rotation rotation = Rotation.getRandom(context.random());
		BlockPos start = getLowestYIn5by5Box(context, context.chunkPos().getBlockX(7), context.chunkPos().getBlockZ(7), rotation);
		if (start.getY() < 60) return Optional.empty();
		return Optional.of(new GenerationStub(start, builder -> generate(context, start, rotation).forEach(builder::addPiece)));
	}

	private List<StructurePiece> generate(GenerationContext context, BlockPos start, Rotation rotation) {
		StructureTemplateManager templates = context.structureTemplateManager();
		StructureTemplate modern = templates.getOrEmpty(Identifier.withDefaultNamespace("end_city/ship"));
		List<StructurePiece> pieces = new ArrayList<>();
		// Most end cities have no ship. These only exist because of theirs, so try until there is one.
		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			pieces.clear();
			EndCityPieces.startHouseTower(templates, start, rotation, pieces, context.random());
			for (int i = 0; i < pieces.size(); i++) {
				if (pieces.get(i) instanceof EndCityPieces.EndCityPiece piece && piece.template() == modern) {
					Identifier old = LegacyStructures.id("end_city/ship_" + ship);
					// The first ship is one block shorter because it does not have the dragon head yet.
					int missing = modern.getSize().getZ() - templates.getOrEmpty(old).getSize().getZ();
					BlockPos position = piece.templatePosition().offset(StructureTemplate.calculateRelativePosition(
							piece.placeSettings(), new BlockPos(0, 0, missing)));
					pieces.set(i, new OriginalPiece(templates, old, position, piece.placeSettings().getRotation(), BlockPos.ZERO));
					return pieces;
				}
			}
		}
		return pieces;
	}
}
