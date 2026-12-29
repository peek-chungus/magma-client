package dev.pneumono.test.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.test.Work;
import net.minecraft.client.renderer.entity.ItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.lang.reflect.Proxy;

@Mixin(ItemRenderer.class)
abstract class FaceProbe {
	/** There are two ways to write a face. The one with eight parameters makes lists for the other. */
	@ModifyVariable(method = "renderQuadList", at = @At("HEAD"), argsOnly = true)
	private static VertexConsumer pneumono$count(VertexConsumer to) {
		if (!Work.watchFaces) return to;
		return (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), new Class<?>[] {VertexConsumer.class}, (proxy, method, args) -> {
			if (method.getParameterCount() == 8) Work.faces++;
			return method.invoke(to, args);
		});
	}
}
