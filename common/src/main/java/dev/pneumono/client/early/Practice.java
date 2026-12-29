package dev.pneumono.client.early;

import dev.pneumono.client.PneumonoClient;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.local.LocalAddress;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.world.level.ChunkPos;

import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Java runs code slowly until it was used often enough to be compiled. That is why the first chunk of the first world takes about
 * 20 times as long as later ones. This does such things once while the player is on the title screen, so that they are quick when
 * it matters. Nothing of it is kept, and it has nothing to do with any world, so no world comes out different.
 */
public final class Practice {
	private static final int CHUNKS = 12;
	private static final CountDownLatch FIRST_CHUNK = new CountDownLatch(1);
	private static final AtomicInteger DONE = new AtomicInteger();
	private static volatile boolean started;

	private Practice() {}

	static void start() {
		if (started) return;
		started = true;
		inBackground("make land", Practice::makeLand);
		inBackground("connect", () -> {
			connect();
			setUpMessages();
		});
	}

	private static void inBackground(String what, Runnable work) {
		Thread.ofPlatform().daemon().name("pneumono practice, " + what).priority(Thread.NORM_PRIORITY).start(() -> {
			long start = System.nanoTime();
			try {
				work.run();
				DONE.incrementAndGet();
				PneumonoClient.LOGGER.info("Practice: {} took {} ms", what, (System.nanoTime() - start) / 1_000_000);
			} catch (RuntimeException | LinkageError e) {
				// It would only have saved time. Another mod may need a real world for this.
				PneumonoClient.LOGGER.info("Practice: could not {}", what, e);
			}
		});
	}

	/** Whether everything has been tried once and worked. */
	static boolean worked() {
		return DONE.get() == 2;
	}

	/** Makes the ground of a few chunks. */
	private static void makeLand() {
		try {
			PracticeLand land = new PracticeLand();
			for (int i = 0; i < CHUNKS; i++) {
				// Far apart, so that there is a bit of everything
				land.make(new ChunkPos(37 * i, 53 * i));
				FIRST_CHUNK.countDown();
			}
		} finally {
			FIRST_CHUNK.countDown();
		}
	}

	/** Making the first chunk can make other mods look at all blocks. This is for when they must be done with that. */
	public static void waitForFirstChunk() {
		if (!started) return;
		try {
			FIRST_CHUNK.await();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	/**
	 * The game sets up all kinds of messages between it and a server, about 250, when it needs the first of them. That is halfway
	 * through joining, and everything else waits for it.
	 */
	private static void setUpMessages() {
		Objects.requireNonNull(ConfigurationProtocols.CLIENTBOUND);
		Objects.requireNonNull(GameProtocols.CLIENTBOUND_TEMPLATE);
	}

	/**
	 * The game talks to its own server through the network library, without going through the network. The first time, that library
	 * asks the system for all network cards, which takes Windows 0.1 s, or a lot more with a few VPNs.
	 */
	private static void connect() {
		EventLoopGroupHolder inside = EventLoopGroupHolder.local();
		@ChannelHandler.Sharable
		class Nothing extends ChannelInboundHandlerAdapter {}
		Channel server = new ServerBootstrap().group(inside.eventLoopGroup()).channel(inside.serverChannelCls()).childHandler(new Nothing()).bind(LocalAddress.ANY).syncUninterruptibly().channel();
		try {
			new Bootstrap().group(inside.eventLoopGroup()).channel(inside.channelCls()).handler(new Nothing()).connect(server.localAddress()).syncUninterruptibly().channel().close().syncUninterruptibly();
		} finally {
			server.close().syncUninterruptibly();
		}
	}
}
