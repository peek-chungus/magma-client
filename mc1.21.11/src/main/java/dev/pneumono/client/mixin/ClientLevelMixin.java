package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Deque;

/** The game adds the light of up to ten new chunks in one frame. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "pollLightUpdates", at = @At("HEAD"))
	private void pneumono$startLight(CallbackInfo info) {
		Modules.FEWER_FREEZES.startLight();
	}

	/** No answer means that there is nothing left to do in this frame. Like the game itself, this never lets a thousand of them wait. */
	@WrapOperation(method = "pollLightUpdates", at = @At(value = "INVOKE", target = "Ljava/util/Deque;poll()Ljava/lang/Object;"))
	private Object pneumono$whileThereIsTime(Deque<Runnable> updates, Operation<Object> poll) {
		return Modules.FEWER_FREEZES.lightWaits() && updates.size() < 1000 ? null : poll.call(updates);
	}
}
