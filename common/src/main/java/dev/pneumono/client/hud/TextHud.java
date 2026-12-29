package dev.pneumono.client.hud;

import dev.pneumono.client.platform.Draw;
import dev.pneumono.core.HudPosition.Anchor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import java.util.List;
import java.util.function.Function;

/** Lines of text, rebuilt ten times a second instead of every frame. */
public class TextHud extends HudItem {
	private static final long REFRESH = 100_000_000L;
	private final Function<Minecraft, List<String>> source;
	private final List<String> sample;
	private List<String> lines = List.of();
	private int width;
	private long next;

	TextHud(String id, String name, String description, boolean on, Anchor h, Anchor v, int dx, int dy, List<String> sample, Function<Minecraft, List<String>> source) {
		super(id, name, description, on, h, v, dx, dy);
		this.sample = sample;
		this.source = source;
	}

	@Override
	public void prepare(boolean editing) {
		long now = System.nanoTime();
		if (!editing && next != 0 && now - next < 0) return;
		next = now + REFRESH;
		lines = source.apply(Minecraft.getInstance());
		if (editing && lines.isEmpty()) lines = sample;
		Font font = Minecraft.getInstance().font;
		width = 0;
		for (String line : lines) width = Math.max(width, font.width(line) + 6);
	}

	@Override
	public int width() {
		return width;
	}

	@Override
	public int height() {
		return lines.size() * 10 + 4;
	}

	@Override
	public void draw(Draw draw) {
		for (int i = 0; i < lines.size(); i++) draw.text(lines.get(i), 3, 3 + i * 10, TEXT);
	}
}
