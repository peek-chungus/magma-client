package dev.pneumono.test;

import dev.pneumono.client.PneumonoClient;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;

final class Pictures {
	private Pictures() {}

	/** Without popups and chat, because a line from an earlier test may fade away between two pictures. */
	static BufferedImage take(ClientGameTestContext context, String name) {
		context.runOnClient(Overlay::clearPopups);
		try {
			return ImageIO.read(context.takeScreenshot(name).toFile());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * Whether two pictures look the same. Where mobs are drawn without their far sides, single pixels may be different: at the very
	 * edge of a box, the far side is as near as the front, and the normal game shows one of them by chance. Never two next to each other.
	 */
	static boolean match(BufferedImage a, BufferedImage b) {
		int different = differences(a, b);
		if (different == 0 || Boxes.skipped() < 0 || different > 10) return different == 0;
		for (int y = 1; y < a.getHeight(); y++) {
			for (int x = 1; x < a.getWidth(); x++) {
				int count = 0;
				for (int i = 0; i < 4; i++) if (!same(a.getRGB(x - i % 2, y - i / 2), b.getRGB(x - i % 2, y - i / 2))) count++;
				if (count > 1) return false;
			}
		}
		return true;
	}

	/** Counts pixels that are clearly different. */
	static int differences(BufferedImage a, BufferedImage b) {
		int count = 0, left = a.getWidth(), top = a.getHeight(), right = 0, bottom = 0;
		for (int y = 0; y < a.getHeight(); y++) {
			for (int x = 0; x < a.getWidth(); x++) {
				if (same(a.getRGB(x, y), b.getRGB(x, y))) continue;
				count++;
				left = Math.min(left, x);
				top = Math.min(top, y);
				right = Math.max(right, x);
				bottom = Math.max(bottom, y);
			}
		}
		// Helps where only the log can be read, not the pictures.
		if (count > 0) PneumonoClient.LOGGER.info("{} pixels are different, from {},{} to {},{}", count, left, top, right, bottom);
		return count;
	}

	static boolean same(int p, int q) {
		for (int shift = 0; shift < 24; shift += 8) {
			if (Math.abs((p >> shift & 255) - (q >> shift & 255)) > 16) return false;
		}
		return true;
	}
}
