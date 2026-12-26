package legacystructures.world;

import legacystructures.LegacyStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/** One of Mojang's structure files, see {@link legacystructures.originals.Originals}. */
public class OriginalPiece extends TemplateStructurePiece {
	public OriginalPiece(StructureTemplateManager templates, Identifier template, BlockPos position, Rotation rotation, BlockPos pivot) {
		super(LegacyStructures.ORIGINAL_PIECE, 0, templates, template, template.toString(), settings(template, rotation, pivot), position);
	}

	public OriginalPiece(StructureTemplateManager templates, CompoundTag tag) {
		super(LegacyStructures.ORIGINAL_PIECE, tag, templates, location -> settings(location,
				tag.read("Rot", Rotation.LEGACY_CODEC).orElse(Rotation.NONE), tag.read("Pivot", BlockPos.CODEC).orElse(BlockPos.ZERO)));
	}

	private static StructurePlaceSettings settings(Identifier template, Rotation rotation, BlockPos pivot) {
		boolean keepsAir = template.getPath().contains("nether_fossils/");
		return new StructurePlaceSettings().setRotation(rotation).setRotationPivot(pivot)
				.addProcessor(keepsAir ? BlockIgnoreProcessor.STRUCTURE_AND_AIR : BlockIgnoreProcessor.STRUCTURE_BLOCK).setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		super.addAdditionalSaveData(context, tag);
		tag.store("Rot", Rotation.LEGACY_CODEC, placeSettings.getRotation());
		tag.store("Pivot", BlockPos.CODEC, placeSettings.getRotationPivot());
	}

	@Override
	public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox chunk, ChunkPos chunkPos, BlockPos reference) {
		super.postProcess(level, structures, generator, random, chunk, chunkPos, reference);
		if (templateName.contains("igloo") && templateName.endsWith("/top")) {
			// Igloos without a basement have snow where the trapdoor would be.
			BlockPos trapdoor = templatePosition.offset(StructureTemplate.calculateRelativePosition(placeSettings, new BlockPos(3, 0, 5)));
			BlockState below = level.getBlockState(trapdoor.below());
			if (chunk.isInside(trapdoor) && !below.isAir() && !below.is(Blocks.LADDER)) {
				level.setBlock(trapdoor, Blocks.SNOW_BLOCK.defaultBlockState(), 3);
			}
		}
	}

	@Override
	protected void handleDataMarker(String marker, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox chunk) {
		if (marker.equals("chest") && chunk.isInside(pos.below())) {
			RandomizableContainer.setBlockEntityLootTable(level, random, pos.below(), BuiltInLootTables.IGLOO_CHEST);
		} else if (marker.startsWith("Chest") && chunk.isInside(pos.below())) {
			RandomizableContainer.setBlockEntityLootTable(level, random, pos.below(), BuiltInLootTables.END_CITY_TREASURE);
		} else if (marker.startsWith("Sentry") && chunk.isInside(pos)) {
			Shulker shulker = EntityTypes.SHULKER.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
			if (shulker == null) return;
			shulker.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
			level.addFreshEntity(shulker);
		} else if (marker.startsWith("Elytra") && chunk.isInside(pos)) {
			ItemFrame frame = new ItemFrame(level.getLevel(), pos, placeSettings.getRotation().rotate(Direction.SOUTH));
			frame.setItem(new ItemStack(Items.ELYTRA), false);
			level.addFreshEntity(frame);
		}
	}
}
