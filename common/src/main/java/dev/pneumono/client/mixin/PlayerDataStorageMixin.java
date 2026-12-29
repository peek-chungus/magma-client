package dev.pneumono.client.mixin;

import dev.pneumono.client.early.EarlyFolder;
import dev.pneumono.client.early.KeepsWorldFolder;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.nio.file.Path;
import java.util.function.UnaryOperator;

@Mixin(PlayerDataStorage.class)
abstract class PlayerDataStorageMixin implements KeepsWorldFolder {
	@Shadow @Final @Mutable private File playerDir;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void pneumono$track(CallbackInfo info) {
		EarlyFolder.track(this, playerDir.toPath());
	}

	@Override
	public void pneumono$worldMoved(UnaryOperator<Path> newPath) {
		playerDir = newPath.apply(playerDir.toPath()).toFile();
		playerDir.mkdirs();
	}
}
