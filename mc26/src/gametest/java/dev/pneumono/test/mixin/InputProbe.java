package dev.pneumono.test.mixin;

import com.mojang.blaze3d.platform.SDLEventHandler;
import dev.pneumono.test.Events;
import org.lwjgl.sdl.SDL_Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SDLEventHandler.class, priority = 500) // Before the test library, which cancels all three.
abstract class InputProbe {
	@Inject(method = {"handleKeyEvent", "handleMouseButtonEvent", "handleMouseMotionEvent"}, at = @At("HEAD"))
	private void pneumono$take(SDL_Event event, CallbackInfo info) {
		Events.taken(event);
	}
}
