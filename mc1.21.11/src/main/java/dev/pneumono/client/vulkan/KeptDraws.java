package dev.pneumono.client.vulkan;

import dev.pneumono.client.WideView;
import net.minecraft.core.SectionPos;
import net.vulkanmod.Initializer;
import net.vulkanmod.vulkan.memory.buffer.IndirectBuffer;
import org.joml.Vector3d;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkCommandBuffer;

/**
 * VulkanMod draws the land in pieces of up to 512 parts of the world, and for each piece it writes a list for the graphics card: where
 * the faces are that it should draw. With a far view these are thousands of entries, and it wrote all of them again in every frame.
 * But a list only changes with a new search for what is in view, with new faces, or when the eyes cross the border of a part of the
 * world, because then other sides face away. Until then it is kept here. One for each piece of land and kind of block, render thread only.
 */
public final class KeptDraws {
	/** One entry, as VulkanMod writes it: with 12 bytes that nobody uses. */
	private static final int SIZE = 32;
	/** Each search empties the lists of what is in view. */
	private static int searches;
	/** For the tests: how many lists were written, how often one was used again, and how many of those were wrong if all get written anyway. */
	public static long written, again, wrong;
	public static boolean checkAll;

	private long list;
	private int room, count;
	/** Whether what gets written now should be the same as what is kept. */
	private boolean checking;
	private int search = -1, changes, x, y, z;
	private boolean sides;

	public static boolean on() {
		return WideView.on();
	}

	public static void search() {
		searches++;
	}

	/** Whether what is kept is still right. If not, it gets written again now, and is empty until then. */
	public boolean check(Vector3d eye, int changes) {
		int x = SectionPos.posToSectionCoord(eye.x), y = SectionPos.posToSectionCoord(eye.y), z = SectionPos.posToSectionCoord(eye.z);
		boolean sides = Initializer.CONFIG.backFaceCulling;
		if (search == searches && this.changes == changes && this.x == x && this.y == y && this.z == z && this.sides == sides) {
			again++;
			checking = checkAll;
			return !checking;
		}
		search = searches;
		this.changes = changes;
		this.x = x;
		this.y = y;
		this.z = z;
		this.sides = sides;
		count = 0;
		written++;
		return false;
	}

	/** @param list what VulkanMod wrote */
	public void keep(long list, int count) {
		if (checking) {
			checking = false;
			boolean same = count == this.count;
			// VulkanMod only writes the first five numbers of each entry.
			for (int i = 0; same && i < count * SIZE; i += i % SIZE == 16 ? 16 : 4) same = MemoryUtil.memGetInt(list + i) == MemoryUtil.memGetInt(this.list + i);
			if (!same) wrong++;
		}
		if (count > room) {
			room = count + count / 4;
			this.list = MemoryUtil.nmemReallocChecked(this.list, (long) room * SIZE);
		}
		MemoryUtil.memCopy(list, this.list, (long) count * SIZE);
		this.count = count;
	}

	/** @param lists where the graphics card reads the lists of this frame */
	public void draw(VkCommandBuffer frame, IndirectBuffer lists) {
		if (count == 0) return;
		lists.recordCopyCmd(MemoryUtil.memByteBuffer(list, count * SIZE));
		VK10.vkCmdDrawIndexedIndirect(frame, lists.getId(), lists.getOffset(), count, SIZE);
	}

	/** VulkanMod is through with this piece. If it did not call {@link #keep}, there is nothing to draw. */
	public void end() {
		if (checking && count > 0) wrong++;
		checking = false;
	}

	/** The world is gone. */
	public void free() {
		MemoryUtil.nmemFree(list);
		list = 0;
		room = count = 0;
		search = -1;
	}

	/** One piece of land. */
	public interface Land {
		/** Faces of it came, went or moved. */
		void pneumono$changed();
	}
}
