package dev.pneumono.test;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import dev.pneumono.client.LetterRun;
import dev.pneumono.client.Modules;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.client.Texts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Writes texts as they are on the screen and in the world, in the normal way and in ours. Every number must be the same, when a text is new,
 * and also when it is kept from an earlier frame.
 */
final class Letters {
	private static final int TEXTS = 300;

	/** How a text looks. */
	record Look(float x, float y, int color, int behind, int outline, int light, boolean shadow, Font.DisplayMode mode, Matrix4f pose) {}

	private Letters() {}

	static void check(Minecraft mc) {
		Random random = new Random(3);
		int letters = 0;
		for (int i = 0; i < TEXTS; i++) {
			StringBuilder words = new StringBuilder();
			for (int j = 0; j < 12; j++) words.append(random.nextInt(3) == 0 ? "§" + "0123456789abcdefklmnor".charAt(random.nextInt(22)) : "").append((char) (33 + random.nextInt(i % 5 == 0 ? 2000 : 90)));
			FormattedCharSequence text = Component.literal(words.toString().replace("§k", "§l")).getVisualOrderText(); // Those letters are random.
			Matrix4f pose = new Matrix4f().translation(random.nextFloat() * 20 - 10, random.nextFloat() * 20 - 10, random.nextFloat() * -30)
					.rotateXYZ(random.nextFloat() * 7, random.nextFloat() * 7, random.nextFloat() * 7).scale(random.nextFloat() * 0.1f, -0.025f, 0.025f);
			Look look = new Look(random.nextFloat() * -50, random.nextInt(20) - 10, random.nextInt(), random.nextInt(2) * 0x40000000, random.nextInt(4) == 0 ? random.nextInt() | 1 : 0,
					random.nextInt(16) << 4 | random.nextInt(16) << 20, random.nextBoolean(), Font.DisplayMode.values()[random.nextInt(3)], pose);
			Matrix3x2f place = new Matrix3x2f().translation(random.nextInt(400), random.nextInt(300)).scale(random.nextInt(3) + 1);
			Map<RenderType, byte[]> world = world(mc, text, look, false);
			byte[] screen = screen(mc, text, look, place, false);
			for (int time = 1; time <= 3; time++) {
				int runs = LetterRun.drawn;
				Map<RenderType, byte[]> ours = world(mc, text, look, true);
				if (!world.keySet().equals(ours.keySet())) throw new AssertionError(words + " is written as " + ours.keySet() + ", not " + world.keySet() + ", time " + time);
				for (RenderType type : world.keySet()) if (!Arrays.equals(world.get(type), ours.get(type))) throw new AssertionError("not the same numbers in the world for " + words + ", time " + time);
				// The outline of a glowing sign goes another way.
				if (time > 1 && look.outline == 0 && LetterRun.drawn == runs) throw new AssertionError(words + " is still written letter by letter in the world, time " + time);
				runs = LetterRun.drawn;
				if (!Arrays.equals(screen, screen(mc, text, look, place, true))) throw new AssertionError("not the same numbers on the screen for " + words + ", time " + time);
				if (time > 1 && LetterRun.drawn == runs) throw new AssertionError(words + " is still written letter by letter on the screen, time " + time);
			}
			for (RenderType type : world.keySet()) letters += world.get(type).length / type.format().getVertexSize() / 4;
		}
		if (letters < 3000) throw new AssertionError("hardly any letters were written");
		FormattedCharSequence magic = Component.literal("abc§kabcdefghijklmnop").getVisualOrderText();
		Look look = new Look(0, 0, -1, 0, 0, 0, false, Font.DisplayMode.NORMAL, new Matrix4f());
		byte[][] magics = new byte[4][];
		for (int time = 0; time < 4; time++) magics[time] = screen(mc, magic, look, new Matrix3x2f(), true);
		if (Arrays.equals(magics[1], magics[2]) || Arrays.equals(magics[2], magics[3])) throw new AssertionError("random letters stand still");
		Modules.FAST_DRAWING.enabled.reset();
		PneumonoClient.LOGGER.info("Letters: {} in the world and as many on the screen, all the same", letters);
	}

	private static Map<RenderType, byte[]> world(Minecraft mc, FormattedCharSequence text, Look look, boolean ours) {
		Modules.FAST_DRAWING.enabled.set(ours);
		try (Caught caught = new Caught()) {
			Parts.write(mc.font, text, look, caught);
			return caught.bytes();
		}
	}

	private static byte[] screen(Minecraft mc, FormattedCharSequence text, Look look, Matrix3x2f place, boolean ours) {
		Modules.FAST_DRAWING.enabled.set(ours);
		try (Pen pen = new Pen(place)) {
			mc.font.prepareText(text, (int) look.x, look.y, look.color, look.shadow, false, look.behind).visit(pen);
			return pen.bytes();
		}
	}

	/** Takes letters like the screen does, one page of a font after the other. */
	private static final class Pen implements Font.GlyphVisitor, Texts.Drawing, AutoCloseable {
		private final Matrix3x2f place;
		private final Map<Object, BufferBuilder> pages = new LinkedHashMap<>();
		private final List<ByteBufferBuilder> memory = new ArrayList<>();

		private Pen(Matrix3x2f place) {
			this.place = place;
		}

		@Override
		public void acceptGlyph(TextRenderable.Styled letter) {
			acceptEffect(letter);
		}

		@Override
		public void acceptEffect(TextRenderable letter) {
			Parts.onScreen(letter, place, pages.computeIfAbsent(letter.textureView(), page -> {
				ByteBufferBuilder room = new ByteBufferBuilder(1 << 12);
				memory.add(room);
				return Parts.builder(room, letter);
			}));
		}

		private byte[] bytes() {
			ByteArrayOutputStream all = new ByteArrayOutputStream();
			for (BufferBuilder page : pages.values()) {
				try (MeshData mesh = page.buildOrThrow()) {
					byte[] bytes = new byte[mesh.vertexBuffer().remaining()];
					mesh.vertexBuffer().get(bytes);
					all.writeBytes(bytes);
				}
			}
			return all.toByteArray();
		}

		@Override
		public void close() {
			memory.forEach(ByteBufferBuilder::close);
		}
	}

	/** The plain letters of a text. */
	static String words(FormattedCharSequence text) {
		StringBuilder words = new StringBuilder();
		text.accept((at, style, letter) -> {
			words.appendCodePoint(letter);
			return true;
		});
		return words.toString();
	}
}
