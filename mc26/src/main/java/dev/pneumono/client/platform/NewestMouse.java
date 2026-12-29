package dev.pneumono.client.platform;

import com.mojang.blaze3d.platform.SDLEventHandler;
import dev.pneumono.client.mixin.SDLEventHandlerAccessor;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDL_Event;

/**
 * Reads the mouse once more halfway a frame, and nothing but the mouse. Keys, clicks, files and changes of the window stay in line until
 * the game asks for input itself, between two frames. It isn't made for them any earlier.
 */
public final class NewestMouse {
	private static final SDL_Event.Buffer NEXT = SDL_Event.create(1);

	private NewestMouse() {}

	public static void read(SDLEventHandler input) {
		SDLEvents.SDL_PumpEvents();
		while (SDLEvents.SDL_PeepEvents(NEXT, SDLEvents.SDL_GETEVENT, SDLEvents.SDL_EVENT_MOUSE_MOTION, SDLEvents.SDL_EVENT_MOUSE_MOTION) > 0) {
			((SDLEventHandlerAccessor) input).pneumono$handleMouseMotionEvent(NEXT.get(0));
		}
	}
}
