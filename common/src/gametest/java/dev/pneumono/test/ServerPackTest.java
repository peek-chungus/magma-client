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
import net.minecraft.util.thread.BlockableEventLoop;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A server that sends the same resource pack again has to hear the same as from the normal game, and its pack has to be in use. */
public final class ServerPackTest implements FabricClientGameTest {
	private static final String[] FILES = {"texts/pneumono_one.txt", "texts/pneumono_two.txt"};
	private static final List<String> HEARD = new CopyOnWriteArrayList<>();
	/** When the server last heard that a pack is downloaded, and the shortest time from then until it is loaded, in milliseconds. */
	private static volatile long downloaded;
	private static volatile long shortest;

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
		long now = System.nanoTime() / 1_000_000;
		if (answer == ServerboundResourcePackPacket.Action.DOWNLOADED) downloaded = now;
		if (answer == ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED) shortest = Math.min(shortest, now - downloaded);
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
			shortest = Long.MAX_VALUE;
			List<Step> ours = play(context, web);
			// The normal game never needs less than a second, and some plugins kick players who are too quick to be true. The server here
			// can be late to notice the first of the two.
			PneumonoClient.LOGGER.info("Server pack test: a pack was loaded {} ms after it was downloaded, or later", shortest);
			check(shortest > 800, "the server heard that a pack is loaded " + shortest + " ms after it was downloaded");
			for (int i = 0; i < normal.size(); i++) {
				check(normal.get(i).loaded, "the normal game did not load its resources in step " + i + ": " + normal.get(i));
				check(ours.get(i).heard.equals(normal.get(i).heard), "in step " + i + " the server heard " + ours.get(i).heard + " and not " + normal.get(i).heard);
				check(ours.get(i).found.equals(normal.get(i).found), "after step " + i + " the packs have " + ours.get(i).found + " and not " + normal.get(i).found);
			}
			List<Integer> kept = new ArrayList<>();
			for (int i = 0; i < ours.size(); i++) if (!ours.get(i).loaded) kept.add(i);
			// In steps 8 and 10 the pack stays at first, but then it has to go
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
		context.runOnClient(ServerPackTest::join);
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
		// The one on top again, but the player leaves for the next server while the game is still at it. That one may not hear about it.
		steps.add(step(context, packs -> changed.send(packs, true), mc -> {
			dropWork(mc);
			mc.getDownloadedPackSource().cleanupAfterDisconnect();
			join(mc);
		}));
		steps.add(step(context, 1, packs -> first.send(packs, true)));
		steps.add(step(context, packs -> first.send(packs, true), mc -> mc.getDownloadedPackSource().popAll()));
		context.runOnClient(mc -> mc.getDownloadedPackSource().configureForLocalWorld());
		return steps;
	}

	/** The game does this first when it leaves a server. What waits for this thread is lost then, but the loading has to go on. */
	private static void dropWork(Minecraft minecraft) {
		// As long as this thread does nothing, more and more is waiting for it. The answer about a pack that stays needs the longest.
		for (long start = System.nanoTime(); System.nanoTime() - start < 1_500_000_000; ) LockSupport.parkNanos(10_000_000);
		check(minecraft.getPendingTasksCount() > 0, "nothing waits for the main thread, so this tests nothing");
		try {
			Method drop = BlockableEventLoop.class.getDeclaredMethod("dropAllTasks");
			drop.setAccessible(true);
			drop.invoke(minecraft);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void join(Minecraft minecraft) {
		minecraft.getDownloadedPackSource().configureForServerControl(minecraft.getConnection().getConnection(), ServerPackManager.PackPromptStatus.ALLOWED);
	}

	/** Does something about packs, and waits for the answers about this many. */
	private static Step step(ClientGameTestContext context, int answers, Consumer<DownloadedPackSource> what) {
		int loads = start(context, what);
		context.waitFor(mc -> !Game.loading() && HEARD.stream().filter(answer -> answer.endsWith("SUCCESSFULLY_LOADED") || answer.contains("FAILED")).count() >= answers, 1200);
		return end(context, loads);
	}

	/** Does something about packs, and something else as soon as they are downloaded, after which there are none left. */
	private static Step step(ClientGameTestContext context, Consumer<DownloadedPackSource> what, Consumer<Minecraft> meanwhile) {
		int loads = start(context, what);
		context.waitFor(mc -> HEARD.stream().anyMatch(answer -> answer.endsWith("DOWNLOADED")), 1200);
		context.runOnClient(meanwhile::accept);
		context.waitFor(mc -> !Game.loading() && read(mc).isEmpty(), 1200);
		return end(context, loads);
	}

	private static int start(ClientGameTestContext context, Consumer<DownloadedPackSource> what) {
		int loads = context.computeOnClient(ServerPackTest::loads);
		HEARD.clear();
		context.runOnClient(mc -> what.accept(mc.getDownloadedPackSource()));
		return loads;
	}

	private static Step end(ClientGameTestContext context, int loads) {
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
