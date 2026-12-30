package dev.pneumono.core;

/**
 * The graphics card is some frames behind, so it may still read what was written for an earlier frame. That must not change under its
 * hands, so a few places in memory take turns, and this says which one is next. All that is written for one frame goes to the same place.
 */
public final class Turns {
	private int place = -1, last = -1;

	/**
	 * @param frame how many frames the card got so far
	 * @param behind how many frames it can be behind
	 * @return the number of the place to write to, from 0
	 */
	public int next(int frame, int behind) {
		if (frame != last) {
			last = frame;
			// A place is read until something newer is written, and by the first half of the frame in which that happens. That is why it
			// takes one more than there are frames that the card may not have finished, and one for what is written now.
			place = (place + 1) % (behind + 2);
		}
		return place;
	}
}
