package langtest;

import com.google.gson.JsonObject;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkQueryPoolCreateInfo;

import java.nio.LongBuffer;

/** Has the graphics card write down the time at a few points of each frame. Render thread only. */
public final class CardClock {
	/** The points: the frame starts, the screen gave back a picture, before and after each layer of the land, and the end. */
	public static final int START = 0, PICTURE = 1, BLOCKS = 2, WATER = 4, END = 6;
	private static final int MARKS = 7;
	/** More than the frames that the card can be behind, so the times of the oldest one are always there. */
	private static final int FRAMES = 5;
	private static final int WHOLE = 1 << START | 1 << PICTURE | 1 << END;

	private static long pool;
	private static double nanosPerStep;
	private static VkCommandBuffer commands;
	private static final int[] MARKED = new int[FRAMES];
	private static final long[] TIMES = new long[MARKS];
	private static int slot;
	/** Marks around the land make the card finish one thing before the next, so they are only there when somebody asks. */
	static boolean aroundLand;
	private static double busy, waited, land;
	private static int frames, landFrames;

	private CardClock() {}

	static void restart() {
		busy = waited = land = 0;
		frames = landFrames = 0;
		// What is still on the way belongs to something else.
		for (int i = 0; i < FRAMES; i++) MARKED[i] = 0;
	}

	public static void starts(VkCommandBuffer buffer) {
		if (pool == 0) create();
		commands = buffer;
		slot = (slot + 1) % FRAMES;
		if ((MARKED[slot] & WHOLE) == WHOLE) read();
		VK10.vkCmdResetQueryPool(commands, pool, slot * MARKS, MARKS);
		MARKED[slot] = 0;
		mark(START);
	}

	public static void land(int point) {
		if (aroundLand) mark(point);
	}

	public static void mark(int point) {
		if (commands == null || (MARKED[slot] & 1 << point) != 0) return;
		VK10.vkCmdWriteTimestamp(commands, VK10.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, pool, slot * MARKS + point);
		MARKED[slot] |= 1 << point;
	}

	public static void ends() {
		mark(END);
		commands = null;
	}

	private static void create() {
		nanosPerStep = DeviceManager.deviceProperties.limits().timestampPeriod();
		try (MemoryStack stack = MemoryStack.stackPush()) {
			LongBuffer handle = stack.callocLong(1);
			int result = VK10.vkCreateQueryPool(Vulkan.getVkDevice(), VkQueryPoolCreateInfo.calloc(stack).sType$Default().queryType(VK10.VK_QUERY_TYPE_TIMESTAMP)
					.queryCount(FRAMES * MARKS), null, handle);
			if (result != VK10.VK_SUCCESS) throw new IllegalStateException("vkCreateQueryPool said " + result);
			pool = handle.get(0);
		}
	}

	private static void read() {
		int marked = MARKED[slot];
		try (MemoryStack stack = MemoryStack.stackPush()) {
			LongBuffer time = stack.mallocLong(1);
			for (int i = 0; i < MARKS; i++) {
				if ((marked & 1 << i) == 0) continue;
				if (VK10.vkGetQueryPoolResults(Vulkan.getVkDevice(), pool, slot * MARKS + i, 1, time, 8, VK10.VK_QUERY_RESULT_64_BIT) != VK10.VK_SUCCESS) return;
				TIMES[i] = time.get(0);
			}
		}
		frames++;
		busy += (TIMES[END] - TIMES[PICTURE]) * nanosPerStep;
		waited += (TIMES[PICTURE] - TIMES[START]) * nanosPerStep;
		int both = 0b11 << BLOCKS | 0b11 << WATER;
		if ((marked & both) != both) return;
		landFrames++;
		land += (TIMES[BLOCKS + 1] - TIMES[BLOCKS] + TIMES[WATER + 1] - TIMES[WATER]) * nanosPerStep;
	}

	static void report(JsonObject json) {
		if (frames > 0) {
			json.addProperty("card", busy / 1e3 / frames);
			json.addProperty("cardWaits", waited / 1e3 / frames);
		}
		if (landFrames > 0) json.addProperty("cardLand", land / 1e3 / landFrames);
	}
}
