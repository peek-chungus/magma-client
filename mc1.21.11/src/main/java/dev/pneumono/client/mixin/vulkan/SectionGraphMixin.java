package dev.pneumono.client.mixin.vulkan;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Frames;
import dev.pneumono.client.Modules;
import dev.pneumono.core.FrameBudget;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.render.chunk.build.RenderRegionBuilder;
import net.vulkanmod.render.chunk.build.task.TaskDispatcher;
import net.vulkanmod.render.chunk.graph.SectionGraph;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Before a part of the world can be drawn again in the background, the render thread has to copy its blocks. VulkanMod does that
 * for every changed part in the same frame, and a new row of chunks changes a hundred. This does the nearest ones first and the
 * rest in the next frames.
 */
@Mixin(value = SectionGraph.class, remap = false)
abstract class SectionGraphMixin {
	@Unique private final FrameBudget pneumono$budget = new FrameBudget(4, 500_000, 10_000_000);
	@Unique private boolean pneumono$later;

	@Inject(method = "scheduleRebuilds", at = @At("HEAD"))
	private void pneumono$start(CallbackInfo info) {
		pneumono$budget.start(System.nanoTime(), Frames.length());
	}

	/** What the player changes always goes at once. */
	@WrapOperation(method = "scheduleRebuilds", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/render/chunk/RenderSection;rebuildChunkAsync"))
	private boolean pneumono$whileThereIsTime(RenderSection section, TaskDispatcher builders, RenderRegionBuilder copier, Vector3d camera, Operation<Boolean> rebuild) {
		pneumono$later = Modules.FEWER_FREEZES.spreads() && !section.isDirtyFromPlayer() && !pneumono$budget.allows(System.nanoTime());
		return !pneumono$later && rebuild.call(section, builders, copier, camera);
	}

	/** A part that has to wait stays marked as changed, and asks for another look in the next frame. */
	@WrapWithCondition(method = "scheduleRebuilds", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/render/chunk/RenderSection;setNotDirty()V"))
	private boolean pneumono$keepForLater(RenderSection section) {
		if (pneumono$later) WorldRenderer.getInstance().scheduleGraphUpdate();
		return !pneumono$later;
	}
}
