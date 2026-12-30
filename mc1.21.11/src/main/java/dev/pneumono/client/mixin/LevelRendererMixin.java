package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.Modules;
import dev.pneumono.client.camera.OwnCamera;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Shadow private ClientLevel level;
	@Unique private boolean pneumono$inBlock;

	@Shadow public abstract void needsUpdate();

	@ModifyExpressionValue(method = "renderBlockOutline", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;black(I)I"))
	private int pneumono$outline(int color) {
		return Modules.BLOCK_OUTLINE.on() ? Modules.BLOCK_OUTLINE.argb() : color;
	}

	/** The game's high contrast outline has its own color. The black border around it stays. */
	@ModifyExpressionValue(method = "renderBlockOutline", at = @At(value = "CONSTANT", args = "intValue=-11010079"))
	private int pneumono$highContrastOutline(int color) {
		return pneumono$outline(color);
	}

	/** Inside of a block, spectators see the world and others would see nearly nothing. VulkanMod and Sodium get the answer from here too. */
	@ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isSpectator()Z"))
	private boolean pneumono$seeFromBlocks(boolean spectator, @Local(argsOnly = true) Camera camera) {
		boolean through = OwnCamera.throughBlocks();
		if (through || pneumono$inBlock) {
			boolean inBlock = through && level.getBlockState(camera.blockPosition()).isSolidRender();
			// The game only searches again after some blocks of way. 26.4.1 does it by itself.
			if (inBlock != pneumono$inBlock) needsUpdate();
			pneumono$inBlock = inBlock;
		}
		return spectator || through;
	}
}
