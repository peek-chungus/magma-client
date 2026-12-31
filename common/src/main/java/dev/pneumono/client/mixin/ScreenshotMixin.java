package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.pneumono.client.Modules;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;

import java.io.File;
import java.util.function.Consumer;

/** Only the key for screenshots uses this method. Pictures for world icons, panoramas and tests are taken with others. */
@Mixin(Screenshot.class)
abstract class ScreenshotMixin {
	@WrapMethod(method = "grab(Ljava/io/File;Lcom/mojang/blaze3d/pipeline/RenderTarget;Ljava/util/function/Consumer;)V")
	private static void pneumono$popup(File folder, RenderTarget target, Consumer<Component> say, Operation<Void> grab) {
		Modules.SCREENSHOTS.take(say, message -> grab.call(folder, target, message));
	}
}
