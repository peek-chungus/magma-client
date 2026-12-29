package dev.pneumono.test.version;

import com.google.common.collect.ConcurrentHashMultiset;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.test.PacketSenders;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import net.fabricmc.fabric.impl.client.gametest.threading.NetworkSynchronizer;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The test framework counts packets on their way, takes a lock, and then waits up to 10 seconds for a signal. Two things
 * made tests fail at random with "Network synchronizer in invalid state":
 * a packet that arrived just before the lock was taken sent its signal to nobody, so this looks once more while holding
 * the lock, when no signal can be missed. And a packet that was sent while a world was closing never arrives, so this
 * stops waiting for it once its connection is closed.
 */
@Mixin(value = NetworkSynchronizer.class, remap = false)
abstract class LostSignalMixin {
	@Shadow @Final public static NetworkSynchronizer CLIENTBOUND;
	@Shadow @Final private AtomicInteger inFlightPackets;
	@Shadow @Final private ConcurrentHashMultiset<?> mainThreadPacketHandlers;

	@WrapOperation(method = "waitForPacketHandlers", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/locks/Condition;await(JLjava/util/concurrent/TimeUnit;)Z"))
	private boolean pneumono$lookAgain(Condition condition, long time, TimeUnit unit, Operation<Boolean> original) {
		PacketFlow direction = (Object) this == CLIENTBOUND ? PacketFlow.CLIENTBOUND : PacketFlow.SERVERBOUND;
		long end = System.nanoTime() + unit.toNanos(time);
		while (inFlightPackets.get() > 0 && mainThreadPacketHandlers.isEmpty()) {
			// A closed connection hands over nothing any more. The extra time is for a packet that is being read right now.
			boolean closed = PacketSenders.closed(direction);
			if (original.call(condition, 200L, TimeUnit.MILLISECONDS)) return true;
			if (closed) inFlightPackets.set(0);
			else if (System.nanoTime() > end) return false;
		}
		return true;
	}
}
