package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.PneumonoClient;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.server.level.ChunkTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Decides which chunks a world of one's own keeps loaded around the player. Minecraft 26 gets this right without us. */
@Mixin(targets = "net.minecraft.server.level.DistanceManager$PlayerTicketTracker")
abstract class PlayerTicketTrackerMixin extends ChunkTracker {
	/** How far away the player was from each chunk when the game last looked. Those that are out of reach are not in here. */
	@Unique private final Long2IntMap pneumono$lastTime = new Long2IntOpenHashMap();

	private PlayerTicketTrackerMixin(int levels, int width, int height) {
		super(levels, width, height);
	}

	/**
	 * A player who went into the next chunk and right back could miss a row of land at the edge of the view, until they moved on. The
	 * game compares with what its background threads have worked off so far. While those are busy, it looked as if nothing had changed.
	 */
	@WrapOperation(method = "runAllUpdates", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/Long2IntMap;get(J)I"), require = 0)
	private int pneumono$lastTime(Long2IntMap workedOff, long chunk, Operation<Integer> get) {
		if (PneumonoClient.BASELINE) return get.call(workedOff, chunk);
		int now = getLevel(chunk), outOfReach = workedOff.defaultReturnValue();
		int before = pneumono$lastTime.getOrDefault(chunk, outOfReach);
		if (now < outOfReach) pneumono$lastTime.put(chunk, now);
		else pneumono$lastTime.remove(chunk);
		return before;
	}
}
