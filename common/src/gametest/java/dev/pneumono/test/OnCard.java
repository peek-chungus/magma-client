package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import java.awt.image.BufferedImage;

/** Takes the same picture once more while the graphics card works out the corners of all mobs and items. Every single pixel has to be the same. */
final class OnCard {
	private OnCard() {}

	/** @param normal the picture with "Faster drawing", where the processor worked out the corners */
	static void compare(ClientGameTestContext context, BufferedImage normal, String name) {
		if (!Kernel.possible()) return;
		context.runOnClient(mc -> Modules.FAST_DRAWING.enabled.set(true));
		// The client makes it as soon as the game runs smoothly, and tries it out first.
		for (int i = 0; i < 600 && !Kernel.ready(); i++) context.waitTick();
		if (!Kernel.ready()) throw new AssertionError("the graphics card can't work out corners");
		int drawn = Kernel.drawn();
		long checked = Kernel.checked();
		BufferedImage picture;
		try {
			context.runOnClient(mc -> Kernel.always(true));
			context.waitTicks(3);
			picture = Pictures.take(context, name + "-card");
		} finally {
			context.runOnClient(mc -> Kernel.always(null));
		}
		drawn = Kernel.drawn() - drawn;
		checked = Kernel.checked() - checked;
		int different = Pictures.differences(normal, picture);
		PneumonoClient.LOGGER.info("On the graphics card, {}: {} batches, {} bytes checked, {} pixels are different", name, drawn, checked, different);
		if (!Kernel.ready()) throw new AssertionError(name + ": the graphics card gets other corners than the processor");
		if (drawn == 0 || checked == 0) throw new AssertionError(name + ": the graphics card had nothing to do");
		if (different > 0) throw new AssertionError(name + " looks different if the graphics card works out the corners");
	}
}
