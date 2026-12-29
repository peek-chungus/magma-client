package dev.pneumono.client.vulkan;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * The mixins in mixin.vulkan change how VulkanMod works inside, so they are only used with the version they were written for.
 * With any other version, or without VulkanMod, the game runs without them.
 */
public final class KnownVersionOnly implements IMixinConfigPlugin {
	public static final boolean MATCHES = FabricLoader.getInstance().getModContainer("vulkanmod")
			.map(mod -> mod.getMetadata().getVersion().getFriendlyString().equals("0.6.8+1.21.11")).orElse(false);

	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		return MATCHES || !mixin.startsWith("dev.pneumono.client.mixin.vulkan.");
	}

	@Override public void onLoad(String mixinPackage) {}

	@Override public String getRefMapperConfig() {
		return null;
	}

	@Override public void acceptTargets(Set<String> mine, Set<String> others) {}

	@Override public List<String> getMixins() {
		return null;
	}

	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}

	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
