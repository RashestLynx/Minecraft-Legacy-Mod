package legacystructures.block;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The shape of the Nether spire, read from {@code /legacystructures/nether_spire.txt}. */
final class NetherSpire {
	private static final int RADIUS = 8, BELOW_CORE = 3, SOLID_LAYERS = 2;

	private record Voxel(int x, int y, int z, boolean solid) {
	}

	private static final List<Voxel> VOXELS = read();

	private NetherSpire() {
	}

	private static List<Voxel> read() {
		List<Voxel> voxels = new ArrayList<>();
		try (InputStream in = NetherSpire.class.getResourceAsStream("/legacystructures/nether_spire.txt");
				BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			int y = -1, z = 0;
			for (String line; (line = reader.readLine()) != null; ) {
				if (line.equals("layer")) {
					y++;
					z = 0;
					continue;
				}
				for (int x = 1; x < line.length(); x++) {
					if (line.charAt(x) != ' ') voxels.add(new Voxel(x - 1, y, z, line.charAt(x) == '#'));
				}
				z++;
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return voxels;
	}

	static void place(ServerLevel level, BlockPos core) {
		BlockPos corner = core.offset(-RADIUS, -BELOW_CORE, -RADIUS);
		BlockState netherrack = Blocks.NETHERRACK.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
		for (Voxel voxel : VOXELS) level.setBlock(corner.offset(voxel.x(), voxel.y(), voxel.z()), voxel.solid() ? netherrack : air, 3);
	}

	/** After the reaction a quarter of the walls falls away. Floors and the ground stay. */
	static void decay(ServerLevel level, BlockPos core) {
		BlockPos corner = core.offset(-RADIUS, -BELOW_CORE, -RADIUS);
		for (Voxel voxel : VOXELS) {
			if (voxel.solid() && voxel.y() >= SOLID_LAYERS && isWall(voxel) && level.getRandom().nextInt(4) == 0) {
				level.setBlock(corner.offset(voxel.x(), voxel.y(), voxel.z()), Blocks.AIR.defaultBlockState(), 3);
			}
		}
	}

	/** The spire is three square tubes inside each other, 17, 11 and 7 blocks wide. */
	private static boolean isWall(Voxel voxel) {
		int ring = Math.max(Math.abs(voxel.x() - RADIUS), Math.abs(voxel.z() - RADIUS));
		int height = voxel.y() - BELOW_CORE;
		return ring == 8 || ring == 5 && height >= 5 || ring == 3 && height >= 11;
	}
}
