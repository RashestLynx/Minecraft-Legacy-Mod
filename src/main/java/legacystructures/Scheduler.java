package legacystructures;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;

/** Runs things a few ticks later. */
public final class Scheduler {
	private record Task(int tick, Runnable action) {
	}

	private static final List<Task> TASKS = new ArrayList<>();
	private static int now;

	private Scheduler() {
	}

	/** Only for the server thread. */
	public static void after(int ticks, Runnable action) {
		TASKS.add(new Task(now + ticks, action));
	}

	static void tick(MinecraftServer server) {
		now++;
		List<Task> due = TASKS.stream().filter(task -> task.tick() <= now).toList();
		TASKS.removeAll(due);
		due.forEach(task -> task.action().run());
	}

	static void clear() {
		TASKS.clear();
	}
}
