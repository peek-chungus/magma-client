package dev.pneumono.client.early;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;

/**
 * The game writes every chunk again that it has just read, for three reasons. Reading fills the chunk in with the same methods that
 * change a chunk. While its light is handed to the light engine, it is marked as wrong and then as right again. And once the light is
 * there, the light engine says that the light of the chunk and of all its neighbors has changed.
 * Here a finished chunk that came out of its file exactly as it went in counts as saved, until something really changes.
 */
public final class SavedLand {
	/** Tells a chunk from an up-to-date file. Only ever in memory: put into what was read from the file, which is thrown away once the chunk is there. */
	public static final String CURRENT = "pneumono_current";

	private SavedLand() {}

	/** What keeps the chunks of a server. */
	public interface Chunks {
		/** Like the game's own method for changed light, but for light that is only new here and in the chunk's file already. */
		void pneumono$lightArrived(LightLayer kind, SectionPos part);
	}

	/** One chunk of a server. */
	public interface Chunk {
		/** The players have to hear about new light, but the chunk does not have to be saved for it. */
		boolean pneumono$lightArrived(LightLayer kind, int height);
	}
}
