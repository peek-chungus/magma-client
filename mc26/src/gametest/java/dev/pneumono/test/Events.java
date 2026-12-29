package dev.pneumono.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_KeyboardEvent;
import org.lwjgl.sdl.SDL_MouseMotionEvent;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.Consumer;

/**
 * Input that waits at the system until the game asks for it, as on a real computer. The test library blocks real input, and its own only
 * comes between frames. Done differently in each Minecraft version.
 */
public final class Events {
	/** The number of the keyboard and the mouse that these events say they are from. */
	private static final int OURS = 26041;
	private static final Queue<Runnable> WHILE_DRAWING = new ArrayDeque<>();

	private Events() {}

	static void key(Minecraft minecraft, int key, boolean down) {
		send(event -> event.key().type(down ? SDLEvents.SDL_EVENT_KEY_DOWN : SDLEvents.SDL_EVENT_KEY_UP).which(OURS).scancode(key));
	}

	/** Presses a key at once, together with Shift. The test library does not tell the game about Shift. */
	static void withShift(Minecraft minecraft, int key) {
		for (int action : new int[] {InputConstants.PRESS, InputConstants.RELEASE}) minecraft.keyboardHandler.keyPress(minecraft.getWindow().handle(), action, new KeyEvent(key, key == InputConstants.KEY_TAB ? '\t' : 0, 1, false));
	}

	static void button(Minecraft minecraft, boolean down) {
		send(event -> event.button().type(down ? SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN : SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP).which(OURS).button((byte) InputConstants.MOUSE_BUTTON_LEFT));
	}

	static void move(Minecraft minecraft, double x) {
		send(event -> event.motion().type(SDLEvents.SDL_EVENT_MOUSE_MOTION).which(OURS).xrel((float) x));
	}

	/** The window has another size. */
	static void size(Minecraft minecraft) {
		send(event -> event.window().type(SDLEvents.SDL_EVENT_WINDOW_PIXEL_SIZE_CHANGED).data1(minecraft.getWindow().getWidth()).data2(minecraft.getWindow().getHeight()));
	}

	private static void send(Consumer<SDL_Event> fill) {
		try (SDL_Event event = SDL_Event.calloc()) {
			fill.accept(event);
			if (!SDLEvents.SDL_PushEvent(event)) throw new AssertionError("SDL took no input");
		}
	}

	/** The game takes an event out of the queue. The test library throws all of them away, so this hands ours over. */
	public static void taken(SDL_Event event) {
		Minecraft minecraft = Minecraft.getInstance();
		long window = minecraft.getWindow().handle();
		switch (event.type()) {
			case SDLEvents.SDL_EVENT_KEY_DOWN, SDLEvents.SDL_EVENT_KEY_UP -> {
				SDL_KeyboardEvent key = event.key();
				if (key.which() == OURS) minecraft.keyboardHandler.keyPress(window, event.type() == SDLEvents.SDL_EVENT_KEY_DOWN ? InputConstants.PRESS : InputConstants.RELEASE, new KeyEvent(key.scancode(), 0, 0, false));
			}
			case SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN, SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP -> {
				if (event.button().which() == OURS) minecraft.mouseHandler.onButton(window, new MouseButtonInfo(event.button().button(), 0), event.type() == SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN ? InputConstants.PRESS : InputConstants.RELEASE);
			}
			case SDLEvents.SDL_EVENT_MOUSE_MOTION -> {
				SDL_MouseMotionEvent move = event.motion();
				if (move.which() == OURS) minecraft.mouseHandler.onMove(window, 0, 0, move.xrel(), 0); // Only the distance counts while playing
			}
			default -> {}
		}
	}

	/** Runs once, when the next picture is being drawn. */
	static void whileDrawing(Runnable action) {
		WHILE_DRAWING.add(action);
	}

	public static void drawing() {
		for (Runnable action; (action = WHILE_DRAWING.poll()) != null; ) action.run();
	}
}
