package dev.pneumono.client.mixin;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.ReloadStep;
import dev.pneumono.client.platform.Game;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.PackReloadConfig;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Many servers send their resource pack again with every move from one of their worlds to another. The game then loads all of its
 * resources anew, also when it is the same pack: seconds of waiting, and a freeze right before the new world opens. Here the pack
 * that is in use just stays. The server still gets the same answers in the same order: accepted, downloaded, loaded. Some servers
 * kick players whose "loaded" comes at once, because that is what cheats do that only claim to have the pack. So it comes as late
 * as from the fastest normal game, whose loading screen stays for a second at least.
 */
@Mixin(DownloadedPackSource.class)
abstract class DownloadedPackSourceMixin {
	/** That second, and a bit for the frames before and after it. */
	@Unique private static final int pneumono$LOADING_MS = 1100;
	@Shadow private PackSource packType;
	/** The files that were opened last, and the names they got. The game makes up a new name each time it opens one. */
	@Unique private List<PackReloadConfig.IdAndPath> pneumono$files = List.of();
	@Unique private Set<String> pneumono$names = Set.of();

	@Inject(method = "loadRequestedPacks", at = @At("RETURN"))
	private void pneumono$opened(List<PackReloadConfig.IdAndPath> files, CallbackInfoReturnable<List<Pack>> info) {
		List<Pack> packs = info.getReturnValue();
		pneumono$files = packs == null ? List.of() : List.copyOf(files);
		pneumono$names = packs == null ? Set.of() : packs.stream().map(Pack::getId).collect(Collectors.toSet());
	}

	/** The file's path has its checksum in it, so the same path means the same content. A world's own pack is different there. */
	@Inject(method = "startReload", at = @At("HEAD"), cancellable = true)
	private void pneumono$keepSame(PackReloadConfig.Callbacks request, CallbackInfo info) {
		if (!Modules.FEWER_FREEZES.on() || packType != PackSource.SERVER || pneumono$files.isEmpty() || Game.loading()) return;
		if (!request.packsToLoad().equals(pneumono$files)) return;
		Set<String> inUse = Minecraft.getInstance().getResourceManager().listPacks().map(PackResources::packId).collect(Collectors.toSet());
		if (!inUse.containsAll(pneumono$names)) return;
		PneumonoClient.LOGGER.info("The server sent the same resource pack again, so it stays as it is");
		info.cancel();
		// Until then the game takes the request for unfinished, as if it were loading. What the server asks for meanwhile has to wait.
		CompletableFuture.delayedExecutor(pneumono$LOADING_MS, TimeUnit.MILLISECONDS, ReloadStep.on(Minecraft.getInstance())).execute(request::onSuccess);
	}
}
