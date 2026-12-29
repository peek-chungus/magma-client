package dev.pneumono.test;

/** Counts how often the game does work that the client should save. */
public final class Work {
	private Work() {}

	public static int sidebar, playerList, icons, names, scores, orders, pages, matrices, rooms, copies, rotations, faces, turns, copied, frames;
	/** Counting the faces of items is slow, so it only happens when a test wants it. */
	public static boolean watchFaces;

	static void reset() {
		sidebar = playerList = icons = names = scores = orders = pages = matrices = rooms = copies = rotations = faces = turns = copied = frames = 0;
	}
}
