package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.PneumonoClient;
import net.fabricmc.loader.api.FabricLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Pauses Gnetum next to VulkanMod, so the game draws the whole HUD itself again. Gnetum draws a third of the HUD per frame into a picture
 * that it puts in place of the screen. VulkanMod 0.6.8 doesn't notice and draws that third straight to the screen, so all of the HUD flickered.
 */
@Pseudo
@Mixin(targets = "me.decce.gnetum.GnetumConfig", remap = false)
abstract class GnetumMixin {
	@Unique private static final boolean pneumono$FLICKERS = FabricLoader.getInstance().isModLoaded("vulkanmod") && !PneumonoClient.BASELINE;

	@ModifyReturnValue(method = "isEnabled", at = @At("RETURN"), require = 0)
	private boolean pneumono$pause(boolean enabled) {
		return enabled && !pneumono$FLICKERS;
	}
}
