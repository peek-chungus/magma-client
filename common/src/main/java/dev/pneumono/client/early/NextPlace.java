package dev.pneumono.client.early;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.portal.PortalForcer;
import net.minecraft.world.level.storage.LevelData;

import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Minecraft lets a player stand in a nether portal for four seconds. Only then it looks for the portal at the other end, and loads
 * or makes the land there. After a death it only starts when they press Respawn. This does that work while the player waits. The
 * game still decides on its own where they come out. If they change their mind, the land is put away again after a second.
 */
public final class NextPlace {
	private static final ResourceKey<PoiType> PORTAL = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, Identifier.withDefaultNamespace("nether_portal"));
	/** As far as the game looks for a portal, in blocks. */
	private static final int LOOK_IN_NETHER = 16;
	private static final int LOOK_IN_OVERWORLD = 128;
	/** Out of the 50 ms that the server has for a tick. */
	private static final long LOOKING_NANOS = 20_000_000L;
	/** When it is time to start with the land where a new portal would be, even if there may be an old one further away. */
	private static final int LOOKING_TICKS = 20;
	/** The game forgets after a second that it was asked. */
	private static final int ASK_EVERY_TICKS = 10;
	private static final int RADIUS = PortalForcer.TICKET_RADIUS;

	private int ticks;
	private Iterator<BlockPos.MutableBlockPos> chunksToLookAt;
	/** The portals within reach at the other end, closest first. */
	private List<BlockPos> portals = List.of();

	/** Has to be called in every tick in which the player stands in a nether portal. */
	public void inPortal(ServerLevel here, ServerPlayer player) {
		ServerLevel there = here.getServer().getLevel(here.dimension() == Level.NETHER ? Level.OVERWORLD : Level.NETHER);
		if (there == null || !here.isAllowedToEnterPortal(there)) return;
		double scale = DimensionType.getTeleportationScale(here.dimensionType(), there.dimensionType());
		BlockPos place = there.getWorldBorder().clampToBounds(player.getX() * scale, player.getY(), player.getZ() * scale);
		boolean looking = look(there, place, there.dimension() == Level.NETHER ? LOOK_IN_NETHER : LOOK_IN_OVERWORLD);
		if (ticks++ % ASK_EVERY_TICKS != 0) return;
		if (!portals.isEmpty()) {
			ask(there, portals.getFirst(), RADIUS);
			// The game looks at the blocks of each one before it picks the closest.
			portals.stream().skip(1).forEach(portal -> ask(there, portal, 0));
		} else if (!looking || ticks > LOOKING_TICKS) {
			ask(there, place, RADIUS);
		}
	}

	/**
	 * Looks for portals like the game does. It has to look at up to 289 chunks on the way back from the Nether, one after the other,
	 * and remembers which ones it has seen until the world closes.
	 */
	private boolean look(ServerLevel there, BlockPos place, int distance) {
		if (chunksToLookAt == null) {
			BlockPos middle = new BlockPos(SectionPos.blockToSectionCoord(place.getX()), 0, SectionPos.blockToSectionCoord(place.getZ()));
			chunksToLookAt = BlockPos.spiralAround(middle, SectionPos.blockToSectionCoord(distance), Direction.EAST, Direction.SOUTH).iterator();
		}
		if (!chunksToLookAt.hasNext()) return false;
		PoiManager places = there.getPoiManager();
		long end = Util.getNanos() + LOOKING_NANOS;
		do {
			BlockPos chunk = chunksToLookAt.next();
			places.ensureLoadedAndValid(there, new BlockPos(SectionPos.sectionToBlockCoord(chunk.getX()), 0, SectionPos.sectionToBlockCoord(chunk.getZ())), 0);
		} while (chunksToLookAt.hasNext() && Util.getNanos() < end);
		if (chunksToLookAt.hasNext()) return true;
		portals = places.getInSquare(type -> type.is(PORTAL), place, distance, PoiManager.Occupancy.ANY)
				.map(PoiRecord::getPos)
				.sorted(Comparator.comparingDouble(portal -> portal.distSqr(place)))
				.toList();
		ticks = 0;
		return false;
	}

	/** Has to be called in every tick in which the player looks at the "You died!" screen. */
	public static void dead(ServerPlayer player) {
		// The player leaves the world a second after their death, and this is all that still counts on then.
		if (player.deathTime % ASK_EVERY_TICKS != 0) return;
		ServerPlayer.RespawnConfig bed = player.getRespawnConfig();
		LevelData.RespawnData place = bed != null ? bed.respawnData() : player.level().getServer().findRespawnDimension().getRespawnData();
		ServerLevel there = player.level().getServer().getLevel(place.dimension());
		if (there != null) ask(there, place.pos(), RADIUS);
	}

	/** With the kind of ticket that the game uses for the place where a player joins: it only loads the land, and nothing moves there. */
	private static void ask(ServerLevel level, BlockPos place, int radius) {
		level.getChunkSource().addTicketWithRadius(TicketType.PLAYER_SPAWN, new ChunkPos(SectionPos.blockToSectionCoord(place.getX()), SectionPos.blockToSectionCoord(place.getZ())), radius);
	}
}
