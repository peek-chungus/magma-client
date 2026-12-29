package dev.pneumono.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.Corners;
import dev.pneumono.client.ItemFaces;
import dev.pneumono.client.OtherMods;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** Draws items with {@link ItemFaces}. Sodium has a hook at the same place, and only a higher priority than its 1000 puts this one before it. */
@Mixin(value = ItemRenderer.class, priority = 1100)
abstract class ItemFacesMixin {
	/** SkyHanni for example makes some items see-through. */
	@Unique private static final boolean pneumono$CHANGED = OtherMods.change(ItemRenderer.class);

	@WrapOperation(method = "renderItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderQuadList(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Ljava/util/List;[III)V"), require = 0)
	private static void pneumono$write(PoseStack poses, VertexConsumer out, List<BakedQuad> quads, int[] tints, int light, int overlay, Operation<Void> draw, @Local(argsOnly = true) RenderType type) {
		if (!pneumono$write(poses.last(), out, quads, tints, light, overlay, type)) draw.call(poses, out, quads, tints, light, overlay);
	}

	/** False if the game has to draw this item itself. */
	@Unique
	private static boolean pneumono$write(PoseStack.Pose pose, VertexConsumer out, List<BakedQuad> quads, int[] tints, int light, int overlay, RenderType type) {
		if (pneumono$CHANGED || !ItemFaces.on()) return false;
		VertexConsumer glint = null;
		if (out instanceof VertexMultiConsumerAccessor both) {
			glint = both.pneumono$first();
			out = both.pneumono$second();
			if (pneumono$corner(glint) != Corners.GLINT) return false;
		}
		if (pneumono$corner(out) != Corners.WHOLE) return false;
		int size = quads.size();
		for (int i = 0; i < size; i++) if (pneumono$face(quads.get(i)).moves()) return false;
		boolean culled = type.pipeline().isCull() && type.pipeline().getVertexShader().getNamespace().equals("minecraft") && BackFaces.start(pose.pose());
		for (int i = 0; i < size; i++) ItemFaces.add(pneumono$face(quads.get(i)), culled);
		// The glint only shows where the item does, so it needs no other faces.
		if (glint != null) ItemFaces.writeGlint((Corners.Room) glint, pose.pose());
		ItemFaces.write((Corners.Room) out, pose, light, overlay, tints);
		return true;
	}

	@Unique
	private static int pneumono$corner(VertexConsumer out) {
		return out instanceof Corners.Room room ? room.pneumono$corner() : 0;
	}

	@Unique
	private static ItemFaces.Face pneumono$face(BakedQuad quad) {
		return ((ItemFaces.Quad) (Object) quad).pneumono$face();
	}
}
