package dev.pneumono.test;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pneumono.client.platform.EmptyAir;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Checks the shortcut for particles in empty air against the game's own answer, all around the blocks of the test. */
final class Air {
	private Air() {}

	static void check(Minecraft mc) {
		Random random = new Random(3);
		int empty = 0, hits = 0;
		for (int i = 0; i < 20000; i++) {
			double x = random.nextDouble() * 32 - 16, y = 94 + random.nextDouble() * 24, z = random.nextDouble() * 24 - 10, size = random.nextDouble() * 0.6;
			AABB box = new AABB(x, y, z, x + size, y + size, z + size);
			Vec3 move = new Vec3(random.nextGaussian() * 0.8, random.nextGaussian() * 0.8, random.nextGaussian() * 0.8);
			boolean air = EmptyAir.around(mc.level, box, move);
			Vec3 real = Entity.collideBoundingBox(CollisionContext.positionContext(y), move, box, mc.level, List.of());
			if (air) empty++;
			if (!real.equals(move)) hits++;
			if (air && !real.equals(move)) throw new AssertionError("a particle at " + box + " moving " + move + " should have hit something");
		}
		checkParts();
		if (empty < 100 || hits < 100) throw new AssertionError("the check saw " + empty + " empty places and " + hits + " hits");
	}

	/** A model part drawn twice must be wrapped once, and again only when its texture changes. */
	private static void checkParts() {
		ModelPart part = new ModelPart(List.of(), Map.of());
		List<Object> models = new ArrayList<>();
		OrderedSubmitNodeCollector collector = (OrderedSubmitNodeCollector) Proxy.newProxyInstance(Air.class.getClassLoader(), new Class<?>[]{OrderedSubmitNodeCollector.class}, (proxy, method, args) -> {
			if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
			if (method.getName().equals("submitModel")) models.add(args[0]);
			return null;
		});
		RenderType first = Sheets.cutoutItemSheet(), second = Sheets.translucentItemSheet();
		for (RenderType type : List.of(first, first, second)) collector.submitModelPart(part, new PoseStack(), type, 0, 0, null);
		if (models.size() != 3 || models.get(0) != models.get(1) || models.get(1) == models.get(2)) throw new AssertionError("model parts are not reused correctly: " + models);
		if (((Model<?>) models.get(2)).renderType(null) != second) throw new AssertionError("a model part kept its old texture");
	}
}
