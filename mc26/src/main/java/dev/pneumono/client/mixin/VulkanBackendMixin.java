package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.vulkan.VulkanBackend;
import com.mojang.renderpearl.backend.vulkan.VulkanPhysicalDevice;
import com.mojang.renderpearl.backend.vulkan.init.FeatureSet;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.VulkanScreen;
import org.lwjgl.vulkan.VkDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VulkanBackend.class)
abstract class VulkanBackendMixin {
	@WrapOperation(method = "createDevice(Ljava/lang/String;ILcom/mojang/renderpearl/api/device/GpuDebugOptions;)Lcom/mojang/renderpearl/api/device/GpuDevice;", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanBackend;createDevice(Lcom/mojang/renderpearl/backend/vulkan/init/FeatureSet;Lcom/mojang/renderpearl/backend/vulkan/VulkanPhysicalDevice;)Lorg/lwjgl/vulkan/VkDevice;"))
	private VkDevice pneumono$tellWhenShown(FeatureSet wanted, VulkanPhysicalDevice card, Operation<VkDevice> create) {
		FeatureSet less = VulkanScreen.without(wanted);
		if (less == null) return create.call(wanted, card);
		try {
			VkDevice device = create.call(wanted, card);
			VulkanScreen.canTell();
			return device;
		} catch (Exception e) {
			// The driver has it, but not for this. The game must start anyway
			PneumonoClient.LOGGER.warn("The graphics card doesn't tell when a picture is on the screen: {}", e.toString());
			return create.call(less, card);
		}
	}
}
