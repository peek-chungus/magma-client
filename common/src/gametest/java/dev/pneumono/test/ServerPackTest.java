package dev.pneumono.test;

import com.sun.net.httpserver.HttpServer;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.Game;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.ServerPackManager;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A server that sends the same resource pack again has to hear the same as from the normal game, and its pack has to be in use. */
public final class ServerPackTest implements FabricClientGameTest {
	private static final String[] FILES = {"texts/pneumono_one.txt", "texts/pneumono_two.txt"};
	private static final List<String> HEARD = new CopyOnWriteArrayList<>();

	private record ServerPack(UUID id, String url, String checksum) {
		void send(DownloadedPackSource packs, boolean checked) {
			try {
				packs.pushPack(id, URI.create(url).toURL(), checked ? checksum : null);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
	}

	/** What the server heard in a step, what the game then found in the packs, and whether it loaded its resources for that. */
	private record Step(List<String> heard, List<String> found, boolean loaded) {
	}

	public static void heard(UUID pack, ServerboundResourcePackPacket.Action answer) {
		HEARD.add(pack.getMostSignificantBits() + " " + answer);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		HttpServer web;
		try {
			web = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		web.start();
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			Modules.FEWER_FREEZES.enabled.set(false);
			List<Step> normal = play(context, web);
			Modules.FEWER_FREEZES.enabled.reset();
			List<Step> ours = play(context, web);
			for (int i = 0; i < normal.size(); i++) {
				check(normal.get(i).loaded, "the normal game did not load its resources in step " + i + ": " + normal.get(i));
				check(ours.get(i).heard.equals(normal.get(i).heard), "in step " + i + " the server heard " + ours.get(i).heard + " and not " + normal.get(i).heard);
				check(ours.get(i).found.equals(normal.get(i).found), "after step " + i + " the packs have " + ours.get(i).found + " and not " + normal.get(i).found);
			}
			List<Integer> kept = new ArrayList<>();
			for (int i = 0; i < ours.size(); i++) if (!ours.get(i).loaded) kept.add(i);
			check(kept.equals(List.of(1, 2, 4, 5)), "the packs stayed as they were in steps " + kept + ": " + ours);
		} finally {
			web.stop(0);
		}
	}

	private static List<Step> play(ClientGameTestContext context, HttpServer web) {
		ServerPack first = pack(web, 1, "first");
		ServerPack changed = pack(web, 1, "changed");
		ServerPack second = pack(web, 2, "second");
		ServerPack broken = pack(web, 3, null);
		context.runOnClient(mc -> mc.getDownloadedPackSource().configureForServerControl(mc.getConnection().getConnection(), ServerPackManager.PackPromptStatus.ALLOWED));
		List<Step> steps = new ArrayList<>();
		steps.add(step(context, 1, packs -> first.send(packs, true)));
		steps.add(step(context, 1, packs -> first.send(packs, true)));
		// The usual way for a plugin to send a pack: away with all, then this one. Without a checksum it is downloaded again.
		steps.add(step(context, 1, packs -> {
			packs.popAll();
			first.send(packs, false);
		}));
		steps.add(step(context, 2, packs -> {
			changed.send(packs, true);
			second.send(packs, true);
		}));
		steps.add(step(context, 2, packs -> {
			changed.send(packs, true);
			second.send(packs, true);
		}));
		// The second one is on top already
		steps.add(step(context, 1, packs -> second.send(packs, true)));
		// This puts it on top
		steps.add(step(context, 1, packs -> changed.send(packs, true)));
		steps.add(step(context, 1, packs -> broken.send(packs, true)));
		steps.add(step(context, 0, DownloadedPackSource::popAll));
		context.runOnClient(mc -> mc.getDownloadedPackSource().configureForLocalWorld());
		return steps;
	}

	private static Step step(ClientGameTestContext context, int sent, Consumer<DownloadedPackSource> what) {
		int loads = context.computeOnClient(ServerPackTest::loads);
		HEARD.clear();
		context.runOnClient(mc -> what.accept(mc.getDownloadedPackSource()));
		context.waitFor(mc -> !Game.loading() && (sent == 0 ? loads(mc) > loads : HEARD.stream().filter(answer -> answer.endsWith("SUCCESSFULLY_LOADED") || answer.contains("FAILED")).count() >= sent), 1200);
		context.waitTicks(5);
		return context.computeOnClient(mc -> {
			Step step = new Step(List.copyOf(HEARD), read(mc), loads(mc) > loads);
			PneumonoClient.LOGGER.info("Server pack test: {}", step);
			return step;
		});
	}

	private static List<String> read(Minecraft minecraft) {
		List<String> found = new ArrayList<>();
		for (String file : FILES) {
			minecraft.getResourceManager().getResource(Identifier.withDefaultNamespace(file)).ifPresent(resource -> {
				try (Reader in = resource.openAsReader()) {
					StringWriter out = new StringWriter();
					in.transferTo(out);
					found.add(out.toString());
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			});
		}
		return found;
	}

	/** How often the game has loaded its resources so far. */
	private static int loads(Minecraft minecraft) {
		try {
			Field tracker = Minecraft.class.getDeclaredField("reloadStateTracker");
			tracker.setAccessible(true);
			Object state = tracker.get(minecraft);
			Field count = state.getClass().getDeclaredField("reloadCount");
			count.setAccessible(true);
			return count.getInt(state);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** Without text, it is a file that is no resource pack. */
	private static ServerPack pack(HttpServer web, int number, String text) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			if (text != null) write(zip, "pack.mcmeta", "{\"pack\":{\"description\":\"test\",\"min_format\":1,\"max_format\":9999,\"pack_format\":75,\"supported_formats\":[1,9999]}}");
			// Both files are in all of them, so it matters which one is on top
			for (String file : FILES) write(zip, "assets/minecraft/" + file, text + " " + file);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		byte[] content = out.toByteArray();
		String path = "/" + number + "-" + text + ".zip";
		try {
			web.removeContext(path);
		} catch (IllegalArgumentException e) {
			// Not there yet
		}
		web.createContext(path, request -> {
			request.sendResponseHeaders(200, content.length);
			request.getResponseBody().write(content);
			request.close();
		});
		try {
			String checksum = HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-1").digest(content));
			return new ServerPack(new UUID(number, 0), "http://127.0.0.1:" + web.getAddress().getPort() + path, checksum);
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new AssertionError(e);
		}
	}

	private static void write(ZipOutputStream zip, String name, String text) throws IOException {
		// The same time in each, or the same pack would have another checksum the next time
		ZipEntry entry = new ZipEntry(name);
		entry.setTime(0);
		zip.putNextEntry(entry);
		zip.write(text.getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
