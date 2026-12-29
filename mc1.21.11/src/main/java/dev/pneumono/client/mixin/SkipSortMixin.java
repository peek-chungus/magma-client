package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PackShaders;
import dev.pneumono.client.platform.MobBoxes;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game sorts all faces of items and players by distance in every frame. That only matters for things you can see through, and almost
 * none of them are. The newest Minecraft no longer does it for items either. A pack with its own shaders could make anything see-through.
 */
@Mixin(MultiBufferSource.BufferSource.class)
abstract class SkipSortMixin {
	@ModifyExpressionValue(method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/rendertype/RenderType;sortOnUpload()Z"), require = 0)
	private boolean pneumono$needed(boolean sort, @Local(argsOnly = true) BufferBuilder corners) {
		return sort && (!Modules.FAST_DRAWING.on() || PackShaders.replaced() || ((MobBoxes.Room) corners).pneumono$seeThrough());
	}
}
