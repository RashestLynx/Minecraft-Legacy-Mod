package legacystructures.world;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import java.util.stream.Stream;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.structures.RuinedPortalPiece;
import net.minecraft.world.level.levelgen.structure.structures.RuinedPortalPiece.VerticalPlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** The ruined portatols of 24w14potato, at the heights and with the chances from that version's data. */
public class RuinedPortatolStructure extends Structure {
	public static final MapCodec<RuinedPortatolStructure> CODEC = simpleCodec(RuinedPortatolStructure::new);

	private enum Setup {
		BURIED(VerticalPlacement.UNDERGROUND, 0.1F, 1.0F, 0.4F, true, false),
		SURFACE(VerticalPlacement.ON_LAND_SURFACE, 0.3F, 0.5F, 0.1F, true, false),
		HALF_BURIED(VerticalPlacement.PARTLY_BURIED, 0.1F, 0.0F, 0.2F, true, false),
		OCEAN(VerticalPlacement.ON_OCEAN_FLOOR, 0.1F, 0.0F, 0.8F, false, true),
		MOUNTAIN(VerticalPlacement.IN_MOUNTAIN, 0.2F, 1.0F, 0.2F, true, false);

		private static final float TOTAL_WEIGHT = 0.8F;
		final VerticalPlacement placement;
		final float weight, airPocket, mossiness;
		final boolean canBeCold, vines;

		Setup(VerticalPlacement placement, float weight, float airPocket, float mossiness, boolean canBeCold, boolean vines) {
			this.placement = placement;
			this.weight = weight;
			this.airPocket = airPocket;
			this.mossiness = mossiness;
			this.canBeCold = canBeCold;
			this.vines = vines;
		}

		static Setup pick(RandomSource random) {
			float left = random.nextFloat() * TOTAL_WEIGHT;
			for (Setup setup : values()) {
				left -= setup.weight;
				if (left < 0) return setup;
			}
			return MOUNTAIN;
		}
	}

	public RuinedPortatolStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.RUINED_PORTATOL;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		if (!Config.get().isEnabled("ruined_portatol")) return Optional.empty();
		RandomSource random = context.random();
		Setup setup = Setup.pick(random);
		boolean airPocket = random.nextFloat() < setup.airPocket;
		String name = random.nextFloat() < 0.05F ? "giant_portal_" + (1 + random.nextInt(3)) : "portal_" + (1 + random.nextInt(10));
		Identifier file = LegacyStructures.id("ruined_portatol/" + name);
		StructureTemplate template = context.structureTemplateManager().getOrEmpty(file);
		Rotation rotation = Util.getRandom(Rotation.values(), random);
		Mirror mirror = random.nextBoolean() ? Mirror.NONE : Mirror.FRONT_BACK;
		BlockPos pivot = new BlockPos(template.getSize().getX() / 2, 0, template.getSize().getZ() / 2);
		BlockPos corner = context.chunkPos().getWorldPosition();
		BoundingBox box = template.getBoundingBox(corner, rotation, pivot, mirror);
		BlockPos position = corner.atY(findHeight(context, random, setup.placement, box));
		return Optional.of(new GenerationStub(position, builder -> {
			boolean cold = setup.canBeCold && context.noiseBiomeResolver().getNoiseBiome(QuartPos.fromBlock(position.getX()), QuartPos.fromBlock(position.getY()),
					QuartPos.fromBlock(position.getZ())).value().coldEnoughToSnow(position, context.chunkGenerator().getSeaLevel());
			builder.addPiece(new RuinedPortalPiece(context.registryAccess(), context.structureTemplateManager(), position, setup.placement,
					new RuinedPortalPiece.Properties(cold, setup.mossiness, airPocket, false, setup.vines, false), file, template, rotation, mirror, pivot));
		}));
	}

	/** The highest place at or below the wanted height where three of the four corners stand on something. */
	private static int findHeight(GenerationContext context, RandomSource random, VerticalPlacement placement, BoundingBox box) {
		int lowest = context.heightAccessor().getMinY() + 15;
		BlockPos centre = box.getCenter();
		int surface = context.chunkGenerator().getFirstFreeHeight(centre.getX(), centre.getZ(), RuinedPortalPiece.getHeightMapType(placement),
				context.heightAccessor(), context.randomState()) - 1;
		int covered = surface - box.getYSpan();
		int y = switch (placement) {
			case UNDERGROUND -> between(random, lowest, covered);
			case IN_MOUNTAIN -> between(random, 70, covered);
			case PARTLY_BURIED -> covered + Mth.randomBetweenInclusive(random, 2, 8);
			default -> surface;
		};
		NoiseColumn[] corners = Stream.of(new BlockPos(box.minX(), 0, box.minZ()), new BlockPos(box.maxX(), 0, box.minZ()),
				new BlockPos(box.minX(), 0, box.maxZ()), new BlockPos(box.maxX(), 0, box.maxZ()))
				.map(pos -> context.chunkGenerator().getBaseColumn(pos.getX(), pos.getZ(), context.heightAccessor(), context.randomState()))
				.toArray(NoiseColumn[]::new);
		for (; y > lowest; y--) {
			int standing = 0;
			for (NoiseColumn corner : corners) {
				if (placement == VerticalPlacement.ON_OCEAN_FLOOR ? corner.isSolid(y) : !corner.isEmpty(y)) standing++;
			}
			if (standing >= 3) break;
		}
		return y;
	}

	private static int between(RandomSource random, int from, int to) {
		return from < to ? Mth.randomBetweenInclusive(random, from, to) : to;
	}
}
