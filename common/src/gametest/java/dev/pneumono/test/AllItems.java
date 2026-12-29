package dev.pneumono.test;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.Corners;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;

/** Draws every item in the game in the normal way and in ours. Every number must be the same, and what is left out must point away from the eye. */
final class AllItems {
	private static final int FACE = 4 * Corners.WHOLE;

	private AllItems() {}

	static void check(Minecraft mc) {
		Random random = new Random(7);
		ItemStackRenderState item = new ItemStackRenderState();
		int faces = 0, left = 0, slow = 0;
		long start = System.nanoTime();
		for (Item kind : BuiltInRegistries.ITEM) {
			ItemStack stack = new ItemStack(kind);
			if (random.nextInt(3) == 0) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			for (ItemDisplayContext where : ItemDisplayContext.values()) {
				String name = kind + " as " + where + (stack.hasFoil() ? ", enchanted" : "");
				if (!equal(size(mc, item, stack, where, false), size(mc, item, stack, where, true))) throw new AssertionError(name + " has another size at first");
				if (!equal(size(mc, item, stack, where, false), size(mc, item, stack, where, true))) throw new AssertionError(name + " has another size later");
				if (random.nextInt(3) > 0) continue;
				for (Parts part : Parts.of(item, pose(random), random.nextInt(16) << 4 | random.nextInt(16) << 20, random)) {
					Map<RenderType, byte[]> normal = draw(part, false, false);
					int before = Work.faces;
					Map<RenderType, byte[]> all = draw(part, true, false), seen = draw(part, true, true);
					slow += Work.faces - before;
					if (!normal.keySet().equals(all.keySet())) throw new AssertionError(name + " is drawn as " + all.keySet() + ", not " + normal.keySet());
					for (RenderType type : normal.keySet()) {
						byte[] whole = all.get(type), some = seen.getOrDefault(type, new byte[0]);
						same(name, normal.get(type), whole, type.format().getVertexSize());
						if (type.format().getVertexSize() == Corners.GLINT) {
							// The faces of a glint can't be told apart, but there have to be as many as the item has.
							if (seen.values().stream().noneMatch(other -> other != some && other.length / Corners.WHOLE == some.length / Corners.GLINT)) throw new AssertionError(name + " and its glint have different faces");
							continue;
						}
						if (type.format().getVertexSize() == Corners.WHOLE && !Arrays.equals(whole, some)) pointAway(name, whole, some);
						faces += whole.length / FACE;
						left += (whole.length - some.length) / FACE;
					}
				}
			}
		}
		Modules.FAST_DRAWING.enabled.reset();
		PneumonoClient.LOGGER.info("All items: {} faces, {} left out, {} drawn by the game with the feature, in {} ms", faces, left, slow, (System.nanoTime() - start) / 1_000_000);
		if (!BackFaces.SHADERS && (left < faces / 4 || slow > faces / 10)) throw new AssertionError("hardly any item is drawn in the new way");
	}

	private static PoseStack pose(Random random) {
		PoseStack pose = new PoseStack();
		pose.translate(random.nextGaussian() * 4, random.nextGaussian() * 4, random.nextGaussian() * 4);
		pose.mulPose(new Matrix4f().rotationXYZ(random.nextFloat() * 7, random.nextFloat() * 7, random.nextFloat() * 7));
		float size = 0.3f + random.nextFloat() * 1.5f;
		if (random.nextBoolean()) pose.scale(size, size, size);
		else pose.scale(random.nextBoolean() ? -size : size, size, size * (0.5f + random.nextFloat()));
		return pose;
	}

	private static AABB size(Minecraft mc, ItemStackRenderState item, ItemStack stack, ItemDisplayContext where, boolean fast) {
		Modules.FAST_DRAWING.enabled.set(fast);
		mc.getItemModelResolver().updateForTopItem(item, stack, where, mc.level, null, 0);
		return item.getModelBoundingBox();
	}

	private static boolean equal(AABB a, AABB b) {
		return a.minX == b.minX && a.minY == b.minY && a.minZ == b.minZ && a.maxX == b.maxX && a.maxY == b.maxY && a.maxZ == b.maxZ;
	}

	private static Map<RenderType, byte[]> draw(Parts part, boolean fast, boolean inWorld) {
		Modules.FAST_DRAWING.enabled.set(fast);
		BackFaces.inWorld = inWorld;
		try (Caught caught = new Caught()) {
			part.draw(caught);
			return caught.bytes();
		} finally {
			BackFaces.inWorld = false;
		}
	}

	/** Not every mod keeps the direction at its full length, so that can be one step of 127 off. */
	private static void same(String name, byte[] normal, byte[] ours, int corner) {
		boolean same = normal.length == ours.length;
		for (int i = 0; same && i < normal.length; i++) {
			int at = corner == Corners.WHOLE ? i % corner : 0;
			same = Math.abs(normal[i] - ours[i]) <= (at < 32 ? 0 : 1);
			if (!same) name += ", face " + i / corner / 4 + ", corner " + i / corner % 4 + ", byte " + i % corner + ": " + normal[i] + " became " + ours[i];
		}
		if (!same) throw new AssertionError("not the same numbers: " + name + ", " + normal.length + " and " + ours.length + " bytes");
	}

	private static void pointAway(String name, byte[] whole, byte[] some) {
		int next = 0;
		for (int at = 0; at < whole.length; at += FACE) {
			if (next < some.length && Arrays.equals(whole, at, at + FACE, some, next, next + FACE)) {
				next += FACE;
				continue;
			}
			ByteBuffer in = ByteBuffer.wrap(whole).order(ByteOrder.LITTLE_ENDIAN);
			Vector3d[] p = new Vector3d[3];
			for (int i = 0, from = at; i < 3; i++, from += Corners.WHOLE) p[i] = new Vector3d(in.getFloat(from), in.getFloat(from + 4), in.getFloat(from + 8));
			Vector3d normal = p[1].sub(p[0], new Vector3d()).cross(p[2].sub(p[0], new Vector3d()));
			if (!(normal.dot(p[0]) > 0)) throw new AssertionError(name + " misses a face that you can see");
		}
		if (next < some.length) throw new AssertionError(name + " has faces that the game does not draw");
	}
}
