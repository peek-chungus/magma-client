package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.SodiumView;
import dev.pneumono.core.KeptView;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sodium 0.9.4 searches the world for three lists at once: one for exactly where your eyes are, one for anywhere in the same part of the
 * world, and one for the parts around it. The first is shorter, but only good until you move. So it is not used together with a wider view,
 * see {@link SodiumSearchMixin}.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
abstract class SodiumExactListMixin {
	/**
	 * The frame since which the player stands still, and lists from older searches are no good. Later than any search means that all exact lists
	 * are thrown away. Sodium counts one frame too low: when you stop, it can keep the list for where you looked one frame before that, and
	 * something at the edge of the screen is missing until you move again.
	 */
	@ModifyExpressionValue(method = "consumeCullTaskResults", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;cameraStableSince:I"), require = 0)
	private int pneumono$neverStill(int frame) {
		SodiumView.hooks |= SodiumView.SKIPS_EXACT;
		return SodiumView.wide ? Integer.MAX_VALUE : PneumonoClient.BASELINE ? frame : frame + 1;
	}

	/** Without an exact list, Sodium would search again and again. */
	@ModifyExpressionValue(method = "prepareRenderTrees", at = @At(value = "INVOKE", target = "Ljava/util/Map;containsKey(Ljava/lang/Object;)Z"), require = 0)
	private boolean pneumono$enough(boolean has) {
		SodiumView.hooks |= SodiumView.SKIPS_SEARCH;
		return has || SodiumView.wide && SodiumView.started;
	}

	/** Until the next list, places at the edge of the fog can come closer by as much as you move. */
	@ModifyExpressionValue(method = "readRenderListFromTree", at = @At(value = "INVOKE",
			target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager;getSearchDistance(Lnet/caffeinemc/mods/sodium/client/util/FogParameters;)F"), require = 0)
	private float pneumono$further(float distance) {
		return SodiumView.wide ? distance + KeptView.MOVE : distance;
	}

	@Inject(method = "scheduleAsyncWork", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/async/CullTask;submitTo(Ljava/util/concurrent/ExecutorService;)V"), require = 0)
	private void pneumono$started(CallbackInfo info) {
		SodiumView.hooks |= SodiumView.SEES_SEARCH;
		SodiumView.started = true;
	}
}
