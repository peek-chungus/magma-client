package dev.pneumono.core;

import dev.pneumono.core.KeptView.Step;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeptViewTest {
	private static final long MS = 1_000_000;

	/** Like the projections of 1.21.11 and of Vulkan, and one without an end. Each has its own numbers for near and far. */
	private static double[] projection(int kind, double fov, double aspect) {
		double up = 1 / Math.tan(Math.toRadians(fov) / 2), near = 0.05, far = 1024;
		double depth = kind == 0 ? (far + near) / (near - far) : kind == 1 ? far / (near - far) : 0;
		double start = kind == 0 ? 2 * far * near / (near - far) : kind == 1 ? far * near / (near - far) : near;
		return new double[]{up / aspect, 0, 0, 0, 0, up, 0, 0, 0, 0, depth, -1, 0, 0, start, 0};
	}

	private static double[] turn(int from, int to, double degrees) {
		double[] m = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
		double sin = Math.sin(Math.toRadians(degrees)), cos = Math.cos(Math.toRadians(degrees));
		m[from * 5] = m[to * 5] = cos;
		m[from * 4 + to] = sin;
		m[to * 4 + from] = -sin;
		return m;
	}

	private static double[] times(double[] a, double[] b) {
		double[] m = new double[16];
		for (int column = 0; column < 4; column++) {
			for (int row = 0; row < 4; row++) {
				for (int i = 0; i < 4; i++) m[column * 4 + row] += a[i * 4 + row] * b[column * 4 + i];
			}
		}
		return m;
	}

	private static float[] view(double[] projection, double yaw, double pitch, double roll) {
		double[] m = times(projection, times(turn(0, 1, roll), times(turn(1, 2, pitch), turn(2, 0, yaw))));
		float[] view = new float[16];
		for (int i = 0; i < 16; i++) view[i] = (float) m[i];
		return view;
	}

	private static float[] view(double yaw, double pitch) {
		return view(projection(0, 70, 16 / 9.0), yaw, pitch, 0);
	}

	/** The way from the eyes to a place on screen, one block deep. Across and up are -1 or 1 at the edges. */
	private static double[] along(float[] view, double across, double up) {
		double[][] rows = {{view[0], view[4], view[8], across}, {view[1], view[5], view[9], up}, {view[3], view[7], view[11], 1}};
		double all = determinant(rows, -1);
		return new double[]{determinant(rows, 0) / all, determinant(rows, 1) / all, determinant(rows, 2) / all};
	}

	/** With one column taken from the right side, as in Cramer's rule. */
	private static double determinant(double[][] rows, int column) {
		double[][] m = new double[3][3];
		for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) m[i][j] = rows[i][j == column ? 3 : j];
		return m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]);
	}

	/** How far a place is outside of a view, in blocks. This is how the drawing mods decide whether it can be seen. */
	private static double outside(float[] view, double x, double y, double z) {
		double worst = 0;
		for (int side = 0; side < 6; side++) {
			double sign = side % 2 == 0 ? 1 : -1;
			double a = view[3] + sign * view[side / 2], b = view[7] + sign * view[4 + side / 2], c = view[11] + sign * view[8 + side / 2];
			double inner = a * x + b * y + c * z + view[15] + sign * view[12 + side / 2];
			worst = Math.max(worst, -inner / Math.sqrt(a * a + b * b + c * c));
		}
		return worst;
	}

	/** Moves and turns at random speeds, with random windows and fields of view. Whatever is on screen has to be in the list. */
	@Test
	void nothingOnScreenIsMissing() {
		int[] steps = new int[3];
		for (int seed = 0; seed < 600; seed++) {
			Random random = new Random(seed);
			KeptView kept = new KeptView();
			double fov = 20 + random.nextInt(110), aspect = 0.4 + 2.6 * random.nextDouble();
			double yaw = random.nextInt(360), pitch = random.nextInt(181) - 90, roll = random.nextInt(4) == 0 ? random.nextInt(360) : 0;
			double x = random.nextInt(2000) - 1000 + random.nextDouble(), y = random.nextInt(300) - 60, z = random.nextInt(30_000_000);
			double turning = Math.pow(10, random.nextDouble() * 4 - 3), moving = Math.pow(10, random.nextDouble() * 4 - 4);
			float[] list = null;
			double listX = 0, listY = 0, listZ = 0;
			long now = random.nextLong();
			for (int frame = 0; frame < 150; frame++) {
				if (random.nextInt(8) > 0) {
					yaw += turning * random.nextGaussian();
					pitch = Math.clamp(pitch + turning * random.nextGaussian(), -90, 90);
					fov = Math.clamp(fov + turning * 0.1 * random.nextGaussian(), 20, 130);
					x += moving * random.nextGaussian();
					y += moving * random.nextGaussian();
					z += moving * random.nextGaussian();
				}
				now += random.nextInt(20 * (int) MS);
				float[] view = view(projection(seed % 3, fov, aspect), yaw, pitch, roll);
				Step step = kept.step(view, x, y, z, 0, 0, random.nextInt(20) == 0, now);
				steps[step.ordinal()]++;
				if (step != Step.KEEP) {
					list = step == Step.WIDE ? kept.wide.clone() : view;
					listX = x;
					listY = y;
					listZ = z;
				}
				for (int i = 0; i < 40; i++) {
					// The first four are the edges, the others anywhere in between.
					double[] way = along(view, i < 4 ? i % 2 * 2 - 1 : random.nextDouble() * 2 - 1, i < 4 ? i / 2 * 2 - 1 : random.nextDouble() * 2 - 1);
					double deep = 0.0501 + (i % 8 < 4 ? 1000 : 2) * random.nextDouble();
					double out = outside(list, x + way[0] * deep - listX, y + way[1] * deep - listY, z + way[2] * deep - listZ);
					// Numbers with 32 bits, as the game has them, are that exact a thousand blocks away.
					assertTrue(out < 0.001, "Game " + seed + ", frame " + frame + ": something is " + out + " blocks outside after " + step);
				}
			}
		}
		for (int count : steps) assertTrue(count > 5000, "Not a good test: " + steps[0] + ", " + steps[1] + ", " + steps[2]);
	}

	/** Half a block and half a degree in any direction, up to the widest view of the game's settings. */
	@Test
	void lastsForAWhile() {
		Random random = new Random(1);
		for (int i = 0; i < 20_000; i++) {
			double[] projection = projection(i % 3, 30 + random.nextInt(81), 1 + random.nextDouble() * 0.8);
			double yaw = random.nextInt(360), pitch = random.nextInt(179) - 89;
			KeptView kept = new KeptView();
			float[] view = view(projection, yaw, pitch, 0);
			kept.step(view, 8, 8, 8, 0, 0, false, 0);
			assertEquals(Step.WIDE, kept.step(view, 8, 8, 8, 0, 0, true, MS));
			double angle = random.nextDouble() * 2 * Math.PI, turn = 0.5, move = 0.499;
			double dx = random.nextGaussian(), dy = random.nextGaussian(), dz = random.nextGaussian(), length = Math.sqrt(dx * dx + dy * dy + dz * dz) / move;
			view = view(projection, yaw + turn * Math.cos(angle), pitch + turn * Math.sin(angle), 0);
			assertEquals(Step.KEEP, kept.step(view, 8 + dx / length, 8 + dy / length, 8 + dz / length, 0, 0, false, 2 * MS), "Window " + i);
		}
	}

	/** Ten seconds of walking around a corner at 1000 frames per second. Without this, that takes 10,000 lists. */
	@Test
	void fewListsWhileWalking() {
		KeptView kept = new KeptView();
		for (int frame = 0; frame < 10_000; frame++) {
			kept.step(view(Math.min(frame * 0.045, 90), 5), 0, 70, frame * 0.0043, (int) (frame * 0.0043) >> 4, 0, false, frame * MS);
		}
		int lists = kept.steps[Step.WIDE.ordinal()] + kept.steps[Step.EXACT.ordinal()];
		assertTrue(lists > 80 && lists < 250, lists + " lists");
	}

	/** What you see stays inside the wider view then, but more land comes into reach. */
	@Test
	void flyingStraightAheadMakesNewLists() {
		KeptView kept = new KeptView();
		for (int frame = 0; frame < 10_000; frame++) kept.step(view(0, 0), 0, 10, frame * -0.01, 0, 0, false, frame * MS);
		int lists = kept.steps[Step.WIDE.ordinal()] + kept.steps[Step.EXACT.ordinal()];
		assertTrue(lists > 190 && lists < 210, lists + " lists for 100 blocks");
	}

	@Test
	void turningFastMakesExactLists() {
		KeptView kept = new KeptView();
		for (int frame = 0; frame < 50; frame++) assertEquals(Step.EXACT, kept.step(view(frame * 3, 0), 0, 10, 0, 0, 0, false, frame * 10 * MS));
	}

	@Test
	void standingStillEndsWithAnExactList() {
		KeptView kept = new KeptView();
		assertEquals(Step.EXACT, kept.step(view(0, 0), 0, 10, 0, 0, 0, false, 0));
		assertEquals(Step.WIDE, kept.step(view(0.1, 0), 0, 10, 0, 0, 0, false, 10 * MS));
		assertEquals(Step.KEEP, kept.step(view(0.2, 0), 0, 10, 0, 0, 0, false, 20 * MS));
		for (int ms = 30; ms < 120; ms += 10) assertEquals(Step.KEEP, kept.step(view(0.2, 0), 0, 10, 0, 0, 0, false, ms * MS));
		assertEquals(Step.EXACT, kept.step(view(0.2, 0), 0, 10, 0, 0, 0, false, 120 * MS));
		for (int ms = 130; ms < 1000; ms += 10) assertEquals(Step.KEEP, kept.step(view(0.2, 0), 0, 10, 0, 0, 0, false, ms * MS));
		// A block changed.
		assertEquals(Step.EXACT, kept.step(view(0.2, 0), 0, 10, 0, 0, 0, true, 1000 * MS));
		assertEquals(Step.KEEP, kept.step(view(0.2, 0), 0, 10, 0, 0, 0, false, 1010 * MS));
		assertEquals(Step.WIDE, kept.step(view(0.3, 0), 0, 10, 0, 0, 0, false, 1020 * MS));
	}

	@Test
	void newListWhenAnythingElseChanges() {
		KeptView kept = new KeptView();
		kept.step(view(0, 0), 0, 10, 0, 0, 0, false, 0);
		assertEquals(Step.WIDE, kept.step(view(0.1, 0), 0, 10, 0, 0, 0, false, MS));
		assertEquals(Step.KEEP, kept.step(view(0.1, 0), 0, 10, 0, 0, 0, false, 2 * MS));
		assertEquals(Step.WIDE, kept.step(view(0.1, 0), 0, 10, 0, 1, 0, false, 3 * MS));
		assertEquals(Step.WIDE, kept.step(view(0.1, 0), 0, 10, 0, 1, 1, false, 4 * MS));
		assertEquals(Step.WIDE, kept.step(view(0.1, 0), 0, 10, 0, 1, 1, true, 5 * MS));
		assertEquals(Step.KEEP, kept.step(view(0.1, 0), 0, 10, 0, 1, 1, false, 6 * MS));
		assertTrue(kept.forget());
		assertFalse(kept.forget());
		assertEquals(Step.WIDE, kept.step(view(0.1, 0), 0, 10, 0, 1, 1, false, 7 * MS));
	}

	/** Another mod could move the picture in a way that nobody thought of. Then every frame gets its own list, as without this. */
	@Test
	void unknownViewsAreLeftAlone() {
		float[] moved = view(0, 0), broken = view(0, 0), flat = view(0, 0);
		moved[12] = 0.1f;
		broken[4] = Float.NaN;
		flat[0] = flat[4] = flat[8] = 0;
		for (float[] view : new float[][]{moved, broken, flat, new float[16]}) {
			KeptView kept = new KeptView();
			for (int frame = 0; frame < 5; frame++) assertEquals(Step.EXACT, kept.step(view, frame * 0.001, 10, 0, 0, 0, false, frame * MS));
			assertNotEquals(Step.KEEP, kept.step(view(0, 0), 0, 10, 0, 0, 0, false, 5 * MS));
			kept.step(view(0.01, 0), 0, 10, 0, 0, 0, false, 6 * MS);
			assertEquals(Step.KEEP, kept.step(view(0.02, 0), 0, 10, 0, 0, 0, false, 7 * MS));
			assertEquals(Step.EXACT, kept.step(view, 0, 10, 0, 0, 0, false, 8 * MS));
		}
	}
}
