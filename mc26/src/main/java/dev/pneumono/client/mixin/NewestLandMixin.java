package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.NewestLand;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fixes blocks that keep their old look in 26.4.1 without Sodium. When a part of the land changes twice in a short time, two drawings of
 * it can get ready for the same frame. The game shows them one after the other, but in no order, so the older one could win and stay
 * there until something close by changed again. A drawing without any blocks in it doesn't even wait for the frame, so there the older one
 * always won: a block was gone, but still there to see.
 */
@Mixin(RenderSection.class)
abstract class NewestLandMixin implements NewestLand {
	/** When the drawing on screen was asked for. */
	@Unique private long pneumono$asked;

	@WrapOperation(method = "checkSectionMesh", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;setSectionMesh(Lnet/minecraft/client/renderer/chunk/SectionMesh;)Lnet/minecraft/client/renderer/chunk/SectionMesh;"), require = 0)
	private SectionMesh pneumono$showNewest(RenderSection section, SectionMesh drawing, Operation<SectionMesh> show) {
		return pneumono$show(drawing, drawing.getCompileTaskStartTime(), show);
	}

	@Override
	public SectionMesh pneumono$show(SectionMesh drawing, long asked, Operation<SectionMesh> show) {
		synchronized (this) {
			if (asked < pneumono$asked && !PneumonoClient.BASELINE) return drawing;
			pneumono$asked = asked;
			return show.call(this, drawing);
		}
	}

	/** The player moved on, and this is now a part of the land somewhere else. What was asked for before doesn't belong here any more. */
	@Inject(method = "reset", at = @At("HEAD"), require = 0)
	private void pneumono$forget(CallbackInfo info) {
		synchronized (this) {
			pneumono$asked = Util.getNanos();
		}
	}
}
