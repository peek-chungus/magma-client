package dev.pneumono.client.platform;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.client.Modules;
import dev.pneumono.client.TickCache;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Remembers for one tick which places have nothing but air, so that many particles there need one look. Render thread only. */
public final class EmptyAir {
	private static final Long2BooleanOpenHashMap KNOWN = new Long2BooleanOpenHashMap();
	private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
	private static int tick;

	private EmptyAir() {}

	/** True only if every block that the game would check for this movement is air. */
	public static boolean around(Level level, AABB box, Vec3 move) {
		// Some mods move particles on several threads at once.
		if (!Modules.FAST_DRAWING.on() || !RenderSystem.isOnRenderThread()) return false;
		int x = low(box.minX, move.x), y = low(box.minY, move.y), z = low(box.minZ, move.z);
		// One answer covers 4x4x4 blocks. Anything that reaches further is left to the game.
		if (high(box.maxX, move.x) > x + 3 || high(box.maxY, move.y) > y + 3 || high(box.maxZ, move.z) > z + 3) return false;
		if (tick != TickCache.tick) {
			KNOWN.clear();
			tick = TickCache.tick;
		}
		long key = BlockPos.asLong(x, y, z);
		if (KNOWN.containsKey(key)) return KNOWN.get(key);
		boolean air = look(level, x, y, z);
		KNOWN.put(key, air);
		return air;
	}

	/** The game also looks one block further on each side, for tall shapes such as fences. */
	private static int low(double min, double move) {
		return Mth.floor(min + Math.min(move, 0) - 1.0E-7) - 1;
	}

	private static int high(double max, double move) {
		return Mth.floor(max + Math.max(move, 0) + 1.0E-7) + 1;
	}

	private static boolean look(Level level, int x, int y, int z) {
		for (int cx = x >> 4; cx <= x + 3 >> 4; cx++) {
			for (int cz = z >> 4; cz <= z + 3 >> 4; cz++) {
				BlockGetter chunk = level.getChunkForCollisions(cx, cz);
				if (chunk == null) return false;
				for (int bx = Math.max(x, cx << 4); bx <= Math.min(x + 3, (cx << 4) + 15); bx++) {
					for (int bz = Math.max(z, cz << 4); bz <= Math.min(z + 3, (cz << 4) + 15); bz++) {
						for (int by = y; by <= y + 3; by++) {
							if (!chunk.getBlockState(POS.set(bx, by, bz)).isAir()) return false;
						}
					}
				}
			}
		}
		return true;
	}
}
