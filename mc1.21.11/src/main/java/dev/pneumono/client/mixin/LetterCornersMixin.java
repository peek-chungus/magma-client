package dev.pneumono.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.Corners;
import dev.pneumono.client.Modules;
import dev.pneumono.client.OtherMods;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.util.ARGB;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Writes a letter in one go. The game writes one number at a time, and makes a throwaway thing for each of its four corners. */
@Mixin(BakedSheetGlyph.class)
abstract class LetterCornersMixin {
	@Unique private static final boolean pneumono$CHANGED = OtherMods.change(BakedSheetGlyph.class);
	@Shadow @Final private float u0, u1, v0, v1, left, right, up, down;

	@Shadow
	private static float extraThickness(boolean bold) {
		throw new AssertionError();
	}

	@Shadow
	private float shearTop() {
		throw new AssertionError();
	}

	@Shadow
	private float shearBottom() {
		throw new AssertionError();
	}

	@Inject(method = "render(ZFFFLorg/joml/Matrix4f;Lcom/mojang/blaze3d/vertex/VertexConsumer;IZI)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void pneumono$write(boolean italic, float x, float y, float z, Matrix4f m, VertexConsumer out, int color, boolean bold, int light, CallbackInfo info) {
		if (pneumono$CHANGED || !(out instanceof Corners.Room room) || room.pneumono$corner() != Corners.LETTER || !Modules.FAST_DRAWING.on()) return;
		float x0 = x + left, x1 = x + right, y0 = y + up, y1 = y + down, thick = extraThickness(bold);
		float top = italic ? shearTop() : 0, bottom = italic ? shearBottom() : 0;
		int tint = ARGB.toABGR(color);
		long to = room.pneumono$room(4);
		pneumono$corner(to, m, x0 + top - thick, y0 - thick, z, tint, u0, v0, light);
		pneumono$corner(to + Corners.LETTER, m, x0 + bottom - thick, y1 + thick, z, tint, u0, v1, light);
		pneumono$corner(to + 2 * Corners.LETTER, m, x1 + bottom + thick, y1 + thick, z, tint, u1, v1, light);
		pneumono$corner(to + 3 * Corners.LETTER, m, x1 + top + thick, y0 - thick, z, tint, u1, v0, light);
		info.cancel();
	}

	@Unique
	private static void pneumono$corner(long to, Matrix4f m, float x, float y, float z, int color, float u, float v, int light) {
		MemoryUtil.memPutLong(to, Corners.two(Corners.x(m, x, y, z), Corners.y(m, x, y, z)));
		MemoryUtil.memPutLong(to + 8, Corners.two(Float.floatToRawIntBits(Corners.z(m, x, y, z)), color));
		MemoryUtil.memPutLong(to + 16, Corners.two(u, v));
		MemoryUtil.memPutInt(to + 24, light);
	}
}
