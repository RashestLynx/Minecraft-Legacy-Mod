package legacystructures.block;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** The core of Pocket Edition's Nether reactor. Tapping it in a finished reactor summons the Nether spire. */
public class NetherReactorCoreBlock extends BaseEntityBlock {
	public enum Phase implements StringRepresentable {
		READY, ACTIVE, FINISHED;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public static final EnumProperty<Phase> PHASE = EnumProperty.create("phase", Phase.class);

	public NetherReactorCoreBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(PHASE, Phase.READY));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(PHASE);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new NetherReactorBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level instanceof ServerLevel && state.getValue(PHASE) == Phase.ACTIVE
				? createTickerHelper(type, LegacyBlocks.NETHER_REACTOR, (l, pos, s, reactor) -> reactor.tick((ServerLevel) l)) : null;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (state.getValue(PHASE) != Phase.READY) return InteractionResult.PASS;
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		String message;
		if (!isReactor(level, pos)) message = "wrong_pattern";
		else if (pos.getY() - 3 < level.getMinY()) message = "too_low";
		else if (pos.getY() + 30 > level.getMaxY()) message = "too_high";
		else {
			message = "active";
			start(server, pos);
		}
		player.sendOverlayMessage(Component.translatable("block.legacystructures.nether_reactor_core." + message));
		return InteractionResult.SUCCESS;
	}

	public static void start(ServerLevel level, BlockPos pos) {
		level.setBlock(pos, LegacyBlocks.NETHER_REACTOR_CORE.defaultBlockState().setValue(PHASE, Phase.ACTIVE), 3);
		NetherSpire.place(level, pos);
		var commands = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
		level.getServer().getCommands().performPrefixedCommand(commands, "time set night");
	}

	/** Bottom: a cross of cobblestone with gold in the corners. Middle: cobblestone pillars. Top: a cross of cobblestone. */
	public static boolean isReactor(Level level, BlockPos core) {
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				boolean corner = x != 0 && z != 0, centre = x == 0 && z == 0;
				if (!level.getBlockState(core.offset(x, -1, z)).is(corner ? Blocks.GOLD_BLOCK : Blocks.COBBLESTONE)) return false;
				if (corner ? !level.getBlockState(core.offset(x, 0, z)).is(Blocks.COBBLESTONE) : !centre && !level.isEmptyBlock(core.offset(x, 0, z))) return false;
				if (corner ? !level.isEmptyBlock(core.offset(x, 1, z)) : !level.getBlockState(core.offset(x, 1, z)).is(Blocks.COBBLESTONE)) return false;
			}
		}
		return true;
	}
}
