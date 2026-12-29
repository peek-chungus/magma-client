package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.vulkan.VulkanCommandEncoder;
import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import dev.pneumono.client.InputDelay;
import dev.pneumono.client.platform.WindowsScreen;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells when the graphics card gets the work for a picture, and how long the game waits for it to finish the one before. */
@Mixin(VulkanCommandEncoder.class)
abstract class VulkanCommandEncoderMixin {
	@Shadow @Final private VulkanDevice device;
	@Shadow @Final private long submitSemaphore;
	@Shadow private long currentSubmitIndex;
	/** The first work that the card got after the game read the mouse, so everything before it is for older pictures. */
	@Unique private long pneumono$newest;
	@Unique private long pneumono$reading;

	@Inject(method = "submit", at = @At("HEAD"))
	private void pneumono$send(CallbackInfo info) {
		// On Windows the game never draws on the window's own images, so every picture can begin right away
		InputDelay.sent((int) InputDelay.picture());
		if (pneumono$reading == InputDelay.readings()) return;
		pneumono$reading = InputDelay.readings();
		pneumono$newest = currentSubmitIndex;
	}

	@Inject(method = "submit", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanCommandEncoder;currentSubmitIndex:J"))
	private void pneumono$sent(CallbackInfo info) {
		WindowsScreen.submitted(device.vkDevice(), submitSemaphore, currentSubmitIndex);
	}

	@WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/vulkan/VulkanCommandEncoder;awaitSubmitCompletion(JJ)Z"))
	private boolean pneumono$waitForCard(VulkanCommandEncoder encoder, long work, long timeout, Operation<Boolean> wait) {
		long start = System.nanoTime();
		boolean done = wait.call(encoder, work, timeout);
		if (work < pneumono$newest) InputDelay.waitedInLine(start);
		else InputDelay.waited(start);
		return done;
	}
}
