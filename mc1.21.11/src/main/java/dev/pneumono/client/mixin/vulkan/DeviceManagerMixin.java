package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.vulkan.VulkanScreen;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.PointerBuffer;
import org.lwjgl.vulkan.VkAllocationCallbacks;
import org.lwjgl.vulkan.VkDeviceCreateInfo;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DeviceManager.class, remap = false)
abstract class DeviceManagerMixin {
	@WrapOperation(method = "createLogicalDevice", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VK10;vkCreateDevice(Lorg/lwjgl/vulkan/VkPhysicalDevice;Lorg/lwjgl/vulkan/VkDeviceCreateInfo;Lorg/lwjgl/vulkan/VkAllocationCallbacks;Lorg/lwjgl/PointerBuffer;)I"))
	private static int pneumono$tellWhenShown(VkPhysicalDevice card, VkDeviceCreateInfo wanted, VkAllocationCallbacks callbacks, PointerBuffer device, Operation<Integer> create) {
		return VulkanScreen.createDevice(card, wanted, () -> create.call(card, wanted, callbacks, device));
	}
}
