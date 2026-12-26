package legacystructures.village;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** What the villages were built from: the first two in Beta 1.8 and 1.3, the others from 1.10 to 1.13.2. */
public enum VillageStyle implements StringRepresentable {
	BETA("oak"), BETA_DESERT("oak"), PLAINS("oak"), DESERT("oak"), SAVANNA("acacia"), TAIGA("spruce");

	public static final Codec<VillageStyle> CODEC = StringRepresentable.fromEnum(VillageStyle::values);

	private final String wood;

	VillageStyle(String wood) {
		this.wood = wood;
	}

	boolean isBeta() {
		return this == BETA || this == BETA_DESERT;
	}

	/** Where the layouts are. The Beta ones are changed for the desert while building, the others exist in every style. */
	String folder() {
		return isBeta() ? "" : getSerializedName() + "/";
	}

	/** Bridges, and what roads through sand are made of. */
	String planks() {
		return this == DESERT ? "cut_sandstone" : wood + "_planks";
	}

	String gravel() {
		return this == DESERT ? "sandstone" : "gravel";
	}

	String stone() {
		return this == DESERT ? "sandstone" : this == SAVANNA ? "acacia_log" : "cobblestone";
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
