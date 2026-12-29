package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.early.EarlyWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.WorldStem;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Function;

@Mixin(Minecraft.class)
abstract class WorldStartMixin {
	@Inject(method = "doWorldLoad", at = @At("HEAD"))
	private void pneumono$onlyOneServer(CallbackInfo info) {
		EarlyWorld.startingServer();
	}

	@WrapOperation(method = "doWorldLoad", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;spin(Ljava/util/function/Function;)Lnet/minecraft/server/MinecraftServer;"))
	private MinecraftServer pneumono$useEarlyWorld(Function<Thread, MinecraftServer> make, Operation<MinecraftServer> original,
			@Local(argsOnly = true) LevelStorageSource.LevelStorageAccess folder, @Local(argsOnly = true) WorldStem world, @Local LevelLoadListener progress) {
		MinecraftServer early = EarlyWorld.takeOver(folder, world, progress);
		return early != null ? early : original.call(make);
	}
}
