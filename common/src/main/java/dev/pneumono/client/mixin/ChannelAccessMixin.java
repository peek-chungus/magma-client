package dev.pneumono.client.mixin;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.audio.Library;
import dev.pneumono.client.Modules;
import net.minecraft.client.sounds.ChannelAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * For every sound, the game asks its sound thread for a free channel, and the picture stops until the answer is there. That thread
 * may be asleep, or busy with the next second of music. Here the sound gets its handle right away and the channel follows. Nothing
 * can come before it, because everything that uses a handle runs on the sound thread too, one after the other.
 */
@Mixin(ChannelAccess.class)
abstract class ChannelAccessMixin {
	@Shadow @Final private Set<ChannelAccess.ChannelHandle> channels;
	@Shadow @Final Library library;
	@Shadow @Final Executor executor;

	/** Not for music and other long sounds: they are rare, and with all channels taken, what they read from would stay open. */
	@Inject(method = "createHandle", at = @At("HEAD"), cancellable = true)
	private void pneumono$dontWait(Library.Pool pool, CallbackInfoReturnable<CompletableFuture<ChannelAccess.ChannelHandle>> info) {
		if (pool != Library.Pool.STATIC || !Modules.FEWER_FREEZES.on()) return;
		ChannelAccess.ChannelHandle handle = ((ChannelAccess) (Object) this).new ChannelHandle(null);
		executor.execute(() -> {
			Channel channel = library.acquireChannel(pool);
			((ChannelHandleAccess) handle).pneumono$setChannel(channel);
			if (channel != null) channels.add(handle);
			// There are about 250. If all of them are taken, the sound is left out, as in the normal game.
			else ((ChannelHandleAccess) handle).pneumono$setStopped(true);
		});
		info.setReturnValue(CompletableFuture.completedFuture(handle));
	}
}
