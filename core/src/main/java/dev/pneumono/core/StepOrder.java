package dev.pneumono.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Sorts the steps of a frame into groups. A step copies something, clears a picture or draws into one. The game has the graphics card
 * finish each step before it starts the next one, and while the last bit of a step gets done, most of the card has nothing to do. But most
 * steps don't need anything from each other. Here a step goes into the first group in which everything it needs is ready. The card can work
 * on a whole group at once, and only has to finish it before the next group starts.
 *
 * <p>Drawing into the same pictures goes on where it stopped, if nothing has to happen in between. The order in which things are drawn into
 * a picture never changes.
 *
 * @param <L> the commands for the card, see {@link Lane}
 */
public final class StepOrder<L extends StepOrder.Lane> {
	/** What the steps so far did with a picture, or with a piece of the card's memory, which is called a buffer. */
	public static final class Trace {
		/** More parts than this in one group are not told apart. */
		private static final int PARTS = 64;
		private static final int NUMBERS = 5;

		private long frame;
		/** The last groups that wrote and read any of it, or -1. */
		private int written, read;
		/** What the last group that wrote has written: for each part its layer, and where it starts and ends in both directions. */
		private long[] parts = {};
		private int count;

		private boolean touches(int layer, long left, long top, long right, long bottom) {
			if (count > PARTS) return true;
			for (int i = 0; i < count * NUMBERS; i += NUMBERS) {
				if (parts[i] == layer && parts[i + 1] < right && left < parts[i + 2] && parts[i + 3] < bottom && top < parts[i + 4]) return true;
			}
			return false;
		}

		private void add(int layer, long left, long top, long right, long bottom) {
			if (count++ >= PARTS) return;
			int at = (count - 1) * NUMBERS;
			if (at == parts.length) parts = Arrays.copyOf(parts, Math.max(NUMBERS, at * 2));
			parts[at] = layer;
			parts[at + 1] = left;
			parts[at + 2] = right;
			parts[at + 3] = top;
			parts[at + 4] = bottom;
		}
	}

	/** A picture to draw into, or one of the smaller copies of it that are for far away. */
	public record Target(Trace trace, int layer) {}

	/** Commands that the card starts one after another. Drawing can be open in it for one pass at a time. */
	public static class Lane {
		private final int group;
		private Pass open;

		protected Lane(int group) {
			this.group = group;
		}

		public final int group() {
			return group;
		}
	}

	public enum Kind {
		/** Is over as soon as something else needs its place. */
		SHORT,
		/** Later passes will likely go on in it, so others go somewhere else. */
		LONG,
		/** Has several parts, so nothing else can go on in it, and it can't move once it has started. */
		ALONE
	}

	/** Drawing into the same pictures without a stop. */
	public static final class Pass {
		private final Kind kind;
		private final Object layout;
		private final Target[] targets;
		private Lane lane;

		/** @param layout how the pictures are used. Only a pass with an equal one can go on in this one. */
		public Pass(Kind kind, Object layout, Target... targets) {
			this.kind = kind;
			this.layout = layout;
			this.targets = targets;
		}
	}

	/** Does what was decided here. */
	public interface Card<L extends Lane> {
		L lane(int group);

		/** Starts to draw into the pictures of this pass. */
		void begin(L lane, Pass pass);

		void end(L lane);

		/** All of this lane is done. The lanes come in the order in which the card gets them. */
		void send(L lane, boolean lastOfGroup);
	}

	private final Card<L> card;
	private final List<List<L>> groups = new ArrayList<>();
	/** Makes everything that is written in a {@link Trace} old at once. */
	private long frame = 1;

	public StepOrder(Card<L> card) {
		this.card = card;
	}

	private void renew(Trace trace) {
		if (trace.frame == frame) return;
		trace.frame = frame;
		trace.written = trace.read = -1;
		trace.count = 0;
	}

	/** The first group that can read this. */
	public int toRead(Trace trace) {
		return trace.frame == frame ? trace.written + 1 : 0;
	}

	/** The first group that can write this part of it. */
	public int toWrite(Trace trace, int layer, long left, long top, long right, long bottom) {
		if (trace.frame != frame) return 0;
		return Math.max(trace.read, trace.touches(layer, left, top, right, bottom) ? trace.written : trace.written - 1) + 1;
	}

	public void read(Trace trace, int group) {
		renew(trace);
		trace.read = Math.max(trace.read, group);
	}

	public void write(Trace trace, int group, int layer, long left, long top, long right, long bottom) {
		renew(trace);
		if (group < trace.written) throw new IllegalArgumentException("Too early");
		if (group > trace.written) trace.count = 0;
		trace.written = group;
		trace.add(layer, left, top, right, bottom);
	}

	/** Where in this group something can happen that is not part of a pass, such as a copy. */
	public L outside(int group) {
		while (groups.size() <= group) groups.add(new ArrayList<>(2));
		List<L> lanes = groups.get(group);
		L other = null;
		for (L lane : lanes) {
			if (((Lane) lane).open == null) return lane;
			if (((Lane) lane).open.kind != Kind.LONG) other = lane;
		}
		if (other == null) lanes.add(other = card.lane(group));
		else end(other);
		return other;
	}

	/** Where this picture can be cleared as part of the pass that draws into it, or null. */
	public L inside(Target target) {
		Trace trace = target.trace;
		if (trace.frame != frame || trace.written < 0 || trace.written < trace.read) return null;
		for (L lane : groups.get(trace.written)) {
			Pass pass = ((Lane) lane).open;
			if (pass != null && pass.kind != Kind.ALONE && Arrays.asList(pass.targets).contains(target)) return lane;
		}
		return null;
	}

	/**
	 * Decides where the next draw of a pass goes. The caller asks {@link #toRead} for everything that the draw needs before this, and tells
	 * {@link #read} about it afterwards.
	 *
	 * @param first the first group in which everything that the draw needs is ready
	 */
	@SuppressWarnings("unchecked")
	public L place(Pass pass, int first) {
		if (pass.lane != null && pass.lane.group >= first) return (L) pass.lane;
		if (pass.kind == Kind.ALONE) {
			if (pass.lane != null) throw new IllegalStateException("Needs something that is not ready before the pass is over");
			// It can't move later, and what its other draws need is not known yet
			first = groups.size();
		} else {
			L same = inside(pass.targets[0]);
			if (same != null && same.group() >= first && goesOn(pass, same)) {
				pass.lane = same;
				return same;
			}
		}
		int group = first;
		for (Target target : pass.targets) {
			group = Math.max(group, toWrite(target.trace, target.layer, 0, 0, Long.MAX_VALUE, Long.MAX_VALUE));
			// Nothing can go on in there anymore
			L before = inside(target);
			if (before != null) end(before);
		}
		L lane = outside(group);
		for (Target target : pass.targets) write(target.trace, group, target.layer, 0, 0, Long.MAX_VALUE, Long.MAX_VALUE);
		((Lane) lane).open = pass;
		pass.lane = lane;
		card.begin(lane, pass);
		return lane;
	}

	/** Whether the pass that is open there draws into the same pictures in the same way. */
	private boolean goesOn(Pass pass, L lane) {
		Pass open = ((Lane) lane).open;
		if (!Arrays.equals(open.targets, pass.targets) || !open.layout.equals(pass.layout)) return false;
		for (Target target : pass.targets) {
			if (inside(target) != lane) return false;
		}
		return true;
	}

	private void end(L lane) {
		card.end(lane);
		((Lane) lane).open = null;
	}

	/** Ends all passes, sends everything, and starts again from nothing. What comes next has to wait for all of it. */
	public void finish() {
		for (List<L> lanes : groups) {
			for (int i = 0; i < lanes.size(); i++) {
				L lane = lanes.get(i);
				if (((Lane) lane).open != null) end(lane);
				card.send(lane, i == lanes.size() - 1);
			}
		}
		groups.clear();
		frame++;
	}
}
