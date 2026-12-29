package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.OtherMods;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.Rainfall;
import dev.pneumono.client.TickCache;
import dev.pneumono.core.Module;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;
import java.util.Set;

/** Checks that "Faster drawing" finds exactly the same rain and snow as the game, and looks at each place only once per tick. */
public final class RainTest implements FabricClientGameTest {
	private static final int VIEWS = 300;
	private static final String[] BLOCKS = {"glowstone", "stone", "glass", "oak_leaves", "water", "torch", "oak_slab"};

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		// Next to mods that change the rain, the game has to find it. What we add ourselves is found in the same way.
		if (!OtherMods.look(WeatherEffectRenderer.class, Set.of()).contains("dev.pneumono.client.mixin.RainfallMixin")) throw new AssertionError("does not notice who changes the rain");
		for (Module m : Modules.ALL) m.enabled.set(false);
		int radius = context.computeOnClient(mc -> mc.options.weatherRadius().get());
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.getInput().resizeWindow(854, 480);
			Chunks.waitFor(world);
			// Snow in the west, nothing in the middle, rain in the east.
			for (int z = -32; z < 32; z += 32) {
				command(world, "fillbiome -40 -64 " + z + " -9 -33 " + (z + 31) + " snowy_plains");
				command(world, "fillbiome -8 -64 " + z + " 7 -33 " + (z + 31) + " desert");
			}
			Random random = new Random(3);
			for (int i = 0; i < 150; i++) {
				command(world, "setblock " + (random.nextInt(70) - 35) + " " + (random.nextInt(25) - 59) + " " + (random.nextInt(50) - 25) + " " + BLOCKS[random.nextInt(BLOCKS.length)]);
			}
			command(world, "gamemode spectator @a");
			command(world, "tp @a 0 -50 0 0 20");
			command(world, "weather rain");
			context.waitTicks(120); // Until it rains as hard as it can.
			context.runOnClient(RainTest::compare);
			for (boolean on : new boolean[] {false, true}) {
				context.runOnClient(mc -> Modules.FAST_DRAWING.enabled.set(on));
				context.waitTicks(5);
				Pictures.take(context, "rain-" + (on ? "on" : "off"));
			}
		} finally {
			context.runOnClient(mc -> mc.options.weatherRadius().set(radius));
			for (Module m : Modules.ALL) m.enabled.reset();
		}
	}

	private static void compare(Minecraft mc) {
		Random random = new Random(5);
		int[] found = new int[2];
		for (int i = 0; i < VIEWS; i++) {
			TickCache.tick++; // Nothing from before may be used now.
			int radius = random.nextInt(3) == 0 ? 5 : 10;
			mc.options.weatherRadius().set(radius);
			// Most worlds are young, but servers can be years old.
			long ticks = random.nextInt(3) == 0 ? random.nextInt(Integer.MAX_VALUE) : random.nextInt(200_000);
			Vec3 eyes = new Vec3(random.nextDouble() * 70 - 35, random.nextDouble() * 40 - 62, random.nextDouble() * 40 - 20);
			int before = Rainfall.looks;
			for (int frame = 0; frame < 4; frame++) {
				float partial = random.nextFloat();
				List<List<ColumnInstance>> normal = find(mc, eyes, ticks, partial, false);
				if (Rainfall.looks - before > (2 * radius + 1) * (2 * radius + 1)) throw new AssertionError("the same places are looked at again");
				List<List<ColumnInstance>> ours = find(mc, eyes, ticks, partial, true);
				if (Rainfall.looks == before) throw new AssertionError("the game still looks for the rain itself");
				for (int kind = 0; kind < 2; kind++) {
					found[kind] += normal.get(kind).size();
					if (!normal.get(kind).equals(ours.get(kind))) throw new AssertionError("other " + (kind == 0 ? "rain" : "snow") + " around " + eyes + " at " + ticks + " + " + partial + ": " + ours.get(kind) + ", not " + normal.get(kind));
				}
				if (frame == 2) eyes = eyes.add(random.nextDouble() * 4 - 2, random.nextDouble() * 4 - 2, random.nextDouble() * 4 - 2);
			}
		}
		PneumonoClient.LOGGER.info("Rain: {} columns of rain and {} of snow in {} pictures, all the same", found[0], found[1], VIEWS * 4);
		if (found[0] < 10_000 || found[1] < 10_000) throw new AssertionError("it hardly rains or snows");
	}

	private static List<List<ColumnInstance>> find(Minecraft mc, Vec3 eyes, long ticks, float partial, boolean ours) {
		Modules.FAST_DRAWING.enabled.set(ours);
		return Rain.find(mc, eyes, ticks, partial).stream().map(all -> all.stream()
				// Turns -0 into 0, which is the same place in a picture.
				.map(c -> new ColumnInstance(c.x(), c.z(), c.bottomY(), c.topY(), c.uOffset() + 0F, c.vOffset() + 0F, c.lightCoords())).toList()).toList();
	}

	private static void command(TestSingleplayerContext world, String command) {
		world.getServer().runCommand(command);
	}
}
