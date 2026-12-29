package langtest.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import langtest.CardClock;
import net.vulkanmod.vulkan.pass.DefaultMainPass;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DefaultMainPass.class, remap = false)
abstract class MainPassMixin {
	@Inject(method = "begin", at = @At("HEAD"))
	private void langtest$starts(VkCommandBuffer commands, MemoryStack stack, CallbackInfo info) {
		CardClock.starts(commands);
	}

	/** The pass draws into the picture that the screen gives back, so the card may have waited for that. */
	@Inject(method = "begin", at = @At("RETURN"))
	private void langtest$waited(VkCommandBuffer commands, MemoryStack stack, CallbackInfo info) {
		CardClock.mark(CardClock.PICTURE);
	}

	@WrapOperation(method = "end", at = @At(value = "INVOKE", target = "Lorg/lwjgl/vulkan/VK10;vkEndCommandBuffer(Lorg/lwjgl/vulkan/VkCommandBuffer;)I"))
	private int langtest$ends(VkCommandBuffer commands, Operation<Integer> normal) {
		CardClock.ends();
		return normal.call(commands);
	}
}
