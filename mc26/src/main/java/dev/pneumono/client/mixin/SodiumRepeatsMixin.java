package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.pneumono.client.Modules;
import dev.pneumono.client.TickCache;
import dev.pneumono.client.platform.SodiumView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Things that Sodium 0.9.4 does for every single frame, although nothing changes that often. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
abstract class SodiumRepeatsMixin {
	@Unique private static final long pneumono$PAUSE = 250_000_000;

	@Unique private Object pneumono$marked;
	@Unique private int pneumono$markedIn;
	@Unique private long pneumono$cleaned;

	/** Marks the animated textures in view. The game looks for these marks only once per tick. */
	@WrapMethod(method = "tickVisibleRenders()V", require = 0)
	private void pneumono$markOnce(Operation<Void> mark) {
		Object lists = SodiumView.lists(this);
		if (lists != null && lists == pneumono$marked && TickCache.tick == pneumono$markedIn && Modules.FAST_DRAWING.on()) return;
		pneumono$marked = lists;
		pneumono$markedIn = TickCache.tick;
		mark.call();
	}

	/** Throws away copies of blocks that nothing has used for five seconds. */
	@WrapWithCondition(method = "cleanupAndFlip", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/world/cloned/ClonedChunkSectionCache;cleanup()V"), require = 0)
	private boolean pneumono$cleanAtTimes(@Coerce Object copies) {
		long now = System.nanoTime();
		if (now - pneumono$cleaned < pneumono$PAUSE && Modules.FAST_DRAWING.on()) return false;
		pneumono$cleaned = now;
		return true;
	}
}
