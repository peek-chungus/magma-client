package dev.pneumono.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.List;
import java.util.function.UnaryOperator;

/** Resource packs with changed shaders, as servers send them, on VulkanMod. */
public final class VulkanModShadersTest implements FabricClientGameTest {
	private static final String SHADER = "shaders/core/rendertype_text.vsh";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested() || !FabricLoader.getInstance().isModLoaded("vulkanmod")) return;
		String original = Packs.read(context, SHADER);
		writePack("pneumono-pink", original, s -> s.replace("texCoord0 = UV0;", "texCoord0 = UV0; if (Color.r > 0.99 && Color.g > 0.99 && Color.b < 0.4) vertexColor.rgb = vec3(1.0, 0.0, 1.0);"));
		writePack("pneumono-broken", original, s -> s.replace("void main() {", "void main() { this is not a shader;"));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Chunks.waitFor(world);
			world.getServer().runCommand("title @a times 0 9999 0");
			world.getServer().runCommand("title @a title {text:\"SHADERS\",color:\"yellow\"}");
			context.waitTicks(10);
			check(pink(context, "vulkan-shader-none") == 0, "pink text before there was a pack");

			usePack(context, "pneumono-pink");
			int pipelines = pipelines(context);
			check(pink(context, "vulkan-shader-pack") > 200, "the pack's shader does nothing");
			usePack(context, "pneumono-broken");
			check(pink(context, "vulkan-shader-broken") > 200, "a broken shader did not leave the last one that worked");
			usePack(context, null);
			check(pink(context, "vulkan-shader-removed") == 0, "the shader stayed after its pack was gone");
			check(pipelines(context) <= pipelines, "old pipelines stay in memory: " + pipelines + " -> " + pipelines(context));
			check(translated() > 100, "the shaders are translated again on every reload: only " + translated() + " were kept");
			context.waitFor(mc -> Files.exists(FabricLoader.getInstance().getGameDir().resolve(".pneumono/vulkan-shaders.bin")), 200);
		}
	}

	/** How often a kept shader was used. By name, because 26.4.1 does not have this. */
	private static int translated() {
		try {
			return (int) Class.forName("dev.pneumono.client.start.CompiledShaders").getMethod("reused").invoke(null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void writePack(String name, String original, UnaryOperator<String> change) {
		String changed = change.apply(original);
		check(!changed.equals(original), "the text shader looks different now, so this test has to change");
		Packs.write(name, SHADER, changed);
	}

	private static void usePack(ClientGameTestContext context, String name) {
		Packs.use(context, name);
		// The loading screen fades out, and VulkanMod frees old pipelines a few frames later
		context.waitTicks(60);
	}

	private static int pink(ClientGameTestContext context, String name) {
		try {
			BufferedImage image = ImageIO.read(context.takeScreenshot(name).toFile());
			int count = 0;
			for (int rgb : image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth())) {
				if ((rgb >> 16 & 255) > 240 && (rgb >> 8 & 255) < 15 && (rgb & 255) > 240) count++;
			}
			return count;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static int pipelines(ClientGameTestContext context) {
		return context.computeOnClient(mc -> {
			try {
				Field all = Class.forName("net.vulkanmod.vulkan.shader.Pipeline").getDeclaredField("PIPELINES");
				all.setAccessible(true);
				return ((List<?>) all.get(null)).size();
			} catch (ReflectiveOperationException e) {
				throw new AssertionError("VulkanMod changed inside, so check that its shader fix is still needed and still works", e);
			}
		});
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
