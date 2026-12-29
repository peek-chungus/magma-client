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
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;

/** Checks our fixes for VulkanMod, so it only runs next to it. */
public final class VulkanModTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested() || !FabricLoader.getInstance().isModLoaded("vulkanmod")) return;
		frameWhileResizing(context);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			terrainThreadHearsSignals(context);
			closedMenu(context);
			fullUploadBuffer(context);
			improvedTransparency(context);
			glowOutline(context, world);
			bannersInOneColor(context, world);
			waterUnderIce(context, world);
			spectatorInsideBlock(context, world);
			pictureOfAnotherSize(context);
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
	 * A terrain thread looks for work and then goes to sleep. It missed signals that came between the two. Then the game waited
	 * forever for a thread that should stop. That is rare, so this sends both signals at exactly that moment.
	 */
	private static void terrainThreadHearsSignals(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			try {
				Class<?> renderer = Class.forName("net.vulkanmod.render.chunk.WorldRenderer");
				Object threads = renderer.getMethod("getTaskDispatcher").invoke(renderer.getMethod("getInstance").invoke(null));
				Class<?> taskType = Class.forName("net.vulkanmod.render.chunk.build.task.ChunkTask");
				Object task = Arrays.stream(taskType.getMethods()).filter(m -> m.getName().equals("createSortTask")).findFirst().orElseThrow().invoke(null, null, null);
				taskType.getMethod("cancel").invoke(task); // So it ends at once.
				Call schedule = () -> threads.getClass().getMethod("schedule", taskType).invoke(threads, task);
				Call stop = () -> threads.getClass().getMethod("stopThreads").invoke(threads);
				Field work = field(threads.getClass(), "lowPriorityTasks");
				Object before = work.get(threads);
				stop.run();
				EmptyMoment queue = new EmptyMoment();
				work.set(threads, queue);

				queue.whenEmpty = schedule;
				threads.getClass().getMethod("createThreads", int.class).invoke(threads, 1);
				boolean worked = soon(() -> queue.whenEmpty == null && queue.isEmpty());

				Thread stopping = new Thread(() -> queue.run(stop), "Stops the terrain thread");
				queue.whenEmpty = () -> {
					stopping.start();
					while (stopping.isAlive() && stopping.getState() != Thread.State.WAITING) Thread.sleep(1);
				};
				schedule.run();
				boolean stopped = soon(() -> queue.whenEmpty == null && !stopping.isAlive());
				if (!stopped) {
					synchronized (threads) {
						threads.notifyAll();
					}
					stopping.join(5000);
				}
				work.set(threads, before);
				threads.getClass().getMethod("createThreads").invoke(threads);
				if (queue.problem != null) throw queue.problem;
				if (!worked) throw new AssertionError("a terrain thread went to sleep although there was work");
				if (!stopped) throw new AssertionError("a terrain thread went to sleep although it should stop, and the game would wait for it forever");
			} catch (Exception e) {
				throw new AssertionError("VulkanMod changed inside, so check that the fix for its terrain threads is still needed and still works", e);
			}
		});
	}

	private static boolean soon(BooleanSupplier done) throws InterruptedException {
		for (int i = 0; i < 300 && !done.getAsBoolean(); i++) Thread.sleep(10);
		return done.getAsBoolean();
	}

	private interface Call {
		void run() throws Exception;
	}

	/** Runs something in the moment in which a terrain thread has just found nothing to do. */
	private static final class EmptyMoment extends ConcurrentLinkedQueue<Object> {
		volatile Call whenEmpty;
		volatile Exception problem;

		@Override
		public Object poll() {
			Object task = super.poll();
			Call now = whenEmpty;
			if (task == null && now != null) {
				run(now);
				whenEmpty = null;
			}
			return task;
		}

		void run(Call call) {
			try {
				call.run();
			} catch (Exception e) {
				problem = e;
			}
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

	/**
	 * A sharp texture pack fills VulkanMod's upload buffer. Then it starts a new list of commands in the middle of a frame, and the texture
	 * sheets that came next were drawn without a pipeline, which crashed the game. This draws a sheet twice, and in between the buffer is full.
	 */
	private static void fullUploadBuffer(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			try {
				Object buffer = Class.forName("net.vulkanmod.vulkan.Vulkan").getMethod("getStagingBuffer").invoke(null);
				Class<?> type = Class.forName("net.vulkanmod.vulkan.memory.buffer.Buffer");
				Method draw = TextureAtlas.class.getDeclaredMethod("uploadInitialContents");
				draw.setAccessible(true);
				Object sheet = mc.getTextureManager().getTexture(Sheets.CHEST_SHEET);
				draw.invoke(sheet);
				field(type, "usedBytes").set(buffer, type.getMethod("getBufferSize").invoke(buffer));
				draw.invoke(sheet);
				if ((long) type.getMethod("getUsedBytes").invoke(buffer) > 1 << 24) throw new AssertionError("the upload buffer was not emptied");
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("VulkanMod changed inside, so check that the fix for its upload buffer is still needed and still works", e);
			}
		});
		context.waitTicks(3);
	}

	/** VulkanMod can't draw this, and the game crashed. It can be on when the settings come from another game folder. */
	private static void improvedTransparency(ClientGameTestContext context) {
		context.runOnClient(mc -> mc.options.improvedTransparency().set(true));
		context.waitTicks(10);
		context.takeScreenshot("vulkan-improved-transparency");
		context.runOnClient(mc -> mc.options.improvedTransparency().set(false));
	}

	/**
	 * In a minimized window VulkanMod's picture has another size than the game thinks. A screenshot was garbled then, and so was the
	 * picture for the world list, which is only taken once. The desktop here can't minimize, so this makes only the window smaller.
	 */
	private static void pictureOfAnotherSize(ClientGameTestContext context) {
		int width = context.computeOnClient(mc -> mc.getWindow().getWidth());
		int height = context.computeOnClient(mc -> mc.getWindow().getHeight());
		context.runOnClient(mc -> resize(mc.getWindow().handle(), width - 200, height - 100));
		context.waitTicks(5);
		BufferedImage image = read(context.takeScreenshot("vulkan-picture-of-another-size"));
		if (image.getWidth() != width - 200 || image.getHeight() != height - 100) throw new AssertionError("the screenshot does not have the size of the picture: " + image.getWidth() + "x" + image.getHeight());
		if (takesWorldPicture(context)) throw new AssertionError("the picture for the world list was taken in a minimized window");
		context.runOnClient(mc -> resize(mc.getWindow().handle(), width, height));
		context.waitTicks(5);
		if (!takesWorldPicture(context)) throw new AssertionError("no picture for the world list");
	}

	private static boolean takesWorldPicture(ClientGameTestContext context) {
		try {
			Path file = Files.createTempDirectory("pneumono").resolve("icon.png");
			context.runOnClient(mc -> {
				Method take = GameRenderer.class.getDeclaredMethod("takeAutoScreenshot", Path.class);
				take.setAccessible(true);
				take.invoke(mc.gameRenderer, file);
			});
			context.waitTicks(10);
			return Files.exists(file);
		} catch (IOException | ReflectiveOperationException e) {
			throw new AssertionError("could not take the picture for the world list", e);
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

	/** The white cloth of a banner showed through its color as stripes. */
	private static void bannersInOneColor(ClientGameTestContext context, TestSingleplayerContext world) {
		List<String> colors = List.of("red", "black", "green", "brown", "blue", "purple", "gray", "cyan");
		world.getServer().runCommand("gamemode creative @a");
		// The slot of the item in the hand stays empty, because its frame is white.
		for (int i = 0; i < colors.size(); i++) world.getServer().runCommand("item replace entity @a hotbar." + (i + 1) + " with " + colors.get(i) + "_banner");
		context.waitTicks(10);
		int scale = context.computeOnClient(mc -> mc.getWindow().getGuiScale());
		BufferedImage image = read(context.takeScreenshot("vulkan-banners"));
		for (int i = 0; i < colors.size(); i++) {
			int left = image.getWidth() / 2 + (20 * (i + 1) - 88) * scale;
			int white = 0;
			int other = 0;
			for (int rgb : image.getRGB(left, image.getHeight() - 19 * scale, 16 * scale, 16 * scale, null, 0, 16 * scale)) {
				if (Math.min(rgb >> 16 & 255, Math.min(rgb >> 8 & 255, rgb & 255)) > 150) white++;
				else other++;
			}
			if (white > other / 100) throw new AssertionError("the " + colors.get(i) + " banner has " + white + " white pixels");
		}
		world.getServer().runCommand("clear @a");
	}

	/** The water surface under ice was nearly black, because of smooth lighting. The game never uses that for water. */
	private static void waterUnderIce(ClientGameTestContext context, TestSingleplayerContext world) {
		for (String command : List.of("gamemode spectator @a", "fill 20 149 20 30 153 30 white_concrete", "fill 21 150 21 29 152 29 water",
				"fill 21 153 21 29 153 29 ice", "tp @a 25.5 150 25.5 0 -90")) world.getServer().runCommand(command);
		context.waitTicks(20);
		double[] brightness = new double[2];
		for (int smooth = 0; smooth < 2; smooth++) {
			boolean on = smooth == 1;
			context.runOnClient(mc -> mc.options.ambientOcclusion().set(on));
			context.waitTicks(5);
			Chunks.waitFor(world);
			brightness[smooth] = middleBrightness(context.takeScreenshot("vulkan-water-under-ice-" + (on ? "smooth" : "flat")));
		}
		if (brightness[1] < 0.9 * brightness[0]) throw new AssertionError("water under ice has a brightness of " + brightness[1] + ", but without smooth lighting " + brightness[0]);
		world.getServer().runCommand("fill 20 149 20 30 153 30 air");
	}

	/** Chests and everything like them, here a shulker box, vanished while a spectator's eyes were inside a block. */
	private static void spectatorInsideBlock(ClientGameTestContext context, TestSingleplayerContext world) {
		for (String command : List.of("gamemode spectator @a", "setblock 40 151 40 stone", "setblock 40 151 43 lime_shulker_box", "tp @a 40.5 149.9 40.5 0 0")) world.getServer().runCommand(command);
		context.waitTicks(20);
		int lime = count(context.takeScreenshot("vulkan-spectator-inside-block"), rgb -> 4 * (rgb >> 8 & 255) > 5 * (rgb >> 16 & 255) && (rgb >> 8 & 255) > 2 * (rgb & 255));
		if (lime < 5000) throw new AssertionError("a spectator inside a block does not see the shulker box: " + lime + " lime pixels");
		world.getServer().runCommand("fill 40 151 40 40 151 43 air");
	}

	private static int count(Path screenshot, IntPredicate color) {
		BufferedImage image = read(screenshot);
		return (int) Arrays.stream(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth())).filter(color).count();
	}

	private static BufferedImage read(Path screenshot) {
		try {
			return ImageIO.read(screenshot.toFile());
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
		BufferedImage image = read(screenshot);
		int w = image.getWidth() / 5;
		int h = image.getHeight() / 5;
		long sum = 0;
		for (int rgb : image.getRGB(2 * w, 2 * h, w, h, null, 0, w)) sum += (rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255);
		return sum / (3.0 * w * h);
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
