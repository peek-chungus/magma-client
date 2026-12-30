package dev.pneumono.test;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.client.gui.components.debug.DebugScreenProfile;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class F3 {
	private F3() {}

	/** Opens it with every line that there is, also those of other mods. */
	static void all(Minecraft mc) {
		for (Identifier entry : DebugScreenEntries.allEntries().keySet()) mc.debugEntries.setStatus(entry, DebugScreenEntryStatus.IN_OVERLAY);
		mc.debugEntries.setOverlayVisible(true);
	}

	/** Keeps these lines on the screen, also without F3. */
	static void pin(Minecraft mc, Set<String> lines) {
		for (var entry : DebugScreenEntries.allEntries().keySet()) if (lines.contains(entry.getPath())) mc.debugEntries.setStatus(entry, DebugScreenEntryStatus.ALWAYS_ON);
	}

	static void reset(Minecraft mc) {
		mc.debugEntries.setOverlayVisible(false);
		mc.debugEntries.loadProfile(DebugScreenProfile.DEFAULT);
		mc.debugEntries.save();
	}

	/** Every text and every box. */
	static List<F3Test.Piece> pieces(Minecraft mc) {
		GuiRenderState screen = new GuiRenderState();
		mc.gui.getDebugOverlay().render(new GuiGraphics(mc, screen, 0, 0));
		List<F3Test.Piece> all = new ArrayList<>();
		screen.forEachText(text -> all.add(new F3Test.Piece(Letters.words(text.text), text.x, text.y, text.color)));
		screen.forEachElement(box -> all.add(new F3Test.Piece("box of " + box.bounds().width() + " x " + box.bounds().height(), box.bounds().left(), box.bounds().top(), 0)), GuiRenderState.TraverseRange.ALL);
		return all;
	}
}
