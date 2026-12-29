package dev.pneumono.client.mixin.vulkan;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import dev.pneumono.client.CardCorners;
import dev.pneumono.client.vulkan.CornerKernel;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.ByteBuffer;

/** If anyone else than the graphics card needs the corners, for example to sort them, they are written after all. */
@Mixin(ByteBufferBuilder.Result.class)
abstract class BufferResultMixin implements CornerKernel.Result {
	@Unique private CardCorners.Mesh pneumono$mesh;

	@Shadow
	public abstract ByteBuffer byteBuffer();

	@Inject(method = "byteBuffer", at = @At("HEAD"))
	private void pneumono$read(CallbackInfoReturnable<ByteBuffer> info) {
		if (pneumono$mesh != null && !CornerKernel.draws(pneumono$mesh)) pneumono$write();
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void pneumono$close(CallbackInfo info) {
		if (pneumono$mesh != null) pneumono$mesh.holder(null);
		pneumono$mesh = null;
	}

	@Override
	public CardCorners.Mesh pneumono$onCard() {
		return pneumono$mesh;
	}

	@Override
	public void pneumono$onCard(CardCorners.Mesh mesh) {
		pneumono$mesh = mesh;
		mesh.holder(this);
	}

	@Override
	public void pneumono$write() {
		CardCorners.Mesh mesh = pneumono$mesh;
		pneumono$mesh = null;
		mesh.holder(null);
		try {
			mesh.write(MemoryUtil.memAddress(byteBuffer()));
		} catch (IllegalStateException e) {
			// The memory was given back, so nobody else can read it either
		}
	}
}
