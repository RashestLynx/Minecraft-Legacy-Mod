package legacystructures.world;

import java.util.ArrayList;
import java.util.List;
import legacystructures.Config;
import legacystructures.LegacyStructures;
import legacystructures.States;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** The house players started in from January 2010, and the plank version from February. */
public final class StartingHouse {
	/** The chest with one stack of every block, in the original order. Water and lava were blocks that never ran dry. */
	private static final String[] BLOCKS_1 = ("stone grass_block cobblestone oak_planks oak_sapling bedrock sand gravel gold_ore iron_ore coal_ore oak_log "
			+ "oak_leaves sponge glass").split(" ");
	private static final String[] BLOCKS_2 = ("dandelion poppy brown_mushroom red_mushroom gold_block iron_block smooth_stone_slab bricks tnt bookshelf "
			+ "mossy_cobblestone obsidian torch water_bucket lava_bucket chest").split(" ");
	/** Cloth had other colors, so it is the wool that comes closest, with the name of the original. */
	private static final String[][] CLOTH = {{"red", "Red"}, {"orange", "Orange"}, {"yellow", "Yellow"}, {"lime", "Chartreuse"}, {"green", "Green"},
			{"lime", "Spring Green"}, {"cyan", "Cyan"}, {"light_blue", "Capri"}, {"blue", "Ultramarine"}, {"purple", "Violet"}, {"purple", "Purple"},
			{"magenta", "Magenta"}, {"pink", "Rose"}, {"gray", "Dark Gray"}, {"light_gray", "Light Gray"}, {"white", "White"}};
	private static final String[] TOOLS = "iron_shovel iron_pickaxe iron_axe flint_and_steel apple bow arrow".split(" ");
	private static final String[] MORE_TOOLS = ("coal diamond iron_ingot gold_ingot iron_sword wooden_sword wooden_shovel wooden_pickaxe wooden_axe "
			+ "stone_sword stone_shovel stone_pickaxe stone_axe diamond_sword diamond_shovel diamond_pickaxe diamond_axe").split(" ");
	private static final List<String> VERSIONS = List.of("20100124-2119", "20100124-2310", "20100125", "20100128", "20100129", "20100130");

	private StartingHouse() {
	}

	public static void placeInNewWorld(MinecraftServer server) {
		ServerLevel level = server.overworld();
		if (level.getGameTime() != 0 || Config.get().startingHouse.equals("none")) return;
		BlockPos spawn = level.getRespawnData().pos();
		level.getChunk(spawn);
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
		place(level, spawn.atY(ground), Config.get().startingHouse);
		LegacyStructures.LOGGER.info("Placed the starting house at {}", spawn.atY(ground).toShortString());
	}

	/** @param pos where the player stands, on top of the floor */
	public static void place(ServerLevel level, BlockPos pos, String version) {
		boolean planks = version.equals("planks");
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
		// Without a version it is the fullest one.
		int age = VERSIONS.contains(version) ? VERSIONS.indexOf(version) : 3;
		if (age == 5) return;
		boolean empty = age == 4;
		List<ItemStack> blocks = new ArrayList<>(), cloth = new ArrayList<>(), tools = new ArrayList<>(), tnt = new ArrayList<>();
		for (String[] color : CLOTH) {
			ItemStack stack = stack(color[0] + "_wool");
			stack.set(DataComponents.ITEM_NAME, Component.literal(color[1] + " Cloth"));
			cloth.add(stack);
		}
		for (String name : BLOCKS_1) blocks.add(stack(name));
		if (age < 2) blocks.addAll(cloth);
		for (String name : BLOCKS_2) blocks.add(stack(name));
		for (String name : TOOLS) tools.add(stack(name));
		if (age >= 3) for (String name : MORE_TOOLS) tools.add(stack(name));
		for (int i = 0; i < 54; i++) tnt.add(stack("tnt"));

		placeChest(level, pos.offset(2, 0, -2), "west,type=right", empty ? List.of() : blocks.subList(0, 27));
		placeChest(level, pos.offset(2, 0, -1), "west,type=left", empty ? List.of() : blocks.subList(27, blocks.size()));
		placeChest(level, pos.offset(-2, 0, -2), "east", empty ? List.of() : tools);
		if (age >= 1 && !empty) {
			placeChest(level, pos.offset(-1, 0, 2), "north,type=left", tnt.subList(0, 27));
			placeChest(level, pos.offset(0, 0, 2), "north,type=right", tnt.subList(27, 54));
		}
		if (age >= 2 && !empty) placeChest(level, pos.offset(2, 0, 1), "west", cloth);
	}

	/** Stacks were 99 items, and later 100, which is more than the game allows today. */
	private static ItemStack stack(String name) {
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(name)));
		if (stack.has(DataComponents.MAX_DAMAGE)) return stack;
		stack.set(DataComponents.MAX_STACK_SIZE, 99);
		stack.setCount(99);
		return stack;
	}

	private static void placeChest(ServerLevel level, BlockPos pos, String facing, List<ItemStack> items) {
		level.setBlock(pos, States.of("chest[facing=" + facing + "]"), 2);
		if (!(level.getBlockEntity(pos) instanceof Container chest)) return;
		for (int i = 0; i < items.size(); i++) chest.setItem(i, items.get(i));
	}
}
