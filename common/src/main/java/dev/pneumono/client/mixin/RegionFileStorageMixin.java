package dev.pneumono.client.mixin;

import dev.pneumono.client.early.EarlyFolder;
import dev.pneumono.client.early.KeepsWorldFolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.function.UnaryOperator;

/** Until the player presses Create, a world that is made early has no chunk files: there is nothing to read and nothing is written. */
@Mixin(RegionFileStorage.class)
abstract class RegionFileStorageMixin implements KeepsWorldFolder {
	@Shadow @Final @Mutable private Path folder;
	/** Set while the world is still being made early. Chunk files are read and written on other threads. */
	@Unique private volatile EarlyFolder pneumono$early;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void pneumono$track(CallbackInfo info) {
		pneumono$early = EarlyFolder.track(this, folder);
	}

	@Override
	public void pneumono$worldMoved(UnaryOperator<Path> newPath) {
		folder = newPath.apply(folder);
		pneumono$early = null;
	}

	@Inject(method = "read", at = @At("HEAD"), cancellable = true)
	private void pneumono$nothingToRead(CallbackInfoReturnable<CompoundTag> info) {
		if (pneumono$early != null) info.setReturnValue(null);
	}

	@Inject(method = "scanChunk", at = @At("HEAD"), cancellable = true)
	private void pneumono$nothingToScan(CallbackInfo info) {
		if (pneumono$early != null) info.cancel();
	}

	@Inject(method = "write", at = @At("HEAD"), cancellable = true)
	private void pneumono$notYet(CallbackInfo info) {
		EarlyFolder early = pneumono$early;
		if (early == null) return;
		early.touch();
		info.cancel();
	}

	/** Other mods can come here directly. */
	@Inject(method = "getRegionFile", at = @At("HEAD"))
	private void pneumono$openedAnyway(CallbackInfoReturnable<RegionFile> info) {
		EarlyFolder early = pneumono$early;
		if (early != null) early.touch();
	}
}
