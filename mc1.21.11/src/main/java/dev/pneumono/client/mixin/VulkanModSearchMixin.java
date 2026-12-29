package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pneumono.client.WideView;
import dev.pneumono.core.KeptView.Step;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * To know what to draw, VulkanMod 0.6.8 searches all loaded parts of the world for those in view. While you walk or fly, it does so for
 * every single frame, which was a quarter of all the game's own work. Now it searches a slightly wider view and keeps what it found until
 * you have moved or turned far enough. That also fills a gap: while you only turn, it searched every two degrees, so until then a
 * strip at the edge of the screen could be missing.
 */
@Pseudo
@Mixin(targets = "net.vulkanmod.render.chunk.WorldRenderer", remap = false)
abstract class VulkanModSearchMixin {
	/** Whether something changed in the world, so that a new search is needed even if nothing moved. */
	@Unique private boolean pneumono$changed;
	/** Whether the two other hooks are there. Without them the first one has to leave everything as it is. */
	@Unique private boolean pneumono$seesChanges, pneumono$setsView;
	@Unique private Step pneumono$step = Step.EXACT;

	/** What VulkanMod knew before it looks whether the player moved. */
	@ModifyExpressionValue(method = "setupRenderer", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, ordinal = 0,
			target = "Lnet/vulkanmod/render/chunk/WorldRenderer;graphNeedsUpdate:Z"), require = 0)
	private boolean pneumono$changes(boolean changed) {
		pneumono$seesChanges = true;
		return pneumono$changed = changed;
	}

	/** Its answer after it looked. */
	@WrapOperation(method = "setupRenderer", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, ordinal = 0,
			target = "Lnet/vulkanmod/render/chunk/WorldRenderer;graphNeedsUpdate:Z"), require = 0)
	private void pneumono$isNeeded(@Coerce Object self, boolean needed, Operation<Void> set, @Local(argsOnly = true) Camera camera, @Local(argsOnly = true) Frustum frustum,
			@Local(argsOnly = true, ordinal = 0) boolean frozen, @Local(argsOnly = true, ordinal = 1) boolean spectator) {
		if (pneumono$seesChanges && pneumono$setsView && !frozen && WideView.on()) {
			pneumono$step = WideView.step(frustum, pneumono$state(camera, spectator), pneumono$changed);
			needed = pneumono$step != Step.KEEP;
		} else {
			pneumono$step = Step.EXACT;
			needed |= WideView.forget();
		}
		set.call(self, needed);
	}

	@ModifyArg(method = "setupRenderer", at = @At(value = "INVOKE", target = "Lnet/vulkanmod/render/chunk/graph/SectionGraph;update"), index = 1, require = 0)
	private Frustum pneumono$widen(Frustum frustum) {
		pneumono$setsView = true;
		return pneumono$step == Step.WIDE ? WideView.around(frustum) : frustum;
	}

	/** What the search depends on besides the view. */
	@Unique
	private static int pneumono$state(Camera camera, boolean spectator) {
		Minecraft minecraft = Minecraft.getInstance();
		int state = minecraft.smartCull ? 1 : 0;
		if (spectator && minecraft.level.getBlockState(camera.blockPosition()).isSolidRender()) state |= 2;
		// VulkanMod moves its parts of the world along by less exact numbers. Millions of blocks out, those are a bit ahead at times.
		Vec3 eyes = camera.position();
		if (SectionPos.posToSectionCoord((float) eyes.x) != SectionPos.posToSectionCoord(eyes.x)) state |= 4;
		if (SectionPos.posToSectionCoord((float) eyes.z) != SectionPos.posToSectionCoord(eyes.z)) state |= 8;
		return state;
	}
}
