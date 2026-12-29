package dev.pneumono.test;

import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.Game;
import dev.pneumono.client.start.ClassesAhead;
import dev.pneumono.client.start.FullSpeed;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What "Quick start" does before the title screen: it has to help, and the game has to end up the same. */
public final class StartTest implements FabricClientGameTest {
	private static final Pattern RESULT = Pattern.compile("loaded (\\d+) classes .* (\\d+) not found, (\\d+) changed by mods, (\\d+) left out");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.special()) return;
		if (Runtime.getRuntime().availableProcessors() > 2) {
			context.waitFor(mc -> ClassesAhead.result() != null, 800);
			String result = ClassesAhead.result();
			PneumonoClient.LOGGER.info("Start: {}", result);
			Matcher m = RESULT.matcher(result);
			check(m.matches() && Integer.parseInt(m.group(1)) > 3000, "hardly any classes were loaded ahead of time, so the list is out of date: " + result);
			check(Integer.parseInt(m.group(2)) < 100, "many listed classes are gone, so make the lists again with tools/start_classes.py: " + result);
		}
		if ("again".equals(WorldLoadTest.START)) archive();
		else firstOptions();
		fullSpeed(context);
		context.runOnClient(mc -> {
			for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
				for (Direction side : Direction.values()) {
					for (SupportType type : SupportType.values()) {
						check(state.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side, type) == type.isSupporting(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side),
								"the " + side + " side of " + state + " is wrong for " + type);
					}
				}
			}
		});
	}

	/** What a new player gets. Only the file shows it, because the test framework puts back all options of the game before each test. */
	private static void firstOptions() {
		try {
			String options = Files.readString(Path.of("options.txt"));
			check(options.contains("enableVsync:true") && options.contains("maxFps:260"), "a new player's FPS limit holds back a fast monitor");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Windows is only asked for full speed while the game loads something, and loading the resource packs again brings the loading screen back. */
	private static void fullSpeed(ClientGameTestContext context) {
		context.waitFor(mc -> !Game.loading(), 1200);
		context.waitTicks(2);
		context.runOnClient(mc -> check(!FullSpeed.asked(), "the game is ready, but still asks for full speed"));
		CompletableFuture<?> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
		context.waitFor(mc -> Game.loading() && FullSpeed.asked(), 100);
		context.waitFor(mc -> reload.isDone() && !Game.loading() && !FullSpeed.asked(), 6000);
	}

	/** The first start had Java make an archive of all classes. This one has to get the game's classes from it. */
	private static void archive() {
		int all = 0, archived = 0;
		try {
			for (String line : Files.readAllLines(Path.of("class-load.txt"))) {
				if (!line.startsWith("net.minecraft.") || line.contains("/0x")) continue;
				all++;
				if (line.contains("source: shared objects file")) archived++;
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		PneumonoClient.LOGGER.info("Start: Java had {} of {} classes of the game in its archive", archived, all);
		check(all > 5000 && archived > all * 0.95, "Java took only " + archived + " of " + all + " classes from its archive");
	}

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
