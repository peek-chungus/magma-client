package dev.pneumono.client;

import dev.pneumono.client.mixin.FrustumAccessor;
import dev.pneumono.core.KeptView;
import dev.pneumono.core.KeptView.Step;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import org.joml.Matrix4f;

/** Spares the mods that draw the world most of their searches for what is in view, see {@link KeptView}. Render thread only. */
public final class WideView {
	private static final KeptView KEPT = new KeptView();
	private static final float[] VIEW = new float[16];

	private WideView() {}

	/** Whether the feature is on. Beryl searches the world once more for its shadows and writes that over the first list. */
	public static boolean on() {
		return !PneumonoClient.BASELINE && !BackFaces.SHADERS && Modules.FAST_DRAWING.on();
	}

	/**
	 * What to do in this frame.
	 *
	 * @param frustum what the player sees
	 * @param state anything besides the view that the search depends on
	 * @param wanted whether a new search is needed in any case
	 */
	public static Step step(Frustum frustum, int state, boolean wanted) {
		double x = frustum.getCamX(), y = frustum.getCamY(), z = frustum.getCamZ();
		((FrustumAccessor) frustum).pneumono$matrix().get(VIEW);
		long section = SectionPos.asLong(SectionPos.posToSectionCoord(x), SectionPos.posToSectionCoord(y), SectionPos.posToSectionCoord(z));
		return KEPT.step(VIEW, x, y, z, section, state, wanted, System.nanoTime());
	}

	/** What to search instead, after {@link #step} said so. */
	public static Frustum around(Frustum frustum) {
		Frustum wide = new Frustum(new Matrix4f(), new Matrix4f().set(KEPT.wide));
		wide.prepare(frustum.getCamX(), frustum.getCamY(), frustum.getCamZ());
		return wide;
	}

	/** For frames without a step. True if a new search is needed now, because the last one was for the wider view. */
	public static boolean forget() {
		return KEPT.forget();
	}

	/** How often a step was taken so far. For the tests. */
	public static int count(Step step) {
		return KEPT.steps[step.ordinal()];
	}
}
