package legacystructures.world;

import java.util.ArrayList;
import java.util.List;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import legacystructures.States;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** The house players started in from January 2010, and the plank version from February. */
public final class StartingHouse {
	/** Everything a player could have back then, as far as it still exists. */
	private static final List<ItemLike> ITEMS = List.of(
			Blocks.STONE, Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COBBLESTONE, Blocks.OAK_PLANKS, Blocks.OAK_SAPLING, Blocks.BEDROCK,
			Items.WATER_BUCKET, Items.LAVA_BUCKET, Blocks.SAND, Blocks.GRAVEL, Blocks.GOLD_ORE, Blocks.IRON_ORE, Blocks.COAL_ORE, Blocks.OAK_LOG,
			Blocks.OAK_LEAVES, Blocks.SPONGE, Blocks.GLASS, Blocks.DANDELION, Blocks.POPPY, Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM,
			Blocks.GOLD_BLOCK, Blocks.IRON_BLOCK, Blocks.SMOOTH_STONE, Blocks.SMOOTH_STONE_SLAB, Blocks.BRICKS, Blocks.BOOKSHELF,
			Blocks.MOSSY_COBBLESTONE, Blocks.OBSIDIAN, Blocks.TORCH, Blocks.CHEST, Blocks.DIAMOND_ORE, Blocks.DIAMOND_BLOCK,
			Blocks.CRAFTING_TABLE, Blocks.FURNACE);

	private StartingHouse() {
	}

	public static void placeInNewWorld(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (level.getGameTime() != 0 || Config.get().startingHouse.equals("none")) return;
		BlockPos spawn = level.getRespawnData().pos();
		level.getChunk(spawn);
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
		place(level, spawn.atY(ground), Config.get().startingHouse.equals("planks"));
		LegacyStructures.LOGGER.info("Placed the starting house at {}", spawn.atY(ground).toShortString());
	}

	/** @param pos where the player stands, on top of the floor */
	public static void place(ServerLevel level, BlockPos pos, boolean planks) {
		BlockState walls = States.of(planks ? "oak_planks" : "mossy_cobblestone"), floor = States.of(planks ? "stone" : "mossy_cobblestone");
		for (int y = -1; y <= 3; y++) {
			for (int x = -3; x <= 3; x++) {
				for (int z = -3; z <= 3; z++) {
					boolean shell = Math.abs(x) == 3 || Math.abs(z) == 3 || y == -1 || y == 3;
					boolean exit = z == -3 && x == 0 && (y == 0 || y == 1);
					BlockState state = !shell || exit ? Blocks.AIR.defaultBlockState() : y == -1 ? floor : walls;
					level.setBlock(pos.offset(x, y, z), state, 3);
				}
			}
		}
		level.setBlock(pos.offset(-2, 1, 0), States.of("wall_torch[facing=east]"), 3);
		level.setBlock(pos.offset(2, 1, 0), States.of("wall_torch[facing=west]"), 3);
		if (planks || !Config.get().startingHouseChests) return;
		List<ItemStack> tnt = new ArrayList<>(), items = new ArrayList<>();
		for (int i = 0; i < 54; i++) tnt.add(new ItemStack(Items.TNT, 64));
		for (ItemLike item : ITEMS) {
			ItemStack stack = new ItemStack(item);
			stack.set(DataComponents.MAX_STACK_SIZE, 99);
			stack.setCount(99);
			items.add(stack);
		}
		placeDoubleChest(level, pos.offset(-2, 0, 2), tnt);
		placeDoubleChest(level, pos.offset(1, 0, 2), items);
	}

	private static void placeDoubleChest(ServerLevel level, BlockPos west, List<ItemStack> items) {
		level.setBlock(west, States.of("chest[facing=north,type=right]"), 2);
		level.setBlock(west.east(), States.of("chest[facing=north,type=left]"), 2);
		for (int i = 0; i < items.size(); i++) {
			if (level.getBlockEntity(i < 27 ? west : west.east()) instanceof Container chest) chest.setItem(i % 27, items.get(i));
		}
	}
}
