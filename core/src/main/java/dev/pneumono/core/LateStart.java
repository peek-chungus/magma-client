package dev.pneumono.core;

/**
 * Decides how long a frame may wait before it reads the mouse. Finished frames stand in line for the screen (with VSync) or for the
 * graphics card. Once the line is full, the game has to wait in every frame. If it does most of that waiting before it reads the mouse
 * and not after, the picture is newer by that time, and no frame gets lost. Times are in nanoseconds.
 */
public final class LateStart {
	private double delay;

	/**
	 * @param waited how long the game still had to wait since the last call, for a frame that another one already stood behind
	 * @param frame how long the last frame took, with all waiting
	 * @return how long after the end of that wait to read the mouse
	 */
	public long next(long waited, long frame) {
		frame = Math.min(frame, 50_000_000);
		// What should be left to wait, so that a frame that takes a bit longer is still in time
		long margin = Math.clamp(frame / 8, 1_000_000, 3_000_000);
		if (waited < margin / 10) {
			// The line may be empty now, and it only fills up again if the next frames start early
			delay /= 2;
		} else {
			// In small steps, because a mouse that is read at uneven times makes turning uneven
			double step = waited < margin ? -Math.min(margin - waited, frame / 100.0) : Math.min((waited - margin) / 16.0, frame / 200.0);
			delay = Math.clamp(delay + step, 0, frame * 0.75);
		}
		return (long) delay;
	}
}
