package legacystructures;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/** Block states written the way commands write them, for example {@code oak_stairs[facing=east]}. */
public final class States {
	private static final Map<String, BlockState> CACHE = new ConcurrentHashMap<>();

	private States() {
	}

	public static BlockState of(String text) {
		return CACHE.computeIfAbsent(text, key -> {
			try {
				return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, key, false).blockState();
			} catch (CommandSyntaxException e) {
				throw new IllegalArgumentException("Bad block state " + key, e);
			}
		});
	}
}
