package dev.pneumono.client.early;

/** Knows where the strongholds of a world are, or will be able to say once it has looked for them. */
public interface Strongholds {
	/** Starts looking for them right away, because the world can't go on without knowing. */
	void pneumono$findNow();
}
