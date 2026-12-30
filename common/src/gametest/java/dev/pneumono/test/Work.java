package dev.pneumono.test;

/** Counts how often the game does work that the client should save. */
public final class Work {
	private Work() {}

	public static int sidebar, playerList, icons, names, scores, orders, pages, matrices, rooms, copies, rotations, faces, blocks, copied, sorted, letters, jobs, frames;

	static void reset() {
		sidebar = playerList = icons = names = scores = orders = pages = matrices = rooms = copies = rotations = faces = blocks = copied = sorted = letters = jobs = frames = 0;
	}
}
