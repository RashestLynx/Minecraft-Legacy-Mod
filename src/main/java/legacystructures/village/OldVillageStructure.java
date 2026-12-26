package legacystructures.village;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/** The village layout used from Beta 1.8 to 1.13.2: a well, gravel roads leading away from it, and buildings along them. */
public class OldVillageStructure extends Structure {
	public static final MapCodec<OldVillageStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			settingsCodec(i), VillageStyle.CODEC.fieldOf("style").forGetter(s -> s.style)).apply(i, OldVillageStructure::new));
	private static final int GROUND = 64;
	private static final int MAX_DISTANCE = 112;

	private final VillageStyle style;

	public OldVillageStructure(StructureSettings settings, VillageStyle style) {
		super(settings);
		this.style = style;
	}

	@Override
	public StructureType<?> type() {
		return LegacyStructures.OLD_VILLAGE;
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		if (!Config.get().isEnabled(name())) return Optional.empty();
		int x = context.chunkPos().getMinBlockX() + 2, z = context.chunkPos().getMinBlockZ() + 2;
		int y = surface(context, x, z);
		if (y < context.chunkGenerator().getSeaLevel()) return Optional.empty();
		return Optional.of(new GenerationStub(new BlockPos(x, y, z), builder -> generate(builder, context, x, z)));
	}

	private String name() {
		return switch (style) {
			case BETA -> "old_village";
			case BETA_DESERT -> "old_desert_village";
			default -> "village_" + style.getSerializedName() + "_1_13";
		};
	}

	private static int surface(GenerationContext context, int x, int z) {
		return context.chunkGenerator().getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
	}

	private void generate(StructurePiecesBuilder builder, GenerationContext context, int x, int z) {
		Plan plan = new Plan(context.random(), x, z);
		plan.build();
		// The original discards villages that ended up with no more than two buildings.
		if (plan.pieces.stream().filter(piece -> !piece.isRoad()).count() <= 2) return;
		for (OldVillagePiece piece : plan.pieces) {
			BoundingBox box = piece.getBoundingBox();
			int total = 0, count = 0;
			for (int px = box.minX(); px <= box.maxX(); px += 3) {
				for (int pz = box.minZ(); pz <= box.maxZ(); pz += 3) {
					total += Math.max(surface(context, px, pz), context.chunkGenerator().getSeaLevel());
					count++;
				}
			}
			piece.move(0, total / count + piece.groundOffset() - box.minY(), 0);
			builder.addPiece(piece);
		}
	}

	private static final class Kind {
		final String name;
		final int weight, limit;
		int placed;

		Kind(String name, int weight, int limit) {
			this.name = name;
			this.weight = weight;
			this.limit = limit;
		}
	}

	private final class Plan {
		final List<OldVillagePiece> pieces = new ArrayList<>();
		private final List<OldVillagePiece> roads = new ArrayList<>();
		private final List<Kind> kinds = new ArrayList<>();
		private final RandomSource random;
		private final int startX, startZ;
		private final boolean zombies;
		private Kind last;

		Plan(RandomSource random, int startX, int startZ) {
			this.random = random;
			this.startX = startX;
			this.startZ = startZ;
			zombies = !style.isBeta() && random.nextInt(50) == 0;
			addKind("hut", 4, 2, 4);
			addKind("church", 20, 0, 1);
			addKind("library", 20, 0, 2);
			addKind("small_house", 3, 2, 5);
			addKind("butcher", 15, 0, 2);
			addKind("double_farm", 3, 1, 4);
			addKind("farm", 3, 2, 4);
			addKind("blacksmith", 15, 0, 1);
			addKind("large_house", 8, 0, 3);
		}

		private void addKind(String name, int weight, int min, int max) {
			int limit = between(min, max);
			if (limit > 0) kinds.add(new Kind(name, weight, limit));
		}

		private int between(int min, int max) {
			return random.nextInt(max - min + 1) + min;
		}

		void build() {
			Direction direction = Direction.from2DDataValue(random.nextInt(4));
			BoundingBox well = new BoundingBox(startX, GROUND, startZ, startX + 5, GROUND + 15, startZ + 5);
			pieces.add(new OldVillagePiece(OldVillagePiece.WELL, style, zombies, well, direction));
			addRoad(well.minX() - 1, well.minZ() + 1, Direction.WEST);
			addRoad(well.maxX() + 1, well.minZ() + 1, Direction.EAST);
			addRoad(well.minX() + 1, well.minZ() - 1, Direction.NORTH);
			addRoad(well.minX() + 1, well.maxZ() + 1, Direction.SOUTH);
			while (!roads.isEmpty()) followRoad(roads.remove(random.nextInt(roads.size())));
		}

		private void followRoad(OldVillagePiece road) {
			BoundingBox box = road.getBoundingBox();
			boolean alongZ = road.getOrientation().getAxis() == Direction.Axis.Z;
			int length = alongZ ? box.getZSpan() : box.getXSpan();
			boolean built = false;
			for (int side = 0; side < 2; side++) {
				for (int at = random.nextInt(5); at < length - 8; at += 2 + random.nextInt(5)) {
					int x, z;
					Direction direction;
					if (alongZ) {
						x = side == 0 ? box.minX() - 1 : box.maxX() + 1;
						z = box.minZ() + at;
						direction = side == 0 ? Direction.WEST : Direction.EAST;
					} else {
						x = box.minX() + at;
						z = side == 0 ? box.minZ() - 1 : box.maxZ() + 1;
						direction = side == 0 ? Direction.NORTH : Direction.SOUTH;
					}
					OldVillagePiece house = addBuilding(x, z, direction);
					if (house != null) {
						at += Math.max(house.getBoundingBox().getXSpan(), house.getBoundingBox().getZSpan());
						built = true;
					}
				}
			}
			for (int side = 0; side < 2; side++) {
				if (!built || random.nextInt(3) == 0) continue;
				int x = side == 0 ? box.minX() - 1 : box.maxX() + 1;
				int z = side == 0 ? box.minZ() - 1 : box.maxZ() + 1;
				switch (road.getOrientation()) {
					case SOUTH -> addRoad(x, box.maxZ() - 2, side == 0 ? Direction.WEST : Direction.EAST);
					case NORTH -> addRoad(x, box.minZ(), side == 0 ? Direction.WEST : Direction.EAST);
					case WEST -> addRoad(box.minX(), z, side == 0 ? Direction.NORTH : Direction.SOUTH);
					default -> addRoad(box.maxX() - 2, z, side == 0 ? Direction.NORTH : Direction.SOUTH);
				}
			}
		}

		private boolean isTooFar(int x, int z) {
			// Structures may only reach eight chunks from their start, so large boxes have to stop earlier.
			return Math.abs(x - startX) > MAX_DISTANCE - 16 || Math.abs(z - startZ) > MAX_DISTANCE - 16;
		}

		private boolean isBlocked(BoundingBox box) {
			return isTooFar(box.minX(), box.minZ()) || isTooFar(box.maxX(), box.maxZ())
					|| pieces.stream().anyMatch(piece -> piece.getBoundingBox().intersects(box));
		}

		private void addRoad(int x, int z, Direction direction) {
			for (int length = 7 * between(3, 5); length >= 7; length -= 7) {
				BoundingBox box = BoundingBox.orientBox(x, GROUND, z, 0, 0, 0, 3, 3, length, direction);
				if (isBlocked(box)) continue;
				OldVillagePiece road = new OldVillagePiece(OldVillagePiece.ROAD, style, zombies, box, direction);
				pieces.add(road);
				roads.add(road);
				return;
			}
		}

		private OldVillagePiece addBuilding(int x, int z, Direction direction) {
			if (isTooFar(x, z)) return null;
			boolean anyLeft = kinds.stream().anyMatch(kind -> kind.placed < kind.limit);
			// The original stops building altogether, lamps included, once every kind has been used up.
			if (!anyLeft) return null;
			int total = kinds.stream().mapToInt(kind -> kind.weight).sum();
			for (int attempt = 0; attempt < 5; attempt++) {
				int roll = random.nextInt(total);
				for (Kind kind : kinds) {
					roll -= kind.weight;
					if (roll >= 0) continue;
					if (kind == last && kinds.size() > 1) break;
					OldVillagePiece piece = tryPlace(variant(kind.name), x, z, direction);
					if (piece == null) continue;
					last = kind;
					if (++kind.placed >= kind.limit) kinds.remove(kind);
					return piece;
				}
			}
			return tryPlace("lamp", x, z, direction);
		}

		private String variant(String name) {
			return switch (name) {
				case "hut" -> random.nextBoolean() ? "hut_terrace" : "hut";
				case "small_house" -> "small_house_" + (random.nextBoolean() ? "low" : "tall") + random.nextInt(3);
				default -> name;
			};
		}

		private OldVillagePiece tryPlace(String building, int x, int z, Direction direction) {
			Layout layout = Layout.get(style.folder() + building);
			BoundingBox box = BoundingBox.orientBox(x, GROUND, z, 0, 0, 0, layout.width, layout.height, layout.depth, direction);
			if (isBlocked(box)) return null;
			OldVillagePiece piece = new OldVillagePiece(building, style, zombies, box, direction);
			pieces.add(piece);
			return piece;
		}
	}
}
