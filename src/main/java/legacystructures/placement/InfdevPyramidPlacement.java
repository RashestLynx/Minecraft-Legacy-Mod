package legacystructures.placement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.Random;
import legacystructures.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.ChunkPos;

/**
 * Infdev 20100227: one pyramid in every 1024x1024 blocks. The world seed plays no part. Because of the way the original
 * rounds, only areas with positive coordinates have one.
 */
public final class InfdevPyramidPlacement extends OriginalPlacement {
	/** What pyramids looked like in different versions. All of them stood at the same places, so here they share them. */
	public enum Kind implements StringRepresentable {
		/** 27 February 2010, 14:33, until 25 March. */
		FINISHED("brick_pyramid"),
		/** 27 February 2010, for the 19 minutes from 14:14: made for a world of 256 blocks, but cut off at 128, with a hole in the middle. */
		CUT_OFF("cut_off_pyramid"),
		/** 25 to 27 March 2010: caves went through everything, pyramids too. */
		CAVES("cave_pyramid");

		public static final StringRepresentable.EnumCodec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
		public final String structure;

		Kind(String structure) {
			this.structure = structure;
		}

		@Override
		public String getSerializedName() {
			return structure;
		}
	}

	public static final MapCodec<InfdevPyramidPlacement> CODEC = Kind.CODEC.optionalFieldOf("kind", Kind.FINISHED)
			.xmap(InfdevPyramidPlacement::new, placement -> placement.kind);
	/** A cut-off pyramid is too wide for one structure, which can only reach 128 blocks. It is made of 3x3 parts, this many chunks apart. */
	public static final int PART = 10;

	private final Kind kind;

	public InfdevPyramidPlacement(Kind kind) {
		super(64, () -> CODEC);
		this.kind = kind;
	}

	/** The centre of the pyramid in the 1024x1024 area of the given chunk. */
	public static BlockPos centre(int chunkX, int chunkZ) {
		int areaX = chunkX >> 6, areaZ = chunkZ >> 6;
		Random random = new Random(areaX + areaZ * 13871);
		int x = (areaX << 10) + 128 + random.nextInt(512);
		int z = (areaZ << 10) + 128 + random.nextInt(512);
		return new BlockPos(x, 0, z);
	}

	/** Which pyramid stands in an area. The original had only one kind at a time, so this rule is made up. The first is always a finished one. */
	public static Kind kindAt(int chunkX, int chunkZ) {
		int areaX = chunkX >> 6, areaZ = chunkZ >> 6;
		if (areaX == 0 && areaZ == 0) return Kind.FINISHED;
		int roll = new Random(areaX * 341873128712L + areaZ * 132897987541L + 20100227L).nextInt(4);
		BlockPos centre = centre(chunkX, chunkZ);
		// Not where it would reach into the next area.
		if (roll == 0 && (centre.getX() & 1023) >= 256 && (centre.getZ() & 1023) >= 256 && Config.get().isEnabled("cut_off_pyramid")) return Kind.CUT_OFF;
		return roll == 1 && Config.get().isEnabled("cave_pyramid") ? Kind.CAVES : Kind.FINISHED;
	}

	private static boolean isPart(int offset) {
		return offset == 0 || Math.abs(offset) == PART;
	}

	@Override
	public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
		ChunkPos centre = ChunkPos.containing(centre(x, z));
		return kind == Kind.CUT_OFF && isPart(x - centre.x()) && isPart(z - centre.z()) ? new ChunkPos(x, z) : centre;
	}

	@Override
	public boolean applyAdditionalChunkRestrictions(int x, int z, long seed) {
		return x >= 0 && z >= 0 && kindAt(x, z) == kind;
	}
}
