package dev.pneumono.client;

import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.List;

/**
 * Rain and snow fall at 441 places around you. For each one, the game looks up how high the ground is there, how warm it is and how bright,
 * and it does that in every frame. This looks only once per tick, and in between it only lets the drops fall on. Render thread only.
 */
public final class Rainfall {
	/** The game's own ways to find out what falls at a place, and how bright it is. */
	public interface Sky {
		Biome.Precipitation pneumono$falls(Level level, BlockPos place);

		int pneumono$light(Level level, BlockPos place);
	}

	/** One place, and what is known about it. */
	private static final class Column {
		int x, z;
		/** How fast rain falls here, and where it starts. The same for every rain. */
		float speed;
		int start;
		/** Where a snowflake starts, and how it drifts. */
		double u, v;
		float driftU, driftV;

		/** What the game said at this tick, for this height of the eyes. */
		int tick, eye;
		Biome.Precipitation falls;
		int bottom, top, light;

		/** The numbers that only depend on the place, in the same order as the game asks for them. */
		void move(int x, int z) {
			this.x = x;
			this.z = z;
			int seed = x * x * 3121 + x * 45238971 ^ z * z * 418711 + z * 13761;
			RANDOM.setSeed(seed);
			speed = 3 + RANDOM.nextFloat();
			start = x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761 & 255;
			RANDOM.setSeed(seed);
			u = RANDOM.nextDouble();
			driftU = (float) RANDOM.nextGaussian();
			v = RANDOM.nextDouble();
			driftV = (float) RANDOM.nextGaussian();
			tick = 0;
		}

		void look(Sky sky, Level level, int eye) {
			tick = TickCache.tick;
			this.eye = eye;
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			bottom = Math.max(eye - radius, ground);
			top = Math.max(eye + radius, ground);
			falls = bottom == top ? Biome.Precipitation.NONE : sky.pneumono$falls(level, PLACE.set(x, eye, z));
			if (falls == Biome.Precipitation.NONE) return;
			light = sky.pneumono$light(level, PLACE.set(x, Math.max(eye, ground), z));
			if (falls != Biome.Precipitation.SNOW) return;
			int block = light >> 4 & 15, day = light >> 20 & 15; // Snow is a little brighter.
			light = (block * 3 + 15) / 4 << 4 | (day * 3 + 15) / 4 << 20;
		}
	}

	/** Places repeat after this many blocks, and the game's own table for them has the same size. */
	private static final int SIDE = 32;
	private static final RandomSource RANDOM = RandomSource.create(0);
	private static final BlockPos.MutableBlockPos PLACE = new BlockPos.MutableBlockPos();
	private static final Column[] COLUMNS = new Column[SIDE * SIDE];
	/** Some mods leave out the rain or the snow, or choose where it falls. */
	private static final boolean CHANGED = OtherMods.change(WeatherEffectRenderer.class);
	private static WeakReference<Level> known = new WeakReference<>(null);
	private static int radius;
	/** How many places were looked up so far. Only the test reads it. */
	public static int looks;

	private Rainfall() {}

	/** Finds everything that falls around the eyes. The snow drifts with {@code time}. False if the game has to do it. */
	public static boolean find(Sky sky, Level level, Vec3 eyes, int around, long ticks, float time, float partial, List<ColumnInstance> rain, List<ColumnInstance> snow) {
		if (!Modules.FAST_DRAWING.on() || CHANGED || around >= SIDE / 2) return false;
		if (known.get() != level || radius != around) {
			known = new WeakReference<>(level);
			radius = around;
			for (Column column : COLUMNS) if (column != null) column.tick = 0;
		}
		int eyeX = Mth.floor(eyes.x), eyeY = Mth.floor(eyes.y), eyeZ = Mth.floor(eyes.z), day = (int) (ticks & 131071);
		float fallen = -((ticks & 511) + partial) / 512;
		for (int z = eyeZ - around; z <= eyeZ + around; z++) {
			for (int x = eyeX - around; x <= eyeX + around; x++) {
				int at = (z & SIDE - 1) * SIDE + (x & SIDE - 1);
				Column c = COLUMNS[at];
				if (c == null) (c = COLUMNS[at] = new Column()).move(x, z);
				else if (c.x != x || c.z != z) c.move(x, z);
				if (c.tick != TickCache.tick || c.eye != eyeY) {
					c.look(sky, level, eyeY);
					looks++;
				}
				if (c.falls == Biome.Precipitation.RAIN) {
					float way = -(day + c.start + partial) / 32 * c.speed;
					way -= (int) (way / 32) * 32F; // The same as way % 32, which is slow.
					rain.add(new ColumnInstance(x, z, c.bottom, c.top, 0, way, c.light));
				} else if (c.falls == Biome.Precipitation.SNOW) {
					float u = (float) (c.u + time * 0.01F * c.driftU), v = (float) (c.v + time * c.driftV * 0.001F);
					snow.add(new ColumnInstance(x, z, c.bottom, c.top, u, fallen + v, c.light));
				}
			}
		}
		return true;
	}
}
