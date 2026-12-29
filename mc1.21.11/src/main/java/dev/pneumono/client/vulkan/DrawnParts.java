package dev.pneumono.client.vulkan;

import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.AABB;
import net.vulkanmod.render.chunk.RenderSection;
import net.vulkanmod.render.chunk.SectionGrid;
import net.vulkanmod.render.chunk.WorldRenderer;

/** The parts of the world that VulkanMod has in view, each 16 blocks wide, high and deep. */
public final class DrawnParts {
	/** Nothing in the game is this many parts long. A server can say that something is. */
	private static final int MANY = 4;

	private DrawnParts() {}

	/** Whether some of this room is in one of them. */
	public static boolean touch(AABB room) {
		int fromX = SectionPos.posToSectionCoord(room.minX), toX = SectionPos.posToSectionCoord(room.maxX);
		int fromY = SectionPos.posToSectionCoord(room.minY), toY = SectionPos.posToSectionCoord(room.maxY);
		int fromZ = SectionPos.posToSectionCoord(room.minZ), toZ = SectionPos.posToSectionCoord(room.maxZ);
		if (toX - fromX > MANY || toY - fromY > MANY || toZ - fromZ > MANY) return true;
		WorldRenderer world = WorldRenderer.getInstance();
		SectionGrid parts = world.getSectionGrid();
		for (int x = fromX; x <= toX; x++) {
			for (int y = fromY; y <= toY; y++) {
				for (int z = fromZ; z <= toZ; z++) {
					RenderSection part = parts.getSectionAtBlockPos(x << 4, y << 4, z << 4);
					if (part == null || part.getLastFrame() == world.getLastFrame()) return true;
				}
			}
		}
		return false;
	}
}
