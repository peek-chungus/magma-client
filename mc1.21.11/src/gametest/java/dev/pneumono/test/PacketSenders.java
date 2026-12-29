package dev.pneumono.test;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;

/** Which connection last sent a packet to the client, and which one to the server. */
public final class PacketSenders {
	private static volatile Connection toClient;
	private static volatile Connection toServer;

	private PacketSenders() {
	}

	public static void sent(Connection from) {
		if (from.getSending() == PacketFlow.CLIENTBOUND) toClient = from;
		else toServer = from;
	}

	/** True when packets that are still on their way never arrive, because their connection is closed. */
	public static boolean closed(PacketFlow direction) {
		Connection sender = direction == PacketFlow.CLIENTBOUND ? toClient : toServer;
		return sender != null && !sender.isConnected();
	}
}
