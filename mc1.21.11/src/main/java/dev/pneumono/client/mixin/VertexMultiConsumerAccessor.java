package dev.pneumono.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.mojang.blaze3d.vertex.VertexMultiConsumer$Double")
public interface VertexMultiConsumerAccessor {
	@Accessor("first")
	VertexConsumer pneumono$first();

	@Accessor("second")
	VertexConsumer pneumono$second();
}
