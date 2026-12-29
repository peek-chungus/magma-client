package dev.pneumono.client.hud;

import com.mojang.blaze3d.platform.Window;
import dev.pneumono.client.PneumonoClient;
import dev.pneumono.core.HudLayout;
import net.minecraft.client.Minecraft;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Xaero's Minimap starts out in the corner where our boxes do, and would be under them. They make room for it, wherever the
 * player puts it. The client does not depend on that mod, so this asks for it by name.
 */
final class Minimap {
	/** The coordinates that the mod writes under its map, or above it in the lower half of the screen. */
	private static final int TEXT = 12;

	private static MethodHandle session;
	private static MethodHandle active;
	private static MethodHandle x;
	private static MethodHandle y;
	private static MethodHandle width;
	private static MethodHandle height;

	static {
		try {
			Object map = Class.forName("xaero.hud.minimap.BuiltInHudModules").getField("MINIMAP").get(null);
			Class<?> type = Class.forName("xaero.hud.module.ModuleSession");
			MethodHandles.Lookup lookup = MethodHandles.publicLookup();
			active = lookup.findVirtual(type, "isActive", MethodType.methodType(boolean.class)).asType(MethodType.methodType(boolean.class, Object.class));
			x = lookup.findVirtual(type, "getEffectiveX", MethodType.methodType(int.class, int.class, double.class)).asType(MethodType.methodType(int.class, Object.class, int.class, double.class));
			y = lookup.findVirtual(type, "getEffectiveY", MethodType.methodType(int.class, int.class, double.class)).asType(x.type());
			width = lookup.findVirtual(type, "getWidth", MethodType.methodType(int.class, double.class)).asType(MethodType.methodType(int.class, Object.class, double.class));
			height = lookup.findVirtual(type, "getHeight", MethodType.methodType(int.class, double.class)).asType(width.type());
			session = lookup.findVirtual(map.getClass(), "getCurrentSession", MethodType.methodType(type)).bindTo(map).asType(MethodType.methodType(Object.class));
		} catch (ClassNotFoundException e) {
			// The player does not have it.
		} catch (ReflectiveOperationException | RuntimeException e) {
			PneumonoClient.LOGGER.warn("The HUD cannot keep clear of Xaero's Minimap: {}", e.toString());
		}
	}

	private Minimap() {}

	/** Tells the layout where the map is now. The game's GUI unit is given in HUD units. */
	static void keepFree(HudLayout layout, float gameUnit) {
		if (session == null) return;
		int left = 0, top = 0, right = 0, bottom = 0;
		try {
			Object map = (Object) session.invokeExact();
			if (map != null && (boolean) active.invokeExact(map)) {
				Window window = Minecraft.getInstance().getWindow();
				double scale = window.getGuiScale();
				int screen = window.getGuiScaledHeight();
				left = (int) x.invokeExact(map, window.getGuiScaledWidth(), scale);
				top = (int) y.invokeExact(map, screen, scale);
				right = left + (int) width.invokeExact(map, scale);
				bottom = top + (int) height.invokeExact(map, scale);
				if (top + bottom < screen) bottom += TEXT;
				else top -= TEXT;
			}
		} catch (Throwable e) {
			session = null;
			PneumonoClient.LOGGER.warn("The HUD cannot keep clear of Xaero's Minimap any more: {}", e.toString());
		}
		layout.keepFree((int) (left * gameUnit), (int) (top * gameUnit), (int) Math.ceil(right * gameUnit), (int) Math.ceil(bottom * gameUnit));
	}
}
