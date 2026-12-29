package dev.pneumono.client.mixin;

import dev.pneumono.client.PneumonoClient;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.reflect.Method;

/**
 * Keeps glass, water and ice in the right order in VulkanMod 0.6.8. They are drawn from the farthest face to the nearest, because a
 * near one hides whatever is drawn after it. They get a new order when the player has moved a bit, but parts were missing in two cases:
 * <ul>
 * <li>Only what was in view just then got the new order. So after walking on and turning around, the old one was used until the next
 * step. Now every part of the world gets a new order when it comes into view, if it needs one.
 * <li>If blocks had just changed, the order was still made from the old faces, but came after the new ones and was used for them.
 * Now it waits until the new faces are there.
 * </ul>
 * All of this runs on the render thread.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.RenderSection", remap = false)
abstract class VulkanModSortMixin {
	/** How far the player can move before the order changes, squared. The same as in VulkanMod. */
	@Unique private static final float pneumono$STEP = 2;
	/** Far away, the order only changes when it is seen from another side. This is about 7 degrees, squared. */
	@Unique private static final float pneumono$TURN = 1 / 64F;
	/** By name, because VulkanMod is not there when this compiles. */
	@Unique private static Method pneumono$sort, pneumono$isSeeThrough;
	/** What makes the order, and the player's eyes. Both are the same for every part of the world, and the eyes move along. */
	@Unique private static Object pneumono$builders;
	@Unique private static Vector3d pneumono$eyes;

	@Shadow public int xOffset, yOffset, zOffset;
	@Shadow private boolean dirty;
	@Unique private boolean pneumono$seeThrough;
	/** Whether new faces are on their way. */
	@Unique private boolean pneumono$rebuilding;
	/** Whether a new order was asked for since the blocks changed. */
	@Unique private boolean pneumono$asked;
	/** Where the player's eyes were when the faces got their order. */
	@Unique private float pneumono$x, pneumono$y, pneumono$z;

	@Inject(method = "rebuildChunkAsync", at = @At("HEAD"), require = 0)
	private void pneumono$remember(@Coerce Object builders, @Coerce Object regions, Vector3d eyes, CallbackInfoReturnable<Boolean> info) {
		pneumono$builders = builders;
		pneumono$eyes = eyes;
	}

	@Inject(method = "createCompileTask", at = @At("RETURN"), require = 0)
	private void pneumono$rebuild(@Coerce Object regions, Vector3d eyes, CallbackInfoReturnable<?> info) {
		pneumono$rebuilding = info.getReturnValue() != null;
		pneumono$orderedFrom(eyes);
	}

	@Inject(method = "cancelTasks", at = @At("HEAD"), require = 0)
	private void pneumono$cancel(CallbackInfoReturnable<Boolean> info) {
		pneumono$rebuilding = false;
		pneumono$asked = false;
	}

	@Inject(method = "resortTransparency", at = @At("HEAD"), cancellable = true, require = 0)
	private void pneumono$wait(@Coerce Object builders, Vector3d eyes, CallbackInfoReturnable<Boolean> info) {
		if (PneumonoClient.BASELINE) return;
		if (pneumono$rebuilding || pneumono$moved(eyes) == 0) {
			info.setReturnValue(false);
			return;
		}
		pneumono$asked = true;
		pneumono$orderedFrom(eyes);
	}

	@Inject(method = "setCompiledSection", at = @At("RETURN"), require = 0)
	private void pneumono$rebuilt(@Coerce Object faces, CallbackInfo info) {
		pneumono$rebuilding = false;
		// With many changes in a row, these can still be older than the last change. An order that was asked for since then may then
		// belong to other faces.
		if (pneumono$asked) pneumono$x = Float.NaN;
		try {
			if (pneumono$isSeeThrough == null) pneumono$isSeeThrough = faces.getClass().getMethod("hasTransparencyState");
			pneumono$seeThrough = !PneumonoClient.BASELINE && (boolean) pneumono$isSeeThrough.invoke(faces);
		} catch (ReflectiveOperationException e) {
			pneumono$changed(e);
		}
	}

	/** Called for everything in view, whenever faces arrive or the player moves or turns. */
	@Inject(method = "setLastFrame", at = @At("HEAD"), require = 0)
	private void pneumono$inView(CallbackInfoReturnable<Boolean> info) {
		if (!pneumono$seeThrough || pneumono$rebuilding || dirty) return;
		Vector3d eyes = pneumono$eyes;
		if (eyes == null) return;
		float moved = pneumono$moved(eyes);
		if (moved <= pneumono$STEP) return;
		float x = xOffset + 8 - (float) eyes.x, y = yOffset + 8 - (float) eyes.y, z = zOffset + 8 - (float) eyes.z;
		if (moved < (x * x + y * y + z * z) * pneumono$TURN) return;
		try {
			if (pneumono$sort == null) pneumono$sort = getClass().getMethod("resortTransparency", pneumono$builders.getClass(), Vector3d.class);
			pneumono$sort.invoke(this, pneumono$builders, eyes);
		} catch (ReflectiveOperationException e) {
			pneumono$seeThrough = false;
			pneumono$changed(e);
		}
	}

	@Unique
	private void pneumono$orderedFrom(Vector3d eyes) {
		pneumono$x = (float) eyes.x;
		pneumono$y = (float) eyes.y;
		pneumono$z = (float) eyes.z;
	}

	/** How far the player has moved since then, squared. Not a number if the faces need a new order in any case. */
	@Unique
	private float pneumono$moved(Vector3d eyes) {
		float x = (float) eyes.x - pneumono$x, y = (float) eyes.y - pneumono$y, z = (float) eyes.z - pneumono$z;
		return x * x + y * y + z * z;
	}

	@Unique
	private static void pneumono$changed(Exception e) {
		PneumonoClient.LOGGER.warn("VulkanMod changed, so parts of glass and water may be missing", e);
	}
}
