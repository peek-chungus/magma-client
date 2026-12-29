package dev.pneumono.client;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Keeps values that the game works out for every frame although they only change with game ticks. Everything is
 * forgotten each tick, so nothing on screen is more than one tick (50 ms) old. Render thread only.
 */
public final class TickCache {
	private TickCache() {}

	/** One table for each kind of value, keyed by the object it was worked out from. */
	public enum Kind {SIDEBAR, PLAYER_LIST, NAME, WIDTH, LINES, NAME_TAG, BELOW_NAME}

	/** Item icons with an enchantment glint are redrawn at most this often. The glint moves slowly, so 60 per second looks the same. */
	public static final long ICON_NANOS = 15_000_000;
	/** Only the test changes this, because a slow computer never reaches 60 frames per second. */
	public static long iconNanos = ICON_NANOS;

	private static final Map<Kind, Map<Object, Object>> VALUES = new EnumMap<>(Kind.class);
	private static long lastIcons;
	/** Changes with every tick, for values that are kept next to the thing they belong to. */
	public static int tick = 1;

	static {
		for (Kind kind : Kind.values()) VALUES.put(kind, new IdentityHashMap<>());
	}

	static void newTick() {
		tick++;
		VALUES.values().forEach(Map::clear);
	}

	public static boolean on() {
		return Modules.CROWDS.on();
	}

	/** The value from earlier in this tick, or null. */
	@SuppressWarnings("unchecked")
	public static <T> T get(Kind kind, Object key) {
		if (!on()) return null;
		return (T) VALUES.get(kind).get(key);
	}

	public static void put(Kind kind, Object key, Object value) {
		if (on()) VALUES.get(kind).put(key, value);
	}

	/** The value from earlier in this tick, or a new one. */
	public static <T> T get(Kind kind, Object key, Supplier<T> compute) {
		T value = get(kind, key);
		if (value == null) {
			value = compute.get();
			put(kind, key, value);
		}
		return value;
	}

	/** Whether icons with an enchantment glint are due for a redraw in this frame. */
	public static boolean redrawIcons() {
		if (!on()) return true;
		long now = System.nanoTime();
		if (now - lastIcons < iconNanos) return false;
		lastIcons = now;
		return true;
	}
}
