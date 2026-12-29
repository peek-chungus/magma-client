package dev.pneumono.client.platform;

import dev.pneumono.core.StepOrder;

/** A picture or a buffer that remembers what the steps of this frame did with it. */
public interface Traced {
	StepOrder.Trace pneumono$trace();
}
