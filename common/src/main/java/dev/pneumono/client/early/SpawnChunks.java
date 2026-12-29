package dev.pneumono.client.early;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;

/**
 * Loads the chunks around the spawn point, nearest first, and keeps them loaded until the player's own chunk loading has
 * them. The game lets the player in once the nearest ones are there, so nothing else is asked for before they are done.
 */
final class SpawnChunks {
	/** The game waits for this many chunks in each direction before it puts the player in the world. */
	private static final int NEAREST = 3;
	private static final int CORES = Runtime.getRuntime().availableProcessors();
	/** Enough to keep every core busy while the player is still picking settings. */
	static final int MANY = 3 * CORES;
	/** Once the player is waiting, joining the world needs some of the cores. */
	static final int FEW = Math.max(1, CORES - 3);

	private record Chunk(int x, int z) {}

	private final ServerChunkCache chunks;
	private final int centerX;
	private final int centerZ;
	private final List<Chunk> all = new ArrayList<>();
	private final List<Chunk> loading = new ArrayList<>();
	private int next;

	SpawnChunks(ServerChunkCache chunks, BlockPos spawn, int radius) {
		this.chunks = chunks;
		centerX = spawn.getX() >> 4;
		centerZ = spawn.getZ() >> 4;
		for (int ring = 0; ring <= radius; ring++) {
			for (int x = -ring; x <= ring; x++) {
				for (int z = -ring; z <= ring; z++) {
					if (Math.max(Math.abs(x), Math.abs(z)) == ring) all.add(new Chunk(centerX + x, centerZ + z));
				}
			}
		}
	}

	/** Asks for more chunks, but not for more than this many at a time. The nearest ones always come at once. */
	void load(int atOnce) {
		if (next == 0) {
			// One ticket for all of them makes the game start with the ones in the middle.
			chunks.addTicketWithRadius(TicketType.PLAYER_LOADING, new ChunkPos(centerX, centerZ), NEAREST);
			next = Math.min((2 * NEAREST + 1) * (2 * NEAREST + 1), all.size());
			loading.addAll(all.subList(0, next));
			return;
		}
		loading.removeIf(chunk -> chunks.getChunkNow(chunk.x, chunk.z) != null);
		if (!loading.isEmpty() && ring(loading.getFirst()) <= NEAREST) return;
		while (loading.size() < atOnce && next < all.size()) {
			Chunk chunk = all.get(next++);
			chunks.addTicketWithRadius(TicketType.PLAYER_LOADING, new ChunkPos(chunk.x, chunk.z), 0);
			loading.add(chunk);
		}
	}

	private int ring(Chunk chunk) {
		return Math.max(Math.abs(chunk.x - centerX), Math.abs(chunk.z - centerZ));
	}

	int ready() {
		return next - loading.size();
	}

	/** The player's own tickets are of another level, so these can be taken away from under them. */
	void release() {
		if (next == 0) return;
		chunks.removeTicketWithRadius(TicketType.PLAYER_LOADING, new ChunkPos(centerX, centerZ), NEAREST);
		for (Chunk chunk : all.subList(0, next)) {
			if (ring(chunk) > NEAREST) chunks.removeTicketWithRadius(TicketType.PLAYER_LOADING, new ChunkPos(chunk.x, chunk.z), 0);
		}
		next = all.size();
	}
}
