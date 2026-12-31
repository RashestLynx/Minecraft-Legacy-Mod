package legacystructures;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import net.minecraft.server.MinecraftServer;

/** Runs things a few ticks later, or a little of them every tick. */
public final class Scheduler {
	private record Task(int tick, Runnable action) {
	}

	/** How much of a tick of 50 ms can go to large builds, in nanoseconds. */
	private static final long BUILD_TIME = 25_000_000;

	private static final List<Task> TASKS = new ArrayList<>();
	private static final Queue<Runnable> BUILDS = new ArrayDeque<>();
	private static int now;

	private Scheduler() {
	}

	/** Only for the server thread. */
	public static void after(int ticks, Runnable action) {
		TASKS.add(new Task(now + ticks, action));
	}

	/** For the parts of something so large that the game would freeze if it was built at once. Only for the server thread. */
	public static void build(Runnable part) {
		BUILDS.add(part);
	}

	static void tick(MinecraftServer server) {
		now++;
		List<Task> due = TASKS.stream().filter(task -> task.tick() <= now).toList();
		TASKS.removeAll(due);
		due.forEach(task -> task.action().run());
		long end = System.nanoTime() + BUILD_TIME;
		while (!BUILDS.isEmpty() && System.nanoTime() < end) BUILDS.remove().run();
	}

	/** Nothing stays half built when the world is closed. */
	static void finishBuilds(MinecraftServer server) {
		while (!BUILDS.isEmpty()) BUILDS.remove().run();
	}

	static void clear() {
		TASKS.clear();
		BUILDS.clear();
	}
}
