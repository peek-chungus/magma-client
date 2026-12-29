package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.WideView;
import dev.pneumono.client.mixin.FrustumAccessor;
import dev.pneumono.core.KeptView.Step;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;

/**
 * Checks that Sodium on 26.4.1 and VulkanMod search the world for what is in view much less often than without us, and that nothing in
 * view is ever missing from what they found. Walks around among walls in thousands of made-up frames, and compares each with a search
 * for just the view. Then it does the same with real pictures, taken in the middle of fast moves and turns.
 */
public final class SearchTest implements FabricClientGameTest {
	private static final int WALKS = 4, FRAMES = 3000;
	/** How many pictures are taken on the way, and how many frames lead to each. */
	private static final int PICTURES = 80, WAY = 10;
	/** Where the walls are, in parts of the world, and how many of the parts have one. */
	private static final int REACH = 4, BOTTOM = 6, TOP = 11, WALLS = 45;
	/** In many colors, so that a missing wall doesn't look like the one behind it. */
	private static final Block[] COLORS = {Blocks.STONE, Blocks.GOLD_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.EMERALD_BLOCK, Blocks.REDSTONE_BLOCK, Blocks.LAPIS_BLOCK, Blocks.SNOW_BLOCK, Blocks.BRICKS};

	/** A mod that draws the world. */
	private interface Searcher {
		/** Does what the mod does in each frame to know what to draw. False if it is still searching in the background, or has to search again. */
		boolean frame(Walk walk) throws ReflectiveOperationException;

		/** The parts of the world that it draws now. */
		Set<Long> found() throws ReflectiveOperationException;

		/** What it finds if it searches for just this view. */
		Set<Long> inView(Walk walk) throws ReflectiveOperationException;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		boolean vulkanMod = FabricLoader.getInstance().isModLoaded("vulkanmod"), sodium = FabricLoader.getInstance().isModLoaded("sodium");
		// Next to shader mods it is off.
		if (WorldLoadTest.requested() || !vulkanMod && !sodium || !WideView.on()) return;
		// Sodium on 1.21.11 searches as it always did. The pictures have to be right there too.
		boolean fewer = vulkanMod || !PneumonoClient.MINECRAFT.contains("1.21.11");
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("gamemode spectator @a");
			context.waitTicks(20);
			context.runOnClient(SearchTest::buildWalls);
			// Only what was in view once gets ready.
			for (int turn = 0; turn < 6; turn++) {
				world.getServer().runCommand("tp @a 8 136 8 " + turn * 90 + " " + (turn < 4 ? 0 : turn == 4 ? 90 : -90));
				context.waitTicks(10);
				Chunks.waitFor(world);
			}
			for (int i = 0; fewer && i < WALKS; i++) {
				int walk = i;
				context.runOnClient(mc -> walk(vulkanMod ? new VulkanMod() : new Sodium(), new Walk(walk, -16, 32)));
				context.waitTicks(5);
			}
			onTheWay(context, world, fewer);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("The mod that draws the world changed inside, so check that its search still works", e);
		}
	}

	private static void buildWalls(Minecraft mc) {
		Random random = new Random(5);
		for (int x = -REACH; x <= REACH; x++) for (int y = BOTTOM; y <= TOP; y++) for (int z = -REACH; z <= REACH; z++) {
			if (random.nextInt(100) >= WALLS) continue;
			int way = random.nextInt(3), deep = random.nextInt(16);
			BlockState color = COLORS[random.nextInt(COLORS.length)].defaultBlockState();
			BlockPos corner = new BlockPos(x * 16, y * 16, z * 16);
			for (int i = 0; i < 256; i++) {
				int a = i & 15, b = i >> 4;
				BlockPos pos = way == 0 ? corner.offset(deep, a, b) : way == 1 ? corner.offset(a, deep, b) : corner.offset(a, b, deep);
				mc.level.setBlock(pos, color, 18, 0);
			}
		}
	}

	private static void walk(Searcher mod, Walk walk) throws ReflectiveOperationException {
		int most = 0, before = searches(), looks = 0;
		for (int i = 0; i < FRAMES; i++) {
			walk.on();
			if (!mod.frame(walk)) continue;
			looks++;
			Set<Long> missing = mod.inView(walk);
			most = Math.max(most, missing.size());
			missing.removeAll(mod.found());
			// They also take land close beside or behind the eyes and behind walls, and how much of it depends on the way they search.
			missing.removeIf(part -> !inSight(walk, part));
			if (!missing.isEmpty()) throw new AssertionError("Walk " + walk.seed + ", frame " + i + ": in sight, but not found: " + missing.stream().map(SectionPos::of).toList());
		}
		int searches = searches() - before;
		PneumonoClient.LOGGER.info("Search for what is in view: {} searches for {} frames, up to {} parts in view, {} looks", searches, FRAMES, most, looks);
		if (searches == 0 || searches > FRAMES / 2) throw new AssertionError(searches + " searches for " + FRAMES + " frames");
		if (most < 50 || looks < FRAMES / 4) throw new AssertionError("Not a good test: only " + most + " parts of the world were in view, and only " + looks + " frames were compared");
	}

	/** Whether a line from the eyes through any point of the screen gets to this part of the world before a block stops it. With the eyes in a block, none does. */
	private static boolean inSight(Walk walk, long part) {
		Minecraft mc = Minecraft.getInstance();
		Vec3 eyes = new Vec3(walk.x, walk.y, walk.z);
		BlockPos corner = SectionPos.of(part).origin();
		AABB box = AABB.encapsulatingFullBlocks(corner, corner.offset(15, 15, 15));
		float up = (float) Math.tan(Math.toRadians(walk.fov / 2)), across = up * 16 / 9;
		for (int i = -80; i <= 80; i++) for (int j = -45; j <= 45; j++) {
			Vec3 way = new Vec3(new Vector3f(across * i / 80, up * j / 45, -1).rotate(walk.rotation()));
			BlockHitResult hit = mc.level.clip(new ClipContext(eyes, eyes.add(way.scale(200)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
			if (hit.isInside()) return false;
			// A hair further than the block, which can be right at the edge of that part.
			if (box.contains(eyes) ? hit.getType() == HitResult.Type.BLOCK && SectionPos.asLong(hit.getBlockPos()) == part : box.clip(eyes, eyes.lerp(hit.getLocation(), 1.0001)).isPresent()) return true;
		}
		return false;
	}

	private record Shots(CompletableFuture<BufferedImage> without, CompletableFuture<BufferedImage> with, boolean kept) {}

	/** Takes pictures without stopping, and compares each with one from the same place where the mods searched for themselves and had all the time they need. */
	private static void onTheWay(ClientGameTestContext context, TestSingleplayerContext world, boolean fewer) {
		double fade = context.computeOnClient(mc -> {
			double before = mc.options.chunkSectionFadeInTime().get();
			mc.options.chunkSectionFadeInTime().set(0.0);
			Overlay.hide(mc, true); // It counts the FPS.
			return before;
		});
		int kept = 0;
		for (int i = 0; i < PICTURES; i++) {
			int seed = 100 + i, length = 1 + i % WAY;
			double[][] way = context.computeOnClient(mc -> way(new Walk(seed, 0.5, 15.5), length));
			int wrong = 0;
			// Land that comes into view for the first time can take longer than the test tool knows.
			for (int tries = 0; tries < 3; tries++) {
				context.runOnClient(mc -> stand(mc, way[way.length - 1]));
				context.waitTicks(2 + 10 * tries);
				Chunks.waitFor(world);
				Shots shots = context.computeOnClient(mc -> {
					Modules.FAST_DRAWING.enabled.set(false);
					for (int j = 0; j < 10; j++) {
						Frames.draw(mc);
						LockSupport.parkNanos(2_000_000); // Sodium searches in the background.
					}
					CompletableFuture<BufferedImage> without = Pictures.drawn(mc);
					Modules.FAST_DRAWING.enabled.reset();
					int before = 0;
					for (double[] place : way) {
						before = WideView.count(Step.KEEP);
						stand(mc, place);
						Frames.draw(mc);
					}
					return new Shots(without, Pictures.drawn(mc), WideView.count(Step.KEEP) > before);
				});
				context.waitFor(mc -> shots.without.isDone() && shots.with.isDone(), 200);
				wrong = Pictures.differences(shots.without.join(), shots.with.join());
				if (wrong > 0) {
					Pictures.save(shots.without.join(), "on-the-way-" + i + "-without");
					Pictures.save(shots.with.join(), "on-the-way-" + i + "-with");
				}
				if (wrong == 0) {
					if (shots.kept) kept++;
					break;
				}
			}
			if (wrong > 0) throw new AssertionError("Picture " + i + " on the way: " + wrong + " pixels are different");
		}
		context.runOnClient(mc -> {
			mc.options.chunkSectionFadeInTime().set(fade);
			Overlay.hide(mc, false);
		});
		PneumonoClient.LOGGER.info("Pictures on the way: all {} are right, {} of them without a new search", PICTURES, kept);
		if (fewer && kept < PICTURES / 4) throw new AssertionError("Not a good test: only " + kept + " pictures were taken without a new search");
	}

	/** A few steps of a walk in the middle of the walls. It never comes closer to other land, because that would have to be drawn first. */
	private static double[][] way(Walk walk, int length) {
		for (int i = 0; i < 200; i++) walk.on();
		double[][] way = new double[length][];
		for (int i = 0; i < length; i++) {
			walk.on();
			way[i] = new double[] {walk.x, walk.y, walk.z, walk.yaw, walk.pitch};
		}
		return way;
	}

	private static void stand(Minecraft mc, double[] place) {
		mc.player.snapTo(place[0], place[1] - mc.player.getEyeHeight(), place[2], (float) place[3], (float) place[4]);
	}

	private static int searches() {
		return WideView.count(Step.WIDE) + WideView.count(Step.EXACT);
	}

	private static Field field(Class<?> type, String name) throws NoSuchFieldException {
		Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static Method method(Class<?> type, String name) throws NoSuchMethodException {
		Method method = Arrays.stream(type.getDeclaredMethods()).filter(m -> m.getName().equals(name)).findFirst().orElseThrow(() -> new NoSuchMethodException(name));
		method.setAccessible(true);
		return method;
	}

	private static final class VulkanMod implements Searcher {
		private final Object renderer, graph;
		private final Method frame, search;
		private final Field x, y, z;
		private Set<Long> found = Set.of();

		VulkanMod() throws ReflectiveOperationException {
			Class<?> type = Class.forName("net.vulkanmod.render.chunk.WorldRenderer");
			renderer = type.getMethod("getInstance").invoke(null);
			graph = field(type, "sectionGraph").get(renderer);
			frame = method(type, "setupRenderer");
			search = method(graph.getClass(), "update");
			Class<?> part = Class.forName("net.vulkanmod.render.chunk.RenderSection");
			x = field(part, "xOffset");
			y = field(part, "yOffset");
			z = field(part, "zOffset");
		}

		@Override
		public boolean frame(Walk walk) throws ReflectiveOperationException {
			int searches = searches();
			frame.invoke(renderer, walk, walk.getCullFrustum(), false, walk.spectator);
			// A search for just the view, as below, writes over the one before.
			if (searches() > searches) found = list();
			return true;
		}

		@Override
		public Set<Long> found() {
			return found;
		}

		@Override
		public Set<Long> inView(Walk walk) throws ReflectiveOperationException {
			search.invoke(graph, walk, walk.getCullFrustum(), walk.spectator);
			return list();
		}

		private Set<Long> list() throws ReflectiveOperationException {
			Set<Long> parts = new HashSet<>();
			Object areas = graph.getClass().getMethod("getChunkAreaQueue").invoke(graph);
			for (Iterator<?> area = (Iterator<?>) areas.getClass().getMethod("iterator").invoke(areas); area.hasNext(); ) {
				Object next = area.next();
				for (Object part : (Iterable<?>) next.getClass().getField("sectionQueue").get(next)) parts.add(SectionPos.asLong(x.getInt(part) >> 4, y.getInt(part) >> 4, z.getInt(part) >> 4));
			}
			return parts;
		}
	}

	private static final class Sodium implements Searcher {
		private static final String PACKAGE = "net.caffeinemc.mods.sodium.client.render.";
		/** What Sodium notes down about each part of the world. Parts without blocks are not in its list. */
		private static final int HAS_BLOCKS = 1;
		private final Object renderer, manager, regions, fog, regular, local, level = Minecraft.getInstance().level;
		private final Class<?> visitor = Class.forName(PACKAGE + "chunk.lists.CoordinateSectionVisitor"), numbers = Class.forName("net.caffeinemc.mods.sodium.client.util.iterator.ByteIterator");
		private final Class<?> task = Class.forName(PACKAGE + "chunk.async.CullTask");
		private final Method frame, builtMore, distance, distanceFor, exact, traverse, regionAt, flags, hasNext, next;

		Sodium() throws ReflectiveOperationException {
			Class<?> type = Class.forName(PACKAGE + "SodiumWorldRenderer");
			renderer = type.getMethod("instance").invoke(null);
			manager = field(type, "renderSectionManager").get(renderer);
			regions = field(manager.getClass(), "regions").get(manager);
			fog = field(type, "lastFogParameters").get(renderer);
			Class<?> kind = Class.forName(PACKAGE + "chunk.occlusion.CullType");
			regular = kind.getField("REGULAR").get(null);
			local = kind.getField("LOCAL").get(null);
			frame = method(type, "setupTerrain");
			builtMore = method(manager.getClass(), "needsUpdate");
			distance = method(manager.getClass(), "getSearchDistance");
			distanceFor = method(manager.getClass(), "getSearchDistanceForCullType");
			exact = method(Class.forName(PACKAGE + "chunk.async.CullResult"), "getCullTreeLocal");
			traverse = Arrays.stream(Class.forName(PACKAGE + "chunk.tree.TraversableForest").getMethods())
					.filter(m -> m.getName().equals("traverse") && m.getParameterTypes()[0] == visitor && m.getParameterCount() == 4).findFirst().orElseThrow(() -> new NoSuchMethodException("traverse"));
			regionAt = method(regions.getClass(), "getForChunk");
			flags = method(Class.forName(PACKAGE + "chunk.region.RenderRegion"), "getSectionFlags");
			hasNext = method(numbers, "hasNext");
			next = method(numbers, "nextByteAsInt");
		}

		@Override
		public boolean frame(Walk walk) throws ReflectiveOperationException {
			Field background = field(manager.getClass(), "pendingTask");
			while (true) {
				frame.invoke(renderer, walk, viewport(walk), fog, true, false, ((FrustumAccessor) walk.getCullFrustum()).pneumono$matrix());
				Object search = background.get(manager);
				// A part that got ready in this frame is found by the next search. That is the same without us.
				if (search == null) return !(boolean) builtMore.invoke(manager);
				// Until the search is done, Sodium draws what it found before, and that can lack something. Now and then the eyes stay until it is.
				if (walk.patience.nextInt(3) > 0) return false;
				task.getMethod("getResult").invoke(search);
			}
		}

		private static Object viewport(Walk walk) throws ReflectiveOperationException {
			return Frustum.class.getMethod("sodium$createViewport").invoke(walk.getCullFrustum());
		}

		@Override
		public Set<Long> found() throws ReflectiveOperationException {
			Set<Long> parts = new HashSet<>();
			Object lists = manager.getClass().getMethod("getRenderLists").invoke(manager);
			for (Iterator<?> list = (Iterator<?>) lists.getClass().getMethod("iterator", boolean.class).invoke(lists, false); list.hasNext(); ) {
				Object part = list.next(), region = part.getClass().getMethod("getRegion").invoke(part);
				int x = at(region, "getChunkX"), y = at(region, "getChunkY"), z = at(region, "getChunkZ");
				Object indexes = part.getClass().getMethod("sectionsWithGeometryIterator", boolean.class).invoke(part, false);
				while (indexes != null && (boolean) hasNext.invoke(indexes)) {
					int index = (int) next.invoke(indexes);
					parts.add(SectionPos.asLong(x + (index >> 5), y + (index & 3), z + (index >> 2 & 7)));
				}
			}
			return parts;
		}

		private static int at(Object region, String axis) throws ReflectiveOperationException {
			return (int) region.getClass().getMethod(axis).invoke(region);
		}

		/** Has Sodium search right now, on this thread, instead of in the background. */
		@Override
		public Set<Long> inView(Walk walk) throws ReflectiveOperationException {
			Object viewport = viewport(walk);
			Object search = task.getConstructors()[0].newInstance(viewport, distanceFor.invoke(manager, regular, fog), distanceFor.invoke(manager, local, fog), 0, field(manager.getClass(), "occlusionCuller").get(manager), true, level);
			Object result = task.getMethod("call").invoke(search);
			Object tree = exact.invoke(result);
			Set<Long> parts = new HashSet<>();
			float reach = (float) distance.invoke(manager, fog);
			Object collect = Proxy.newProxyInstance(visitor.getClassLoader(), new Class<?>[] {visitor}, (self, method, xyz) -> {
				int x = (int) xyz[0], y = (int) xyz[1], z = (int) xyz[2];
				Object region = regionAt.invoke(regions, x, y, z);
				// Sodium also takes what is up to a block further away than the end of the fog, where nothing can be seen.
				if (region != null && walk.distance(x * 16, y * 16, z * 16) < reach && ((int) flags.invoke(region, (x & 7) << 5 | (z & 7) << 2 | y & 3) & HAS_BLOCKS) != 0) parts.add(SectionPos.asLong(x, y, z));
				return null;
			});
			traverse.invoke(tree.getClass().getField("tree").get(tree), collect, viewport, reach, true);
			return parts;
		}
	}

	/** Eyes that move and turn at all kinds of speeds, stand still at times, and now and then are suddenly somewhere else. */
	private static final class Walk extends Camera {
		private final int seed;
		/** Walks through walls. */
		private final boolean spectator;
		private final Random random;
		/** Not {@link #random}, because it is asked more or less often, depending on the computer. The way should be the same on all of them. */
		private final Random patience;
		private double x, y, z, speedX, speedY, speedZ, turnX, turnY, fov = 70;
		private float yaw, pitch;
		private Frustum view;
		/** It stays in this area, from west to east and from north to south. */
		private final double low, high;

		Walk(int seed, double low, double high) {
			this.seed = seed;
			this.low = low;
			this.high = high;
			spectator = seed % 2 == 1;
			random = new Random(seed);
			patience = new Random(seed);
			jump();
		}

		private void jump() {
			x = low + 4 + random.nextDouble() * (high - low - 8);
			y = 124 + random.nextDouble() * 24;
			z = low + 4 + random.nextDouble() * (high - low - 8);
			yaw = random.nextInt(360);
			pitch = random.nextInt(181) - 90;
		}

		void on() {
			if (random.nextInt(300) == 0) jump();
			if (random.nextInt(40) == 0) {
				double speed = random.nextInt(4) == 0 ? 0 : Math.pow(10, random.nextDouble() * 3 - 3), turn = random.nextInt(4) == 0 ? 0 : Math.pow(10, random.nextDouble() * 3 - 2.5);
				speedX = speed * random.nextGaussian();
				speedY = speed * random.nextGaussian();
				speedZ = speed * random.nextGaussian();
				turnX = turn * random.nextGaussian();
				turnY = turn * random.nextGaussian();
			}
			if (x + speedX < low || x + speedX > high) speedX = -speedX;
			if (y + speedY < 116 || y + speedY > 156) speedY = -speedY;
			if (z + speedZ < low || z + speedZ > high) speedZ = -speedZ;
			x += speedX;
			y += speedY;
			z += speedZ;
			yaw += (float) turnY;
			pitch = Math.clamp(pitch + (float) turnX, -90, 90);
			if (random.nextInt(4) == 0) fov = Math.clamp(fov + random.nextGaussian() * 0.05, 30, 120);
			setRotation(yaw, pitch);
			setPosition(new Vec3(x, y, z));
			Matrix4f projection = new Matrix4f().perspective((float) Math.toRadians(fov), 16 / 9F, 0.05F, 2048);
			view = new Frustum(new Matrix4f().rotation(rotation().conjugate(new Quaternionf())), projection);
			view.prepare(x, y, z);
		}

		/** How far away a part of the world is that starts there. */
		double distance(int partX, int partY, int partZ) {
			double awayX = x - Math.clamp(x, partX, partX + 16), awayY = y - Math.clamp(y, partY, partY + 16), awayZ = z - Math.clamp(z, partZ, partZ + 16);
			return Math.sqrt(awayX * awayX + awayY * awayY + awayZ * awayZ);
		}

		/** Minecraft 26.4.1 asks for it here. */
		public Frustum getCullFrustum() {
			return view;
		}
	}
}
