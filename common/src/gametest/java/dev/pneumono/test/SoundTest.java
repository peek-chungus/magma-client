package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.openal.AL10;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** A sound must not stop the picture until the sound thread has time, and it still has to play in the way in which the game wants it. */
public final class SoundTest implements FabricClientGameTest {
	/** How long the sound thread has something else to do. Without that, nobody would notice whether the game waits for it. */
	private static final int BUSY_MS = 400;
	private static final float PITCH = 1.5F;
	/** A sound plays for a second in real time, and the test doesn't wait for a real tick each time. */
	private static final int MAX_TICKS = 6000;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		// gradle/client.gradle asks for a sound device that plays into nowhere, because the test machines have none
		if (!context.computeOnClient(mc -> (boolean) get(engine(mc), "loaded"))) throw new AssertionError("the game has no sound here");
		context.runOnClient(mc -> engine(mc).stopAll());
		Modules.FEWER_FREEZES.enabled.set(false);
		double normal = whileBusy(context);
		int most = all(context);
		Modules.FEWER_FREEZES.enabled.reset();
		double ours = whileBusy(context);
		PneumonoClient.LOGGER.info("Sound test: with a busy sound thread, a sound takes {} ms in the normal game and {} ms with \"Fewer freezes\"", normal, ours);
		if (normal < BUSY_MS * 0.8) throw new AssertionError("the normal game only waits " + normal + " ms, so this test finds nothing");
		if (ours > BUSY_MS * 0.5) throw new AssertionError("a sound still stops the picture for " + ours + " ms");
		int mostOfOurs = all(context);
		if (mostOfOurs != most) throw new AssertionError(mostOfOurs + " sounds play at once, and " + most + " in the normal game");
		stoppedAtOnce(context);
	}

	/** Starts a sound while the sound thread is busy, and says how long that took. */
	private static double whileBusy(ClientGameTestContext context) {
		SoundInstance sound = sound();
		double millis = context.computeOnClient(mc -> {
			SoundEngine engine = engine(mc);
			busy(engine);
			long start = System.nanoTime();
			SoundEngine.PlayResult result = mc.getSoundManager().play(sound);
			double took = (System.nanoTime() - start) / 1e6;
			if (result != SoundEngine.PlayResult.STARTED) throw new AssertionError("the sound did not start: " + result);
			if (!engine.isActive(sound)) throw new AssertionError("the game does not know the sound that it just started");
			return took;
		});
		context.waitFor(mc -> plays(engine(mc), sound), MAX_TICKS);
		context.waitFor(mc -> channels(engine(mc)) == 0 && !engine(mc).isActive(sound), MAX_TICKS);
		return millis;
	}

	/** Starts more sounds than there are channels. The rest is left out, and afterwards all channels are free again. Returns how many there were. */
	private static int all(ClientGameTestContext context) {
		List<SoundInstance> sounds = new ArrayList<>();
		int most = context.computeOnClient(mc -> {
			for (int i = 0; i < 400; i++) {
				sounds.add(sound());
				mc.getSoundManager().play(sounds.getLast());
			}
			CompletableFuture.runAsync(() -> {}, executor(engine(mc))).join();
			return channels(engine(mc));
		});
		context.waitFor(mc -> channels(engine(mc)) == 0 && sounds.stream().noneMatch(engine(mc)::isActive), MAX_TICKS);
		return most;
	}

	/** The game stops all sounds when it loads its resources again. One that has no channel yet must not leave anything behind. */
	private static void stoppedAtOnce(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			SoundEngine engine = engine(mc);
			busy(engine);
			SoundInstance sound = sound();
			mc.getSoundManager().play(sound);
			engine.stopAll();
			if (engine.isActive(sound) || channels(engine) != 0) throw new AssertionError("a sound is left after all of them were stopped");
		});
		whileBusy(context);
	}

	private static SoundInstance sound() {
		return new SimpleSoundInstance(Identifier.withDefaultNamespace("entity.player.levelup"), SoundSource.UI, 0.5F, PITCH, SoundInstance.createUnseededRandom(), false, 0,
				SoundInstance.Attenuation.NONE, 0, 0, 0, true);
	}

	private static Executor executor(SoundEngine engine) {
		return (Executor) get(engine, "executor");
	}

	private static void busy(SoundEngine engine) {
		executor(engine).execute(() -> {
			try {
				Thread.sleep(BUSY_MS);
			} catch (InterruptedException e) {
				// The game stops the sound thread like this
			}
		});
	}

	/** How many channels are taken. Music and other long sounds have their own. */
	private static int channels(SoundEngine engine) {
		return ((Set<?>) get(get(get(engine, "library"), "staticChannels"), "activeChannels")).size();
	}

	/** Whether it can be heard, and as high as the game asked for. The game does that right after the start, when there may be no channel yet. */
	private static boolean plays(SoundEngine engine, SoundInstance sound) {
		Object handle = ((Map<?, ?>) get(engine, "instanceToChannel")).get(sound);
		Object channel = handle == null ? null : get(handle, "channel");
		if (channel == null) return false;
		int source = (int) get(channel, "source");
		return AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) == AL10.AL_PLAYING && Math.abs(AL10.alGetSourcef(source, AL10.AL_PITCH) - PITCH) < 0.001;
	}

	private static SoundEngine engine(Minecraft minecraft) {
		return (SoundEngine) get(minecraft.getSoundManager(), "soundEngine");
	}

	private static Object get(Object from, String name) {
		try {
			Field field = from.getClass().getDeclaredField(name);
			field.setAccessible(true);
			return field.get(from);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
