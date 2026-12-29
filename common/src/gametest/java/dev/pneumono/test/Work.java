package dev.pneumono.test;

/** Counts how often the game does work that the client should save. */
public final class Work {
	private Work() {}

	public static int sidebar, playerList, icons, frames;

	static void reset() {
		sidebar = playerList = icons = frames = 0;
	}
}
