package legacystructures.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import legacystructures.LegacyStructures;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ColorRGBA;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowyBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.phys.shapes.Shapes;

public final class LegacyBlocks {
	private static final List<Item> ITEMS = new ArrayList<>();

	public static final Block NETHER_REACTOR_CORE = item("nether_reactor_core", NetherReactorCoreBlock::new,
			copy(Blocks.IRON_BLOCK).strength(10.0F, 6.0F));
	public static final Block GLOWING_OBSIDIAN = item("glowing_obsidian", Block::new, copy(Blocks.OBSIDIAN).lightLevel(state -> 12));
	public static final BlockEntityType<NetherReactorBlockEntity> NETHER_REACTOR = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			LegacyStructures.id("nether_reactor"), new BlockEntityType<>(NetherReactorBlockEntity::new, Set.of(NETHER_REACTOR_CORE)));

	public static final Block ANT = item("ant", AntBlock::new, copy(Blocks.STONE));
	public static final Block BOOK_BOX = item("book_box", BookBoxBlock::new, copy(Blocks.BOOKSHELF));
	public static final Block FUNKY_PORTAL = block("neither_portal", FunkyPortalBlock::new, copy(Blocks.NETHER_PORTAL));
	public static final Block COPPER_SPLEAVES = item("copper_spleaves", CopperSpleavesBlock::new, copy(Blocks.OAK_LEAVES));

	static {
		registerPotatoBlocks();
	}

	private LegacyBlocks() {
	}

	/** Blocks of the 2024 April Fools' snapshot that its structures are built from. */
	private static void registerPotatoBlocks() {
		Block bricks = item("baked_potato_bricks", Block::new, copy(Blocks.STONE_BRICKS));
		stairsAndSlab("baked_potato_brick", bricks);
		item("baked_potato_brick_wall", WallBlock::new, copy(bricks).forceSolidOn());
		Block charred = item("charred_baked_potato_bricks", Block::new, copy(Blocks.STONE_BRICKS));
		stairsAndSlab("charred_baked_potato_brick", charred);
		Block expired = item("expired_baked_potato_bricks", Block::new, copy(Blocks.STONE_BRICKS));
		stairsAndSlab("expired_baked_potato_brick", expired);
		Block potone = item("potone", Block::new, copy(Blocks.STONE));
		stairsAndSlab("potone", potone);
		item("potone_wall", WallBlock::new, copy(potone).forceSolidOn());
		Block taterstone = item("taterstone", Block::new, copy(Blocks.COBBLESTONE));
		stairsAndSlab("taterstone", taterstone);
		item("taterstone_wall", WallBlock::new, copy(taterstone).forceSolidOn());
		item("gravtater", p -> new ColoredFallingBlock(new ColorRGBA(0xFF7D7A4C), p), copy(Blocks.GRAVEL));
		Block soil = item("terredepomme", Block::new, copy(Blocks.DIRT));
		item("peelgrass_block", SnowyBlock::new, copy(soil));
		item("poison_path", p -> new ShapedBlock(p, Block.box(0, 0, 0, 16, 15, 16)), copy(Blocks.DIRT_PATH));
		item("poison_farmland", p -> new FarmlandBlock(soil, p) {
			@Override
			protected void randomTick(BlockState state, net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos,
					net.minecraft.util.RandomSource random) {
				// Potato farms never dry out.
			}
		}, copy(Blocks.FARMLAND));
		item("lime_potato_peels_block", Block::new, copy(Blocks.MOSS_BLOCK));
		item("pedestal", p -> new ShapedBlock(p, Shapes.or(Block.box(0, 0, 0, 16, 3, 16), Block.box(3, 3, 3, 13, 13, 13), Block.box(0, 13, 0, 16, 16, 16))),
				copy(Blocks.STONE_BRICKS).noOcclusion());
		item("strong_roots", StrongRootsBlock::new, copy(Blocks.CHORUS_PLANT));
		item("frying_table", FryingTableBlock::new, copy(Blocks.FURNACE)
				.lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0));

		Block planks = item("potato_planks", Block::new, copy(Blocks.OAK_PLANKS));
		item("potato_stem", RotatedPillarBlock::new, copy(Blocks.CRIMSON_STEM));
		stairsAndSlab("potato", planks);
		item("potato_fence", FenceBlock::new, copy(Blocks.OAK_FENCE));
		item("potato_fence_gate", p -> new FenceGateBlock(WoodType.OAK, p), copy(Blocks.OAK_FENCE_GATE));
		item("potato_door", p -> new DoorBlock(BlockSetType.DEFAULT_WOOD, p), copy(Blocks.OAK_DOOR));
		item("potato_trapdoor", p -> new TrapDoorBlock(BlockSetType.DEFAULT_WOOD, p), copy(Blocks.OAK_TRAPDOOR));
		item("potato_pressure_plate", p -> new PressurePlateBlock(BlockSetType.DEFAULT_WOOD, p), copy(Blocks.OAK_PRESSURE_PLATE));
		item("potato_button", p -> new ButtonBlock(BlockSetType.DEFAULT_WOOD, 30, p), copy(Blocks.OAK_BUTTON));
		item("potato_leaves", p -> new LeavesBlock(Optional.empty(), p), copy(Blocks.OAK_LEAVES));
		item("potato_fruit", Block::new, copy(Blocks.NETHER_WART_BLOCK));
		item("potato_pedicule", ChainBlock::new, copy(Blocks.OAK_FENCE).noOcclusion());
	}

	private static void stairsAndSlab(String name, Block full) {
		item(name + "_stairs", p -> new StairBlock(full.defaultBlockState(), p), copy(full));
		item(name + "_slab", SlabBlock::new, copy(full));
	}

	private static BlockBehaviour.Properties copy(Block block) {
		return BlockBehaviour.Properties.ofFullCopy(block);
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LegacyStructures.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key).overrideLootTable(
				Optional.of(ResourceKey.create(Registries.LOOT_TABLE, LegacyStructures.id("blocks/" + name))))));
	}

	private static Block item(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		Block block = block(name, factory, properties);
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LegacyStructures.id(name));
		ITEMS.add(Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix())));
		return block;
	}

	public static void register() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, LegacyStructures.id("blocks"), FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.legacystructures.blocks"))
				.icon(() -> new ItemStack(NETHER_REACTOR_CORE))
				.displayItems((parameters, output) -> ITEMS.forEach(output::accept))
				.build());
	}
}
