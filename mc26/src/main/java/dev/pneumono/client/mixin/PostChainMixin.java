package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import dev.pneumono.client.platform.Pipelines;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.RenderPassLayouts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PostChain.class)
abstract class PostChainMixin {
	/** The game only looks whether it gets one here, so any will do until {@link Pipelines} has made the right one. */
	@WrapOperation(method = "createPass", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipelineNullable(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout$Subpass;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"))
	private static CompiledRenderPipeline pneumono$later(RenderPipeline pipeline, RenderPassLayout.Subpass subpass, Operation<CompiledRenderPipeline> get) {
		return Pipelines.later(pipeline, subpass) ? get.call(GuiPipeline.DEFAULT.pipeline(), RenderPassLayouts.COLOR_ONLY.subpass(0)) : get.call(pipeline, subpass);
	}
}
