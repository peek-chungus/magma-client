package dev.pneumono.client.mixin.vulkan;

import com.google.gson.JsonParseException;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.vulkanmod.config.Config;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * A PC that goes down right after VulkanMod saved its settings leaves a file with nothing or only zeros in it. The game crashed on that
 * at every start. Now VulkanMod begins with its normal settings again, and the old file stays next to the new one.
 */
@Mixin(value = Config.class, remap = false)
abstract class ConfigMixin {
	@WrapMethod(method = "load")
	private static Config pneumono$unreadable(Path file, Operation<Config> load) {
		try {
			Config config = load.call(file);
			if (config != null) return config;
		} catch (JsonParseException e) {
			// The same as an empty one
		}
		Path old = file.resolveSibling(file.getFileName() + ".broken");
		LoggerFactory.getLogger("pneumono").warn("VulkanMod can't read its settings, so it starts with the normal ones. The old file is now {}", old);
		try {
			Files.move(file, old, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return load.call(file);
	}
}
