package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pneumono.client.Modules;
import dev.pneumono.client.early.EarlyServer;
import dev.pneumono.client.early.QuickJoin;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Unique private final QuickJoin pneumono$join = new QuickJoin();

	@Shadow protected abstract boolean pollTask();

	@Inject(method = "runServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;buildServerStatus()Lnet/minecraft/network/protocol/status/ServerStatus;"))
	private void pneumono$worldLoaded(CallbackInfo info) {
		if ((Object) this instanceof IntegratedServer server && Modules.FAST_WORLD_LOAD.on()) pneumono$join.worldLoaded(server);
	}

	@Inject(method = "waitUntilNextTick", at = @At("HEAD"), cancellable = true)
	private void pneumono$letPlayerIn(CallbackInfo info) {
		if ((Object) this instanceof IntegratedServer server && Modules.FAST_WORLD_LOAD.on() && pneumono$join.letPlayerIn(server, this::pollTask)) info.cancel();
	}

	/** Looking for a spawn point can take seconds. A world nobody wants anymore stops doing that, and this keeps the game from treating it as a crash. */
	@WrapOperation(method = "createLevels", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;setInitialSpawn(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/storage/ServerLevelData;ZZLnet/minecraft/server/level/progress/LevelLoadListener;)V"))
	private void pneumono$canStop(ServerLevel level, ServerLevelData data, boolean bonusChest, boolean debug, LevelLoadListener progress, Operation<Void> original) {
		try {
			original.call(level, data, bonusChest, debug, progress);
		} catch (EarlyServer.Unwanted unwanted) {
			// The server stops at its first tick.
		}
	}
}
