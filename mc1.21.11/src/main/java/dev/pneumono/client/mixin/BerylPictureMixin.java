package dev.pneumono.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Field;

/**
 * Fixes a crash in Beryl 0.2.1. It remembers which picture it draws into, but only while it draws. In a game that started with
 * shaders off there is none yet, and switching them on ended the game. After the window changed size it can also be an old one that
 * is gone. This takes every new picture as soon as Beryl makes it.
 */
@Pseudo
@Mixin(targets = "net.beryl.render.ShaderMainPass", remap = false)
abstract class BerylPictureMixin {
	@Inject(method = "initFramebuffer", at = @At("RETURN"), require = 0)
	private void pneumono$takeNewPicture(CallbackInfo info) {
		try {
			Field picture = getClass().getField("finalFramebuffer");
			getClass().getMethod("setCurrentFramebuffer", picture.getType()).invoke(this, picture.get(this));
		} catch (ReflectiveOperationException e) {
			// Another version, which may not have this bug.
		}
	}
}
