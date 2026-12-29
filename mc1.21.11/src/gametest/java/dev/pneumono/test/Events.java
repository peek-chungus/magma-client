package dev.pneumono.test;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.pneumono.test.mixin.KeyboardProbe;
import dev.pneumono.test.mixin.MouseProbe;
import dev.pneumono.test.mixin.WindowProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;

import java.util.ArrayDeque;
import java.util.Queue;

/**
 * Input that waits at the system until the game asks for it, as on a real computer. The test library blocks real input, and its own only
 * comes between frames. Done differently in each Minecraft version.
 */
public final class Events {
	private static final Queue<Runnable> WAITING = new ArrayDeque<>();
	private static final Queue<Runnable> WHILE_DRAWING = new ArrayDeque<>();

	private Events() {}

	static void key(Minecraft minecraft, int key, boolean down) {
		WAITING.add(() -> ((KeyboardProbe) minecraft.keyboardHandler).pneumono$keyPress(minecraft.getWindow().handle(), down ? InputConstants.PRESS : InputConstants.RELEASE, new KeyEvent(key, 0, 0)));
	}

	/** Presses a key at once, together with Shift. The test library does not tell the game about Shift. */
	static void withShift(Minecraft minecraft, int key) {
		for (int action : new int[] {InputConstants.PRESS, InputConstants.RELEASE}) ((KeyboardProbe) minecraft.keyboardHandler).pneumono$keyPress(minecraft.getWindow().handle(), action, new KeyEvent(key, 0, 1));
	}

	static void button(Minecraft minecraft, boolean down) {
		WAITING.add(() -> ((MouseProbe) minecraft.mouseHandler).pneumono$onButton(minecraft.getWindow().handle(), new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0), down ? InputConstants.PRESS : InputConstants.RELEASE));
	}

	static void move(Minecraft minecraft, double x) {
		WAITING.add(() -> ((MouseProbe) minecraft.mouseHandler).pneumono$onMove(minecraft.getWindow().handle(), minecraft.mouseHandler.xpos() + x, minecraft.mouseHandler.ypos()));
	}

	/** The window has another size. */
	static void size(Minecraft minecraft) {
		Window window = minecraft.getWindow();
		WAITING.add(() -> ((WindowProbe) (Object) window).pneumono$onFramebufferResize(window.handle(), window.getWidth(), window.getHeight()));
	}

	/** Runs once, when the next picture is being drawn. */
	static void whileDrawing(Runnable action) {
		WHILE_DRAWING.add(action);
	}

	/** The game asks for new input. */
	public static void take() {
		run(WAITING);
	}

	public static void drawing() {
		run(WHILE_DRAWING);
	}

	private static void run(Queue<Runnable> actions) {
		for (Runnable action; (action = actions.poll()) != null; ) action.run();
	}
}
