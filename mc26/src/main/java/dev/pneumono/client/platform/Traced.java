package dev.pneumono.client.platform;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.pneumono.core.StepOrder;

/** A picture or a buffer that remembers what the steps of this frame did with it. */
public interface Traced {
	StepOrder.Trace pneumono$trace();

	interface Buffer extends Traced {
		/** Where the same numbers are until the frame is sent, or null. */
		GpuBufferSlice pneumono$fresh();

		void pneumono$fresh(GpuBufferSlice from);
	}
}
