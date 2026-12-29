package dev.pneumono.test.mixin;

import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(RenderTypeFeatureRenderer.class)
public interface BuildGroupAccess<S extends SubmitNode> {
	@Invoker("buildGroup")
	void pneumono$build(FeatureFrameContext context, List<S> submits);
}
