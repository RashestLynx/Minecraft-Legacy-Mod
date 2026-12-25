package legacystructures.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** The growths on a lunar base. */
public class CopperSpleavesBlock extends Block {
	public static final BooleanProperty FALLING = BooleanProperty.create("falling");

	public CopperSpleavesBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FALLING, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FALLING);
	}
}
