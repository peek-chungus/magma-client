package dev.pneumono.client.start;

import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Remembers which sides of a shape can hold a torch, a lever and so on while the game sets up its blocks. It works that out for
 * every state of every block, about 30,000 in all, and most of them share a few shapes.
 */
public final class SupportedFaces {
	private static volatile Map<VoxelShape, boolean[]> known;

	private SupportedFaces() {}

	/** Not if a mod changes the rules, because then the shape may not be all that counts. */
	static void start() {
		String rules = SupportType.class.getName();
		if (Stream.of(rules, rules + "$1", rules + "$2", rules + "$3").noneMatch(EarlyStart::changedByMods)) known = Collections.synchronizedMap(new IdentityHashMap<>());
	}

	/** Once the game has started, few blocks are left to set up. */
	public static void stop() {
		known = null;
	}

	public static boolean on() {
		return known != null;
	}

	/** Null if this shape is new. */
	public static boolean[] find(VoxelShape shape) {
		Map<VoxelShape, boolean[]> map = known;
		return map == null ? null : map.get(shape);
	}

	public static void remember(VoxelShape shape, boolean[] faces) {
		Map<VoxelShape, boolean[]> map = known;
		if (map != null) map.putIfAbsent(shape, faces);
	}
}
