package dev.pneumono.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * "Less input delay" reads the mouse once more halfway a frame. Keys, clicks and a new window size that arrive then have to wait until
 * the picture is done, as in the normal game. A screenshot was only sky with VulkanMod, because the new picture was still empty.
 */
public final class HalfwayTest implements FabricClientGameTest {
	private static final int F2 = key("f2"), W = key("w");
	/** From the start of a frame until its picture is done. */
	public static boolean inFrame;
	/** What the game did with its input, in order. */
	private static final List<String> HANDLED = new ArrayList<>();

	/** The game handles a key, a click or a new window size. */
	public static void handle(String what) {
		HANDLED.add(what + (inFrame ? " halfway" : ""));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		boolean on = Modules.LOW_LATENCY.on();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			for (boolean less : new boolean[] {false, true}) {
				context.runOnClient(mc -> {
					Modules.LOW_LATENCY.enabled.set(less);
					mc.player.setXRot(20);
				});
				context.waitTicks(10);
				screenshots(context, less ? "on" : "off");
				order(context);
				if (less) mouse(context);
			}
		} finally {
			Modules.LOW_LATENCY.enabled.set(on);
		}
	}

	private static void screenshots(ClientGameTestContext context, String name) {
		BufferedImage normal = Pictures.take(context, "halfway-" + name);
		for (int i = 0; i < 3; i++) {
			context.runOnClient(Overlay::clearPopups);
			Set<Path> before = files();
			List<String> handled = during(context, mc -> {
				Events.key(mc, F2, true);
				Events.key(mc, F2, false);
			});
			check(handled.equals(List.of("key", "key")), "F2 was handled like this: " + handled);
			BufferedImage picture = newPicture(context, before);
			Pictures.save(picture, "halfway-f2-" + name + "-" + i);
			double same = same(normal, picture), plain = plain(picture);
			PneumonoClient.LOGGER.info("F2 with less input delay {}: {}% like the picture on the screen, {}% of it has one color", name, Math.round(same * 100), Math.round(plain * 100));
			check(same > 0.9, "a screenshot shows something else than the screen: only " + Math.round(same * 100) + "% is the same, and " + Math.round(plain * 100) + "% of it has one color");
		}
	}

	/** A key that goes down halfway a frame and up right after it must not stay down. */
	private static void order(ClientGameTestContext context) {
		List<String> handled = during(context, mc -> {
			Events.key(mc, W, true);
			Events.whileDrawing(() -> Events.key(mc, W, false));
			Events.button(mc, true);
			Events.whileDrawing(() -> Events.button(mc, false));
			Events.size(mc);
		});
		check(handled.equals(List.of("key", "button", "size", "key", "button")), "input was handled like this: " + handled);
		check(context.computeOnClient(mc -> !mc.options.keyUp.isDown() && !mc.options.keyAttack.isDown()), "a key or a button stayed down");
		handled = during(context, mc -> Events.key(mc, W, true));
		check(handled.equals(List.of("key")) && context.computeOnClient(mc -> mc.options.keyUp.isDown()), "a key did not go down");
		during(context, mc -> Events.key(mc, W, false));
	}

	/** Mouse movement still counts for the very frame that it arrives in. */
	private static void mouse(ClientGameTestContext context) {
		during(context, mc -> Events.move(mc, 1)); // The game ignores the first movement after it grabs the mouse.
		float[] turned = new float[1];
		context.runOnClient(mc -> {
			float before = mc.player.getYRot();
			Events.move(mc, 40);
			Events.whileDrawing(() -> turned[0] = mc.player.getYRot() - before);
		});
		context.waitTicks(2);
		check(turned[0] != 0, "mouse movement that arrived halfway a frame didn't turn its picture");
	}

	/** Sends input while the game is halfway a frame. Returns what the game did with it. */
	private static List<String> during(ClientGameTestContext context, Consumer<Minecraft> send) {
		context.runOnClient(mc -> {
			HANDLED.clear();
			send.accept(mc);
		});
		context.waitTicks(3);
		return context.computeOnClient(mc -> List.copyOf(HANDLED));
	}

	private static BufferedImage newPicture(ClientGameTestContext context, Set<Path> before) {
		for (int i = 0; i < 100; i++) {
			context.waitTicks(2);
			for (Path file : files()) {
				if (before.contains(file)) continue;
				try {
					BufferedImage picture = ImageIO.read(file.toFile());
					if (picture == null) continue;
					Files.delete(file);
					return picture;
				} catch (IOException e) {
					// Still being written
				}
			}
		}
		throw new AssertionError("F2 saved no picture");
	}

	private static Set<Path> files() {
		Path folder = FabricLoader.getInstance().getGameDir().resolve("screenshots");
		if (!Files.isDirectory(folder)) return Set.of();
		try (Stream<Path> files = Files.list(folder)) {
			return new HashSet<>(files.toList());
		} catch (IOException e) {
			throw new AssertionError(e);
		}
	}

	/** How much of two pictures is about the same. Clouds move and the hand sways a bit. */
	private static double same(BufferedImage a, BufferedImage b) {
		if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return 0;
		int same = 0;
		for (int y = 0; y < a.getHeight(); y++) {
			for (int x = 0; x < a.getWidth(); x++) {
				int p = a.getRGB(x, y), q = b.getRGB(x, y);
				if (Math.abs((p >> 16 & 255) - (q >> 16 & 255)) < 16 && Math.abs((p >> 8 & 255) - (q >> 8 & 255)) < 16 && Math.abs((p & 255) - (q & 255)) < 16) same++;
			}
		}
		return (double) same / a.getWidth() / a.getHeight();
	}

	/** How much of a picture has its most common color. */
	private static double plain(BufferedImage picture) {
		Map<Integer, Integer> colors = new HashMap<>();
		int most = 0;
		for (int y = 0; y < picture.getHeight(); y++) {
			for (int x = 0; x < picture.getWidth(); x++) most = Math.max(most, colors.merge(picture.getRGB(x, y), 1, Integer::sum));
		}
		return (double) most / picture.getWidth() / picture.getHeight();
	}

	private static int key(String name) {
		return InputConstants.getKey("key.keyboard." + name).getValue();
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
