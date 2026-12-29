package dev.pneumono.test;

import dev.pneumono.client.platform.Game;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Resource packs with one changed shader, as servers send them. */
final class Packs {
	private Packs() {}

	/** The game's own shader. */
	static String read(ClientGameTestContext context, String shader) {
		return context.computeOnClient(mc -> {
			try (Reader in = mc.getResourceManager().getResourceOrThrow(Identifier.withDefaultNamespace(shader)).openAsReader()) {
				StringWriter out = new StringWriter();
				in.transferTo(out);
				return out.toString();
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}

	static void write(String name, String shader, String text) {
		Path pack = FabricLoader.getInstance().getGameDir().resolve("resourcepacks").resolve(name);
		try {
			Path file = pack.resolve("assets/minecraft").resolve(shader);
			Files.createDirectories(file.getParent());
			Files.writeString(file, text);
			Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"description\":\"test\",\"min_format\":1,\"max_format\":9999,\"pack_format\":75,\"supported_formats\":[1,9999]}}");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Uses this pack and no other one of ours, and waits until the loading screen is gone. */
	static void use(ClientGameTestContext context, String name) {
		CompletableFuture<Void> done = context.computeOnClient(mc -> {
			var packs = mc.getResourcePackRepository();
			packs.reload();
			List<String> selected = new ArrayList<>(packs.getSelectedIds());
			selected.removeIf(id -> id.startsWith("file/pneumono-"));
			if (name != null) selected.add("file/" + name);
			packs.setSelected(selected);
			if (name != null && !packs.getSelectedIds().contains("file/" + name)) throw new AssertionError("the game does not take the pack " + name);
			return mc.reloadResourcePacks();
		});
		context.waitFor(mc -> done.isDone() && !Game.loading(), 1200);
	}
}
