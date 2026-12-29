package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.backend.vulkan.VulkanFeatureSets;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import dev.pneumono.client.platform.VulkanScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Set;

@Mixin(VulkanFeatureSets.class)
abstract class VulkanFeatureSetsMixin {
	@ModifyReturnValue(method = "optionalFeatureSets", at = @At("RETURN"))
	private static Set<FeatureSet> pneumono$tellWhenShown(Set<FeatureSet> game) {
		return VulkanScreen.optional(game);
	}
}
