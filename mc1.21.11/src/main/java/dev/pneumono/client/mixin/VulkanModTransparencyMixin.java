package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pneumono.client.PneumonoClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Fixes a crash with VulkanMod 0.6.8. It can't draw "Improved Transparency" (the "Fabulous" graphics of older versions), and its video
 * settings don't offer it. But settings that were copied from another game folder can have it on, and then the game crashed as soon as
 * a world opened. The setting itself stays as it is, for playing without VulkanMod.
 */
@Mixin(Minecraft.class)
abstract class VulkanModTransparencyMixin {
	@Unique
	private static final boolean pneumono$IMPOSSIBLE = FabricLoader.getInstance().isModLoaded("vulkanmod") && !PneumonoClient.BASELINE;

	@ModifyReturnValue(method = "useShaderTransparency", at = @At("RETURN"))
	private static boolean pneumono$ordinary(boolean improved) {
		return improved && !pneumono$IMPOSSIBLE;
	}
}
