package legacystructures.dimension;

import java.util.Locale;
import java.util.Set;
import legacystructures.LegacyStructures;
import legacystructures.block.FunkyPortalBlock;
import legacystructures.block.LegacyBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/** The Easter egg dimensions, and where their return portals stand. */
public enum Destination implements StringRepresentable {
	OVERWORLD(0xFF9B30FF, null, null),
	LIBRARY(0xFFC08040, new BlockPos(10, 32, 14), new Vec3(12, 33, 13.5)),
	NOTHING(0xFFB0B0B0, new BlockPos(0, 64, 0), new Vec3(2, 65, 2.5)),
	ANT(0xFFFF4040, new BlockPos(48, 0, -48), new Vec3(50, 1, -46)),
	LAST_PAGE(0xFFE8D8A0, new BlockPos(-2, 0, 112), new Vec3(0, 1, 110)),
	PERFECTION(0xFF8FD0FF, new BlockPos(3, 63, 5), new Vec3(5, 64, 7.5)),
	BRIDGES(0xFFE8F0A0, new BlockPos(6, 130, 7), new Vec3(8, 131, 9.5)),
	TERMINAL(0xFF20E020, new BlockPos(-8, 15, 5), new Vec3(-6, 16, 7.5)),
	ISOLATION(0xFF805030, new BlockPos(-6, 63, 5), new Vec3(-4, 64, 7.5)),
	/** The snapshot's room has a portal of its own. */
	LLAMA(0xFF80C0F0, new BlockPos(14, 64, 12), new Vec3(11.5, 65.1, 13.5)),
	MISSING(0xFFFFD040, new BlockPos(-2, 64, 2), new Vec3(0.5, 65, 0.5)),
	CONTENT(0xFF40B040, new BlockPos(8, 68, 15), new Vec3(10, 69, 17.5)),
	HUB(0xFF6060FF, new BlockPos(-20, 33, 8), new Vec3(-18, 34, 10.5));

	public final int color;
	/** The lower west corner of the frame. */
	private final BlockPos frame;
	private final Vec3 arrival;

	Destination(int color, BlockPos frame, Vec3 arrival) {
		this.color = color;
		this.frame = frame;
		this.arrival = arrival;
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}

	public ResourceKey<Level> dimension() {
		return this == OVERWORLD ? Level.OVERWORLD : ResourceKey.create(Registries.DIMENSION, LegacyStructures.id(getSerializedName()));
	}

	/** Books that name a place lead there. As in the snapshot, any other book leads somewhere too. */
	public static Destination fromBook(String text) {
		if (text.contains("library")) return LIBRARY;
		if (text.contains("nothing")) return NOTHING;
		if (text.contains("last page")) return LAST_PAGE;
		if (text.matches("(?s).*\\bants?\\b.*")) return ANT;
		// The names of the snapshot's own worlds, and "hub" for the place between the mines.
		for (Destination destination : values()) {
			if (destination.ordinal() > LAST_PAGE.ordinal() && text.matches("(?s).*\\b" + destination.getSerializedName() + "\\b.*")) return destination;
		}
		return values()[1 + Math.floorMod(text.strip().hashCode(), values().length - 1)];
	}

	public TeleportTransition transition(MinecraftServer server, Entity entity) {
		if (this == OVERWORLD) {
			if (entity instanceof ServerPlayer player) return TeleportTransition.createDefault(player, TeleportTransition.PLAY_PORTAL_SOUND);
			ServerLevel overworld = server.overworld();
			return new TeleportTransition(overworld, Vec3.atBottomCenterOf(overworld.getRespawnData().pos()), Vec3.ZERO, entity.getYRot(), entity.getXRot(),
					TeleportTransition.PLAY_PORTAL_SOUND);
		}
		ServerLevel level = server.getLevel(dimension());
		if (level == null) return null;
		prepareArrival(level);
		return new TeleportTransition(level, arrival, Vec3.ZERO, this == LAST_PAGE || this == MISSING ? 180.0F : 0.0F, 0.0F, Set.of(), TeleportTransition.PLAY_PORTAL_SOUND);
	}

	/** Builds the portal back if it is not there. */
	public void prepareArrival(ServerLevel level) {
		if (this == LLAMA || level.getBlockState(frame.offset(1, 1, 0)).is(LegacyBlocks.FUNKY_PORTAL)) return;
		BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
		BlockState portal = LegacyBlocks.FUNKY_PORTAL.defaultBlockState().setValue(FunkyPortalBlock.DESTINATION, OVERWORLD);
		if (this == NOTHING || this == CONTENT) {
			for (BlockPos pos : BlockPos.betweenClosed(frame, frame.offset(3, 0, 3))) level.setBlock(pos, obsidian, 3);
		}
		for (int pass = 0; pass < 2; pass++) {
			for (int x = 0; x < 4; x++) {
				for (int y = 0; y < 5; y++) {
					boolean edge = x == 0 || x == 3 || y == 0 || y == 4;
					if (edge == (pass == 0)) level.setBlock(frame.offset(x, y, 0), edge ? obsidian : portal, edge ? 3 : 18);
				}
			}
		}
	}
}
