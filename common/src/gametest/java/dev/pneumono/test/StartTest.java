package dev.pneumono.test;

import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.start.ClassesAhead;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What "Quick start" does before the title screen: it has to help, and the game has to end up the same. */
public final class StartTest implements FabricClientGameTest {
	private static final Pattern RESULT = Pattern.compile("loaded (\\d+) classes .* (\\d+) not found, (\\d+) changed by mods, (\\d+) left out");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (WorldLoadTest.requested()) return;
		if (Runtime.getRuntime().availableProcessors() > 2) {
			context.waitFor(mc -> ClassesAhead.result() != null, 800);
			String result = ClassesAhead.result();
			PneumonoClient.LOGGER.info("Start: {}", result);
			Matcher m = RESULT.matcher(result);
			check(m.matches() && Integer.parseInt(m.group(1)) > 3000, "hardly any classes were loaded ahead of time, so the list is out of date: " + result);
			check(Integer.parseInt(m.group(2)) < 100, "many listed classes are gone, so make the lists again with tools/start_classes.py: " + result);
		}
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

	private static void check(boolean ok, String problem) {
		if (!ok) throw new AssertionError(problem);
	}
}
