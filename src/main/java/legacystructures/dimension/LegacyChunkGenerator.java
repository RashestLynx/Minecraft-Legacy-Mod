package legacystructures.dimension;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import legacystructures.LegacyStructures;
import legacystructures.States;
import legacystructures.block.LegacyBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** The worlds behind the Funky Portal. */
public class LegacyChunkGenerator extends ChunkGenerator {
	public enum Kind implements StringRepresentable {
		LIBRARY, NOTHING, ANT, LAST_PAGE, PERFECTION, BRIDGES, TERMINAL, ISOLATION, LLAMA, MISSING, CONTENT, HUB;

		private static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public static final MapCodec<LegacyChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Kind.CODEC.fieldOf("kind").forGetter(g -> g.kind),
			Biome.CODEC.fieldOf("biome").forGetter(g -> g.biome)).apply(i, LegacyChunkGenerator::new));
	/** Where the snapshot hid the only thing in Nothing: far away, in the chunk (31415, 92653). */
	public static final BlockPos NOTHING_SIGN = new BlockPos(31415 * 16, 100, 92653 * 16);
	public static final BlockPos ANT_START = new BlockPos(0, 1, 0);

	private final Kind kind;
	private final Holder<Biome> biome;

	public LegacyChunkGenerator(Kind kind, Holder<Biome> biome) {
		super(new FixedBiomeSource(biome));
		this.kind = kind;
		this.biome = biome;
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) {
		return ChunkGeneratorStructureState.createForFlat(random, seed, getOrigin(random), biomeSource, Stream.empty());
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random, StructureManager structures,
			WorldGenRegion region, Set<Holder<Biome>> biomes) {
		BlockState floor = floor();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = 0; y < floorHeight(); y++) {
			for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) chunk.setBlockState(pos.set(x, y, z), floor);
		}
		return CompletableFuture.completedFuture(chunk);
	}

	private BlockState floor() {
		return switch (kind) {
			case ANT -> Blocks.CONCRETE.white().defaultBlockState();
			case LAST_PAGE, TERMINAL -> Blocks.CONCRETE.black().defaultBlockState();
			case PERFECTION -> Blocks.STONE.defaultBlockState();
			case ISOLATION -> Blocks.DIRT.defaultBlockState();
			case LLAMA -> Blocks.BEDROCK.defaultBlockState();
			default -> null;
		};
	}

	private int floorHeight() {
		return switch (kind) {
			case ANT, LAST_PAGE -> 1;
			case TERMINAL -> 16;
			case PERFECTION, ISOLATION -> 64;
			case LLAMA -> 256;
			default -> 0;
		};
	}

	@Override
	public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
		ChunkPos pos = chunk.getPos();
		switch (kind) {
			case LIBRARY -> placeLibrary(level, pos);
			case NOTHING -> {
				if (ChunkPos.containing(NOTHING_SIGN).equals(pos)) {
					level.setBlock(NOTHING_SIGN.below(), Blocks.STONE.defaultBlockState(), 2);
					placeSign(level, NOTHING_SIGN, "Ha! I lied!", "This isn't", "nothing!");
				}
			}
			case ANT -> {
				if (ChunkPos.containing(ANT_START).equals(pos)) {
					level.setBlock(ANT_START, LegacyBlocks.ANT.defaultBlockState(), 2);
					level.scheduleTick(ANT_START, LegacyBlocks.ANT, 100);
					placeSign(level, ANT_START.above(2), "", "PATIENCE");
				}
			}
			case LAST_PAGE -> LastPage.place(level, pos);
			case HUB -> Hub.place(level, pos);
			default -> EasterEggs.place(kind, level, pos);
		}
	}

	private static void placeLibrary(WorldGenLevel level, ChunkPos chunk) {
		StructureTemplate room = level.getLevel().getServer().getStructureTemplateManager().getOrEmpty(LegacyStructures.id("library"));
		StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(Rotation.NONE)
				.setBoundingBox(new BoundingBox(chunk.getMinBlockX(), 0, chunk.getMinBlockZ(), chunk.getMaxBlockX(), 255, chunk.getMaxBlockZ()));
		for (int y = 0; y < 256; y += 16) {
			BlockPos corner = new BlockPos(chunk.getMinBlockX(), y, chunk.getMinBlockZ());
			room.placeInWorld(level, corner, corner, settings, RandomSource.create(corner.asLong()), Block.UPDATE_CLIENTS);
		}
	}

	private static void placeSign(WorldGenLevel level, BlockPos pos, String... lines) {
		level.setBlock(pos, States.of("oak_sign"), 2);
		ListTag messages = new ListTag();
		for (int i = 0; i < 4; i++) messages.add(StringTag.valueOf(i < lines.length ? lines[i] : ""));
		CompoundTag front = new CompoundTag(), sign = new CompoundTag();
		front.put("messages", messages);
		sign.putString("id", "minecraft:sign");
		sign.putInt("x", pos.getX());
		sign.putInt("y", pos.getY());
		sign.putInt("z", pos.getZ());
		sign.put("front_text", front);
		level.getChunk(pos).setBlockEntityNbt(sign);
	}

	/** Something readable, built from blocks. The snapshot's own last page was encrypted, so this one is not the original. */
	static final class LastPage {
		private static final List<String> ROWS = read();

		private static List<String> read() {
			try (InputStream in = LegacyChunkGenerator.class.getResourceAsStream("/legacystructures/last_page.txt");
					BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
				return reader.lines().toList();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		static void place(WorldGenLevel level, ChunkPos chunk) {
			if (chunk.z() != 0) return;
			int width = ROWS.stream().mapToInt(String::length).max().orElse(0);
			BlockState paper = Blocks.CONCRETE.white().defaultBlockState(), ink = Blocks.CONCRETE.black().defaultBlockState();
			for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
				int column = x + width / 2;
				if (column < 0 || column >= width) continue;
				for (int row = 0; row < ROWS.size(); row++) {
					String text = ROWS.get(row);
					boolean black = column < text.length() && text.charAt(column) == '#';
					level.setBlock(new BlockPos(x, ROWS.size() - row, 0), black ? ink : paper, 2);
				}
			}
		}
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState random) {
		NoiseColumn column = new NoiseColumn(getMinY(), Math.max(floorHeight(), 1));
		for (int y = 0; y < floorHeight(); y++) column.setSolid(y);
		return column;
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String, String> facts, RandomState random, BlockPos pos,
			net.minecraft.world.level.levelgen.densityfunction.SamplerContext context) {
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	@Override
	public int getMinY() {
		return 0;
	}

	@Override
	public int getGenDepth() {
		return 256;
	}

	@Override
	public int getSeaLevel() {
		return 0;
	}
}
