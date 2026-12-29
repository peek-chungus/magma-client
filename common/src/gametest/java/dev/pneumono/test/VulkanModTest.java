package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.core.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

/** Checks our fixes for VulkanMod, so it only runs next to it. */
public final class VulkanModTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested() || !FabricLoader.getInstance().isModLoaded("vulkanmod")) return;
		frameWhileResizing(context);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			closedMenu(context);
			glowOutline(context, world);
			spectatorView(context, world);
		}
	}

	/**
	 * Draws a frame before the game has heard that the window changed size, as when it goes fullscreen while a world starts. There is
	 * no picture to draw on then, and VulkanMod crashed or waited forever.
	 */
	private static void frameWhileResizing(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			int width = mc.getWindow().getWidth();
			int height = mc.getWindow().getHeight();
			for (int i = 0; i < 4; i++) {
				// Back to the first size in the end, because the test tool keeps its own idea of the size.
				resize(mc.getWindow().handle(), i % 2 == 0 ? width + 100 + i : width, i % 2 == 0 ? height + 50 : height);
				mc.setScreenAndShow(new GenericMessageScreen(Component.literal("Resizing")));
			}
		});
		context.setScreen(TitleScreen::new);
		context.waitTicks(5);
		keepsDrawingPrograms(context);
	}

	/** Every size change built all drawing programs again and kept the old ones, a few megabytes each time. */
	private static void keepsDrawingPrograms(ClientGameTestContext context) {
		int before = context.computeOnClient(mc -> drawingPrograms());
		int width = context.computeOnClient(mc -> mc.getWindow().getWidth());
		int height = context.computeOnClient(mc -> mc.getWindow().getHeight());
		for (int i = 0; i < 4; i++) {
			// Back to the first size in the end here too, or the screenshots of later tests are garbled.
			int extra = i % 2 == 0 ? 60 : 0;
			context.runOnClient(mc -> resize(mc.getWindow().handle(), width + extra, height));
			context.waitTicks(5);
		}
		int after = context.computeOnClient(mc -> drawingPrograms());
		if (before == 0 || after != before) throw new AssertionError("VulkanMod had " + before + " drawing programs, and after changing the window size " + after);
	}

	private static int drawingPrograms() {
		int programs = 0;
		try {
			for (Object pipeline : (List<?>) field(Class.forName("net.vulkanmod.vulkan.shader.Pipeline"), "PIPELINES").get(null)) {
				if (pipeline.getClass().getSimpleName().equals("GraphicsPipeline")) programs += ((Map<?, ?>) field(pipeline.getClass(), "graphicsPipelines").get(pipeline)).size();
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("VulkanMod changed inside, so check that its memory fix is still needed and still works", e);
		}
		return programs;
	}

	/** Straight through the window library, which 26.4.1 does not have. */
	private static void resize(long window, int width, int height) {
		try {
			Class.forName("org.lwjgl.glfw.GLFW").getMethod("glfwSetWindowSize", long.class, int.class, int.class).invoke(null, window, width, height);
			// The desktop needs a moment to do it.
			Thread.sleep(150);
		} catch (ReflectiveOperationException | InterruptedException e) {
			throw new AssertionError("could not change the window size", e);
		}
	}

	/**
	 * Once a menu is closed, its blur may not remember any texture: after the window changed size, that texture is gone and the
	 * next menu would crash the game. The crash itself comes only now and then, so this looks at the cause.
	 */
	private static void closedMenu(ClientGameTestContext context) {
		// An odd and an even number of frames, because VulkanMod takes turns between two sets of textures.
		for (int ticks = 5; ticks < 9; ticks++) {
			context.setScreen(() -> new PauseScreen(true));
			context.waitTicks(ticks);
			context.setScreen(() -> null);
			context.waitTicks(ticks);
			context.runOnClient(mc -> checkForgotten());
		}
	}

	/** A mob in the red team has to glow red. It was blue. */
	private static void glowOutline(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runCommand("gamemode spectator @a");
		world.getServer().runCommand("tp @a 0 150 0 0 10");
		world.getServer().runCommand("team add red");
		world.getServer().runCommand("team modify red color red");
		world.getServer().runCommand("summon cow 0 150 4 {NoAI:1b,NoGravity:1b,Silent:1b,Glowing:1b,Tags:[\"glow\"]}");
		world.getServer().runCommand("team join red @e[tag=glow]");
		context.waitTicks(20);
		Path screenshot = context.takeScreenshot("vulkan-glow-outline");
		int red = count(screenshot, rgb -> (rgb >> 16 & 255) > 200 && (rgb >> 8 & 255) < 120 && (rgb & 255) < 120);
		int blue = count(screenshot, rgb -> (rgb >> 16 & 255) < 120 && (rgb >> 8 & 255) < 120 && (rgb & 255) > 200);
		if (red < 100 || blue > red / 10) throw new AssertionError("the outline of the red team is not red: " + red + " red and " + blue + " blue pixels");
		world.getServer().runCommand("kill @e[tag=glow]");
	}

	private static int count(Path screenshot, IntPredicate color) {
		try {
			BufferedImage image = ImageIO.read(screenshot.toFile());
			return (int) Arrays.stream(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth())).filter(color).count();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** A spectator in powder snow sees no sky, and with our HUD and the command messages off nothing else either. This view was black. */
	private static void spectatorView(ClientGameTestContext context, TestSingleplayerContext world) {
		for (Module m : Modules.ALL) m.enabled.set(false);
		world.getServer().runCommand("gamerule send_command_feedback false");
		world.getServer().runCommand("gamemode spectator @a");
		world.getServer().runCommand("tp @a 0 110 0 0 10");
		world.getServer().runCommand("fill -4 106 -4 4 114 4 powder_snow");
		context.waitTicks(20);
		for (int i = 0; i < 5; i++) {
			context.waitTicks(3);
			double brightness = middleBrightness(context.takeScreenshot("vulkan-spectator-in-powder-snow"));
			if (brightness < 20) throw new AssertionError("the view of a spectator in powder snow is black: " + brightness);
		}
		for (Module m : Modules.ALL) m.enabled.reset();
	}

	/** Average of the middle of the picture, from 0 to 255. */
	private static double middleBrightness(Path screenshot) {
		try {
			BufferedImage image = ImageIO.read(screenshot.toFile());
			int w = image.getWidth() / 5;
			int h = image.getHeight() / 5;
			long sum = 0;
			for (int rgb : image.getRGB(2 * w, 2 * h, w, h, null, 0, w)) sum += (rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255);
			return sum / (3.0 * w * h);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void checkForgotten() {
		int blurs = 0;
		try {
			Class<?> type = Class.forName("net.vulkanmod.vulkan.shader.Pipeline");
			for (Object pipeline : (List<?>) field(type, "PIPELINES").get(null)) {
				String name = (String) field(type, "name").get(pipeline);
				if (!name.startsWith("blur/")) continue;
				blurs++;
				for (Object sets : (Object[]) field(type, "descriptorSets").get(pipeline)) {
					if (field(sets.getClass(), "currentIdx").getInt(sets) != -1) throw new AssertionError(name + " still remembers a texture");
				}
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("VulkanMod changed inside, so check that its texture fix is still needed and still works", e);
		}
		if (blurs == 0) throw new AssertionError("found no menu blur in VulkanMod");
	}

	private static Field field(Class<?> type, String name) throws NoSuchFieldException {
		Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
