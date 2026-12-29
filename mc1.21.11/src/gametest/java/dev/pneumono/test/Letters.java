package dev.pneumono.test;

import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

import java.util.Arrays;
import java.util.Map;
import java.util.Random;

/** Writes names and signs as they are in the world, in the normal way and in ours. Every number must be the same. */
final class Letters {
	private Letters() {}

	static void check(Minecraft mc) {
		Random random = new Random(3);
		int letters = 0;
		for (int i = 0; i < 300; i++) {
			StringBuilder text = new StringBuilder();
			for (int j = 0; j < 12; j++) text.append(random.nextInt(3) == 0 ? "§" + "0123456789abcdefklmnor".charAt(random.nextInt(22)) : "").append((char) (33 + random.nextInt(i % 5 == 0 ? 2000 : 90)));
			Component name = Component.literal(text.toString().replace("§k", "§l")); // Those letters are random.
			Matrix4f pose = new Matrix4f().translation(random.nextFloat() * 20 - 10, random.nextFloat() * 20 - 10, random.nextFloat() * -30)
					.rotateXYZ(random.nextFloat() * 7, random.nextFloat() * 7, random.nextFloat() * 7).scale(random.nextFloat() * 0.1f, -0.025f, 0.025f);
			float x = random.nextFloat() * -50, y = random.nextInt(20) - 10;
			int color = random.nextInt(), behind = random.nextInt(2) * 0x40000000, light = random.nextInt(16) << 4 | random.nextInt(16) << 20;
			boolean shadow = random.nextBoolean();
			Font.DisplayMode mode = Font.DisplayMode.values()[random.nextInt(3)];
			Map<RenderType, byte[]> normal = draw(mc, name, x, y, color, shadow, pose, mode, behind, light, false), ours = draw(mc, name, x, y, color, shadow, pose, mode, behind, light, true);
			if (!normal.keySet().equals(ours.keySet())) throw new AssertionError(text + " is written as " + ours.keySet() + ", not " + normal.keySet());
			for (RenderType type : normal.keySet()) {
				if (!Arrays.equals(normal.get(type), ours.get(type))) throw new AssertionError("not the same numbers for " + text);
				letters += normal.get(type).length / type.format().getVertexSize() / 4;
			}
		}
		Modules.FAST_DRAWING.enabled.reset();
		PneumonoClient.LOGGER.info("Letters in the world: {}, all the same", letters);
		if (letters < 3000) throw new AssertionError("hardly any letters were written");
	}

	private static Map<RenderType, byte[]> draw(Minecraft mc, Component name, float x, float y, int color, boolean shadow, Matrix4f pose, Font.DisplayMode mode, int behind, int light, boolean fast) {
		Modules.FAST_DRAWING.enabled.set(fast);
		try (Caught caught = new Caught()) {
			mc.font.drawInBatch(name, x, y, color, shadow, pose, caught::get, mode, behind, light);
			return caught.bytes();
		}
	}
}
