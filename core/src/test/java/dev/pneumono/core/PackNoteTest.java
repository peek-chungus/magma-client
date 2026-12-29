package dev.pneumono.core;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PackNoteTest {
	private static final String INSTALLED = "31946daedaf6259609c714304fc7a65ccc4129882bd20679670dc6a743ea1b64";

	@TempDir Path game;

	@Test void saysWhatIsNewest() throws IOException {
		HttpServer website = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		website.createContext("/pack.toml", exchange -> {
			exchange.sendResponseHeaders(200, 2);
			exchange.getResponseBody().write("39".getBytes());
			exchange.close();
		});
		website.start();
		String address = "http://localhost:" + website.getAddress().getPort();
		Path note = game.resolve(".pneumono/newest-pack.txt");
		try {
			PackNote.write(game, address + "/pack.toml");
			assertEquals("0b918943df0962bc7a1824c0555a389347b4febdc7cf9d1254406d80ce44e3f9", Files.readString(note));

			Files.writeString(game.resolve("packwiz.json"), "{\"packFileHash\":{\"type\":\"sha256\",\"value\":\"" + INSTALLED + "\"},\"cachedFiles\":{}}");
			PackNote.write(game, address + "/gone.toml");
			assertEquals(INSTALLED, Files.readString(note));
		} finally {
			website.stop(0);
		}
		Files.delete(note);
		PackNote.write(game, address + "/pack.toml");
		assertEquals(INSTALLED, Files.readString(note), "without internet");
	}

	@Test void noNoteIfNothingIsKnown() {
		assertThrows(NoSuchFileException.class, () -> PackNote.write(game, "http://localhost:1/pack.toml"));
		assertFalse(Files.exists(game.resolve(".pneumono")));
	}
}
