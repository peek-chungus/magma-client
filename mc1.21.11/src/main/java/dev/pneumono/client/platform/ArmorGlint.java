package dev.pneumono.client.platform;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pneumono.client.BackFaces;
import dev.pneumono.client.CardCorners;
import dev.pneumono.client.Corners;
import dev.pneumono.client.Modules;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.lwjgl.system.MemoryUtil;

/**
 * Enchanted armor is drawn twice: first the armor, and then the glint over it. For the glint, the game moves the whole body and works out
 * every corner once more, although they all end up in the same place. This keeps the corners of the armor instead. Sides that were left out
 * there are then missing here too, which is fine, because the glint only shows where the armor does. If the graphics card works out the
 * corners, it gets the same faces twice. The newest Minecraft draws both at once. Render thread only.
 */
public final class ArmorGlint {
	/** Something with a model that is about to be drawn. */
	public interface Drawing {
		/** What the armor and its glint share, or null for everything else. */
		ArmorGlint pneumono$glint();

		void pneumono$glint(ArmorGlint glint);
	}

	/** How many glints were drawn this way so far. Only the test reads it. */
	public static int drawn;
	private static SubmitNodeStorage.ModelSubmit<?> last;
	/** The corners of all enchanted armor in this round of drawing. */
	private static long memory;
	private static int size, used, round;
	/** How many corners there were before the armor that is being drawn, and how many entries for the graphics card. */
	private static int before, shown;

	/** Where the corners of this armor are, how many there are, and from which round. */
	private int at, corners, from = -1;
	/** If the graphics card works them out, {@link #at} is the first entry for it, and this is behind the last one. Otherwise 0. */
	private int end;

	private ArmorGlint() {}

	/** Everything that was waiting is drawn now, so nothing from before is needed. */
	public static void newRound() {
		last = null;
		used = 0;
		round++;
	}

	/** Called for everything with a model, in order. If this is the glint of the armor just before it, both get to know. */
	public static void add(SubmitNodeStorage.ModelSubmit<?> now, RenderType type) {
		SubmitNodeStorage.ModelSubmit<?> armor = last;
		last = now;
		if (type != RenderTypes.armorEntityGlint() || armor == null || BackFaces.SHADERS || !Modules.FAST_DRAWING.on()) return;
		if (armor.model() != now.model() || armor.state() != now.state() || armor.sprite() != null || !armor.pose().pose().equals(now.pose().pose())) return;
		ArmorGlint glint = new ArmorGlint();
		of(armor, glint);
		of(now, glint);
	}

	/** Whether this is a glint, and its armor has been drawn. */
	public static boolean ready(SubmitNodeStorage.ModelSubmit<?> model, VertexConsumer out) {
		ArmorGlint glint = of(model);
		return glint != null && glint.from == round && out instanceof Corners.Room room && room.pneumono$corner() == Corners.GLINT
				&& (glint.end == 0 || room.pneumono$mesh(glint.corners / 4) != null);
	}

	/** Draws the glint. False if the game has to draw this. */
	public static boolean draw(SubmitNodeStorage.ModelSubmit<?> model, VertexConsumer out) {
		if (!ready(model, out)) {
			if (out instanceof MobBoxes.Room room) before = room.pneumono$count();
			shown = CardCorners.shown().count();
			return false;
		}
		ArmorGlint glint = of(model);
		Corners.Room room = (Corners.Room) out;
		if (glint.end > 0) room.pneumono$mesh(glint.corners / 4).again(glint.at, glint.end);
		if (glint.corners > 0) {
			long to = room.pneumono$room(glint.corners);
			if (glint.end == 0) MemoryUtil.memCopy(memory + glint.at, to, (long) glint.corners * Corners.GLINT);
		}
		drawn++;
		return true;
	}

	/** Keeps the corners of this armor, which the game has just drawn. */
	public static void keep(SubmitNodeStorage.ModelSubmit<?> model, VertexConsumer out) {
		ArmorGlint glint = of(model);
		if (glint == null || !(out instanceof MobBoxes.Room room) || room.pneumono$corner() != Corners.WHOLE) return;
		int corners = room.pneumono$count() - before, end = used + corners * Corners.GLINT;
		CardCorners.Mesh mesh = room.pneumono$onCard();
		if (mesh != null) {
			if (mesh.faces() * 4 != room.pneumono$count()) return; // Some are written and some are not, so the game has to do it.
			glint.at = shown;
			glint.end = CardCorners.shown().count();
			glint.corners = corners;
			glint.from = round;
			return;
		}
		if (end > size) memory = MemoryUtil.nmemReallocChecked(memory, size = Math.max(end, size * 2));
		long from = room.pneumono$last(corners);
		for (long to = memory + used; to < memory + end; from += Corners.WHOLE, to += Corners.GLINT) {
			MemoryUtil.memPutLong(to, MemoryUtil.memGetLong(from));
			MemoryUtil.memPutInt(to + 8, MemoryUtil.memGetInt(from + 8));
			MemoryUtil.memPutLong(to + 12, MemoryUtil.memGetLong(from + 16));
		}
		glint.at = used;
		glint.corners = corners;
		glint.from = round;
		used = end;
	}

	private static ArmorGlint of(SubmitNodeStorage.ModelSubmit<?> model) {
		return ((Drawing) (Object) model).pneumono$glint();
	}

	private static void of(SubmitNodeStorage.ModelSubmit<?> model, ArmorGlint glint) {
		((Drawing) (Object) model).pneumono$glint(glint);
	}
}
