package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.camera.OwnCamera;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Unique private boolean pneumono$leftOutHidden = true;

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
	private boolean pneumono$seeFromBlocks(boolean spectator) {
		return spectator || OwnCamera.throughBlocks();
	}

	/**
	 * Fixes a mistake of the game that 26.4.1 no longer has: it only looks anew for what is in view every 8 blocks, also when the eyes
	 * go into a block or out of one. Until then spectators and Freecam saw the sky under the ground. Not used with VulkanMod and Sodium,
	 * which search in their own way.
	 */
	@WrapOperation(method = "cullTerrain", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SectionOcclusionGraph;update(ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;Ljava/util/List;Lit/unimi/dsi/fastutil/longs/LongOpenHashSet;)V"))
	private void pneumono$searchAnewInBlocks(SectionOcclusionGraph search, boolean leaveOutHidden, Camera camera, Frustum view, List<SectionRenderDispatcher.RenderSection> found, LongOpenHashSet empty, Operation<Void> update) {
		if (leaveOutHidden != pneumono$leftOutHidden) {
			pneumono$leftOutHidden = leaveOutHidden;
			if (!PneumonoClient.BASELINE) search.invalidate();
		}
		update.call(search, leaveOutHidden, camera, view, found, empty);
	}
}
