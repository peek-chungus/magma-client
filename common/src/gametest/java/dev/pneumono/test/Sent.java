package dev.pneumono.test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToIntFunction;

/** What the graphics card gets in each frame. Only counted next to VulkanMod. */
public final class Sent {
	/** How often it has to finish what it draws on and start over. */
	public int passes;
	public int draws;
	/** Without the land, which has lists of its own. */
	public int corners;
	/** Lists of corners whose numbers take four bytes instead of two. */
	public int bigLists;

	/** The frame that is being drawn. */
	public static Sent now = new Sent();
	private static List<Sent> frames;

	private Sent() {}

	public static void nextFrame() {
		if (frames != null) frames.add(now);
		now = new Sent();
	}

	static void start() {
		frames = new ArrayList<>();
	}

	/** All frames since the start. The first one had begun before, so it is left out. */
	static List<Sent> stop() {
		List<Sent> all = frames.subList(1, frames.size());
		frames = null;
		return all;
	}

	/** For the frame in the middle, so that single ones with a new menu or moving textures don't matter. */
	static int middle(List<Sent> frames, ToIntFunction<Sent> what) {
		int[] sorted = frames.stream().mapToInt(what).sorted().toArray();
		return sorted[sorted.length / 2];
	}

	static String describe(List<Sent> frames) {
		return frames.size() + " frames, each with " + middle(frames, s -> s.passes) + " passes, " + middle(frames, s -> s.draws) + " draws, " + middle(frames, s -> s.corners)
				+ " corners and " + middle(frames, s -> s.bigLists) + " lists with big numbers";
	}

	@Override
	public String toString() {
		return Arrays.toString(new int[] {passes, draws, corners, bigLists});
	}
}
