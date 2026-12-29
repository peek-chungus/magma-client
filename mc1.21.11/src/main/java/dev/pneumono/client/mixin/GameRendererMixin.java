package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.ZoomState;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	/** The hand is drawn with useFovSetting off, and stays the same size while zoomed. */
	@ModifyReturnValue(method = "getFov", at = @At("RETURN"))
	private float pneumono$zoom(float fov, Camera camera, float partialTicks, boolean useFovSetting) {
		return useFovSetting ? ZoomState.apply(fov) : fov;
	}
}
