package legacystructures.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Langton's ant. On white it turns right, on black it turns left, and it flips the colour of every block it leaves. */
public class AntBlock extends Block {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

	public AntBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
		level.scheduleTick(pos, this, 1);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		BlockState ground = level.getBlockState(pos.below());
		boolean white = ground.is(Blocks.CONCRETE.white());
		if (!white && !ground.is(Blocks.CONCRETE.black())) return;
		Direction direction = white ? state.getValue(FACING).getClockWise() : state.getValue(FACING).getCounterClockWise();
		BlockPos next = pos.relative(direction);
		if (!level.isLoaded(next) || !level.isEmptyBlock(next)) return;
		level.setBlock(pos.below(), (white ? Blocks.CONCRETE.black() : Blocks.CONCRETE.white()).defaultBlockState(), 19);
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
		level.setBlock(next, state.setValue(FACING, direction), 3);
	}
}
