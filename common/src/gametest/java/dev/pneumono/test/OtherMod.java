package dev.pneumono.test;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pneumono.client.platform.Game;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.KeyMapping;

/** What the pretend mod in {@code othermod} makes of the game's numbers. Zero leaves a number as it is. */
public final class OtherMod implements ClientModInitializer {
	public static volatile float fade;
	public static volatile int chatLines;
	public static volatile long closeDelay;
	/** The delay that the last loading screen really got. */
	public static volatile long usedDelay;
	/** Named like the keys of Zoomify, OK Zoomer and Logical Zoom. Theirs are on C, this one is on no key until a test needs it. */
	public static final KeyMapping ZOOM_KEY = new KeyMapping("key.othermod.zoom", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC);

	@Override
	public void onInitializeClient() {
		Game.registerKey(ZOOM_KEY);
	}
}
