package dev.pneumono.test;

import dev.pneumono.client.early.EarlyServer;
import dev.pneumono.client.early.EarlyWorld;
import dev.pneumono.client.early.PreparedData;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Looks into the world that is being made in the menus. */
public final class EarlyWorlds {
	private static volatile boolean allowed;

	private EarlyWorlds() {}

	/** Off by default, because the test API opens the Create World screen for servers of its own, and there can only be one. */
	static void allow(boolean allow) {
		allowed = allow;
	}

	public static boolean allowed() {
		return allowed;
	}

	/**
	 * Waits until the game has left the last world for good. The test API goes on once the server has stopped, but the game waits
	 * for the end of the server's thread, which has a folder to tidy up after a world that was made early. Then the game shows
	 * one last screen, which would replace the one that a test on a fast computer has opened by then.
	 */
	static void left(ClientGameTestContext context) {
		context.waitFor(minecraft -> !ThreadingImpl.isServerRunning && servers() == 0, 400);
		context.waitTick();
	}

	static long servers() {
		return Thread.getAllStackTraces().keySet().stream().filter(thread -> thread.getName().equals("Server thread")).count();
	}

	/** The server that is making the world, or null if there is none yet. */
	static EarlyServer server() {
		return (EarlyServer) ofThread("server");
	}

	/** Whether one could be made at once, but is not, because the settings keep changing. */
	static boolean waiting() {
		return ofThread("data") != null && ofThread("next") == null && ofThread("plan") == null;
	}

	static boolean none() {
		return thread() == null;
	}

	/** Whether the world is being made with the settings on the Create World screen. */
	static boolean upToDate() {
		return (boolean) get(EarlyWorld.class, null, "told");
	}

	private static Object thread() {
		return get(EarlyWorld.class, null, "making");
	}

	static int chunksReady() {
		EarlyServer server = server();
		Object chunks = server == null ? null : get(EarlyServer.class, server, "spawnChunks");
		return chunks == null ? 0 : (int) call(chunks, "ready");
	}

	/** The recipes, tags and so on that were loaded on the list of worlds. */
	static Object preparedData() {
		CompletableFuture<?> loading = (CompletableFuture<?>) get(PreparedData.class, get(EarlyWorld.class, null, "next"), "loading");
		return get(loading.join().getClass(), loading.join(), "managers");
	}

	/** The same of a server. */
	static Object data(MinecraftServer server) {
		Object resources = get(MinecraftServer.class, server, "resources");
		return get(resources.getClass(), resources, "managers");
	}

	/** One round of the test API's phases, in which the server gets its turn. */
	public static void nextPhases(Minecraft minecraft) {
		for (String phase : List.of("preRunTasks", "postRunTasks")) {
			for (Method method : Minecraft.class.getDeclaredMethods()) {
				if (method.getName().equals(phase) && method.getParameterCount() == 0) call(minecraft, method);
			}
		}
	}

	private static Object ofThread(String field) {
		Object thread = thread();
		return thread == null ? null : get(thread.getClass(), thread, field);
	}

	private static Object get(Class<?> owner, Object of, String name) {
		try {
			Field field = owner.getDeclaredField(name);
			field.setAccessible(true);
			return field.get(of);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static Object call(Object of, String name) {
		try {
			return call(of, of.getClass().getDeclaredMethod(name));
		} catch (NoSuchMethodException e) {
			throw new AssertionError(e);
		}
	}

	private static Object call(Object of, Method method) {
		try {
			method.setAccessible(true);
			return method.invoke(of);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
