package dev.pneumono.client.mixin;

import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.early.EarlyFolder;
import dev.pneumono.client.early.KeepsWorldFolder;
import net.minecraft.util.FileUtil;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.UnaryOperator;

@Mixin(DimensionDataStorage.class)
abstract class DimensionDataStorageMixin implements KeepsWorldFolder {
	@Shadow @Final @Mutable private Path dataFolder;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void pneumono$track(CallbackInfo info) {
		EarlyFolder.track(this, dataFolder);
	}

	@Override
	public void pneumono$worldMoved(UnaryOperator<Path> newPath) {
		dataFolder = newPath.apply(dataFolder);
		try {
			// The game only makes this folder when the world starts.
			FileUtil.createDirectoriesSafe(dataFolder);
		} catch (IOException e) {
			PneumonoClient.LOGGER.error("Could not make {}", dataFolder, e);
		}
	}
}
