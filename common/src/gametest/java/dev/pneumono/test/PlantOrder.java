package dev.pneumono.test;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Trees, plants and ores grow into the next chunk, so the world depends a little on which chunk gets them first. This writes down the
 * order, and can make the game follow the same order in another world.
 */
public final class PlantOrder {
	private static final List<ChunkPos> SEEN = new ArrayList<>();
	private static final Map<ChunkPos, Runnable> EARLY = new HashMap<>();
	private static volatile @Nullable ChunkPos middle;
	private static volatile @Nullable List<ChunkPos> plan;
	private static int radius;
	private static int next;
	private static int running;
	private static int most;

	/** @param atOnce how many chunks got their plants at the same time */
	record Seen(List<ChunkPos> order, int atOnce) {}

	private PlantOrder() {}

	/** From now on, looks at the chunks up to this far from the middle, and has them follow the order if there is one. */
	static void watch(ChunkPos middle, int radius, @Nullable List<ChunkPos> order) {
		synchronized (SEEN) {
			SEEN.clear();
			EARLY.clear();
			next = running = most = 0;
			PlantOrder.radius = radius;
			plan = order;
			PlantOrder.middle = middle;
		}
	}

	static Seen stop() {
		synchronized (SEEN) {
			middle = null;
			plan = null;
			return new Seen(List.copyOf(SEEN), most);
		}
	}

	public static boolean watching() {
		return middle != null;
	}

	private static boolean covers(ChunkAccess chunk) {
		ChunkPos center = middle;
		return center != null && center.getChessboardDistance(chunk.getPos()) <= radius;
	}

	/** Called on the thread that plants. */
	public static void begins(ChunkAccess chunk) {
		if (!covers(chunk)) return;
		synchronized (SEEN) {
			SEEN.add(chunk.getPos());
			most = Math.max(most, ++running);
		}
	}

	public static void ends(ChunkAccess chunk) {
		if (!covers(chunk)) return;
		synchronized (SEEN) {
			running--;
		}
	}

	/** Called when a chunk could get its plants. With an order it has to wait until it is its turn. Only for a game that plants with a single thread. */
	public static CompletableFuture<ChunkAccess> inTurn(ChunkAccess chunk, Supplier<CompletableFuture<ChunkAccess>> game) {
		List<ChunkPos> order = plan;
		if (order == null || !covers(chunk)) return game.get();
		CompletableFuture<ChunkAccess> result = new CompletableFuture<>();
		EARLY.put(chunk.getPos(), () -> game.get().whenComplete((done, failure) -> {
			if (failure == null) result.complete(done);
			else result.completeExceptionally(failure);
		}));
		while (next < order.size()) {
			Runnable plant = EARLY.remove(order.get(next));
			if (plant == null) break;
			next++;
			plant.run();
		}
		return result;
	}
}
