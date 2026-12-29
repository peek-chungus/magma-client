package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pneumono.client.KeptHud;
import dev.pneumono.client.OtherHuds;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

/** Keeps what the game drew for the last HUD and draws it again, see {@link KeptHud}. */
@Mixin(GuiRenderer.class)
abstract class KeptHudDrawMixin implements KeptHud.Drawer {
	@Shadow @Final GuiRenderState renderState;
	@Shadow @Final private List<?> draws;
	@Shadow @Final private Map<VertexFormat, MappableRingBuffer> vertexBuffers;
	@Shadow @Final private MultiBufferSource.BufferSource bufferSource;
	@Shadow private int firstDrawIndexAfterBlur;
	/** Whether to keep what is being drawn, and whether something is kept. */
	@Unique private boolean pneumono$keep, pneumono$kept;

	@Shadow
	protected abstract void draw(GpuBufferSlice fog);

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void pneumono$start(GpuBufferSlice fog, CallbackInfo info) {
		KeptHud.Step step = KeptHud.take(this);
		if (step == KeptHud.Step.AGAIN) {
			bufferSource.endBatch();
			draw(fog);
			if (((HudStateAccessor) renderState).pneumono$last() == null) {
				renderState.reset();
				info.cancel();
				return;
			}
			// Another mod adds something after the game's HUD. This once it is drawn on top.
			OtherHuds.foundLate();
		}
		pneumono$keep = step == KeptHud.Step.KEEP;
		if (!pneumono$kept) return;
		// The game does this right after drawing. The graphics card may have used the memory until just now, though.
		pneumono$kept = false;
		for (MappableRingBuffer buffer : vertexBuffers.values()) buffer.rotate();
		draws.clear();
	}

	/** Something blurry is only behind menus. Then the second half would be drawn like the first. */
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;draw(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
	private void pneumono$onlyPlain(GpuBufferSlice fog, CallbackInfo info) {
		pneumono$keep &= firstDrawIndexAfterBlur >= draws.size();
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MappableRingBuffer;rotate()V"))
	private void pneumono$keepMemory(MappableRingBuffer buffer, Operation<Void> rotate) {
		if (!pneumono$keep) rotate.call(buffer);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/List;clear()V", ordinal = 0))
	private void pneumono$keepDraws(List<?> list, Operation<Void> clear) {
		if (pneumono$keep) {
			pneumono$kept = true;
			KeptHud.kept();
		} else {
			clear.call(list);
		}
	}

	@Override
	public boolean pneumono$usable() {
		if (!pneumono$kept) return false;
		for (int i = 0; i < draws.size(); i++) {
			TextureSetup textures = ((HudDrawAccessor) draws.get(i)).pneumono$textures();
			if (pneumono$gone(textures.texure0()) || pneumono$gone(textures.texure1()) || pneumono$gone(textures.texure2())) return false;
		}
		return true;
	}

	@Unique
	private static boolean pneumono$gone(GpuTextureView texture) {
		return texture != null && texture.isClosed();
	}
}
