package dev.pneumono.client.early;

import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;

/** Where the strongholds of a world can be, and where they are. The second takes much longer to find out. */
public interface Strongholds {
	/** Whether this chunk is too far away from every place where one can be. Then it has none, without knowing where they are. */
	boolean pneumono$noneNear(ConcentricRingsStructurePlacement strongholds, int chunkX, int chunkZ);
}
