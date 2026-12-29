package dev.pneumono.test;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.CardCorners;
import dev.pneumono.client.Corners;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.platform.ArmorGlint;
import dev.pneumono.client.platform.MobBoxes;
import dev.pneumono.client.platform.MobPicture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SpriteCoordinateExpander;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Draws every model in the game with VulkanMod's way and with ours. Every number must be the same, and what is left out must be out of sight. */
final class Boxes {
	private static final int SIDE = 4 * Corners.WHOLE, SIZE = 64;
	private static final Identifier SKIN = Identifier.fromNamespaceAndPath("pneumono", "test_skin");
	/** Whether the last model has to be sorted. */
	private static boolean seeThrough;

	private Boxes() {}

	/** How many sides of boxes were left out so far, or -1 without that. */
	static int skipped() {
		return MobBoxes.ON ? MobBoxes.skipped : -1;
	}

	/** How many times the glint of armor was drawn from the corners of the armor so far, or -1 without that. */
	static int glints() {
		return BackFaces.SHADERS ? -1 : ArmorGlint.drawn;
	}

	/** One side of a box, as the graphics card gets it. The eye is at zero. */
	private record Side(byte[] bytes, Vector3d a, Vector3d right, Vector3d down, Vector3d normal, float[] spot) {
		static Side read(byte[] all, int at) {
			ByteBuffer in = ByteBuffer.wrap(all, at, SIDE).slice().order(ByteOrder.LITTLE_ENDIAN);
			Vector3d[] p = new Vector3d[4];
			float[] spot = new float[8];
			for (int i = 0; i < 4; i++) {
				int corner = i * Corners.WHOLE;
				p[i] = new Vector3d(in.getFloat(corner), in.getFloat(corner + 4), in.getFloat(corner + 8));
				spot[i * 2] = in.getFloat(corner + 16);
				spot[i * 2 + 1] = in.getFloat(corner + 20);
			}
			Vector3d right = p[1].sub(p[0]), down = p[3].sub(p[0]);
			return new Side(Arrays.copyOfRange(all, at, at + SIDE), p[0], right, down, right.cross(down, new Vector3d()), spot);
		}

		/** How much the picture shows at this place, from 0 to 255. */
		int alpha(NativeImage skin, double s, double t) {
			double u = spot[0] + s * (spot[2] - spot[0]) + t * (spot[6] - spot[0]), v = spot[1] + s * (spot[3] - spot[1]) + t * (spot[7] - spot[1]);
			return skin.getPixel(Math.clamp((int) (u * SIZE), 0, SIZE - 1), Math.clamp((int) (v * SIZE), 0, SIZE - 1)) >>> 24;
		}

		/** Whether this side hides that point from the eye. */
		boolean hides(Vector3d point, NativeImage skin) {
			double far = normal.dot(a) / normal.dot(point);
			if (!(far > 0) || far > 1 - 1e-6) return false;
			Vector3d from = new Vector3d(point).mul(far).sub(a);
			double size = normal.lengthSquared(), s = from.cross(down, new Vector3d()).dot(normal) / size, t = right.cross(from, new Vector3d()).dot(normal) / size;
			return s > -1e-3 && s < 1.001 && t > -1e-3 && t < 1.001 && alpha(skin, Math.clamp(s, 1e-3, 0.999), Math.clamp(t, 1e-3, 0.999)) == 255;
		}
	}

	static void check(Minecraft mc) {
		if (!MobBoxes.ON) return;
		Random random = new Random(5);
		TextureAtlasSprite sprite = mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(Blocks.STONE.defaultBlockState());
		int[] sides = new int[3], left = new int[3];
		int before = MobBoxes.skipped;
		for (var layer : LayerDefinitions.createRoots().entrySet()) {
			ModelPart root = layer.getValue().bakeRoot();
			NativeImage skin = skin(random);
			mc.getTextureManager().register(SKIN, new DynamicTexture(SKIN::toString, skin));
			for (int i = 0; i < 6; i++) {
				PoseStack pose = new PoseStack();
				float far = random.nextInt(4) == 0 ? 0.7f : 7;
				pose.translate(random.nextGaussian() * far, random.nextGaussian() * far, random.nextGaussian() * far);
				pose.mulPose(new Quaternionf().rotationXYZ(random.nextFloat() * 7, random.nextFloat() * 7, random.nextFloat() * 7));
				float size = 0.3f + random.nextFloat() * 1.5f;
				pose.scale(random.nextInt(4) == 0 ? -size : size, size, size * (0.8f + random.nextFloat() * 0.4f));
				int color = random.nextInt(4) == 0 ? 0x99ff8800 : 0xffcceeff, kind = i % 3;
				RenderType type = kind == 0 ? RenderTypes.entitySolid(SKIN) : kind == 1 ? RenderTypes.entityCutoutNoCull(SKIN) : RenderTypes.entityTranslucent(SKIN);
				byte[] normal = draw(root, pose, color, false, null, null), all = draw(root, pose, color, true, null, null), seen = draw(root, pose, color, true, type, null);
				boolean sorted = seeThrough;
				String name = layer.getKey() + ", way " + i;
				onCard(name, seen, root, pose, color, type, null);
				onCard(name + ", from a sprite", draw(root, pose, color, true, null, sprite), root, pose, color, null, sprite);
				if (!Arrays.equals(normal, all)) throw new AssertionError(name + " is not drawn as VulkanMod draws it");
				if (!Arrays.equals(draw(root, pose, color, false, null, sprite), draw(root, pose, color, true, null, sprite))) throw new AssertionError(name + " is not drawn as VulkanMod draws it from a sprite");
				if (kind != 0 && seen.length > 0 && sorted != (color >>> 24 != 255 || !solid(skin))) throw new AssertionError(name + (sorted ? " is sorted for nothing" : " is not sorted, but you can see through it"));
				if (color >>> 24 != 255 && kind != 0 && seen.length != all.length) throw new AssertionError(name + " can be seen through, but has sides missing");
				outOfSight(name, all, seen, kind == 0 ? null : skin);
				sides[kind] += all.length / SIDE;
				left[kind] += (all.length - seen.length) / SIDE;
			}
		}
		pictures(mc, random);
		mc.getTextureManager().release(SKIN);
		PneumonoClient.LOGGER.info("Boxes of mobs: of {} sides, {} were left out", Arrays.toString(sides), Arrays.toString(left));
		for (int kind = 0; kind < 3; kind++) if (left[kind] < sides[kind] / 10) throw new AssertionError("hardly any side is left out");
		if (MobBoxes.skipped - before != left[0] + left[1] + left[2]) throw new AssertionError("the count of sides is wrong");
		Modules.FAST_DRAWING.enabled.reset();
	}

	/** What we leave to the graphics card has to come to the same. Here the client does that in place of the card. */
	private static void onCard(String name, byte[] normal, ModelPart root, PoseStack pose, int color, RenderType type, TextureAtlasSprite sprite) {
		if (!Kernel.possible()) return;
		int before = MobBoxes.skipped;
		CardCorners.newFrame(true);
		byte[] card = draw(root, pose, color, true, type, sprite);
		int faces = 0;
		for (int i = 0; i < CardCorners.meshes(); i++) faces += CardCorners.mesh(i).faces();
		CardCorners.newFrame(false);
		MobBoxes.skipped = before;
		if (!Arrays.equals(normal, card)) throw new AssertionError(name + " has other corners from the graphics card");
		if (faces != normal.length / SIDE) throw new AssertionError(name + " is not left to the graphics card");
	}

	/** The pictures of the game are known, and one that keeps changing is not trusted. */
	private static void pictures(Minecraft mc, Random random) {
		RenderType creeper = RenderTypes.entityCutoutNoCull(Identifier.withDefaultNamespace("textures/entity/creeper/creeper.png")), test = RenderTypes.entityCutoutNoCull(SKIN);
		if (MobBoxes.Unseen.of(creeper).picture() == null) throw new AssertionError("the picture of the creeper is not known");
		DynamicTexture changing = new DynamicTexture(SKIN::toString, skin(random));
		mc.getTextureManager().register(SKIN, changing);
		MobPicture first = MobBoxes.Unseen.of(test).picture();
		changing.upload();
		MobPicture second = MobBoxes.Unseen.of(test).picture();
		if (first == null || second == null || first == second) throw new AssertionError("a picture that changed once is not looked at again");
		for (int i = 0; i < 9; i++) changing.upload();
		if (MobBoxes.Unseen.of(test).picture() != null) throw new AssertionError("a picture that keeps changing is still trusted");
	}

	/** Whether every pixel is either solid or thrown away by the game's shader. */
	private static boolean solid(NativeImage skin) {
		return Arrays.stream(skin.getPixels()).map(color -> color >>> 24).allMatch(alpha -> alpha == 255 || alpha / 255f < 0.1f);
	}

	/** Solid, or with some holes and empty parts of all sizes. */
	private static NativeImage skin(Random random) {
		NativeImage skin = new NativeImage(SIZE, SIZE, false);
		for (int i = 0; i < SIZE * SIZE; i++) skin.setPixel(i % SIZE, i / SIZE, random.nextInt() | 0xff000000);
		int[] alphas = {0, 25, 26, 128, 254};
		for (int i = random.nextInt(10); i < 9; i++) {
			int x = random.nextInt(SIZE), y = random.nextInt(SIZE), w = 1 + random.nextInt(i < 5 ? 2 : 30), h = 1 + random.nextInt(i < 5 ? 2 : 30), alpha = alphas[i % 5];
			for (int k = 0; k < w * h; k++) skin.setPixel((x + k % w) % SIZE, (y + k / w) % SIZE, alpha << 24 | 0x336699);
		}
		return skin;
	}

	private static byte[] draw(ModelPart root, PoseStack pose, int color, boolean fast, RenderType type, TextureAtlasSprite sprite) {
		Modules.FAST_DRAWING.enabled.set(fast);
		BackFaces.inWorld = true;
		try (ByteBufferBuilder memory = new ByteBufferBuilder(1 << 16)) {
			BufferBuilder builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
			if (type != null) ((MobBoxes.Room) builder).pneumono$unseen(MobBoxes.Unseen.of(type));
			VertexConsumer out = sprite == null ? builder : new SpriteCoordinateExpander(builder, sprite);
			root.render(pose, out, 0xa000f0, 0x30005, color);
			seeThrough = ((MobBoxes.Room) builder).pneumono$seeThrough();
			try (MeshData mesh = builder.build()) {
				if (mesh == null) return new byte[0];
				byte[] bytes = new byte[mesh.vertexBuffer().remaining()];
				mesh.vertexBuffer().get(bytes);
				return bytes;
			}
		} finally {
			BackFaces.inWorld = false;
		}
	}

	/** Without a picture, the graphics card shows only the outside of each side. */
	private static void outOfSight(String name, byte[] all, byte[] seen, NativeImage skin) {
		List<Side> kept = new ArrayList<>(), missing = new ArrayList<>();
		for (int at = 0; at < seen.length; at += SIDE) kept.add(Side.read(seen, at));
		int next = 0;
		for (int at = 0; at < all.length; at += SIDE) {
			Side side = Side.read(all, at);
			if (next < kept.size() && Arrays.equals(side.bytes, kept.get(next).bytes)) next++;
			else missing.add(side);
		}
		if (next < kept.size()) throw new AssertionError(name + " has sides that VulkanMod does not draw");
		for (Side side : missing) {
			if (skin == null) {
				if (side.normal.dot(side.a) <= 0) throw new AssertionError(name + " misses a side that you can see");
				continue;
			}
			for (int i = 0; i < 9; i++) {
				double s = 0.1 + i % 3 * 0.4, t = 0.1 + i / 3 * 0.4;
				if (side.alpha(skin, s, t) < 26) continue;
				Vector3d point = new Vector3d(side.a).fma(s, side.right).fma(t, side.down);
				if (kept.stream().noneMatch(other -> other.hides(point, skin))) throw new AssertionError(name + " misses a side that you can see: " + side + " at " + s + ", " + t);
			}
		}
	}
}
