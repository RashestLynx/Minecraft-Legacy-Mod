package legacystructures.block;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/** Runs the 46 seconds of a Nether reactor. The times and amounts are the ones people measured in Pocket Edition. */
public class NetherReactorBlockEntity extends BlockEntity {
	/** When things appear, and at most how many items and zombified piglins. The first three waves always give all their items. */
	private record Wave(int tick, int items, int mobs) {
	}

	private static final List<Wave> WAVES = List.of(
			new Wave(200, 15, 2), new Wave(260, 15, 2), new Wave(400, 15, 2), new Wave(440, 35, 1), new Wave(500, 40, 1),
			new Wave(600, 32, 0), new Wave(680, 20, 0), new Wave(720, 24, 0), new Wave(760, 36, 0), new Wave(800, 20, 0));
	private static final int CERTAIN_WAVES = 3, MAX_MOBS = 3, END = 920;

	private int ticks;

	public NetherReactorBlockEntity(BlockPos pos, BlockState state) {
		super(LegacyBlocks.NETHER_REACTOR, pos, state);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		ticks = input.getIntOr("Ticks", 0);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("Ticks", ticks);
	}

	void tick(ServerLevel level) {
		ticks++;
		setChanged();
		switch (ticks) {
			case 40 -> replaceLayer(level, -1, LegacyBlocks.GLOWING_OBSIDIAN, true, false);
			case 60 -> replaceLayer(level, 0, LegacyBlocks.GLOWING_OBSIDIAN, false, true);
			case 80 -> replaceLayer(level, 1, LegacyBlocks.GLOWING_OBSIDIAN, true, false);
			case 140 -> replaceLayer(level, -1, LegacyBlocks.GLOWING_OBSIDIAN, false, true);
			case 860 -> replaceLayer(level, 1, Blocks.OBSIDIAN, true, true);
			case 880 -> replaceLayer(level, 0, Blocks.OBSIDIAN, true, true);
			case 900 -> replaceLayer(level, -1, Blocks.OBSIDIAN, true, true);
			default -> {
			}
		}
		for (int i = 0; i < WAVES.size(); i++) {
			Wave wave = WAVES.get(i);
			if (wave.tick() != ticks) continue;
			int items = i < CERTAIN_WAVES ? wave.items() : level.getRandom().nextInt(wave.items() + 1);
			for (int n = 0; n < items; n++) spawnItem(level);
			for (int n = 0; n < wave.mobs() && mobs(level).size() < MAX_MOBS; n++) spawnMob(level);
		}
		for (ZombifiedPiglin mob : mobs(level)) {
			Player player = level.getNearestPlayer(mob, 4.0);
			if (mob.getTarget() == null && player != null && mob.canAttack(player)) mob.setTarget(player);
		}
		if (ticks >= END) finish(level);
	}

	private void replaceLayer(ServerLevel level, int y, Block block, boolean cross, boolean corners) {
		for (int x = -1; x <= 1; x++) {
			for (int z = -1; z <= 1; z++) {
				boolean corner = x != 0 && z != 0, core = x == 0 && y == 0 && z == 0;
				if (!core && (corner ? corners : cross)) level.setBlock(worldPosition.offset(x, y, z), block.defaultBlockState(), 3);
			}
		}
	}

	private void finish(ServerLevel level) {
		for (int y = -1; y <= 1; y++) replaceLayer(level, y, Blocks.OBSIDIAN, true, true);
		NetherSpire.decay(level, worldPosition);
		level.setBlock(worldPosition, getBlockState().setValue(NetherReactorCoreBlock.PHASE, NetherReactorCoreBlock.Phase.FINISHED), 3);
	}

	private AABB room() {
		return new AABB(worldPosition).inflate(7, 0, 7).expandTowards(0, 2, 0).expandTowards(0, -1, 0);
	}

	private List<ZombifiedPiglin> mobs(ServerLevel level) {
		return level.getEntitiesOfClass(ZombifiedPiglin.class, room());
	}

	/** Somewhere on the floor, three to seven blocks away. */
	private double[] randomSpot(RandomSource random) {
		double distance = 3 + random.nextDouble() * 4, angle = random.nextDouble() * Math.PI * 2;
		return new double[] {worldPosition.getX() + 0.5 + Math.cos(angle) * distance, worldPosition.getZ() + 0.5 + Math.sin(angle) * distance};
	}

	private void spawnItem(ServerLevel level) {
		ItemStack stack = switch (level.getRandom().nextInt(8)) {
			case 0 -> new ItemStack(Items.RED_MUSHROOM);
			case 1 -> new ItemStack(Items.BROWN_MUSHROOM);
			case 2 -> new ItemStack(Items.CACTUS);
			case 3 -> new ItemStack(Items.QUARTZ, 4);
			case 4 -> new ItemStack(Items.SUGAR_CANE);
			case 5 -> new ItemStack(Items.GLOWSTONE_DUST, 3);
			case 6 -> new ItemStack(Items.PUMPKIN_SEEDS);
			default -> new ItemStack(Items.MELON_SEEDS);
		};
		double[] spot = randomSpot(level.getRandom());
		level.addFreshEntity(new ItemEntity(level, spot[0], worldPosition.getY() - 1, spot[1], stack));
	}

	private void spawnMob(ServerLevel level) {
		ZombifiedPiglin mob = EntityTypes.ZOMBIFIED_PIGLIN.create(level, EntitySpawnReason.TRIGGERED);
		if (mob == null) return;
		double[] spot = randomSpot(level.getRandom());
		mob.snapTo(spot[0], worldPosition.getY() - 1, spot[1], level.getRandom().nextFloat() * 360, 0);
		mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
		level.addFreshEntity(mob);
	}
}
