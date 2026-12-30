package dev.pneumono.client;

import dev.pneumono.client.platform.Game;
import dev.pneumono.core.Module;
import dev.pneumono.core.ServerRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/** Keeps features off on servers whose rules do not allow them. It knows a server by its address only. */
public final class ServerLock extends Module {
	private ServerRules.Rule active;
	/** The connection the player was told about. Networks move players between their servers without ending it. */
	private WeakReference<Connection> told = new WeakReference<>(null);

	ServerLock() {
		super("server_lock", "Server lock", "Turns off features that a server's rules do not allow, while you play there. Knows Hypixel, MCC Island, DonutSMP and PikaNetwork", Category.GAMEPLAY, true);
	}

	void tick(Minecraft mc) {
		ServerData server = mc.player == null ? null : mc.getCurrentServer();
		ServerRules.Rule rule = on() && server != null ? ServerRules.find(server.ip) : null;
		if (rule == active) return;
		active = rule;
		for (Module m : Modules.ALL) m.lock(rule != null && rule.modules().contains(m.id) ? rule.server() : null);
		Modules.SPRINT_TOGGLE.lockAlways(rule != null && rule.modules().contains("always_sprint") ? rule.server() : null);
		if (rule == null) return;
		Connection connection = mc.player.connection.getConnection();
		if (told.refersTo(connection)) return;
		List<String> stopped = new ArrayList<>(Modules.ALL.stream().filter(m -> m.lockedBy() != null && m.enabled.get()).map(m -> m.name).toList());
		if (Modules.SPRINT_TOGGLE.alwaysLockedBy() != null) stopped.add("Always sprint");
		if (stopped.isEmpty()) return;
		told = new WeakReference<>(connection);
		Game.showMessage("Off while you are on " + rule.server() + ", because of its rules: " + String.join(", ", stopped));
	}
}
