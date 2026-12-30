package dev.pneumono.core;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Features that a server's own published rules do not allow, or that its rules say to treat as not allowed.
 * Read the linked page again before changing a line. An id may belong to a feature that is not in this build.
 */
public final class ServerRules {
	/** The features to keep off on every address that ends in the domain. */
	public record Rule(String server, String domain, Set<String> modules) {}

	private static final List<Rule> RULES = List.of(
			// "Allowed Modifications", read 2026-12-29: a HUD may not add information the player would not normally have,
			// and anything that does not clearly fit an allowed kind counts as disallowed. It names auto-sprint as disallowed.
			// Seeing and playing on while a resource pack loads fits none of the allowed kinds.
			// https://support.hypixel.net/hc/en-us/articles/6472550754962
			new Rule("Hypixel", "hypixel.net", Set.of("food", "fog", "no_fog", "always_sprint", "keep_playing")),
			// Read 2026-12-29: seeing your own saturation is allowed, seeing further than normal is not listed as allowed.
			// "Auto-movement mods" are not.
			// Seeing more than the normal game while a resource pack loads is not listed either.
			// https://mcchampionship.com/help/mods
			new Rule("MCC Island", "mccisland.net", Set.of("fog", "no_fog", "always_sprint", "keep_playing")));

	private ServerRules() {}

	/** The rule for an address as typed in the server list, or null. */
	public static Rule find(String address) {
		if (address == null) return null;
		String host = host(address);
		for (Rule rule : RULES) if (host.equals(rule.domain) || host.endsWith("." + rule.domain)) return rule;
		return null;
	}

	private static String host(String address) {
		String host = address.strip().toLowerCase(Locale.ROOT);
		int port = host.lastIndexOf(':');
		if (port >= 0) host = host.substring(0, port);
		return host.endsWith(".") ? host.substring(0, host.length() - 1) : host;
	}
}
