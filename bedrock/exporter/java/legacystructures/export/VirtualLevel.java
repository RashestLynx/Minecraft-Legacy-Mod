package legacystructures.export;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A world that only exists in memory: flat layers, and a record of everything that was placed on top of them. */
final class VirtualLevel implements InvocationHandler {
	final Map<BlockPos, BlockState> placed = new LinkedHashMap<>();
	final Map<BlockPos, BlockEntity> blockEntities = new HashMap<>();
	final List<Entity> entities = new ArrayList<>();
	/** The highest block of every column that was filled down to the ground: x, z -> state and y. */
	final Map<BlockPos, BlockState> supports = new LinkedHashMap<>();
	final WorldGenLevel level;
	private final ServerLevel real;
	private final IntFunction<BlockState> layers;
	private final int ground;
	VirtualLevel(ServerLevel real, IntFunction<BlockState> layers, int ground) {
		this.real = real;
		this.layers = layers;
		this.ground = ground;
		level = (WorldGenLevel) Proxy.newProxyInstance(VirtualLevel.class.getClassLoader(), new Class<?>[] {WorldGenLevel.class}, this);
	}

	private final Map<BlockPos, BlockState> below = new HashMap<>();

	BlockState get(BlockPos pos) {
		BlockState state = placed.get(pos);
		if (state == null) state = below.get(pos);
		return state != null ? state : layers.apply(pos.getY());
	}

	private boolean set(BlockPos at, BlockState state) {
		BlockPos pos = at.immutable();
		if (isSupport()) {
			// Only the highest block matters, how long the column gets depends on the ground.
			if (get(pos.above()) != state || !below.containsKey(pos.above())) supports.putIfAbsent(pos, state);
			below.put(pos, state);
			return true;
		}
		BlockState old = placed.put(pos, state);
		if (old != null && old.is(state.getBlock()) && blockEntities.containsKey(pos)) return true;
		blockEntities.remove(pos);
		if (state.getBlock() instanceof EntityBlock block) {
			BlockEntity entity = block.newBlockEntity(pos, state);
			if (entity != null) blockEntities.put(pos, entity);
		}
		return true;
	}

	private static boolean isSupport() {
		return StackWalker.getInstance().walk(frames -> frames.limit(12).anyMatch(frame ->
				frame.getMethodName().equals("fillColumnDown") || frame.getMethodName().equals("setPlanksBlock")));
	}

	/** Connects fences, walls and the like to what is next to them. */
	void connect() {
		for (BlockPos pos : List.copyOf(placed.keySet())) {
			BlockState state = placed.get(pos);
			Block block = state.getBlock();
			if (block instanceof FenceBlock || block instanceof WallBlock || block instanceof IronBarsBlock || block instanceof StairBlock) {
				BlockState connected = Block.updateFromNeighbourShapes(state, level, pos);
				if (connected.is(block)) placed.put(pos, connected);
			}
		}
	}

	@Override
	public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
		int count = args == null ? 0 : args.length;
		switch (method.getName()) {
			case "getBlockState": return get((BlockPos) args[0]);
			case "getFluidState": return get((BlockPos) args[0]).getFluidState();
			case "setBlock": return set((BlockPos) args[0], (BlockState) args[1]);
			case "removeBlock", "destroyBlock": return set((BlockPos) args[0], Blocks.AIR.defaultBlockState());
			case "getBlockEntity": if (count == 1) return blockEntities.get(args[0]); break;
			case "getHeight": if (count == 3) return ground; break;
			case "addFreshEntity": entities.add((Entity) args[0]); return true;
			case "addFreshEntityWithPassengers": entities.add((Entity) args[0]); return null;
			case "ensureCanWrite", "hasChunk", "hasChunkAt", "isLoaded": return true;
			case "scheduleTick", "updateNeighborsAt", "neighborShapeChanged", "blockUpdated", "setCurrentlyGenerating", "playSound", "levelEvent", "gameEvent":
				return null;
			case "equals": return proxy == args[0];
			case "hashCode": return System.identityHashCode(proxy);
			default:
		}
		try {
			if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
			return method.invoke(real, args);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}
}
