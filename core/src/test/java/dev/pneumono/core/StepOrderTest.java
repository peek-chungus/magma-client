package dev.pneumono.core;

import dev.pneumono.core.StepOrder.Kind;
import dev.pneumono.core.StepOrder.Lane;
import dev.pneumono.core.StepOrder.Pass;
import dev.pneumono.core.StepOrder.Target;
import dev.pneumono.core.StepOrder.Trace;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StepOrderTest {
	/** Pictures and buffers are both this here: a few layers with a few places. */
	private static final class Memory {
		static final int LAYERS = 2, SIDE = 4;
		final Trace trace = new Trace();
		final int id;

		Memory(int id) {
			this.id = id;
		}

		Target layer(int layer) {
			return new Target(trace, layer);
		}
	}

	private record Part(int layer, int left, int top, int right, int bottom) {
		static Part random(Random random) {
			int left = random.nextInt(Memory.SIDE), top = random.nextInt(Memory.SIDE);
			return new Part(random.nextInt(Memory.LAYERS), left, top, left + 1 + random.nextInt(Memory.SIDE - left), top + 1 + random.nextInt(Memory.SIDE - top));
		}

		static Part all(int layer) {
			return new Part(layer, 0, 0, Memory.SIDE, Memory.SIDE);
		}
	}

	/** Reads all of some memory and changes a part of others. What it writes depends on everything it read and on what was there. */
	private record Work(int number, List<Memory> reads, List<Memory> writes, List<Part> parts, boolean keeps) {
		void run(long[][] contents) {
			long sum = number;
			for (Memory memory : reads) sum = sum * 31 + Arrays.hashCode(contents[memory.id]);
			for (int i = 0; i < writes.size(); i++) {
				long[] into = contents[writes.get(i).id];
				Part part = parts.get(i);
				for (int y = part.top; y < part.bottom; y++) {
					for (int x = part.left; x < part.right; x++) {
						int at = (part.layer * Memory.SIDE + y) * Memory.SIDE + x;
						into[at] = (keeps ? into[at] : 0) * 1_000_003 + sum * 8191 + at;
					}
				}
			}
		}
	}

	private static final class Stream extends Lane {
		/** What is drawn in one pass stays in order. */
		List<Work> pass;

		Stream(int group) {
			super(group);
		}
	}

	/** Plays the groups like a card that starts everything in a group at the same time and gets it done in any order. */
	private static final class Player implements StepOrder.Card<Stream> {
		final StepOrder<Stream> order = new StepOrder<>(this);
		/** For each group what can run side by side. */
		final List<List<List<Work>>> groups = new ArrayList<>();
		int begun, lanes, sent, lastSent;

		@Override
		public Stream lane(int group) {
			while (groups.size() <= group) groups.add(new ArrayList<>());
			lanes++;
			return new Stream(group);
		}

		@Override
		public void begin(Stream lane, Pass pass) {
			assertEquals(null, lane.pass, "Two passes are open");
			groups.get(lane.group()).add(lane.pass = new ArrayList<>());
			begun++;
		}

		@Override
		public void end(Stream lane) {
			assertTrue(lane.pass != null, "No pass is open");
			lane.pass = null;
		}

		@Override
		public void send(Stream lane, boolean lastOfGroup) {
			assertEquals(null, lane.pass, "The pass is still open");
			assertEquals(lastSent, lane.group());
			if (lastOfGroup) lastSent++;
			sent++;
		}

		void outside(int group, Work work) {
			assertEquals(null, order.outside(group).pass, "A copy inside a pass");
			groups.get(group).add(new ArrayList<>(List.of(work)));
		}

		void draw(Pass pass, Work work) {
			int first = 0;
			for (Memory memory : work.reads) first = Math.max(first, order.toRead(memory.trace));
			Stream lane = order.place(pass, first);
			assertTrue(lane.group() >= first);
			for (Memory memory : work.reads) order.read(memory.trace, lane.group());
			lane.pass.add(work);
		}

		void upload(Memory memory, int number) {
			int group = order.toWrite(memory.trace, 0, 0, 0, Memory.SIDE, Memory.SIDE);
			outside(group, new Work(number, List.of(), List.of(memory), List.of(Part.all(0)), false));
			order.write(memory.trace, group, 0, 0, 0, Memory.SIDE, Memory.SIDE);
		}

		void clear(Memory memory, int number) {
			Stream lane = order.inside(memory.layer(0));
			if (lane == null) upload(memory, number);
			else lane.pass.add(new Work(number, List.of(), List.of(memory), List.of(Part.all(0)), false));
		}

		void draws(Kind kind, int number, List<Memory> targets, List<Memory> reads, int count) {
			Pass pass = new Pass(kind, "", targets.stream().map(memory -> memory.layer(0)).toArray(Target[]::new));
			for (int i = 0; i < count; i++) draw(pass, new Work(number * 100 + i, reads, targets, targets.stream().map(memory -> Part.all(0)).toList(), true));
		}

		/** Returns how many groups there were. */
		int finish(long[][] contents, Random random) {
			sent = lastSent = 0;
			order.finish();
			assertEquals(lanes, sent);
			lanes = 0;
			int count = groups.size();
			assertEquals(lastSent, count);
			for (List<List<Work>> group : groups) {
				List<List<Work>> left = new ArrayList<>(group);
				left.removeIf(List::isEmpty);
				while (!left.isEmpty()) {
					List<Work> some = left.get(random.nextInt(left.size()));
					some.remove(0).run(contents);
					if (some.isEmpty()) left.remove(some);
				}
			}
			groups.clear();
			return count;
		}
	}

	private static List<Memory> memory(int count) {
		List<Memory> all = new ArrayList<>();
		for (int i = 0; i < count; i++) all.add(new Memory(i));
		return all;
	}

	private static long[][] contents(int count) {
		return new long[count][Memory.LAYERS * Memory.SIDE * Memory.SIDE];
	}

	@Test
	void madeUpFramesLookTheSame() {
		int before = 0, after = 0;
		for (int seed = 0; seed < 5000; seed++) {
			Random random = new Random(seed);
			List<Memory> all = memory(2 + random.nextInt(8));
			long[][] wanted = contents(all.size()), got = contents(all.size());
			Player player = new Player();
			for (int frame = 0; frame < 3; frame++) {
				for (int step = random.nextInt(25); step > 0; step--) {
					before++;
					int number = random.nextInt();
					Memory into = all.get(random.nextInt(all.size()));
					switch (random.nextInt(4)) {
						case 0 -> {
							Part part = Part.random(random);
							Memory from = all.get(random.nextInt(all.size()));
							Work copy = new Work(number, List.of(from), List.of(into), List.of(part), false);
							copy.run(wanted);
							int group = Math.max(player.order.toRead(from.trace), player.order.toWrite(into.trace, part.layer, part.left, part.top, part.right, part.bottom));
							player.outside(group, copy);
							player.order.read(from.trace, group);
							player.order.write(into.trace, group, part.layer, part.left, part.top, part.right, part.bottom);
						}
						case 1 -> {
							int layer = random.nextInt(Memory.LAYERS);
							Work clear = new Work(number, List.of(), List.of(into), List.of(Part.all(layer)), false);
							clear.run(wanted);
							Stream lane = player.order.inside(into.layer(layer));
							if (lane != null) {
								lane.pass.add(clear);
							} else {
								int group = player.order.toWrite(into.trace, layer, 0, 0, Memory.SIDE, Memory.SIDE);
								player.outside(group, clear);
								player.order.write(into.trace, group, layer, 0, 0, Memory.SIDE, Memory.SIDE);
							}
						}
						default -> {
							List<Memory> others = new ArrayList<>(all);
							List<Memory> targets = new ArrayList<>();
							List<Part> parts = new ArrayList<>();
							for (int i = 1 + random.nextInt(2); i > 0 && !others.isEmpty(); i--) {
								targets.add(others.remove(random.nextInt(2) == 0 ? 0 : random.nextInt(others.size())));
								parts.add(Part.random(random));
							}
							Target[] drawnInto = new Target[targets.size()];
							for (int i = 0; i < drawnInto.length; i++) drawnInto[i] = targets.get(i).layer(parts.get(i).layer);
							Kind kind = Kind.values()[random.nextInt(3)];
							Pass pass = new Pass(kind, random.nextInt(5) == 0, drawnInto);
							if (kind == Kind.ALONE) player.order.place(pass, 0);
							for (int draw = random.nextInt(4); draw > 0; draw--) {
								List<Memory> reads = new ArrayList<>();
								for (int i = random.nextInt(3); i > 0 && !others.isEmpty(); i--) reads.add(others.get(random.nextInt(others.size())));
								Work work = new Work(number + draw, reads, targets, parts, true);
								work.run(wanted);
								player.draw(pass, work);
							}
						}
					}
				}
				after += player.finish(got, random);
				assertArrayEquals(wanted, got, "Made-up frames " + seed + ", frame " + frame);
			}
		}
		assertTrue(after < before * 0.7, after + " groups for " + before + " steps");
	}

	/** The steps of a normal frame of Minecraft 26.4.1. The card had to stop after each of them. */
	@Test
	void aNormalFrameNeedsThreeGroups() {
		List<Memory> all = memory(9);
		Memory camera = all.get(0), corners = all.get(1), sky = all.get(2), color = all.get(3), depth = all.get(4), hand = all.get(5), icons = all.get(6), hud = all.get(7), boats = all.get(8);
		long[][] contents = contents(all.size());
		Player player = new Player();
		int number = 0;
		for (int frame = 0; frame < 2; frame++) {
			player.upload(camera, number++);
			player.upload(corners, number++);
			player.draws(Kind.SHORT, number++, List.of(sky), List.of(camera), 4);
			player.clear(boats, number++);
			player.draws(Kind.LONG, number++, List.of(color, depth), List.of(camera, corners, sky, boats), 20);
			player.clear(depth, number++);
			player.upload(hand, number++);
			player.draws(Kind.LONG, number++, List.of(color, depth), List.of(hand), 2);
			player.clear(depth, number++);
			player.draws(Kind.SHORT, number++, List.of(icons), List.of(camera), 1);
			player.upload(hud, number++);
			player.draws(Kind.LONG, number++, List.of(color, depth), List.of(hud, icons), 9);
			assertEquals(3, player.lanes);
			assertEquals(3, player.begun);
			assertEquals(3, player.finish(contents, new Random(frame)));
			player.begun = 0;
		}
		assertEquals(24, number);
	}

	/** Without the new fog the sky is drawn right into the picture, in the same group as the item icons. */
	@Test
	void aLongPassIsNotEndedByOthersInItsGroup() {
		for (Kind kind : List.of(Kind.LONG, Kind.SHORT)) {
			List<Memory> all = memory(4);
			Memory camera = all.get(0), color = all.get(1), icons = all.get(2), hud = all.get(3);
			Player player = new Player();
			player.upload(camera, 0);
			player.draws(kind, 1, List.of(color), List.of(camera), 5);
			player.draws(Kind.SHORT, 2, List.of(icons), List.of(camera), 1);
			player.upload(hud, 3);
			player.draws(kind, 4, List.of(color), List.of(hud), 1);
			assertEquals(kind == Kind.LONG ? 2 : 3, player.begun);
			assertEquals(3, player.lanes);
			assertEquals(kind == Kind.LONG ? 2 : 3, player.finish(contents(4), new Random(1)));
		}
	}

	@Test
	void onlyTheSamePicturesInTheSameWayGoOn() {
		Player player = new Player();
		List<Memory> all = memory(2);
		Target one = all.get(0).layer(0), two = all.get(1).layer(0);
		Stream lane = player.order.place(new Pass(Kind.LONG, "a", one, two), 0);
		assertSame(lane, player.order.place(new Pass(Kind.SHORT, "a", one, two), 0));
		assertEquals(1, player.order.place(new Pass(Kind.LONG, "a", two, one), 0).group());
		assertEquals(2, player.order.place(new Pass(Kind.LONG, "b", two, one), 0).group());
		assertEquals(3, player.order.place(new Pass(Kind.LONG, "b", two), 0).group());
		assertEquals(4, player.order.place(new Pass(Kind.LONG, "b", all.get(1).layer(1), two), 0).group());
		assertEquals(null, lane.pass);
	}

	@Test
	void aPassWithSeveralPartsStaysWhereItIs() {
		Player player = new Player();
		List<Memory> all = memory(3);
		player.upload(all.get(0), 0);
		player.draws(Kind.SHORT, 1, List.of(all.get(1)), List.of(all.get(0)), 1);
		Pass pass = new Pass(Kind.ALONE, "", all.get(2).layer(0));
		assertEquals(2, player.order.place(pass, 0).group());
		// Everything before is ready there
		assertEquals(2, player.order.place(pass, player.order.toRead(all.get(1).trace)).group());
		assertThrows(IllegalStateException.class, () -> player.order.place(pass, 3));
		assertEquals(null, player.order.inside(all.get(2).layer(0)));
		assertEquals(3, player.order.place(new Pass(Kind.SHORT, "", all.get(2).layer(0)), 0).group());
	}

	@Test
	void partsThatDoNotTouchAreWrittenSideBySide() {
		StepOrder<Stream> order = new StepOrder<>(new Player());
		Trace land = new Trace();
		for (int i = 0; i < 40; i++) {
			assertEquals(0, order.toWrite(land, 0, i * 10, 0, i * 10 + 10, 1));
			order.write(land, 0, 0, i * 10, 0, i * 10 + 10, 1);
		}
		assertEquals(1, order.toWrite(land, 0, 399, 0, 401, 1));
		assertEquals(0, order.toWrite(land, 1, 399, 0, 401, 1));
		assertEquals(1, order.toRead(land));
		order.read(land, 1);
		// Someone still reads the rest of it
		assertEquals(2, order.toWrite(land, 0, 1000, 0, 1001, 1));
		order.finish();
		assertEquals(0, order.toWrite(land, 0, 0, 0, 1000, 1));
		assertEquals(0, order.toRead(land));
	}

	@Test
	void manyPartsStillNeedFewGroups() {
		StepOrder<Stream> order = new StepOrder<>(new Player());
		Trace land = new Trace();
		int group = 0;
		for (int i = 0; i < 1000; i++) {
			group = order.toWrite(land, 0, i, 0, i + 1, 1);
			order.write(land, group, 0, i, 0, i + 1, 1);
		}
		assertTrue(group > 0 && group < 20, "Ended in group " + group);
		assertFalse(order.toWrite(land, 0, 0, 0, 1, 1) > group + 1);
	}
}
