package dev.pneumono.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.platform.Game;
import dev.pneumono.core.ClickCounter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

/** Counts how often the player presses attack and use, on whatever key or button those are. */
public final class Clicks {
	public static final ClickCounter LEFT = new ClickCounter();
	public static final ClickCounter RIGHT = new ClickCounter();

	private Clicks() {}

	/** Called for every key and mouse button pressed while playing, but not for the repeats of a key held down. */
	public static void pressed(InputConstants.Key key) {
		Options options = Minecraft.getInstance().options;
		if (key.equals(Game.boundKey(options.keyAttack))) LEFT.click(System.nanoTime());
		if (key.equals(Game.boundKey(options.keyUse))) RIGHT.click(System.nanoTime());
	}
}
