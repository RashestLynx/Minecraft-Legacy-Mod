package legacystructures.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import legacystructures.LegacyStructures;
import legacystructures.Scheduler;
import legacystructures.States;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.loot.LootTable;

/** Grows copper corridors out of a pod, step by step, the same way the 2023 April Fools' snapshot does it. */
public final class LunarBase {
	private static final String[] BLOCKS = {"waxed_copper_block", "waxed_exposed_copper", "waxed_weathered_copper", "waxed_oxidized_copper"};
	private static final String[] CUT_BLOCKS = {"waxed_cut_copper", "waxed_exposed_cut_copper", "waxed_weathered_cut_copper", "waxed_oxidized_cut_copper"};
	private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

	private record Corridor(BlockPos from, BlockPos to, int length, int depth, int distance, Direction direction) {
	}

	private record Frame(BlockPos pos, int ticks) {
	}

	private final ServerLevel level;
	private final BlockPos start;
	private final RandomSource random;
	private final int stepTicks, maxDepth;
	private final Map<BlockPos, Corridor> corridors = new HashMap<>();
	private List<Corridor> growing = List.of();
	private final List<BlockPos> tips = new ArrayList<>();

	private LunarBase(ServerLevel level, BlockPos start, RandomSource random, int stepTicks, int maxDepth) {
		this.level = level;
		this.start = start;
		this.random = random;
		this.stepTicks = stepTicks;
		this.maxDepth = maxDepth;
	}

	static void launch(ServerLevel level, BlockPos pos) {
		level.explode(null, pos.getX(), pos.getY() + 50.0, pos.getZ(), 15.0F, Level.ExplosionInteraction.NONE);
		for (Direction side : SIDES) drop(level, pos.relative(side), States.of("raw_copper_block"));
		drop(level, pos, States.of("raw_copper_block"));
		for (Direction side : SIDES) {
			drop(level, pos.above().relative(side), States.of("waxed_cut_copper_stairs").setValue(BlockStateProperties.HORIZONTAL_FACING, side.getOpposite()));
		}
		drop(level, pos.above(), States.of("raw_copper_block"));
		drop(level, pos.above(2), States.of("waxed_copper_block"));
		Scheduler.after(100, () -> {
			level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0F, 1.4F);
			for (Direction side : SIDES) {
				move(level, States.of("lightning_rod").setValue(BlockStateProperties.FACING, side), pos.above(2).relative(side), new Frame(pos.above(2), 100));
			}
			BlockState leg = States.of("polished_basalt[axis=y]"), chain = States.of("iron_chain[axis=y]");
			level.setBlock(pos.north().east(), leg, 3);
			level.setBlock(pos.north().east().above(), chain, 3);
			level.setBlock(pos.north().west(), leg, 3);
			level.setBlock(pos.south().east(), leg, 3);
			level.setBlock(pos.south().west().above(), chain, 3);
			level.setBlock(pos.south().west(), leg, 3);
		});
		Scheduler.after(200, () -> {
			WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(level.getGameTime()));
			random.setLargeFeatureSeed(level.getSeed(), pos.getX() >> 4, pos.getZ() >> 4);
			new LunarBase(level, pos.above(2), random, 20, 20).begin();
		});
	}

	private static void drop(ServerLevel level, BlockPos pos, BlockState state) {
		move(level, state, pos, new Frame(pos.above(50), 50), new Frame(pos.above(3), 45), new Frame(pos.above(4), 5));
	}

	/** Shows a block that moves from frame to frame and then becomes a real one at its target. */
	private static void move(ServerLevel level, BlockState state, BlockPos target, Frame... frames) {
		Entity display = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.TRIGGERED);
		int time = 0;
		if (display != null) {
			CompoundTag tag = new CompoundTag();
			tag.put("block_state", NbtUtils.writeBlockState(state));
			tag.putInt("teleport_duration", Math.min(frames[0].ticks(), 59));
			display.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
			BlockPos from = frames[0].pos();
			display.setPos(from.getX(), from.getY(), from.getZ());
			level.addFreshEntity(display);
			for (int i = 0; i < frames.length; i++) {
				BlockPos next = i + 1 < frames.length ? frames[i + 1].pos() : target;
				// A display has to exist for a moment before it can glide.
				Scheduler.after(time + 1, () -> display.setPos(next.getX(), next.getY(), next.getZ()));
				time += frames[i].ticks();
			}
		}
		Scheduler.after(time, () -> {
			if (display != null) display.discard();
			level.setBlock(target, state, 3);
		});
	}

	private void begin() {
		growing = grow(start, 0, 0);
		Scheduler.after(stepTicks, this::continueGrowing);
	}

	private void continueGrowing() {
		if (growing.isEmpty()) {
			decorate();
			return;
		}
		List<Corridor> next = new ArrayList<>();
		for (Corridor corridor : growing) {
			List<Corridor> branches = grow(corridor.to(), corridor.depth(), corridor.distance());
			next.addAll(branches);
			if (branches.isEmpty()) tips.add(corridor.to());
			corridors.put(corridor.to(), corridor);
		}
		growing = next;
		Scheduler.after(stepTicks, this::continueGrowing);
	}

	private List<Corridor> grow(BlockPos from, int depth, int distance) {
		if (depth > maxDepth || distance > 100) return List.of();
		Map<Direction, Integer> lengths = new EnumMap<>(Direction.class);
		List<Direction> directions = new ArrayList<>();
		for (Direction direction : chooseDirections(depth)) {
			int length = random.nextInt(direction == Direction.UP ? 3 : 4) + 3;
			lengths.put(direction, length);
			if (hasSpace(from, direction, length)) directions.add(direction);
		}
		Collections.shuffle(directions, new java.util.Random(random.nextLong()));
		List<Corridor> result = new ArrayList<>();
		for (Direction direction : directions) {
			int length = lengths.get(direction);
			for (int i = 1; i <= length; i++) {
				boolean plain = i == length || random.nextInt() == 1;
				move(level, copper(distance + i, plain, direction), from.relative(direction, i), new Frame(from, stepTicks));
			}
			result.add(new Corridor(from, from.relative(direction, length), length, depth + 1, distance + length, direction));
		}
		if (!result.isEmpty()) {
			level.playSound(null, from, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.3F, 0.3F + 0.3F * random.nextFloat());
		}
		return result;
	}

	private List<Direction> chooseDirections(int depth) {
		float up = depth < 4 ? 1.0F : 2.0F / (depth + 1);
		float sideways = (float) Math.sin(depth * Math.PI / 20.0);
		float down = (depth - 10) / 5.0F;
		List<Direction> directions = new ArrayList<>();
		if (random.nextFloat() < up) directions.add(Direction.UP);
		for (Direction side : SIDES) if (random.nextFloat() < sideways) directions.add(side);
		if (random.nextFloat() < down) directions.add(Direction.DOWN);
		return directions;
	}

	private boolean hasSpace(BlockPos from, Direction direction, int length) {
		for (int i = 2; i <= length; i++) {
			BlockPos centre = from.relative(direction, i);
			for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-1, -1, -1), centre.offset(1, 1, 1))) {
				if (!level.getBlockState(pos).isAir()) return false;
			}
		}
		for (int i = 3; i <= length; i++) {
			for (Direction side : Direction.values()) {
				if (!level.getBlockState(from.relative(direction, i).relative(side, 2)).isAir()) return false;
			}
		}
		return true;
	}

	private BlockState copper(int distance, boolean plain, Direction direction) {
		int age = distance + random.nextInt(20) - random.nextInt(20);
		int stage = age < 40 ? 0 : age < 60 ? 1 : age < 80 ? 2 : 3;
		BlockState state = States.of((plain ? BLOCKS : CUT_BLOCKS)[stage]);
		return state.hasProperty(BlockStateProperties.AXIS) ? state.setValue(BlockStateProperties.AXIS, direction.getAxis()) : state;
	}

	private void decorate() {
		Map<BlockPos, Integer> levels = new HashMap<>();
		for (BlockPos tip : tips) {
			Corridor corridor = corridors.get(tip);
			levels.put(corridor.to(), 4);
			int value = 4;
			while (corridors.containsKey(corridor.from())) {
				corridor = corridors.get(corridor.from());
				value--;
				levels.merge(corridor.to(), value, Math::min);
			}
		}
		levels.forEach((pos, value) -> Scheduler.after(stepTicks * (4 - value) + random.nextInt(stepTicks),
				() -> decorate(corridors.get(pos), value)));
	}

	private void decorate(Corridor corridor, int value) {
		if (value < 0) {
			placeButtons(corridor);
			level.playSound(null, corridor.to(), States.of("stone").getSounds(level).placeSound().orElseThrow(), SoundSource.BLOCKS, 0.6F, 0.6F + 0.2F * random.nextFloat());
			return;
		}
		level.playSound(null, corridor.to(), States.of("copper_block").getSounds(level).placeSound().orElseThrow(), SoundSource.BLOCKS, 0.6F, 0.5F + 0.2F * random.nextFloat());
		Direction.Axis axis = corridor.direction().getAxis();
		for (int i = 0; i < value; i++) {
			int along = random.nextInt(corridor.length());
			Direction side = perpendicular(axis);
			BlockPos.MutableBlockPos pos = corridor.from().relative(corridor.direction(), along).relative(side).mutable();
			for (int j = 0; j < value && level.isEmptyBlock(pos); j++) {
				setIfEmpty(pos, States.of("legacystructures:copper_spleaves"));
				pos.move(switch (random.nextInt(6)) {
					case 0, 1, 2 -> corridor.direction();
					case 3 -> side;
					case 4 -> side.getClockWise(axis);
					default -> side.getCounterClockWise(axis);
				});
			}
		}
		if (value == 4) placeTip(corridor);
	}

	private void placeTip(Corridor corridor) {
		BlockPos pos = corridor.to().relative(corridor.direction());
		boolean surface = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, pos).getY() == pos.getY();
		setIfEmpty(pos, switch (corridor.direction()) {
			case UP -> States.of(surface ? "chest" : "green_shulker_box");
			case DOWN -> switch (random.nextInt(10)) {
				case 0 -> States.of("end_rod[facing=down]");
				case 1, 2 -> States.of("soul_lantern[hanging=true]");
				default -> States.of("iron_chain[axis=y]");
			};
			default -> States.of("legacystructures:copper_spleaves");
		});
		if (level.getBlockEntity(pos) instanceof RandomizableContainer) {
			ResourceKey<LootTable> loot = ResourceKey.create(Registries.LOOT_TABLE, LegacyStructures.id(surface ? "chests/moon_resuply" : "chests/moon_lab"));
			RandomizableContainer.setBlockEntityLootTable(level, random, pos, loot);
			LunarBaseFeature.setName(level.getBlockEntity(pos), "block.legacystructures.chest." + (surface ? "moon" : "lab"));
		}
	}

	private void placeButtons(Corridor corridor) {
		Direction.Axis axis = corridor.direction().getAxis();
		for (int i = 0; i < corridor.length(); i++) {
			for (int n = random.nextInt(3); n < 2; n++) {
				Direction side = perpendicular(axis);
				BlockPos pos = corridor.from().relative(corridor.direction(), i).relative(side);
				String face = side == Direction.UP ? "floor" : side == Direction.DOWN ? "ceiling" : "wall";
				Direction facing = side.getAxis().isHorizontal() ? side
						: corridor.direction();
				setIfEmpty(pos, States.of("polished_blackstone_button[face=" + face + ",facing=" + facing.getName() + "]"));
			}
		}
	}

	private Direction perpendicular(Direction.Axis axis) {
		List<Direction> directions = new ArrayList<>(List.of(Direction.values()));
		for (Iterator<Direction> i = directions.iterator(); i.hasNext(); ) if (i.next().getAxis() == axis) i.remove();
		return directions.get(random.nextInt(directions.size()));
	}

	private void setIfEmpty(BlockPos pos, BlockState state) {
		if (level.isEmptyBlock(pos)) level.setBlock(pos, state, 3);
	}
}
