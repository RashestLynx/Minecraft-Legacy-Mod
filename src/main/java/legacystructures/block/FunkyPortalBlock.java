package legacystructures.block;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.stream.Collectors;
import legacystructures.dimension.Destination;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The portal a Nether portal turns into when it gets a book. What the book says decides where it leads. */
public class FunkyPortalBlock extends Block implements Portal {
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
	public static final EnumProperty<Destination> DESTINATION = EnumProperty.create("destination", Destination.class);
	private static final Map<Direction.Axis, VoxelShape> SHAPES = Shapes.rotateHorizontalAxis(Block.column(4.0, 16.0, 0.0, 16.0));

	public FunkyPortalBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(DESTINATION, Destination.OVERWORLD));
	}

	/** @return whether the item was a book and the portal has changed */
	public static boolean readBook(Level level, BlockPos start, BlockState portal, ItemEntity item) {
		String text = text(item.getItem());
		if (text == null) return false;
		Direction.Axis axis = portal.getValue(NetherPortalBlock.AXIS);
		BlockState state = LegacyBlocks.FUNKY_PORTAL.defaultBlockState().setValue(AXIS, axis).setValue(DESTINATION, Destination.fromBook(text));
		Set<BlockPos> seen = new HashSet<>(Set.of(start));
		Queue<BlockPos> queue = new ArrayDeque<>(seen);
		while (!queue.isEmpty()) {
			BlockPos pos = queue.remove();
			level.setBlock(pos, state, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
			for (Direction direction : Direction.values()) {
				BlockPos next = pos.relative(direction);
				if (level.getBlockState(next) == portal && seen.add(next)) queue.add(next);
			}
		}
		item.discard();
		level.playSound(null, start, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0F, 1.0F);
		return true;
	}

	private static String text(ItemStack stack) {
		var written = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
		if (written != null) {
			String pages = written.getPages(false).stream().map(Component::getString).collect(Collectors.joining(" "));
			return (written.title().raw() + " " + pages).toLowerCase(Locale.ROOT);
		}
		var writable = stack.get(DataComponents.WRITABLE_BOOK_CONTENT);
		return writable == null ? null : writable.getPages(false).collect(Collectors.joining(" ")).toLowerCase(Locale.ROOT);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AXIS, DESTINATION);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES.get(state.getValue(AXIS));
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
			BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
		boolean inFrame = direction.getAxis().isVertical() || direction.getAxis() == state.getValue(AXIS);
		if (inFrame && !neighbour.is(this) && !neighbour.is(Blocks.OBSIDIAN)) return Blocks.AIR.defaultBlockState();
		return super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbour, random);
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean precise) {
		if (entity.canUsePortal(false)) entity.setAsInsidePortal(this, pos);
	}

	@Override
	public int getPortalTransitionTime(ServerLevel level, Entity entity) {
		return entity instanceof Player player && !player.getAbilities().invulnerable ? 80 : 0;
	}

	@Override
	public TeleportTransition getPortalDestination(ServerLevel level, Entity entity, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.is(this) ? state.getValue(DESTINATION).transition(level.getServer(), entity) : null;
	}

	@Override
	public Transition getLocalTransition() {
		return Transition.CONFUSION;
	}

	@Override
	protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
		return ItemStack.EMPTY;
	}
}
