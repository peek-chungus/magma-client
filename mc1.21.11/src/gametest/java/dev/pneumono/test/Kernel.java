package dev.pneumono.test;

import dev.pneumono.client.BackFaces;
import dev.pneumono.client.vulkan.CornerKernel;
import dev.pneumono.client.vulkan.KnownVersionOnly;

/** The program with which the graphics card works out the corners of mobs and items. */
final class Kernel {
	private Kernel() {}

	static boolean possible() {
		return KnownVersionOnly.MATCHES && !BackFaces.SHADERS;
	}

	static boolean ready() {
		return CornerKernel.ready();
	}

	/** Uses it for every single face, and has the processor check all that comes out. Null leaves it to the client again. */
	static void always(Boolean always) {
		if (always != null) CornerKernel.way = CornerKernel.Way.values()[(CornerKernel.way.ordinal() + 1) % CornerKernel.Way.values().length];
		CornerKernel.always = always;
		CornerKernel.checkAll = always == Boolean.TRUE;
	}

	/** How many batches it has worked out so far. */
	static int drawn() {
		return CornerKernel.drawn;
	}

	/** How many bytes the processor has checked so far. */
	static long checked() {
		return CornerKernel.checked;
	}
}
