package dev.pneumono.test.version;

import net.fabricmc.fabric.impl.client.gametest.context.ClientGameTestContextImpl;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.apache.commons.lang3.function.FailableFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Beryl takes screenshots of a picture that was on the screen a few frames ago, so a test would see the menu it just closed. Right after
 * the window changed size there is no picture at all, and that must not crash the game.
 */
@Mixin(value = ClientGameTestContextImpl.class, remap = false)
abstract class BerylScreenshotMixin {
	@Shadow
	public abstract void waitTicks(int ticks);

	@Shadow
	public abstract <T, E extends Throwable> T computeOnClient(FailableFunction<Minecraft, T, E> function) throws E;

	@Inject(method = "doTakeScreenshot", at = @At("HEAD"))
	private void pneumono$waitForNewPictures(CallbackInfoReturnable<Object> info) {
		if (!FabricLoader.getInstance().isModLoaded("beryl")) return;
		computeOnClient(BerylScreenshotMixin::pneumono$hasPicture);
		waitTicks(5);
		for (int i = 0; i < 100 && !computeOnClient(BerylScreenshotMixin::pneumono$hasPicture); i++) waitTicks(1);
	}

	@Unique
	private static boolean pneumono$hasPicture(Minecraft mc) {
		boolean[] taken = {false};
		Screenshot.takeScreenshot(mc.getMainRenderTarget(), picture -> {
			picture.close();
			taken[0] = true;
		});
		return taken[0];
	}
}
