package dev.pneumono.client.start;

import dev.pneumono.core.SavedResults;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * VulkanMod translates all of the game's shaders for the graphics card again on every start and every resource reload, and the
 * game stands still meanwhile. The translation only depends on the shader and on the mods, so this keeps it.
 */
public final class CompiledShaders {
	public static final Path FILE = FabricLoader.getInstance().getGameDir().resolve(".pneumono/vulkan-shaders.bin");
	private static final int MAX_BYTES = 32 << 20;
	private static final AtomicBoolean SAVING = new AtomicBoolean();

	private static SavedResults saved;
	private static String mods;
	private static Constructor<?> asCompiled;
	private static Method bytes;

	private CompiledShaders() {}

	public static synchronized Object get(String name, String source, Object kind, Supplier<Object> translate) {
		if (source == null || !EarlyStart.quick() || !ready()) return translate.get();
		ByteBuffer key = SavedResults.key(mods, kind.toString(), name, source);
		try {
			ByteBuffer known = saved.get(key);
			if (known != null) return asCompiled.newInstance(0L, known);
			Object translated = translate.get();
			saved.put(key, (ByteBuffer) bytes.invoke(translated));
			saveSoon();
			return translated;
		} catch (ReflectiveOperationException e) {
			saved = null;
			EarlyStart.LOGGER.warn("VulkanMod changed, so its shaders are translated on every start", e);
			return translate.get();
		}
	}

	/** How many shaders did not have to be translated. */
	public static int reused() {
		return saved == null ? 0 : saved.hits();
	}

	/** VulkanMod's types by name, because it is not there when this compiles. */
	private static boolean ready() {
		if (mods != null) return saved != null;
		// A shader can include files from the mods, so every update of a mod starts over.
		mods = FabricLoader.getInstance().getAllMods().stream().map(ModContainer::getMetadata).map(mod -> mod.getId() + " " + mod.getVersion().getFriendlyString())
				.sorted().collect(Collectors.joining("\n"));
		try {
			Class<?> type = Class.forName("net.vulkanmod.vulkan.shader.SPIRVUtils$SPIRV");
			asCompiled = type.getConstructor(long.class, ByteBuffer.class);
			bytes = type.getMethod("bytecode");
			saved = new SavedResults(FILE, MAX_BYTES);
		} catch (ReflectiveOperationException e) {
			EarlyStart.LOGGER.warn("VulkanMod changed, so its shaders are translated on every start", e);
		}
		return saved != null;
	}

	/** Shaders come in bursts, so this waits for the end of one. */
	private static void saveSoon() {
		if (SAVING.getAndSet(true)) return;
		SavedResults results = saved;
		Thread.ofPlatform().daemon().name("pneumono shaders").start(() -> {
			try {
				Thread.sleep(3000);
				SAVING.set(false);
				results.save();
			} catch (IOException e) {
				EarlyStart.LOGGER.warn("Could not save the shaders for the next start", e);
			} catch (InterruptedException e) {
				SAVING.set(false);
			}
		});
	}
}
