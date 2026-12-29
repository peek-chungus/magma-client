package dev.pneumono.client.platform;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.pneumono.client.mixin.PostChainAccessor;
import dev.pneumono.client.mixin.PostPassAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;

import java.util.Map;

/** Runs the motion blur shaders in assets/pneumono/post_effect/motion_blur.json. */
public final class BlurPass {
	private static final Identifier ID = Identifier.fromNamespaceAndPath("pneumono", "motion_blur");
	private static final String UNIFORM = "MotionBlur";

	private PostChain chain;
	/** Replaces the fixed value from the JSON file, because the strength changes with the frame rate. */
	private MappableRingBuffer buffer;
	private CrossFrameResourcePool pool;

	/** Mixes this much of the last frame into the current one. */
	public void draw(float keep) {
		Minecraft minecraft = Minecraft.getInstance();
		PostChain current = minecraft.getShaderManager().getPostChain(ID, LevelTargetBundle.MAIN_TARGETS);
		if (current == null) throw new IllegalStateException("the motion blur shaders did not load");
		if (buffer == null) {
			buffer = new MappableRingBuffer(() -> "Motion blur", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, new Std140SizeCalculator().putFloat().get());
			pool = new CrossFrameResourcePool(3);
		}
		chain = current;
		try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer.currentBuffer(), false, true)) {
			Std140Builder.intoBuffer(view.data()).putFloat(keep);
		}
		Map<String, GpuBuffer> uniforms = ((PostPassAccessor) ((PostChainAccessor) chain).pneumono$passes().getFirst()).pneumono$uniforms();
		GpuBuffer fixed = uniforms.put(UNIFORM, buffer.currentBuffer());
		try {
			chain.process(minecraft.getMainRenderTarget(), pool);
		} finally {
			uniforms.put(UNIFORM, fixed);
		}
		buffer.rotate();
		pool.endFrame();
	}

	/** Frees the graphics memory used while blurring. */
	public void release() {
		if (chain == null) return;
		Map<Identifier, RenderTarget> targets = ((PostChainAccessor) chain).pneumono$persistentTargets();
		targets.values().forEach(RenderTarget::destroyBuffers);
		targets.clear();
		pool.clear();
		chain = null;
	}
}
