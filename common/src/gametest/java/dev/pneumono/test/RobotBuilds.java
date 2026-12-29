package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.core.Module;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * Changes many blocks while the player flies around, for {@link RobotTest}. Mods that draw the world faster only redraw what
 * changed, and do it in the background. So afterwards everything has to look as if all of it was drawn again, and the game has to
 * know the same blocks and light as the server.
 */
final class RobotBuilds {
	/** The blocks that change, high above the ground. */
	private static final BlockPos FROM = new BlockPos(0, 96, 0), TO = new BlockPos(47, 127, 47);
	/** Tells the player, but no other blocks, so that nothing flows or falls down. */
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ALL_SIDEEFFECTS;
	/** See-through ones have to be drawn in the right order, the others hide each other's sides, give light, or are drawn in their own way. */
	private static final String[] BLOCKS = {"glass", "red_stained_glass", "blue_stained_glass", "ice", "water", "slime_block", "honey_block", "tinted_glass",
			"glass_pane", "oak_leaves", "stone", "white_concrete", "glowstone", "lava", "oak_stairs", "stone_slab", "torch", "short_grass", "oak_fence", "chest", "oak_sign",
			"white_bed", "shulker_box", "decorated_pot", "cobweb", "nether_portal", "snow", "copper_grate"};
	/** Drawn with other pictures each time, or not made to be put down by themselves. */
	private static final List<String> NOT = List.of("moving_piston");
	/** Looks a bit different when it is drawn from another point. */
	private static final int JUMP = 5;
	/** Where two blocks touch, a pixel may show either of them, depending on which one is drawn first. */
	private static final int SEAMS = 8;

	private record Change(BlockPos pos, BlockState state) {}

	private final ClientGameTestContext context;
	private final Random random;
	private final Consumer<String> say;
	private final TestSingleplayerContext world;
	private final String name;
	/** Where the player was, so that the last jump of a round goes somewhere else. */
	private final List<Vec3> been = new ArrayList<>();

	private RobotBuilds(ClientGameTestContext context, Random random, Consumer<String> say, TestSingleplayerContext world, String name) {
		this.context = context;
		this.random = random;
		this.say = say;
		this.world = world;
		this.name = name;
	}

	/** Every round starts from an empty place, so it can be played alone. */
	static void play(ClientGameTestContext context, TestSingleplayerContext world, long seed, int round, Consumer<String> say) {
		new RobotBuilds(context, new Random(seed * 1_000_003 + round), say, world, "robot-" + seed + "-" + round).round();
	}

	static void prepare(ClientGameTestContext context, TestSingleplayerContext world) {
		for (String command : new String[] {"gamemode spectator @a", "tick freeze", "time set noon"}) world.getServer().runCommand(command);
		// The dark corners follow the light very slowly.
		context.runOnClient(mc -> mc.options.vignette().set(false));
		context.waitTicks(5);
		Still.on = true;
	}

	static void end() {
		Still.on = false;
	}

	private void round() {
		say.accept("clear");
		List<Change> air = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(FROM, TO)) air.add(new Change(pos.immutable(), Blocks.AIR.defaultBlockState()));
		onServer(air);
		context.runOnClient(mc -> {
			for (Module m : Modules.ALL) {
				if (m.category == Module.Category.HUD) m.enabled.set(false);
				else m.enabled.reset();
				if (RobotTest.CONTROL) m.enabled.set(false);
			}
		});
		jump(false);
		settle();
		for (int i = 3 + random.nextInt(4); i > 0; i--) onServer(shape());
		wait(random.nextInt(2) == 0 ? 0 : random.nextInt(20));
		for (int i = 4 + random.nextInt(12); i > 0; i--) act();
		// The last jump and the last changes meet in every possible way. After that nothing moves, which would repair a lot.
		boolean changeFirst = random.nextBoolean(), together = random.nextInt(3) == 0;
		List<Change> last = shape();
		int between = random.nextInt(4);
		say.accept("the last jump, " + (together ? "with" : changeFirst ? between + " ticks after" : between + " ticks before") + " the last change of " + last.size() + " blocks");
		if (together) {
			Runnable move = jumpFar();
			context.runOnClient(mc -> {
				set(mc.level, last, 19);
				move.run();
			});
			onServer(last);
		} else if (changeFirst) {
			onServer(last);
			wait(between);
			Runnable move = jumpFar();
			context.runOnClient(mc -> move.run());
		} else {
			Runnable move = jumpFar();
			context.runOnClient(mc -> move.run());
			wait(between);
			onServer(last);
		}
		check();
	}

	private void act() {
		switch (random.nextInt(10)) {
			case 0, 1, 2 -> {
				List<Change> changes = shape();
				boolean own = random.nextInt(3) == 0;
				say.accept("change " + changes.size() + " blocks " + (own ? "here" : "on the server"));
				if (own) context.runOnClient(mc -> set(mc.level, changes, 19));
				onServer(changes);
			}
			case 3 -> jump(true);
			case 4, 5 -> {
				List<Change> changes = shape();
				say.accept("change " + changes.size() + " blocks and move in the same moment");
				Runnable move = move(random.nextInt(3) == 0 ? 20 : 2);
				context.runOnClient(mc -> {
					set(mc.level, changes, 19);
					move.run();
				});
				onServer(changes);
			}
			case 6, 7 -> {
				int ticks = 2 + random.nextInt(12);
				double speed = random.nextInt(3) == 0 ? 4 : random.nextDouble();
				say.accept("fly for " + ticks + " ticks");
				Vec3 way = new Vec3(random.nextGaussian(), random.nextGaussian() / 2, random.nextGaussian()).normalize().scale(speed);
				for (int i = 0; i < ticks; i++) {
					if (random.nextInt(3) == 0) onServer(shape());
					context.runOnClient(mc -> go(mc.player.position().add(way), mc.player.getYRot() + 3, mc.player.getXRot()));
					context.waitTick();
				}
			}
			case 8 -> {
				int ticks = random.nextInt(5);
				List<Change> changes = shape();
				say.accept("draw everything again, and change " + changes.size() + " blocks " + ticks + " ticks later");
				context.runOnClient(mc -> Chunks.redraw());
				wait(ticks);
				context.runOnClient(mc -> set(mc.level, changes, 19));
				onServer(changes);
			}
			default -> {
				Module m = Modules.ALL.get(random.nextInt(Modules.ALL.size()));
				if (m.category != Module.Category.PERFORMANCE || RobotTest.CONTROL) return;
				say.accept((m.on() ? "turn off " : "turn on ") + m.name);
				context.runOnClient(mc -> m.enabled.toggle());
			}
		}
		wait(random.nextInt(3) == 0 ? random.nextInt(12) : random.nextInt(2));
	}

	/** A box, a wall, a floor or a single block of one or a few kinds, and some of them with holes. */
	private List<Change> shape() {
		int[] from = new int[3], size = new int[3];
		int[] low = {FROM.getX(), FROM.getY(), FROM.getZ()}, high = {TO.getX(), TO.getY(), TO.getZ()};
		int flat = random.nextInt(6), most = random.nextInt(4) == 0 ? 24 : 10;
		for (int i = 0; i < 3; i++) {
			size[i] = flat == i ? 1 : 1 + random.nextInt(most);
			from[i] = low[i] + random.nextInt(high[i] - low[i] + 1);
		}
		BlockState[] states = new BlockState[1 + random.nextInt(3)];
		for (int i = 0; i < states.length; i++) states[i] = random.nextInt(4) == 0 ? Blocks.AIR.defaultBlockState() : state();
		double holes = random.nextInt(3) == 0 ? random.nextDouble() : 0;
		boolean hollow = random.nextInt(4) == 0;
		List<Change> out = new ArrayList<>();
		for (int x = 0; x < size[0]; x++) {
			for (int y = 0; y < size[1]; y++) {
				for (int z = 0; z < size[2]; z++) {
					boolean inside = x > 0 && y > 0 && z > 0 && x < size[0] - 1 && y < size[1] - 1 && z < size[2] - 1;
					BlockPos pos = new BlockPos(from[0] + x, from[1] + y, from[2] + z);
					BlockState state = states[random.nextInt(states.length)];
					if (random.nextDouble() < holes || hollow && inside || pos.getX() > high[0] || pos.getY() > high[1] || pos.getZ() > high[2]) continue;
					out.add(new Change(pos, state));
				}
			}
		}
		return out;
	}

	private BlockState state() {
		String name = BLOCKS[random.nextInt(BLOCKS.length)];
		if (random.nextInt(5) == 0) {
			List<String> all = BuiltInRegistries.BLOCK.keySet().stream().map(id -> id.getPath()).filter(id -> !NOT.contains(id)).sorted().toList();
			name = all.get(random.nextInt(all.size()));
		}
		String id = name;
		Block block = BuiltInRegistries.BLOCK.stream().filter(b -> BuiltInRegistries.BLOCK.getKey(b).getPath().equals(id)).findFirst().orElseThrow();
		List<BlockState> states = block.getStateDefinition().getPossibleStates();
		return random.nextBoolean() ? block.defaultBlockState() : states.get(random.nextInt(states.size()));
	}

	private static void set(Level level, List<Change> changes, int flags) {
		for (Change c : changes) level.setBlock(c.pos, c.state, flags, 512);
	}

	private void onServer(List<Change> changes) {
		world.getServer().runOnServer(server -> set(server.overworld(), changes, QUIETLY));
	}

	// The view

	/** To a random place near the blocks, or further away than the game draws and back. */
	private void jump(boolean maybeFar) {
		boolean far = maybeFar && random.nextInt(4) == 0;
		say.accept(far ? "far away and back" : "jump");
		if (far) {
			context.runOnClient(mc -> go(new Vec3(400, 120, 300), 0, 0));
			wait(random.nextInt(20));
		}
		Runnable move = jumpFar();
		context.runOnClient(mc -> move.run());
	}

	private Runnable jumpFar() {
		Vec3 to;
		do to = new Vec3(Mth.lerp(random.nextDouble(), -16, 64), Mth.lerp(random.nextDouble(), 84, 144), Mth.lerp(random.nextDouble(), -16, 64));
		while (near(to));
		return goTo(to);
	}

	private boolean near(Vec3 to) {
		return been.stream().anyMatch(v -> v.distanceTo(to) < JUMP);
	}

	private Runnable move(double distance) {
		Vec3 by = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize().scale(distance * random.nextDouble());
		return () -> {
			var player = net.minecraft.client.Minecraft.getInstance().player;
			go(player.position().add(by), player.getYRot(), player.getXRot());
		};
	}

	/** Looks at one of the blocks from there. */
	private Runnable goTo(Vec3 to) {
		been.add(to);
		if (been.size() > 20) been.removeFirst();
		Vec3 at = new Vec3(Mth.lerp(random.nextDouble(), FROM.getX(), TO.getX()), Mth.lerp(random.nextDouble(), FROM.getY(), TO.getY()), Mth.lerp(random.nextDouble(), FROM.getZ(), TO.getZ()));
		Vec3 way = at.subtract(to);
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
		return () -> go(to, yaw, pitch);
	}

	private static void go(Vec3 to, float yaw, float pitch) {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		player.setPos(to);
		player.setYRot(yaw);
		player.setXRot(pitch);
		player.setOldPosAndRot();
	}

	// What has to be true

	private void check() {
		settle();
		sameWorld();
		BufferedImage now = Pictures.take(context, name + "-now");
		redraw();
		BufferedImage fresh = Pictures.take(context, name + "-fresh");
		int different = Pictures.differences(now, fresh);
		if (different == 0) return;
		say.accept("different: " + behind(now, fresh));
		if (different <= SEAMS) return;
		redraw();
		int again = Pictures.differences(fresh, Pictures.take(context, name + "-fresh-again"));
		throw new AssertionError("after many changes the world is drawn wrong: " + different + " pixels, and " + again + " when it is drawn twice in the same way");
	}

	/** The blocks at the first pixel that is different, from near to far. */
	private String behind(BufferedImage a, BufferedImage b) {
		for (int y = 0; y < a.getHeight(); y++) {
			for (int x = 0; x < a.getWidth(); x++) {
				if (Pictures.same(a.getRGB(x, y), b.getRGB(x, y))) continue;
				double up = 1 - (y + 0.5) * 2 / a.getHeight(), right = ((x + 0.5) * 2 - a.getWidth()) / a.getHeight();
				String where = x + "," + y + " ";
				return where + context.computeOnClient(mc -> {
					double size = Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
					Vec3 way = Vec3.directionFromRotation(mc.player.getXRot(), mc.player.getYRot());
					Vec3 top = Vec3.directionFromRotation(mc.player.getXRot() - 90, mc.player.getYRot());
					Vec3 step = way.add(top.scale(up * size)).add(way.cross(top).scale(right * size)).normalize().scale(0.02), at = mc.player.getEyePosition();
					List<String> found = new ArrayList<>();
					BlockPos last = null;
					for (int i = 0; i < 6000 && found.size() < 12; i++, at = at.add(step)) {
						BlockPos pos = BlockPos.containing(at);
						if (pos.equals(last)) continue;
						last = pos;
						BlockState state = mc.level.getBlockState(pos);
						if (!state.isAir()) found.add(pos.toShortString() + " " + state);
					}
					return found.toString();
				});
			}
		}
		return "";
	}

	private void settle() {
		wait(10);
		Chunks.waitFor(world);
		wait(20);
	}

	private void redraw() {
		context.runOnClient(mc -> Chunks.redraw());
		settle();
	}

	/** The server may still be working on the light, and the game on its own is one step off now and then. */
	private void sameWorld() {
		for (int i = 0; i < 5; i++) {
			if (differences().isEmpty()) return;
			wait(20);
		}
		Map<String, Integer> wrong = differences();
		if (wrong.containsKey("block")) throw new AssertionError("the game does not know what is on the server: " + wrong);
		if (!wrong.isEmpty()) say.accept("the light is different from the server's: " + wrong);
	}

	private Map<String, Integer> differences() {
		int[] server = world.getServer().computeOnServer(s -> read(s.overworld()));
		int[] here = context.computeOnClient(mc -> read(mc.level));
		Map<String, Integer> wrong = new TreeMap<>();
		int i = 0;
		for (BlockPos pos : BlockPos.betweenClosed(FROM, TO)) {
			int a = server[i], b = here[i++];
			if (a == b) continue;
			String what = a >>> 8 != b >>> 8 ? "block" : (a & 15) != (b & 15) ? "block light" : "sky light";
			if (wrong.isEmpty()) PneumonoClient.LOGGER.info("{} here and {} on the server at {}", text(b), text(a), pos.toShortString());
			wrong.merge(what, 1, Integer::sum);
		}
		return wrong;
	}

	private static int[] read(Level level) {
		int[] out = new int[(TO.getX() - FROM.getX() + 1) * (TO.getY() - FROM.getY() + 1) * (TO.getZ() - FROM.getZ() + 1)];
		int i = 0;
		for (BlockPos pos : BlockPos.betweenClosed(FROM, TO)) {
			out[i++] = Block.getId(level.getBlockState(pos)) << 8 | level.getBrightness(LightLayer.SKY, pos) << 4 | level.getBrightness(LightLayer.BLOCK, pos);
		}
		return out;
	}

	private static String text(int value) {
		return Block.stateById(value >>> 8) + " with light " + (value & 15) + " and sky light " + (value >> 4 & 15);
	}

	private void wait(int ticks) {
		context.waitTicks(ticks);
	}
}
