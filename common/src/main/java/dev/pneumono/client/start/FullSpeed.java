package dev.pneumono.client.start;

import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.windows.Kernel32;

/**
 * Windows looks at the window of a program to decide how much speed it gets. While a game loads behind another window, it can end up on
 * nothing but the slow cores of a processor that has two kinds, and a start took 12 seconds instead of 8. So this asks for full speed while
 * the game starts or loads a world. Any program may ask that for itself, and it changes nothing else. After that Windows decides again.
 * -Dpneumono.fullSpeed=false leaves it to Windows all the time.
 */
public final class FullSpeed {
	/** From Microsoft's header files: what to set, and which part of it. */
	private static final int PROCESS_POWER_THROTTLING = 4, EXECUTION_SPEED = 1;
	/** Where to find the function that sets it, or 0. */
	private static long function;
	private static boolean asked;

	private FullSpeed() {}

	/** Called early in every quick start, as soon as the game's libraries can be used. */
	static void start() {
		asked = true;
		if (!System.getProperty("os.name").startsWith("Windows") || "false".equals(System.getProperty("pneumono.fullSpeed"))) return;
		try {
			function = Kernel32.getLibrary().getFunctionAddress("SetProcessInformation");
			tell();
			if (function != 0) EarlyStart.LOGGER.info("Quick start: Windows was asked for full speed while the game loads");
		} catch (LinkageError | RuntimeException e) {
			function = 0;
			EarlyStart.LOGGER.warn("Quick start: could not ask Windows for full speed", e);
		}
	}

	/** Called in every tick. */
	public static void tick(boolean loading) {
		if (loading == asked || !EarlyStart.quick()) return;
		asked = loading;
		tell();
	}

	/** Whether Windows was asked for full speed. */
	public static boolean asked() {
		return asked;
	}

	private static void tell() {
		if (function == 0) return;
		try (MemoryStack stack = MemoryStack.stackPush()) {
			// The version of this message, what the program wants to decide by itself, and what of that saves power.
			long wish = MemoryUtil.memAddress(stack.ints(1, asked ? EXECUTION_SPEED : 0, 0));
			boolean done = JNI.callPPI(Kernel32.GetCurrentProcess(), PROCESS_POWER_THROTTLING, wish, 3 * Integer.BYTES, function) != 0;
			// An old Windows does not know this. It has no such trouble with slow cores either.
			if (!done) function = 0;
		}
	}
}
