package langtest.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import langtest.CardClock;
import langtest.Meter;
import langtest.Route;
import langtest.Saver;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import net.vulkanmod.render.chunk.WorldRenderer;
import net.vulkanmod.render.chunk.graph.SectionGraph;
import net.vulkanmod.render.vertex.TerrainRenderType;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.shader.Pipeline;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WorldRenderer.class, remap = false)
abstract class WorldRendererMixin implements Saver.InView {
	@Shadow private SectionGraph sectionGraph;

	@Override
	public SectionGraph langtest$inView() {
		return sectionGraph;
	}

	@WrapMethod(method = "setupRenderer")
	private void langtest$search(Camera camera, Frustum frustum, boolean frozen, boolean spectator, Operation<Void> normal) {
		long since = System.nanoTime();
		normal.call(camera, frustum, frozen, spectator);
		Meter.add(Meter.SEARCH, since);
	}

	@WrapMethod(method = "renderSectionLayer")
	private void langtest$land(TerrainRenderType type, double x, double y, double z, Matrix4f rotation, Matrix4f projection, Operation<Void> normal) {
		if (Saver.watching()) Saver.layer(type, x, y, z, rotation, projection);
		if (type == TerrainRenderType.CUTOUT) CardClock.land(CardClock.BLOCKS);
		if (type == TerrainRenderType.TRANSLUCENT) CardClock.land(CardClock.WATER);
		long since = System.nanoTime();
		normal.call(type, x, y, z, rotation, projection);
		Meter.add(Meter.LAND, since);
		if (type == TerrainRenderType.CUTOUT) CardClock.land(CardClock.BLOCKS + 1);
		if (type == TerrainRenderType.TRANSLUCENT) CardClock.land(CardClock.WATER + 1);
	}

	@WrapOperation(method = "renderSectionLayer", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/vulkan/Renderer;uploadAndBindUBOs(Lnet/vulkanmod/vulkan/shader/Pipeline;)V"))
	private void langtest$values(Renderer renderer, Pipeline pipeline, Operation<Void> normal) {
		normal.call(renderer, pipeline);
		if (Saver.watching()) Saver.values(pipeline);
	}

	@Inject(method = "renderBlockEntities", at = @At("HEAD"), cancellable = true)
	private void langtest$noChests(CallbackInfo info) {
		if (Route.onlyLand) info.cancel();
	}
}
