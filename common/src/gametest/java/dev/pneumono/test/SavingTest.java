package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.SecondCopy;
import dev.pneumono.client.gui.MenuScreen;
import dev.pneumono.client.platform.Game;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.player.ChatVisiblity;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** What the player changes is saved even if the game crashes a moment later, and the client says so when something is wrong. */
public final class SavingTest implements FabricClientGameTest {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("pneumono.json");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		context.runOnClient(Overlay::clearPopups);
		try {
			openMenu(context);
			readOnly(context);
			hiddenChat(context);
			secondCopy(context);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} finally {
			Modules.ZOOM.factor.reset();
			context.setScreen(() -> null);
			context.runOnClient(Overlay::clearPopups);
		}
	}

	private static void openMenu(ClientGameTestContext context) throws IOException {
		context.setScreen(() -> new MenuScreen(null));
		Modules.ZOOM.factor.set(7.5);
		context.waitTicks(45);
		check(saved().contains("7.5"), "a change in the open menu is not saved after two seconds: " + saved());
		var before = Files.getLastModifiedTime(FILE);
		context.waitTicks(45);
		check(Files.getLastModifiedTime(FILE).equals(before), "the open menu writes the same settings again and again");
		Modules.ZOOM.factor.reset();
		context.waitTicks(45);
		check(!saved().contains("7.5"), "going back to the default is not saved in the open menu");
	}

	/** Nothing can take the place of a folder that is not empty. The user of a test machine may write into every read-only one. */
	private static void readOnly(ClientGameTestContext context) throws IOException {
		Path aside = FILE.resolveSibling("aside.json");
		Files.move(FILE, aside, StandardCopyOption.REPLACE_EXISTING);
		Files.createDirectory(FILE);
		Files.createFile(FILE.resolve("full"));
		try {
			Modules.ZOOM.factor.set(6.5);
			context.waitTicks(45);
			String note = context.computeOnClient(Overlay::note);
			check(note.startsWith("Settings not saved: "), "the settings can't be saved, but the client says \"" + note + "\"");
			context.takeScreenshot("saving-not-possible");
			context.runOnClient(Overlay::clearPopups);
			Modules.ZOOM.factor.set(5.5);
			context.waitTicks(65);
			check(context.computeOnClient(Overlay::note).isEmpty(), "the client says it again and again");
		} finally {
			Files.delete(FILE.resolve("full"));
			Files.delete(FILE);
			Files.move(aside, FILE);
		}
		context.runOnClient(mc -> Game.screen().onClose());
		context.waitTicks(5);
		check(saved().contains("5.5"), "closing the menu does not save the settings once that is possible again");
	}

	/** On 1.21.11, the game's setting for that hides everything in the chat. */
	private static void hiddenChat(ClientGameTestContext context) {
		boolean hides = PneumonoClient.MINECRAFT.contains("1.21.11");
		ChatVisiblity before = context.computeOnClient(mc -> mc.options.chatVisibility().get());
		try {
			for (ChatVisiblity shown : ChatVisiblity.values()) {
				context.runOnClient(mc -> {
					Overlay.clearPopups(mc);
					mc.options.chatVisibility().set(shown);
					Game.showMessage("The benchmark is saved");
				});
				context.waitTicks(3);
				boolean noted = context.computeOnClient(Overlay::note).contains("The benchmark is saved");
				check(noted == (hides && shown == ChatVisiblity.HIDDEN), "with the chat set to " + shown + " there is " + (noted ? "a" : "no") + " note of the client");
			}
		} finally {
			context.runOnClient(mc -> mc.options.chatVisibility().set(before));
		}
	}

	/** Fabric runs one of two mods with the same version without a word. */
	private static void secondCopy(ClientGameTestContext context) throws IOException {
		context.runOnClient(Overlay::clearPopups);
		Path mods = Files.createTempDirectory("mods");
		Path running = jar(mods, "pneumono-1.0.jar", "pneumono", "1.0");
		jar(mods, "pneumono-old.jar", "pneumono", "0.9");
		jar(mods, "pneumono-addon.jar", "addon", "1.0");
		jar(mods, "sodium.jar", "sodium", "1.0");
		Files.writeString(mods.resolve("pneumono-half.jar"), "half of a download");
		Files.createDirectory(mods.resolve("pneumono-folder.jar"));
		check(SecondCopy.others(running, "1.0").isEmpty(), "found a second copy that is none: " + SecondCopy.others(running, "1.0"));
		jar(mods, "pneumono-1.0 (1).jar", "pneumono", "1.0");
		check(SecondCopy.others(running, "1.0").equals(List.of("pneumono-1.0 (1).jar")), "found " + SecondCopy.others(running, "1.0") + " and not the second copy");
		context.runOnClient(mc -> SecondCopy.warn(running, SecondCopy.others(running, "1.0")));
		context.waitTicks(10);
		context.takeScreenshot("saving-second-copy");
		String note = context.computeOnClient(Overlay::note);
		check(note.contains("pneumono-1.0 (1).jar"), "the note about a second copy says \"" + note + "\"");
	}

	private static Path jar(Path folder, String name, String id, String version) throws IOException {
		Path jar = folder.resolve(name);
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
			out.putNextEntry(new ZipEntry("fabric.mod.json"));
			out.write(("{\"schemaVersion\": 1, \"id\": \"" + id + "\", \"version\": \"" + version + "\"}").getBytes(StandardCharsets.UTF_8));
		}
		return jar;
	}

	private static String saved() throws IOException {
		return Files.exists(FILE) ? Files.readString(FILE) : "";
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
