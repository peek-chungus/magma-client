package dev.pneumono.client.platform;

import net.minecraft.client.renderer.culling.Frustum;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** What the hooks into Sodium share, for one frame. By name, because Sodium is not there when this compiles. */
public final class SodiumView {
	/** A bit for each hook that has run. If one of them is missing, the others have to leave everything as it is. */
	public static final int SKIPS_LIST = 1, SKIPS_EXACT = 2, SKIPS_SEARCH = 4, SEES_SEARCH = 8, ALL = 15;
	private static final MethodHandle FOG_END, VIEWPORT, LISTS;

	public static int hooks;
	/** Whether Sodium may keep its list in this frame. */
	public static boolean keep;
	/** Whether its list is for the wider view. */
	public static boolean wide;
	/** Whether the search for the wider view has started. It has to wait for the one before, which can take longer than a frame. */
	public static boolean started;

	static {
		MethodHandles.Lookup lookup = MethodHandles.publicLookup();
		MethodHandle fogEnd = null, viewport = null, lists = null;
		try {
			fogEnd = lookup.unreflect(Class.forName("net.caffeinemc.mods.sodium.client.util.FogParameters").getMethod("cullDistance")).asType(MethodType.methodType(float.class, Object.class));
			viewport = lookup.unreflect(Frustum.class.getMethod("sodium$createViewport")).asType(MethodType.methodType(Object.class, Frustum.class));
			lists = lookup.unreflect(Class.forName("net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager").getMethod("getRenderLists")).asType(MethodType.methodType(Object.class, Object.class));
		} catch (ReflectiveOperationException e) {
			// Another Sodium. Then it stays as it is.
		}
		FOG_END = fogEnd;
		VIEWPORT = viewport;
		LISTS = lists;
	}

	private SodiumView() {}

	public static boolean ready() {
		return hooks == ALL && FOG_END != null && VIEWPORT != null;
	}

	/** Sodium looks no further than this, because the fog hides the rest. */
	public static float fogEnd(Object fog) {
		try {
			return (float) FOG_END.invokeExact(fog);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	/** What Sodium makes out of the game's view. */
	public static Object viewport(Frustum frustum) {
		try {
			return (Object) VIEWPORT.invokeExact(frustum);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	/** What Sodium draws, sorted by region. A new object each time it changes. Null if this is another Sodium. */
	public static Object lists(Object manager) {
		if (LISTS == null) return null;
		try {
			return (Object) LISTS.invokeExact(manager);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}
}
