package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.pneumono.client.platform.CardSteps;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.RenderPassLayouts;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Supplier;

/**
 * The game draws the world with depths and the HUD without, and the graphics card can't change that halfway. Nothing on the HUD looks at
 * the depths, though, so it can also be drawn with them, right behind the world and without another stop. See {@link CardSteps}.
 */
@Mixin(GuiRenderer.class)
abstract class HudPassMixin {
	@Shadow @Final private List<?> draws;

	@WrapOperation(method = "executeDrawRange", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;[Lcom/mojang/renderpearl/api/textures/GpuTextureView;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
	private RenderPass pneumono$rightBehindTheWorld(CommandEncoder encoder, Supplier<String> label, RenderPassLayout layout, GpuTextureView colors, GpuTextureView[] more, Operation<RenderPass> begin,
			@Local(argsOnly = true) RenderTarget target, @Local(argsOnly = true, ordinal = 0) int first, @Local(argsOnly = true, ordinal = 1) int end) {
		GpuTextureView depths = target.getDepthTextureView();
		if (layout != RenderPassLayouts.COLOR_ONLY || depths == null || !CardSteps.drawing(encoder, colors, depths) || pneumono$looksAtDepth(first, end)) return begin.call(encoder, label, layout, colors, more);
		return begin.call(encoder, label, RenderPassLayouts.COLOR_DEPTH, colors, new GpuTextureView[]{depths});
	}

	/** Without depths the card skips such a check. Only things that other mods draw could want one. */
	@Unique
	private boolean pneumono$looksAtDepth(int first, int end) {
		for (int i = first; i < end; i++) {
			if (((HudDrawAccessor) draws.get(i)).pneumono$pipeline().getDepthStencilState() != null) return true;
		}
		return false;
	}
}
